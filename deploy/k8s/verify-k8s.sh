#!/usr/bin/env bash
# T11-10 K8s 部署包验证：应用清单、等待探针就绪、端口转发完成前端 / 反代 / 登录 / 业务接口冒烟，结束后清理命名空间。
# 前置：本地已有 debt-audit-backend:1.0.0 / debt-audit-web:1.0.0 镜像，且集群可访问 mysql:8.0（离线环境先导入）。
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"

NAMESPACE="${NAMESPACE:-debt-audit}"
LOCAL_PORT="${LOCAL_PORT:-18082}"
KEEP_NAMESPACE="${KEEP_NAMESPACE:-false}"
PF_PID=""

cleanup() {
  [ -n "$PF_PID" ] && kill "$PF_PID" >/dev/null 2>&1 || true
  if [ "$KEEP_NAMESPACE" != "true" ]; then
    kubectl delete namespace "$NAMESPACE" --ignore-not-found --wait=false >/dev/null 2>&1 || true
  fi
}
trap cleanup EXIT

echo "== 1. 应用 K8s 清单"
kubectl apply -k deploy/k8s

echo "== 2. 等待 MySQL / 后端 / 前端就绪"
kubectl -n "$NAMESPACE" rollout status statefulset/mysql --timeout=180s
kubectl -n "$NAMESPACE" rollout status deployment/backend --timeout=300s
kubectl -n "$NAMESPACE" rollout status deployment/web --timeout=120s
kubectl -n "$NAMESPACE" get pods -o wide

ready_backend="$(kubectl -n "$NAMESPACE" get deployment backend -o jsonpath='{.status.readyReplicas}')"
ready_web="$(kubectl -n "$NAMESPACE" get deployment web -o jsonpath='{.status.readyReplicas}')"
[ "$ready_backend" = "1" ] || { echo "后端就绪副本异常：$ready_backend" >&2; exit 1; }
[ "$ready_web" -ge 1 ] || { echo "前端就绪副本异常：$ready_web" >&2; exit 1; }
echo "就绪副本：backend=$ready_backend web=$ready_web"

echo "== 3. 端口转发并冒烟"
kubectl -n "$NAMESPACE" port-forward svc/web "${LOCAL_PORT}:80" >/tmp/debt-audit-k8s-pf.log 2>&1 &
PF_PID=$!
ok=""
for _ in $(seq 1 30); do
  if curl -fsS "http://127.0.0.1:${LOCAL_PORT}/" >/dev/null 2>&1; then ok="yes"; break; fi
  sleep 1
done
[ -n "$ok" ] || { echo "端口转发未就绪" >&2; cat /tmp/debt-audit-k8s-pf.log >&2; exit 1; }

curl -fsS "http://127.0.0.1:${LOCAL_PORT}/" | grep -q 'id="app"'
echo "前端首页：OK"
curl -fsS "http://127.0.0.1:${LOCAL_PORT}/api/auth/login-config" | grep -q '"code"'
echo "Nginx -> backend 反代：OK"

mysql_password="$(kubectl -n "$NAMESPACE" get secret debt-audit-secret -o jsonpath='{.data.mysql-root-password}' | base64 -d)"
kubectl -n "$NAMESPACE" exec mysql-0 -- mysql -uroot -p"$mysql_password" debt_audit -e \
  "UPDATE sys_security_policy SET captcha_enabled=0 WHERE current_flag=1;" >/dev/null 2>&1
token="$(curl -s -X POST "http://127.0.0.1:${LOCAL_PORT}/api/auth/login" \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"Admin@123"}' \
  | python3 -c 'import sys,json;print(json.load(sys.stdin)["data"]["token"])')"
[ -n "$token" ] || { echo "登录失败" >&2; exit 1; }
curl -fsS "http://127.0.0.1:${LOCAL_PORT}/api/ai/usage/queues" -H "Authorization: Bearer $token" \
  | python3 -c 'import sys,json;d=json.load(sys.stdin)["data"];assert len(d)==3;print("resource queues:", ", ".join(q["type"]+"="+str(q["concurrency"]) for q in d))'
kubectl -n "$NAMESPACE" exec mysql-0 -- mysql -uroot -p"$mysql_password" debt_audit -e \
  "UPDATE sys_security_policy SET captcha_enabled=1 WHERE current_flag=1;" >/dev/null 2>&1

echo "== 验证通过：命名空间、探针、启动、反代、登录与业务接口均正常"
