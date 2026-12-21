#!/usr/bin/env bash
# T11-07 镜像构建：默认构建鲲鹏 / 飞腾（linux/arm64）镜像，可按需构建 amd64 或多架构。
# 用法示例：
#   deploy/images/build-images.sh                                  # 本机架构 linux/arm64，加载到本地
#   PLATFORMS=linux/amd64 deploy/images/build-images.sh            # 海光 / 兆芯等 x86 信创环境
#   REGISTRY_PREFIX=harbor.local/debt PLATFORMS=linux/amd64,linux/arm64 deploy/images/build-images.sh
#   BASE_IMAGE=harbor.local/kylin/jdk:21-arm64 RUNTIME_IMAGE=harbor.local/kylin/nginx:1.27 deploy/images/build-images.sh
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"

PLATFORMS="${PLATFORMS:-linux/arm64}"
APP_VERSION="${APP_VERSION:-1.0.0}"
REGISTRY_PREFIX="${REGISTRY_PREFIX:-}"
BASE_IMAGE="${BASE_IMAGE:-eclipse-temurin:21-jre}"
INSTALL_FONTS="${INSTALL_FONTS:-true}"
BUILD_IMAGE="${BUILD_IMAGE:-node:20-alpine}"
RUNTIME_IMAGE="${RUNTIME_IMAGE:-nginx:1.27-alpine}"
WEB_MODE="${WEB_MODE:-source}"

JAR="server/debt-audit-server/target/debt-audit-server-1.0.0-SNAPSHOT.jar"
if [ ! -f "$JAR" ]; then
  echo "缺少后端 jar：$JAR" >&2
  echo "请先执行：cd server && mvn -pl debt-audit-server -am package -DskipTests" >&2
  exit 1
fi

if [ "$WEB_MODE" = "prebuilt" ]; then
  WEB_DOCKERFILE="deploy/images/Dockerfile.web.prebuilt"
  if [ ! -f web/dist/index.html ]; then
    echo "缺少前端构建产物 web/dist，请先执行：cd web && npm run build" >&2
    exit 1
  fi
  WEB_BUILD_ARGS=(--build-arg "RUNTIME_IMAGE=${RUNTIME_IMAGE:-alpine:3.20}")
else
  WEB_DOCKERFILE="deploy/images/Dockerfile.web"
  WEB_BUILD_ARGS=(--build-arg "BUILD_IMAGE=$BUILD_IMAGE" --build-arg "RUNTIME_IMAGE=$RUNTIME_IMAGE")
fi

OUTPUT=(--load)
if [[ "$PLATFORMS" == *,* ]]; then
  if [ -z "$REGISTRY_PREFIX" ]; then
    echo "多架构构建需推送镜像仓库，请设置 REGISTRY_PREFIX（例如 harbor.local/debt）" >&2
    exit 1
  fi
  OUTPUT=(--push)
fi

echo "== 构建后端镜像：${REGISTRY_PREFIX}debt-audit-backend:${APP_VERSION}（${PLATFORMS}）"
docker buildx build --platform "$PLATFORMS" "${OUTPUT[@]}" \
  -f deploy/images/Dockerfile.backend \
  --build-arg BASE_IMAGE="$BASE_IMAGE" \
  --build-arg INSTALL_FONTS="$INSTALL_FONTS" \
  -t "${REGISTRY_PREFIX}debt-audit-backend:${APP_VERSION}" .

echo "== 构建前端镜像：${REGISTRY_PREFIX}debt-audit-web:${APP_VERSION}（${PLATFORMS}，模式 ${WEB_MODE}）"
docker buildx build --platform "$PLATFORMS" "${OUTPUT[@]}" \
  -f "$WEB_DOCKERFILE" \
  "${WEB_BUILD_ARGS[@]}" \
  -t "${REGISTRY_PREFIX}debt-audit-web:${APP_VERSION}" .

echo "构建完成。运行时内核架构自检：deploy/images/verify-images.sh"
