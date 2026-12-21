#!/usr/bin/env bash
# 生成一条可直接跑通的「债券审核」示例工作流并发布：
#   开始（query） → HTTP 请求（调本系统 /api/dify/tools/projects） → 代码执行（规则校验/汇总） → 结束
# 不依赖大模型：只用 HTTP 与代码节点，装好 Dify 就能跑。
#
# 用法：
#   bash deploy/dify/seed-audit-workflow.sh
#   WORKFLOW_TOOL_URL='http://host.docker.internal:8080/api/dify/tools/projects?page=1&size=5' bash deploy/dify/seed-audit-workflow.sh
#
# 凭据从 deploy/dify/.credentials.env 读取，脚本不回显 API Key / 工具令牌。
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
CRED_FILE="$ROOT/deploy/dify/.credentials.env"

[ -f "$CRED_FILE" ] || { echo "[dify] 未找到 ${CRED_FILE}，请先执行 init-admin.sh" >&2; exit 1; }
# shellcheck disable=SC1090
. "$CRED_FILE"

DIFY_BASE="$DIFY_CONSOLE_BASE_URL"
APP_ID="$DIFY_APP_ID"
# Dify 容器内访问本系统后端：macOS/Windows 用 host.docker.internal，Linux 可传 --add-host 或改网关地址
WORKFLOW_TOOL_URL="${WORKFLOW_TOOL_URL:-http://host.docker.internal:8080/api/dify/tools/projects?page=1&size=5}"
TOOL_TOKEN="${DIFY_TOOL_TOKEN:-}"

[ -n "$TOOL_TOKEN" ] || { echo "[dify] 未取到 DIFY_TOOL_TOKEN，请先执行 apply-params.sh" >&2; exit 1; }

COOKIE_JAR="$(mktemp)"
RESP_FILE="$(mktemp)"
GRAPH_FILE="$(mktemp)"
ENV_FILE="$(mktemp)"
ENV_BODY_FILE="$(mktemp)"
trap 'rm -f "$COOKIE_JAR" "$RESP_FILE" "$GRAPH_FILE" "$ENV_FILE" "$ENV_BODY_FILE"' EXIT

jget() { python3 -c 'import json,sys
try:
    d=json.load(open(sys.argv[1]))
except Exception:
    print(""); sys.exit(0)
expr=sys.argv[2]
v=eval(expr, {"d": d}) if isinstance(d, dict) else None
print("" if v is None else v)' "$RESP_FILE" "$1"; }

echo "== 1. 登录 Dify 控制台 =="
login_body="$(python3 -c 'import base64,json,sys;print(json.dumps({"email":sys.argv[1],"password":base64.b64encode(sys.argv[2].encode()).decode(),"remember_me":True,"language":"zh-Hans"}))' "$DIFY_ADMIN_EMAIL" "$DIFY_ADMIN_PASSWORD")"
code="$(curl -s --max-time 30 -o "$RESP_FILE" -w '%{http_code}' -c "$COOKIE_JAR" -b "$COOKIE_JAR" \
  -X POST "${DIFY_BASE}/console/api/login" -H 'Content-Type: application/json' -d "$login_body" || echo 000)"
ACCESS="$(awk -F'\t' '$6=="access_token"{print $7}' "$COOKIE_JAR" | tail -1)"
CSRF="$(awk -F'\t' '$6=="csrf_token"{print $7}' "$COOKIE_JAR" | tail -1)"
if [ "$code" != "200" ] || [ -z "$ACCESS" ]; then
  echo "[dify] 登录失败（HTTP ${code}），请先确认容器与管理员账号可用" >&2
  exit 2
fi
AUTH=(-H "Authorization: Bearer ${ACCESS}")
CSRF_HEADER=()
if [ -n "$CSRF" ]; then CSRF_HEADER=(-H "X-CSRF-Token: ${CSRF}"); fi

echo "== 2. 写入密钥型环境变量 DIFY_TOOL_TOKEN =="
# 工作流图中只保留 {{#env.DIFY_TOOL_TOKEN#}} 引用，令牌明文不进入草稿/DSL。
ENV_URL="${DIFY_BASE}/console/api/apps/${APP_ID}/workflows/draft/environment-variables"
code="$(curl -s --max-time 30 -o "$ENV_FILE" -w '%{http_code}' -b "$COOKIE_JAR" "${AUTH[@]}" ${CSRF_HEADER[@]+"${CSRF_HEADER[@]}"} "$ENV_URL" || echo 000)"
if [ "$code" != "200" ]; then
  echo "[dify] 读取环境变量失败（HTTP ${code}）" >&2
  exit 2
fi
TOOL_TOKEN="$TOOL_TOKEN" ENV_FILE="$ENV_FILE" python3 - <<'PY' >"$ENV_BODY_FILE"
import json
import os
import uuid

try:
    data = json.load(open(os.environ["ENV_FILE"]))
except Exception:
    data = {}
items = data.get("items") or []
old = next((x for x in items if x.get("name") == "DIFY_TOOL_TOKEN"), None)
variable_id = (old or {}).get("id") or str(uuid.uuid4())
payload = {
    "environment_variables": [{
        "id": variable_id,
        "name": "DIFY_TOOL_TOKEN",
        "value_type": "secret",
        "value": os.environ["TOOL_TOKEN"],
        "description": "专项债审核平台工具接口令牌（示例工作流引用；令牌轮换时更新此变量）",
    }],
    "patch": True,
    "deleted_environment_variable_ids": [],
}
print(json.dumps(payload, ensure_ascii=False))
PY
code="$(curl -s --max-time 30 -o "$RESP_FILE" -w '%{http_code}' -b "$COOKIE_JAR" "${AUTH[@]}" ${CSRF_HEADER[@]+"${CSRF_HEADER[@]}"} \
  -H 'Content-Type: application/json' -X POST "$ENV_URL" --data-binary "@$ENV_BODY_FILE" || echo 000)"
if [ "$code" != "200" ]; then
  echo "[dify] 写入密钥环境变量失败（HTTP ${code}）：$(jget "d.get('message','')")" >&2
  exit 2
fi
echo "环境变量已就绪（密钥值不回显）"

echo "== 3. 生成示例工作流图 =="
# Dify 草稿有乐观锁：提交时必须带上当前草稿 hash，否则 409
DRAFT_HASH="$(curl -s --max-time 30 -b "$COOKIE_JAR" "${AUTH[@]}" \
  "${DIFY_BASE}/console/api/apps/${APP_ID}/workflows/draft" \
  | python3 -c 'import json,sys
try:
    print(json.load(sys.stdin).get("hash") or "")
except Exception:
    print("")' 2>/dev/null)"
python3 - "$WORKFLOW_TOOL_URL" "$DRAFT_HASH" >"$GRAPH_FILE" <<'PY'
import json
import sys

url, draft_hash = sys.argv[1], sys.argv[2]

graph = {
    "nodes": [
        {"id": "start", "type": "custom", "position": {"x": 60, "y": 220},
         "data": {"type": "start", "title": "开始", "desc": "接收审核请求",
                  "variables": [{"variable": "query", "label": "审核诉求", "type": "text-input",
                                 "required": False, "max_length": 128, "options": []}]}},
        {"id": "http_projects", "type": "custom", "position": {"x": 360, "y": 220},
         "data": {"type": "http-request", "title": "查询项目清单", "desc": "调本系统工具接口",
                  "method": "get", "url": url,
                  "authorization": {"type": "no-auth", "config": None},
                  "headers": "X-Dify-Tool-Token: {{#env.DIFY_TOOL_TOKEN#}}\nContent-Type: application/json",
                  "params": "",
                  "body": {"type": "none", "data": []},
                  "timeout": {"connect": 10, "read": 30, "write": 30},
                  "retry_config": {"max_retries": 2, "retry_interval": 200, "retry_enabled": True},
                  "ssl_verify": True}},
        {"id": "code_check", "type": "custom", "position": {"x": 680, "y": 220},
         "data": {"type": "code", "title": "规则校验", "desc": "解析项目数据并做基础校验",
                  "code_language": "python3",
                  "variables": [{"variable": "projects_resp", "value_selector": ["http_projects", "body"]}],
                  "code": (
                      "def main(projects_resp: str) -> dict:\n"
                      "    import json\n"
                      "    try:\n"
                      "        payload = json.loads(projects_resp)\n"
                      "    except Exception:\n"
                      "        return {'summary': '项目接口返回非 JSON：' + str(projects_resp)[:120], 'count': 0}\n"
                      "    data = payload.get('data') if isinstance(payload.get('data'), dict) else payload\n"
                      "    items = data.get('items') or data.get('records') or data.get('list') or []\n"
                      "    total = data.get('total')\n"
                      "    if total is None:\n"
                      "        total = len(items)\n"
                      "    names = [str((row or {}).get('projectName') or (row or {}).get('name') or '') for row in items][:5]\n"
                      "    summary = '项目接口连通：本页 %d 条，总数 %s；样例：%s' % (len(items), total, '、'.join([n for n in names if n]) or '无')\n"
                      "    return {'summary': summary, 'count': len(items)}\n"
                  ),
                  "outputs": {"summary": {"type": "string", "children": None},
                              "count": {"type": "number", "children": None}}}},
        {"id": "end", "type": "custom", "position": {"x": 980, "y": 220},
         "data": {"type": "end", "title": "结束", "desc": "",
                  "outputs": [{"variable": "summary", "value_selector": ["code_check", "summary"]},
                              {"variable": "count", "value_selector": ["code_check", "count"]}]}},
    ],
    "edges": [
        {"id": "e-start-http", "source": "start", "sourceHandle": "source",
         "target": "http_projects", "targetHandle": "target", "type": "custom",
         "data": {"sourceType": "start", "targetType": "http-request", "isInIteration": False, "isInLoop": False}},
        {"id": "e-http-code", "source": "http_projects", "sourceHandle": "source",
         "target": "code_check", "targetHandle": "target", "type": "custom",
         "data": {"sourceType": "http-request", "targetType": "code", "isInIteration": False, "isInLoop": False}},
        {"id": "e-code-end", "source": "code_check", "sourceHandle": "source",
         "target": "end", "targetHandle": "target", "type": "custom",
         "data": {"sourceType": "code", "targetType": "end", "isInIteration": False, "isInLoop": False}},
    ],
    "viewport": {"x": 0, "y": 0, "zoom": 0.8},
}

print(json.dumps({"graph": graph, "features": {}, "hash": draft_hash or None, "force": False,
                  "conversation_variables": []}))
PY
echo "已生成图：开始 → HTTP 请求 → 代码执行 → 结束"

echo "== 4. 写入草稿 =="
code="$(curl -s --max-time 60 -o "$RESP_FILE" -w '%{http_code}' -b "$COOKIE_JAR" "${AUTH[@]}" ${CSRF_HEADER[@]+"${CSRF_HEADER[@]}"} \
  -H 'Content-Type: application/json' -X POST "${DIFY_BASE}/console/api/apps/${APP_ID}/workflows/draft" --data-binary "@${GRAPH_FILE}" || echo 000)"
if [ "$code" != "200" ]; then
  echo "[dify] 写入草稿失败（HTTP ${code}）：$(jget "d.get('message','')")" >&2
  exit 3
fi
echo "草稿已写入"

echo "== 5. 发布 =="
code="$(curl -s --max-time 60 -o "$RESP_FILE" -w '%{http_code}' -b "$COOKIE_JAR" "${AUTH[@]}" ${CSRF_HEADER[@]+"${CSRF_HEADER[@]}"} \
  -H 'Content-Type: application/json' -X POST "${DIFY_BASE}/console/api/apps/${APP_ID}/workflows/publish" \
  -d '{"marked_name":"示例审核流程","marked_comment":"开始→HTTP→代码→结束"}' || echo 000)"
if [ "$code" != "200" ]; then
  echo "[dify] 发布失败（HTTP ${code}）：$(jget "d.get('message','')")" >&2
  exit 4
fi
echo "已发布"

echo "== 6. 冒烟运行（Dify API）=="
code="$(curl -s --max-time 120 -o "$RESP_FILE" -w '%{http_code}' \
  -X POST "${DIFY_API_BASE_URL}/workflows/run" -H "Authorization: Bearer ${DIFY_API_KEY}" \
  -H 'Content-Type: application/json' \
  -d '{"inputs":{"query":"示例：列出前 5 个项目"},"response_mode":"blocking","user":"debt-audit"}' || echo 000)"
status="$(jget "(d.get('data') or {}).get('status')")"
summary="$(jget "((d.get('data') or {}).get('outputs') or {}).get('summary')")"
if [ "$code" = "200" ] && [ "$status" = "succeeded" ]; then
  echo "运行成功：${summary}"
else
  echo "[dify] 冒烟运行未成功（HTTP $code status=${status}）：$(jget "d.get('message','')")" >&2
  echo "[dify] HTTP 节点访问本系统失败时，多半是 Dify 容器到宿主机的地址不通，可用 WORKFLOW_TOOL_URL 覆盖后重跑" >&2
  exit 5
fi

echo "打开「流程编排（Dify）」即可看到并继续编辑该流程。"
