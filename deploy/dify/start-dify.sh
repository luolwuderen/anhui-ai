#!/usr/bin/env bash
# 启动项目内置的 Dify 社区版（源码见 third-party/dify，版本 1.21.0）。
# 镜像由本工程源码构建（debt-audit/dify-api、debt-audit/dify-web），不拉官方 langgenius/* 镜像。
# 与业务容器隔离：独立 compose 项目 debt-audit-dify、独立库 debt_audit_dify、端口 8088。
# 用法：
#   bash deploy/dify/start-dify.sh            # 启动全部服务（本地无镜像时自动构建）
#   bash deploy/dify/start-dify.sh --build    # 先强制重建镜像再启动
#   bash deploy/dify/start-dify.sh api web    # 只启动指定服务及其依赖
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
SRC="$ROOT/third-party/dify/docker"
ENV_FILE="$ROOT/deploy/dify/.env"
OVERRIDE_FILE="$ROOT/deploy/dify/docker-compose.override.yaml"
PROJECT_NAME="debt-audit-dify"

BUILD_FIRST=0
SERVICES=()
for arg in "$@"; do
  case "$arg" in
    --build) BUILD_FIRST=1 ;;
    *) SERVICES+=("$arg") ;;
  esac
done

if [ ! -f "$SRC/docker-compose.yaml" ]; then
  echo "[dify] 未找到 $SRC/docker-compose.yaml，请确认 third-party/dify 已内置" >&2
  exit 1
fi

if [ ! -f "$OVERRIDE_FILE" ]; then
  echo "[dify] 未找到 $OVERRIDE_FILE，无法把镜像指向本工程构建产物" >&2
  exit 1
fi

if [ ! -f "$ENV_FILE" ]; then
  cp "$ROOT/deploy/dify/.env.example" "$ENV_FILE"
  echo "[dify] 已生成 deploy/dify/.env（模板复制）"
fi

fill_secret() {
  local key="$1"
  local length="$2"
  local value
  value="$(grep -E "^${key}=" "$ENV_FILE" | head -1 | cut -d= -f2- || true)"
  if [ -z "$value" ]; then
    local generated
    generated="$(openssl rand -hex "$length")"
    if grep -qE "^${key}=" "$ENV_FILE"; then
      sed -i.bak "s|^${key}=.*|${key}=${generated}|" "$ENV_FILE" && rm -f "$ENV_FILE.bak"
    else
      printf '%s=%s\n' "$key" "$generated" >>"$ENV_FILE"
    fi
    echo "[dify] 已生成随机 ${key}"
  fi
}

fill_secret SECRET_KEY 32
fill_secret DB_PASSWORD 16
fill_secret DIFY_AGENT_LOCAL_SANDBOX_AUTH_TOKEN 32
fill_secret INIT_PASSWORD 12

# 官方 compose 的服务级 env_file 里引用了 $SRC/.env，必须存在；
# 这里以 deploy/dify/.env 为唯一配置来源，生成该文件（模板 + 我方覆盖段）。
sync_service_env() {
  local target="$SRC/.env"
  if [ ! -f "$target" ] || ! grep -q '^# >>> deploy/dify/.env' "$target"; then
    cp "$SRC/.env.example" "$target"
  fi
  sed -i.bak '/^# >>> deploy\/dify\/\.env/,$d' "$target" && rm -f "$target.bak"
  { echo "# >>> deploy/dify/.env（由 start-dify.sh 生成，请改 deploy/dify/.env）"; cat "$ENV_FILE"; } >>"$target"
  echo "[dify] 已同步 third-party/dify/docker/.env（覆盖段来自 deploy/dify/.env）"
}
sync_service_env

# 子路径部署（文档 11.3）：把 /dify 路由片段注入 nginx 模板，产物挂进容器
# 生成到 deploy/dify/nginx/default.conf.template，不改动 third-party 源码
render_nginx_template() {
  local base="$SRC/nginx/conf.d/default.conf.template"
  local snippet="$ROOT/deploy/dify/nginx/dify-subpath.conf"
  local out="$ROOT/deploy/dify/nginx/default.conf.template"
  if [ ! -f "$base" ] || [ ! -f "$snippet" ]; then
    echo "[dify] 缺少 nginx 模板或子路径片段，跳过注入（同源代理将无法嵌入 /dify）" >&2
    return 0
  fi
  awk -v snip="$snippet" '
    BEGIN { while ((getline line < snip) > 0) block = block line "\n" }
    /location \/console\/api/ && !done { printf "%s", block; done = 1 }
    { print }
  ' "$base" >"$out"
  echo "[dify] 已生成 nginx 模板（含 /dify 子路径路由）：$out"
}
render_nginx_template

# 工作流 HTTP 节点需要回调本系统后端，而官方 squid 只放行插件市场，私网一律 403；
# 这里在模板里插入一条显式白名单（默认 host.docker.internal），同样不改 third-party 源文件
render_squid_template() {
  local base="$SRC/ssrf_proxy/squid.conf.template"
  local out="$ROOT/deploy/dify/ssrf/squid.conf.template"
  local hosts="${DIFY_SSRF_ALLOW_HOSTS:-host.docker.internal}"
  if [ ! -f "$base" ]; then
    echo "[dify] 未找到 $base，跳过 SSRF 白名单注入" >&2
    return 0
  fi
  mkdir -p "$ROOT/deploy/dify/ssrf"
  local block_file
  block_file="$(mktemp)"
  printf 'acl dify_backend_hosts dstdomain %s\nhttp_access allow dify_backend_hosts\n' "$hosts" >"$block_file"
  awk -v blk="$block_file" '
    BEGIN { while ((getline line < blk) > 0) block = block line "\n" }
    /^http_access deny to_private_networks/ && !done { printf "%s", block; done = 1 }
    { print }
  ' "$base" >"$out"
  rm -f "$block_file"
  echo "[dify] 已生成 squid 模板（放行 ${hosts}）：$out"
}
render_squid_template

cd "$SRC"
# COMPOSE_PROFILES 需要作为 CLI 环境变量生效，仅放在 --env-file 里不会启用 profile
COMPOSE_PROFILES_VALUE="$(grep -E '^COMPOSE_PROFILES=' "$ENV_FILE" | head -1 | cut -d= -f2-)"
if [ -n "${COMPOSE_PROFILES_VALUE}" ]; then
  export COMPOSE_PROFILES="${COMPOSE_PROFILES_VALUE}"
fi

COMPOSE=(docker compose --project-name "$PROJECT_NAME" --env-file "$ENV_FILE" -f docker-compose.yaml -f "$OVERRIDE_FILE")

if [ "$BUILD_FIRST" -eq 1 ]; then
  echo "[dify] 先用 third-party/dify 源码构建镜像"
  API_IMAGE_VALUE="$(grep -E '^DIFY_API_IMAGE=' "$ENV_FILE" | head -1 | cut -d= -f2- || true)"
  WEB_IMAGE_VALUE="$(grep -E '^DIFY_WEB_IMAGE=' "$ENV_FILE" | head -1 | cut -d= -f2- || true)"
  if [ -n "$API_IMAGE_VALUE" ]; then export DIFY_API_IMAGE="$API_IMAGE_VALUE"; fi
  if [ -n "$WEB_IMAGE_VALUE" ]; then export DIFY_WEB_IMAGE="$WEB_IMAGE_VALUE"; fi
  bash "$ROOT/deploy/dify/build-dify.sh" api web
fi

echo "[dify] 启动容器（项目 ${PROJECT_NAME}，端口 $(grep -E '^EXPOSE_NGINX_PORT=' "$ENV_FILE" | cut -d= -f2)，profiles ${COMPOSE_PROFILES_VALUE:-默认}）"
"${COMPOSE[@]}" up -d ${SERVICES[@]+"${SERVICES[@]}"}
echo "[dify] 启动命令已下发，可用 bash deploy/dify/verify-dify.sh 检查就绪状态"
