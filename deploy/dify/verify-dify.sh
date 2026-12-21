#!/usr/bin/env bash
# 检查 Dify 就绪状态：容器状态 + 控制台 setup 状态 + API 端口。
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
ENV_FILE="$ROOT/deploy/dify/.env"

if [ ! -f "$ENV_FILE" ]; then
  echo "[dify] 未找到 deploy/dify/.env" >&2
  exit 1
fi

PORT="$(grep -E '^EXPOSE_NGINX_PORT=' "$ENV_FILE" | head -1 | cut -d= -f2)"
PORT="${PORT:-8088}"
BASE="http://127.0.0.1:${PORT}"

echo "== 容器状态（项目 debt-audit-dify）=="
docker ps --filter "label=com.docker.compose.project=debt-audit-dify" \
  --format 'table {{.Names}}\t{{.Status}}\t{{.Ports}}'

echo "== 控制台 setup 状态 =="
setup_body="$(curl -s --max-time 8 "${BASE}/console/api/setup" || true)"
echo "${setup_body:-<无响应>}"

echo "== API 健康检查 =="
health_code="$(curl -s -o /dev/null -w '%{http_code}' --max-time 8 "${BASE}/console/api/setup" || true)"
echo "console/api/setup -> HTTP ${health_code:-000}（${BASE}）"

if [ "${health_code}" != "200" ]; then
  echo "[dify] 尚未就绪：可查看日志 docker logs debt-audit-dify-api-1 --tail 80" >&2
  exit 2
fi

echo "[dify] 就绪：控制台 ${BASE}，API ${BASE}/v1"
