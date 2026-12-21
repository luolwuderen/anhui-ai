#!/usr/bin/env bash
# 初始化 Dify：建管理员（仅首次）、登录、建工作流应用、签发应用 API Key，
# 最后打印可直接填进「系统管理 / 参数配置」的四个参数值。
#
# 用法：
#   bash deploy/dify/init-admin.sh
#   ADMIN_EMAIL=admin@example.com APP_NAME=债券审核编排 bash deploy/dify/init-admin.sh
#
# 说明：Dify 控制台接口随版本可能调整，任一步失败脚本会打印响应体并给出手工兜底步骤，
# 不会伪造成功。管理员口令默认取 deploy/dify/.env 的 INIT_PASSWORD。
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
ENV_FILE="$ROOT/deploy/dify/.env"

[ -f "$ENV_FILE" ] || { echo "[dify] 未找到 deploy/dify/.env，请先执行 start-dify.sh" >&2; exit 1; }

PORT="$(grep -E '^EXPOSE_NGINX_PORT=' "$ENV_FILE" | head -1 | cut -d= -f2)"
PORT="${PORT:-8088}"
BASE="http://127.0.0.1:${PORT}"
ADMIN_EMAIL="${ADMIN_EMAIL:-admin@debt-audit.local}"
ADMIN_NAME="${ADMIN_NAME:-系统管理员}"
ADMIN_PASSWORD="${ADMIN_PASSWORD:-$(grep -E '^INIT_PASSWORD=' "$ENV_FILE" | head -1 | cut -d= -f2)}"
# Dify 1.21 起的「初始化校验口令」= api 容器的 INIT_PASSWORD 配置，默认与管理员口令同源
INIT_VALIDATE_PASSWORD="${INIT_VALIDATE_PASSWORD:-$(grep -E '^INIT_PASSWORD=' "$ENV_FILE" | head -1 | cut -d= -f2)}"
APP_NAME="${APP_NAME:-债券审核流程编排}"

if [ -z "${ADMIN_PASSWORD}" ]; then
  echo "[dify] 未取到管理员口令：请在 deploy/dify/.env 设置 INIT_PASSWORD 或通过环境变量传入" >&2
  exit 1
fi

json_get() {
  # $1=json $2=python 表达式（从变量 data 起）
  python3 - "$1" "$2" <<'PY'
import json, sys
raw, expr = sys.argv[1], sys.argv[2]
try:
    data = json.loads(raw)
except Exception:
    print("")
    sys.exit(0)
if not isinstance(data, dict):
    print("")
    sys.exit(0)
value = eval(expr, {"data": data})  # noqa: S307 - 脚本内部固定表达式
print("" if value is None else value)
PY
}

# 1.21 起初始化校验状态存在会话里，后续 setup / login 必须带同一 Cookie
COOKIE_JAR="$(mktemp)"
trap 'rm -f "${COOKIE_JAR}"' EXIT
SESSION=(-c "${COOKIE_JAR}" -b "${COOKIE_JAR}")

echo "== 1. 控制台 setup 状态 =="
setup="$(curl -s --max-time 10 "${SESSION[@]}" "${BASE}/console/api/setup" || true)"
step="$(json_get "${setup}" "data.get('step','')")"
echo "step=${step:-<无响应>}"

if [ "${step}" != "finished" ] && [ "${step}" != "finished_with_skip" ]; then
  echo "== 2. 初始化校验（Dify 1.21 新增，口令取 .env 的 INIT_PASSWORD）=="
  init_state="$(curl -s --max-time 10 "${SESSION[@]}" "${BASE}/console/api/init" || true)"
  init_status="$(json_get "${init_state}" "data.get('status','')")"
  if [ "${init_status}" != "finished" ]; then
    if [ -z "${INIT_VALIDATE_PASSWORD}" ]; then
      echo "[dify] 未取到初始化校验口令：请在 deploy/dify/.env 设置 INIT_PASSWORD 或通过环境变量 INIT_VALIDATE_PASSWORD 传入" >&2
      exit 1
    fi
    init_body="$(python3 -c 'import json,sys;print(json.dumps({"password":sys.argv[1]}))' "${INIT_VALIDATE_PASSWORD}")"
    init_resp="$(curl -s --max-time 30 "${SESSION[@]}" -X POST "${BASE}/console/api/init" \
      -H 'Content-Type: application/json' -d "${init_body}" || true)"
    if [ -z "$(json_get "${init_resp}" "data.get('result','')")" ]; then
      echo "[dify] 初始化校验失败，响应：${init_resp}" >&2
      echo "[dify] 请确认 deploy/dify/.env 的 INIT_PASSWORD 与运行中 api 容器的同名变量一致（改后需重建 api 容器）" >&2
      exit 1
    fi
    echo "[dify] 初始化校验通过"
  else
    echo "[dify] 已完成初始化校验，跳过"
  fi

  echo "== 3. 创建初始管理员 =="
  body="$(python3 -c 'import json,sys;print(json.dumps({"email":sys.argv[1],"name":sys.argv[2],"password":sys.argv[3]}))' \
    "${ADMIN_EMAIL}" "${ADMIN_NAME}" "${ADMIN_PASSWORD}")"
  created="$(curl -s --max-time 30 "${SESSION[@]}" -X POST "${BASE}/console/api/setup" \
    -H 'Content-Type: application/json' -d "${body}" || true)"
  echo "${created}"
  if [ -z "$(json_get "${created}" "data.get('result','')")" ]; then
    echo "[dify] 管理员创建可能失败，请检查上方响应或直接在浏览器完成初始化" >&2
  fi
else
  echo "[dify] 已初始化，跳过建管理员（若忘记口令请在控制台重置）"
fi

echo "== 4. 登录控制台 =="
# Dify 1.21 的登录口令需按 Base64 传入（区别于 setup 的明文口令）
login_body="$(python3 -c 'import base64,json,sys;print(json.dumps({"email":sys.argv[1],"password":base64.b64encode(sys.argv[2].encode()).decode(),"remember_me":True,"language":"zh-Hans"}))' \
  "${ADMIN_EMAIL}" "${ADMIN_PASSWORD}")"
login="$(curl -s --max-time 30 "${SESSION[@]}" -X POST "${BASE}/console/api/login" \
  -H 'Content-Type: application/json' -d "${login_body}" || true)"
# Dify 1.21 登录把 access_token / csrf_token 放 HttpOnly Cookie，响应体只有 result
TOKEN="$(awk -F'\t' '$6=="access_token"{print $7}' "${COOKIE_JAR}" | tail -1)"
CSRF="$(awk -F'\t' '$6=="csrf_token"{print $7}' "${COOKIE_JAR}" | tail -1)"
if [ "$(json_get "${login}" "data.get('result','')")" != "success" ] || [ -z "${TOKEN}" ]; then
  # 只回显错误码与 HTTP 语义，不回显响应体/Cookie（含 token）
  echo "[dify] 登录失败：code=$(json_get "${login}" "data.get('code','')") message=$(json_get "${login}" "data.get('message','')")" >&2
  if [ -z "${login}" ]; then
    echo "[dify] 登录接口无响应，请检查容器：docker logs debt-audit-dify-api-1 --tail 60" >&2
  fi
  echo "[dify] 请用浏览器登录 ${BASE} 后手工创建应用并签发 API Key，再把 appId 与 Key 填入参数配置" >&2
  exit 2
fi
AUTH=(-H "Authorization: Bearer ${TOKEN}")
# 控制台写接口需要 CSRF 头，值等于 csrf_token Cookie
CSRF_HEADER=()
if [ -n "${CSRF}" ]; then CSRF_HEADER=(-H "X-CSRF-Token: ${CSRF}"); fi

echo "== 5. 查找或创建工作流应用 =="
apps="$(curl -s --max-time 30 "${SESSION[@]}" "${BASE}/console/api/apps?page=1&limit=100" "${AUTH[@]}" || true)"
APP_ID="$(json_get "${apps}" "next((a['id'] for a in data.get('data',[]) if a.get('mode')=='workflow' and a.get('name')=='${APP_NAME}'), '')")"
if [ -z "${APP_ID}" ]; then
  app_body="$(python3 -c 'import json,sys;print(json.dumps({"name":sys.argv[1],"mode":"workflow","icon":"\U0001F9FE","icon_background":"#E0F2FE","description":"项目内置 Dify 编排应用"}))' "${APP_NAME}")"
  created_app="$(curl -s --max-time 30 "${SESSION[@]}" -X POST "${BASE}/console/api/apps" \
    -H 'Content-Type: application/json' "${AUTH[@]}" ${CSRF_HEADER[@]+"${CSRF_HEADER[@]}"} -d "${app_body}" || true)"
  APP_ID="$(json_get "${created_app}" "data.get('id','')")"
  if [ -z "${APP_ID}" ]; then
    echo "[dify] 创建应用失败，响应：${created_app}" >&2
    exit 3
  fi
  echo "已创建工作流应用：${APP_NAME}（${APP_ID}）"
else
  echo "已存在工作流应用：${APP_NAME}（${APP_ID}）"
fi

echo "== 6. 签发应用 API Key =="
key_resp="$(curl -s --max-time 30 "${SESSION[@]}" -X POST "${BASE}/console/api/apps/${APP_ID}/api-keys" \
  -H 'Content-Type: application/json' "${AUTH[@]}" ${CSRF_HEADER[@]+"${CSRF_HEADER[@]}"} -d '{"type":"app"}' || true)"
API_KEY="$(json_get "${key_resp}" "data.get('token','')")"
if [ -z "${API_KEY}" ]; then
  echo "[dify] 签发 API Key 失败，响应：${key_resp}" >&2
  echo "[dify] 请在控制台「访问 API」页面手工创建密钥" >&2
  exit 4
fi

# 凭据只落本地受控文件（600 权限），不回显到终端/日志
CRED_FILE="$ROOT/deploy/dify/.credentials.env"
umask 077
cat >"${CRED_FILE}" <<EOF
# 由 init-admin.sh 生成（权限 600，勿提交、勿外发）
DIFY_CONSOLE_BASE_URL=${BASE}
DIFY_API_BASE_URL=${BASE}/v1
DIFY_APP_ID=${APP_ID}
DIFY_API_KEY=${API_KEY}
DIFY_ADMIN_EMAIL=${ADMIN_EMAIL}
DIFY_ADMIN_PASSWORD=${ADMIN_PASSWORD}
EOF
chmod 600 "${CRED_FILE}"

cat <<EOF

== 完成：四个参数已写入 ${CRED_FILE}（权限 600，不回显明文）==
dify.console.base-url = ${BASE}
dify.api.base-url     = ${BASE}/v1
dify.app.id           = ${APP_ID}
dify.api.key          = <已写入凭据文件，不回显>

管理员账号：${ADMIN_EMAIL}（口令见 ${CRED_FILE}，首次登录后请及时改密）
控制台地址：${BASE}
下一步：执行 bash deploy/dify/apply-params.sh 把参数写入本系统参数配置
EOF
