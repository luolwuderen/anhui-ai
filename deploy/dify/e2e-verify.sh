#!/usr/bin/env bash
# Dify 端到端联调自检（文档 12 章「验证记录」的实测脚本）
# 覆盖：容器就绪 → 控制台登录 → 工作流草稿/发布 → Dify API 运行 → 业务后端参数与连通性
#       → 试运行落库 → 同源代理嵌入 → 自定义工具鉴权
# 凭据全部从 deploy/dify/.credentials.env / deploy/dify/.env 读取，输出不回显任何密钥。
#
# 用法：bash deploy/dify/e2e-verify.sh
# 退出码：0 全部通过；1 有失败项（逐项标 FAIL）
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
CRED_FILE="$ROOT/deploy/dify/.credentials.env"
ENV_FILE="$ROOT/deploy/dify/.env"

[ -f "$CRED_FILE" ] || { echo "[dify] 未找到 $CRED_FILE，请先执行 init-admin.sh" >&2; exit 1; }
# shellcheck disable=SC1090
. "$CRED_FILE"

BIZ_BASE="${BIZ_BASE:-http://127.0.0.1:8080}"
BIZ_ADMIN_USER="${BIZ_ADMIN_USER:-admin}"
BIZ_ADMIN_PASSWORD="${BIZ_ADMIN_PASSWORD:-Admin@123}"
MYSQL_CONTAINER="${MYSQL_CONTAINER:-debt-audit-mysql}"
MYSQL_DATABASE="${MYSQL_DATABASE:-debt_audit}"
MYSQL_ROOT_PASSWORD="${MYSQL_ROOT_PASSWORD:-123456}"

DIFY_BASE="$DIFY_CONSOLE_BASE_URL"
APP_ID="$DIFY_APP_ID"
COOKIE_JAR="$(mktemp)"
RESP_FILE="$(mktemp)"
trap 'rm -f "$COOKIE_JAR" "$RESP_FILE"' EXIT

PASS=0
FAIL=0
ok() { printf 'PASS  %s\n' "$1"; PASS=$((PASS + 1)); }
ng() { printf 'FAIL  %s%s\n' "$1" "${2:+（$2）}"; FAIL=$((FAIL + 1)); }
jget() { python3 -c 'import json,sys
try:
    d=json.load(open(sys.argv[1]))
except Exception:
    print(""); sys.exit(0)
expr=sys.argv[2]
v=eval(expr, {"d": d}) if isinstance(d, dict) else None
print("" if v is None else v)' "$RESP_FILE" "$1"; }

http() { # http METHOD URL [curl args...] -> 输出状态码，响应存 RESP_FILE
  local method="$1" url="$2"
  shift 2
  curl -s --max-time "${HTTP_TIMEOUT:-30}" -o "$RESP_FILE" -w '%{http_code}' -X "$method" "$url" "$@" || echo 000
}

echo "== A. Dify 容器与就绪 =="
running="$(docker ps --filter 'label=com.docker.compose.project=debt-audit-dify' --format '{{.Names}}' | wc -l | tr -d ' ')"
if [ "${running:-0}" -ge 10 ]; then ok "Dify 容器运行中（${running} 个）"; else ng "Dify 容器数量不足" "仅 ${running} 个"; fi
code="$(curl -s -o "$RESP_FILE" -w '%{http_code}' --max-time 10 "${DIFY_BASE}/console/api/setup" || echo 000)"
if [ "$code" = "200" ] && [ "$(jget "d.get('step','')")" = "finished" ]; then ok "Dify 控制台就绪且已初始化"; else ng "Dify 控制台未就绪" "HTTP $code"; fi

echo "== B. 控制台登录（Dify 1.21：Cookie + CSRF）=="
login_body="$(python3 -c 'import base64,json,sys;print(json.dumps({"email":sys.argv[1],"password":base64.b64encode(sys.argv[2].encode()).decode(),"remember_me":True,"language":"zh-Hans"}))' "$DIFY_ADMIN_EMAIL" "$DIFY_ADMIN_PASSWORD")"
code="$(http POST "${DIFY_BASE}/console/api/login" -c "$COOKIE_JAR" -b "$COOKIE_JAR" -H 'Content-Type: application/json' -d "$login_body")"
CONSOLE_TOKEN="$(awk -F'\t' '$6=="access_token"{print $7}' "$COOKIE_JAR" | tail -1)"
CSRF="$(awk -F'\t' '$6=="csrf_token"{print $7}' "$COOKIE_JAR" | tail -1)"
if [ "$code" = "200" ] && [ -n "$CONSOLE_TOKEN" ]; then ok "控制台登录成功"; else ng "控制台登录失败" "HTTP $code"; fi
AUTH=(-H "Authorization: Bearer ${CONSOLE_TOKEN}")
if [ -n "$CSRF" ]; then CSRF_HEADER=(-H "X-CSRF-Token: ${CSRF}"); else CSRF_HEADER=(); fi

echo "== C. 工作流草稿与发布 =="
code="$(http GET "${DIFY_BASE}/console/api/apps/${APP_ID}/workflows" -b "$COOKIE_JAR" "${AUTH[@]}")"
published="$(jget "len(d.get('items') or d.get('data') or [])")"
if [ -z "$published" ] || [ "$published" = "0" ]; then
  graph_json="$(python3 - "$APP_ID" <<'PY'
import json, sys
graph = {
    "nodes": [
        {"id": "start", "type": "custom", "position": {"x": 80, "y": 160},
         "data": {"type": "start", "title": "开始", "desc": "",
                  "variables": [{"variable": "query", "label": "查询内容", "type": "text-input",
                                 "required": False, "max_length": 48, "options": []}]}},
        {"id": "end", "type": "custom", "position": {"x": 480, "y": 160},
         "data": {"type": "end", "title": "结束", "desc": "",
                  "outputs": [{"variable": "result", "value_selector": ["start", "query"]}]}},
    ],
    "edges": [{"id": "e-start-end", "source": "start", "sourceHandle": "source",
               "target": "end", "targetHandle": "target", "type": "custom",
               "data": {"sourceType": "start", "targetType": "end",
                        "isInIteration": False, "isInLoop": False}}],
    "viewport": {"x": 0, "y": 0, "zoom": 1},
}
print(json.dumps({"graph": graph, "features": {}, "hash": None, "force": False,
                  "conversation_variables": []}))
PY
)"
  code="$(http POST "${DIFY_BASE}/console/api/apps/${APP_ID}/workflows/draft" -b "$COOKIE_JAR" "${AUTH[@]}" ${CSRF_HEADER[@]+"${CSRF_HEADER[@]}"} -H 'Content-Type: application/json' -d "$graph_json")"
  if [ "$code" = "200" ]; then ok "写入默认草稿（开始 → 结束）"; else ng "写入草稿失败" "HTTP $code"; fi
  code="$(http POST "${DIFY_BASE}/console/api/apps/${APP_ID}/workflows/publish" -b "$COOKIE_JAR" "${AUTH[@]}" ${CSRF_HEADER[@]+"${CSRF_HEADER[@]}"} -H 'Content-Type: application/json' -d '{"marked_name":"v1","marked_comment":"联调初始化"}')"
  if [ "$code" = "200" ]; then ok "发布工作流"; else ng "发布工作流失败" "HTTP $code"; fi
else
  ok "工作流已有发布版本（${published} 个）"
fi

echo "== D. Dify 应用 API Key 与运行 =="
code="$(http GET "${DIFY_API_BASE_URL}/parameters" -H "Authorization: Bearer ${DIFY_API_KEY}")"
if [ "$code" = "200" ]; then ok "应用密钥有效（GET /v1/parameters 200）"; else ng "应用密钥校验失败" "HTTP $code"; fi
code="$(HTTP_TIMEOUT=180 http POST "${DIFY_API_BASE_URL}/workflows/run" -H "Authorization: Bearer ${DIFY_API_KEY}" -H 'Content-Type: application/json' \
  -d '{"inputs":{"query":"联调冒烟"},"response_mode":"blocking","user":"debt-audit"}')"
status="$(jget "(d.get('data') or {}).get('status')")"
result="$(jget "((d.get('data') or {}).get('outputs') or {}).get('result')")"
if [ "$code" = "200" ] && [ "$status" = "succeeded" ]; then ok "Dify 工作流运行成功（outputs.result=${result}）"; else ng "Dify 工作流运行失败" "HTTP $code status=${status}"; fi

echo "== E. 业务后端：参数、连通性、试运行落库 =="
docker exec -i -e MYSQL_PWD="$MYSQL_ROOT_PASSWORD" "$MYSQL_CONTAINER" mysql -uroot "$MYSQL_DATABASE" -e \
  "UPDATE sys_security_policy SET captcha_enabled=0 WHERE current_flag=1;" >/dev/null 2>&1 || true
biz_login="$(python3 -c 'import json,sys;print(json.dumps({"username":sys.argv[1],"password":sys.argv[2]}))' "$BIZ_ADMIN_USER" "$BIZ_ADMIN_PASSWORD")"
code="$(http POST "${BIZ_BASE}/api/auth/login" -H 'Content-Type: application/json' -d "$biz_login")"
BIZ_TOKEN="$(jget "(d.get('data') or {}).get('token')")"
if [ -n "$BIZ_TOKEN" ]; then ok "业务后端登录成功"; else ng "业务后端登录失败" "HTTP $code"; fi
BIZ_AUTH=(-H "Authorization: Bearer ${BIZ_TOKEN}")

code="$(http GET "${BIZ_BASE}/api/dify/config" "${BIZ_AUTH[@]}")"
ready="$(jget "(d.get('data') or {}).get('ready')")"
embed="$(jget "(d.get('data') or {}).get('embedUrl')")"
if [ "$code" = "200" ] && [ "$ready" = "True" ]; then ok "配置视图 ready=true，embedUrl=${embed}"; else ng "配置视图未就绪" "HTTP $code ready=${ready}"; fi

code="$(http POST "${BIZ_BASE}/api/dify/connectivity" "${BIZ_AUTH[@]}")"
conn_ok="$(jget "(d.get('data') or {}).get('ok')")"
if [ "$code" = "200" ] && [ "$conn_ok" = "True" ]; then ok "连通性检测通过"; else ng "连通性检测失败" "HTTP $code ok=${conn_ok}"; fi

code="$(HTTP_TIMEOUT=180 http POST "${BIZ_BASE}/api/dify/runs" "${BIZ_AUTH[@]}" -H 'Content-Type: application/json' \
  -d '{"inputs":{"query":"后端透传联调"}}')"
run_id="$(jget "(d.get('data') or {}).get('id')")"
run_status="$(jget "(d.get('data') or {}).get('status')")"
if [ "$code" = "200" ] && [ "$run_status" = "SUCCEEDED" ]; then ok "试运行成功并落库（id=${run_id}）"; else ng "试运行失败" "HTTP $code status=${run_status}"; fi

rows="$(docker exec -i -e MYSQL_PWD="$MYSQL_ROOT_PASSWORD" "$MYSQL_CONTAINER" mysql -uroot "$MYSQL_DATABASE" -N -B -e \
  "SELECT COUNT(*) FROM biz_workflow_dify_run WHERE status='SUCCEEDED';" 2>/dev/null | tr -d ' ')"
if [ "${rows:-0}" -ge 1 ]; then ok "biz_workflow_dify_run 有 ${rows} 条成功记录"; else ng "biz_workflow_dify_run 无成功记录"; fi

echo "== F. 同源代理嵌入 =="
code="$(curl -s -o "$RESP_FILE" -D /tmp/dify_proxy_head.txt -w '%{http_code}' --max-time 15 "${BIZ_BASE}/dify/app/${APP_ID}/workflow")"
# 未登录时 Dify 会 307 到 /dify/signin（说明子路径路由生效）；已登录直接 200
if { [ "$code" = "200" ] && grep -q '/dify/_next/static' "$RESP_FILE" 2>/dev/null; } \
  || { [ "$code" = "307" ] && grep -qi 'location: /dify/' /tmp/dify_proxy_head.txt 2>/dev/null; }; then
  ok "GET /dify/app/{id}/workflow 经同源代理返回 Dify 页面（HTTP ${code}）"
else
  ng "同源代理页面异常" "HTTP $code"
fi
code="$(curl -s -o /dev/null -w '%{http_code}' --max-time 15 "${BIZ_BASE}/dify/console/api/setup")"
if [ "$code" = "200" ]; then ok "GET /dify/console/api/setup 经代理返回 200"; else ng "代理下控制台接口异常" "HTTP $code"; fi
code="$(curl -s -o /dev/null -w '%{http_code}' --max-time 15 "${BIZ_BASE}/dify/console/api/account/profile")"
if [ "$code" = "200" ]; then ok "免登录会话注入：account/profile 200（浏览器无需登录 Dify）"; else ng "免登录会话注入失败" "HTTP $code"; fi

echo "== G. 自定义工具（Dify → 本系统）=="
code="$(curl -s -o /dev/null -w '%{http_code}' "${BIZ_BASE}/api/dify/tools/projects")"
if [ "$code" = "401" ]; then ok "无令牌访问工具接口返回 401"; else ng "无令牌访问未拒绝" "HTTP $code"; fi
code="$(http GET "${BIZ_BASE}/api/dify/tools/projects?page=1&size=5" -H "X-Dify-Tool-Token: ${DIFY_TOOL_TOKEN}")"
total="$(jget "(d.get('data') or {}).get('total')")"
if [ "$code" = "200" ]; then ok "带令牌访问工具接口返回 200（total=${total}）"; else ng "带令牌访问工具接口失败" "HTTP $code"; fi
code="$(http GET "${BIZ_BASE}/api/dify/tools/openapi.json" -H "X-Dify-Tool-Token: ${DIFY_TOOL_TOKEN}")"
paths="$(jget "len(d.get('paths') or {})")"
if [ "$code" = "200" ] && [ "${paths:-0}" -ge 3 ]; then ok "OpenAPI 描述可导入（${paths} 个路径）"; else ng "OpenAPI 描述异常" "HTTP $code paths=${paths}"; fi

docker exec -i -e MYSQL_PWD="$MYSQL_ROOT_PASSWORD" "$MYSQL_CONTAINER" mysql -uroot "$MYSQL_DATABASE" -e \
  "UPDATE sys_security_policy SET captcha_enabled=1 WHERE current_flag=1;" >/dev/null 2>&1 || true

echo
echo "== 汇总：PASS=${PASS} FAIL=${FAIL} =="
[ "$FAIL" -eq 0 ]
