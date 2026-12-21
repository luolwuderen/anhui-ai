#!/usr/bin/env bash
# 用工程内置源码 third-party/dify 构建 Dify 自有镜像（不走官方 langgenius/* 镜像）。
# 产物：debt-audit/dify-api:<版本>、debt-audit/dify-web:<版本>
# 用法：
#   bash deploy/dify/build-dify.sh             # 构建 api + web
#   bash deploy/dify/build-dify.sh web         # 只构建前端
#   bash deploy/dify/build-dify.sh api --no-cache
#   bash deploy/dify/build-dify.sh --list      # 只打印构建计划，不执行
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
SRC="$ROOT/third-party/dify"

VERSION="${DIFY_VERSION:-1.21.0}"
API_IMAGE="${DIFY_API_IMAGE:-debt-audit/dify-api:$VERSION}"
WEB_IMAGE="${DIFY_WEB_IMAGE:-debt-audit/dify-web:$VERSION}"
PLATFORM="${DIFY_BUILD_PLATFORM:-}"                       # 留空用宿主机架构；Apple Silicon 可显式指定 linux/arm64
UV_INDEX="${DIFY_BUILD_UV_INDEX:-https://mirrors.aliyun.com/pypi/simple}"
NPM_REGISTRY="${DIFY_BUILD_NPM_REGISTRY:-https://registry.npmmirror.com}"
APT_MIRROR="${DIFY_BUILD_APT_MIRROR:-mirrors.aliyun.com}"
WEB_BASE_PATH="${DIFY_WEB_BASE_PATH:-}"

TARGETS=()
NO_CACHE=()
LIST_ONLY=0
for arg in "$@"; do
  case "$arg" in
    api|web) TARGETS+=("$arg") ;;
    all) TARGETS=(api web) ;;
    --no-cache) NO_CACHE=(--no-cache) ;;
    --list) LIST_ONLY=1 ;;
    -h|--help)
      sed -n '2,9p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'
      exit 0
      ;;
    *)
      echo "[build] 未知参数：$arg（可用：api | web | all | --no-cache | --list）" >&2
      exit 2
      ;;
  esac
done
if [ ${#TARGETS[@]} -eq 0 ]; then
  TARGETS=(api web)
fi

if [ ! -d "$SRC/api" ] || [ ! -d "$SRC/web" ]; then
  echo "[build] 未找到 $SRC/api 与 $SRC/web，请确认 third-party/dify 已内置" >&2
  exit 1
fi

# 内置 Dockerfile 的 FROM 直接写官方镜像名，受限网络下 docker.io 认证会超时；
# 本地缺失时先经镜像站拉取并重命名，构建阶段即无需再访问 docker.io。
BASE_MIRROR="${DIFY_BASE_IMAGE_MIRROR:-docker.m.daocloud.io}"
ensure_base_image() {
  local name="$1"
  if docker image inspect "$name" >/dev/null 2>&1; then
    return 0
  fi
  echo "[build] 本地缺少基础镜像 ${name}，经 ${BASE_MIRROR} 拉取后重命名"
  docker pull ${PLATFORM:+--platform "$PLATFORM"} "$BASE_MIRROR/library/$name"
  docker tag "$BASE_MIRROR/library/$name" "$name"
}

build_api() {
  ensure_base_image "python:3.13-slim-bookworm"
  echo "[build] 构建 ${API_IMAGE}（上下文 ${SRC}，Dockerfile api/Dockerfile）"
  docker build \
    --file "$SRC/api/Dockerfile" \
    --tag "$API_IMAGE" \
    --build-arg "APT_MIRROR=$APT_MIRROR" \
    --build-arg "UV_DEFAULT_INDEX=$UV_INDEX" \
    ${PLATFORM:+--platform "$PLATFORM"} \
    ${NO_CACHE[@]+"${NO_CACHE[@]}"} \
    "$SRC"
}

build_web() {
  ensure_base_image "node:24.24.0-alpine"
  echo "[build] 构建 ${WEB_IMAGE}（上下文 ${SRC}，Dockerfile web/Dockerfile）"
  docker build \
    --file "$SRC/web/Dockerfile" \
    --tag "$WEB_IMAGE" \
    --build-arg "NPM_REGISTRY=$NPM_REGISTRY" \
    --build-arg "NEXT_PUBLIC_BASE_PATH=$WEB_BASE_PATH" \
    ${PLATFORM:+--platform "$PLATFORM"} \
    ${NO_CACHE[@]+"${NO_CACHE[@]}"} \
    "$SRC"
}

echo "[build] 计划：${TARGETS[*]}；平台 ${PLATFORM:-宿主机默认}；pip 源 ${UV_INDEX}；npm 源 ${NPM_REGISTRY}"
if [ "$LIST_ONLY" -eq 1 ]; then
  echo "[build] 仅打印计划，未执行构建"
  exit 0
fi

for target in "${TARGETS[@]}"; do
  case "$target" in
    api) build_api ;;
    web) build_web ;;
  esac
done

echo "[build] 完成，镜像清单："
docker image ls --format 'table {{.Repository}}:{{.Tag}}\t{{.Size}}\t{{.CreatedSince}}' | grep -E 'REPOSITORY|debt-audit/dify-' || true
