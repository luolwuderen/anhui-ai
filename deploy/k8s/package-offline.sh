#!/usr/bin/env bash
# T11-10 K8s 离线部署包：渲染清单 + 导出镜像，生成可直接拷贝到内网的单文件包。
# 用法：
#   deploy/k8s/package-offline.sh                       # 默认包含镜像（离线必需）
#   WITH_IMAGES=false deploy/k8s/package-offline.sh     # 仅清单，镜像另行导入
#   APP_VERSION=1.0.0 OUT_DIR=dist/k8s-offline deploy/k8s/package-offline.sh
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"

APP_VERSION="${APP_VERSION:-1.0.0}"
WITH_IMAGES="${WITH_IMAGES:-true}"
OUT_DIR="${OUT_DIR:-dist/k8s-offline-${APP_VERSION}}"
IMAGES=("mysql:8.0" "debt-audit-backend:${APP_VERSION}" "debt-audit-web:${APP_VERSION}")

rm -rf "$OUT_DIR"
mkdir -p "$OUT_DIR"

echo "== 渲染清单"
kubectl kustomize deploy/k8s > "$OUT_DIR/manifests.yaml"
cp deploy/k8s/ingress.yaml "$OUT_DIR/ingress-optional.yaml"
# 网络策略依赖现场节点/Dify 网段，需改完再 apply，作为可选清单随包分发
cp deploy/k8s/networkpolicy.yaml "$OUT_DIR/networkpolicy-optional.yaml"
if [ -f docs/M11/02-K8s部署说明.md ]; then
  cp docs/M11/02-K8s部署说明.md "$OUT_DIR/README.md"
fi
printf '%s\n' "${IMAGES[@]}" > "$OUT_DIR/images.txt"

if [ "$WITH_IMAGES" = "true" ]; then
  echo "== 导出镜像（体积较大，请确认磁盘空间）"
  docker save "${IMAGES[@]}" -o "$OUT_DIR/images.tar"
fi

BUNDLE="dist/k8s-offline-${APP_VERSION}.tar.gz"
echo "== 打包 $BUNDLE"
tar -czf "$BUNDLE" -C "$(dirname "$OUT_DIR")" "$(basename "$OUT_DIR")"
ls -lh "$BUNDLE"
echo "离线部署：解包后 kubectl apply -f manifests.yaml；镜像用 crictl / ctr / docker load 导入各节点"
