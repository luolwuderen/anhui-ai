#!/usr/bin/env bash
# 停止项目内置的 Dify（保留数据卷；需要清空时追加参数 --volumes 由 stop-dify-clean 处理）。
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
SRC="$ROOT/third-party/dify/docker"
ENV_FILE="$ROOT/deploy/dify/.env"

if [ ! -f "$ENV_FILE" ]; then
  echo "[dify] 未找到 deploy/dify/.env，说明尚未启动过" >&2
  exit 1
fi

cd "$SRC"
docker compose --project-name debt-audit-dify --env-file "$ENV_FILE" -f docker-compose.yaml down "$@"
echo "[dify] 已停止（数据卷仍保留，可用 down -v 清理数据）"
