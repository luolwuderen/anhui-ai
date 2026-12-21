#!/usr/bin/env bash
# T11-07 镜像运行验证：检查架构、启动 MySQL + 后端 + 前端，走 Nginx 代理完成登录与接口冒烟，结束后清理。
# 前置：已执行 deploy/images/build-images.sh。
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"

APP_VERSION="${APP_VERSION:-1.0.0}"
PLATFORMS="${PLATFORMS:-linux/arm64}"
PROJECT="${PROJECT:-debt-audit-verify}"
MYSQL_PORT="${MYSQL_PORT:-13306}"
BACKEND_PORT="${BACKEND_PORT:-18080}"
WEB_PORT="${WEB_PORT:-18081}"
COMPOSE=(docker compose -p "$PROJECT" -f deploy/docker-compose.images.yml)

cleanup() {
  "${COMPOSE[@]}" down -v >/dev/null 2>&1 || true
}
trap cleanup EXIT

export APP_VERSION MYSQL_PORT BACKEND_PORT WEB_PORT

backend_image="debt-audit-backend:${APP_VERSION}"
web_image="debt-audit-web:${APP_VERSION}"

echo "== 1. 镜像架构"
docker image inspect "$backend_image" --format 'backend: {{.Architecture}} / {{.Os}}'
docker image inspect "$web_image" --format 'web:     {{.Architecture}} / {{.Os}}'
docker run --rm --platform "$PLATFORMS" --entrypoint sh "$backend_image" \
  -c 'java -version 2>&1 | head -3; echo "uname: $(uname -m)"'

echo "== 2. 启动 compose（mysql + backend + web）"
"${COMPOSE[@]}" up -d --no-build

echo "== 3. 等待后端就绪"
ok=""
for _ in $(seq 1 60); do
  body="$(curl -s "http://127.0.0.1:${BACKEND_PORT}/api/auth/login-config" || true)"
  if printf '%s' "$body" | grep -q '"code"'; then ok="yes"; break; fi
  sleep 2
done
if [ -z "$ok" ]; then
  echo "后端 120 秒内未就绪，最近日志：" >&2
  "${COMPOSE[@]}" logs --tail 80 backend >&2
  exit 1
fi
printf 'login-config: %s\n' "$(printf '%s' "$body" | head -c 160)"

echo "== 4. 前端静态页与 Nginx 代理"
curl -fsS "http://127.0.0.1:${WEB_PORT}/" | grep -q 'id="app"'
echo "web index: OK"
curl -fsS "http://127.0.0.1:${WEB_PORT}/api/auth/login-config" | grep -q '"code"'
echo "nginx -> backend proxy: OK"

echo "== 5. 经 Nginx 完成登录与业务接口冒烟"
"${COMPOSE[@]}" exec -T mysql mysql -uroot -p123456 debt_audit -e \
  "UPDATE sys_security_policy SET captcha_enabled=0 WHERE current_flag=1;" >/dev/null 2>&1
token="$(curl -s -X POST "http://127.0.0.1:${WEB_PORT}/api/auth/login" \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"Admin@123"}' \
  | python3 -c 'import sys,json;print(json.load(sys.stdin)["data"]["token"])')"
[ -n "$token" ] || { echo "登录失败" >&2; exit 1; }
curl -fsS "http://127.0.0.1:${WEB_PORT}/api/ai/usage/queues" -H "Authorization: Bearer $token" \
  | python3 -c 'import sys,json;d=json.load(sys.stdin)["data"];assert len(d)==3;print("resource queues:", ", ".join(q["type"]+"="+str(q["concurrency"]) for q in d))'
"${COMPOSE[@]}" exec -T mysql mysql -uroot -p123456 debt_audit -e \
  "UPDATE sys_security_policy SET captcha_enabled=1 WHERE current_flag=1;" >/dev/null 2>&1

echo "== 验证通过：架构、启动、静态页、反向代理、登录与业务接口均正常"
