#!/usr/bin/env bash
# T11-11 灰度发布与回滚演练
#
# 演练内容：按副本比例灰度（1 旧 : 1 新）并暂停观察 → 全量切换 → 失败注入（不存在的镜像 tag）→ 按修订版回滚。
# 证据采集：各阶段 Deployment / Pod / Endpoints 快照、Service 级流量采样（新旧版本命中比例、业务接口成功率）、
#           后端 Pod 内版本标记、修订版历史，全部写入 dist/gray-drill-<时间戳>/。
#
# 前置：
#   1. 本地已有 debt-audit-backend:1.0.0 与 debt-audit-web:1.0.0 镜像，集群可访问 mysql:8.0；
#   2. 集群可拉取演练客户端镜像 curlimages/curl:8.10.1（在集群内发请求，避免端口转发固定到单个 Pod）；
#   3. 演练只改动演练命名空间内的 Deployment / ReplicaSet，不改动仓库清单。
#
# 用法：
#   deploy/k8s/gray-drill.sh all          # 全流程
#   deploy/k8s/gray-drill.sh prepare      # 仅构建 1.0.0-drill / 1.0.1 标记镜像
#   deploy/k8s/gray-drill.sh deploy-stable|canary|verify|promote|inject|rollback|status|cleanup
#   KEEP_NAMESPACE=true deploy/k8s/gray-drill.sh all     # 结束后保留命名空间排查
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"

NAMESPACE="${NAMESPACE:-debt-audit}"
STABLE_VERSION="${STABLE_VERSION:-1.0.0-drill}"
CANARY_VERSION="${CANARY_VERSION:-1.0.1}"
BROKEN_TAG="${BROKEN_TAG:-1.0.1-broken}"
CLIENT_IMAGE="${CLIENT_IMAGE:-curlimages/curl:8.10.1}"
CLIENT_POD="${CLIENT_POD:-drill-client}"
KEEP_NAMESPACE="${KEEP_NAMESPACE:-false}"
EVID_DIR="${EVID_DIR:-dist/gray-drill-$(date +%Y%m%d-%H%M%S)}"
mkdir -p "$EVID_DIR"
EVID_DIR="$(cd "$EVID_DIR" && pwd)"

log() {
  local msg
  msg="[$(date +%H:%M:%S)] $*"
  printf '%s\n' "$msg"
  printf '%s\n' "$msg" >> "$EVID_DIR/timeline.log"
}

snap() {
  local name="$1"
  {
    date '+%F %T'
    echo "---- deployments"
    kubectl -n "$NAMESPACE" get deployment -o wide
    echo "---- pods"
    kubectl -n "$NAMESPACE" get pods -o wide
    echo "---- endpoints"
    kubectl -n "$NAMESPACE" get endpoints backend web
  } > "$EVID_DIR/$name.txt" 2>&1 || true
  log "快照已保存：$name.txt"
}

# Pod 列表：名称 容器就绪 状态 镜像
pods_of() {
  kubectl -n "$NAMESPACE" get pods -l "app=$1" \
    -o jsonpath='{range .items[*]}{.metadata.name}{" "}{.status.containerStatuses[0].ready}{" "}{.status.phase}{" "}{.spec.containers[0].image}{"\n"}{end}' 2>/dev/null || true
}

wait_one_new_ready() {
  local app="$1" image="$2" timeout="${3:-600}" i
  for i in $(seq 1 "$timeout"); do
    if pods_of "$app" | awk -v img="$image" '$2=="true" && index($4, img)>0 {found=1} END{exit found?0:1}'; then
      return 0
    fi
    sleep 1
  done
  log "超时：$app 未出现使用 $image 的就绪 Pod"
  return 1
}

wait_image_pull_failure() {
  local app="$1" timeout="${2:-180}" i
  for i in $(seq 1 "$timeout"); do
    if kubectl -n "$NAMESPACE" get pods -l "app=$app" -o jsonpath='{range .items[*]}{.status.containerStatuses[0].state.waiting.reason}{"\n"}{end}' 2>/dev/null \
        | grep -Eq 'ImagePullBackOff|ErrImagePull'; then
      return 0
    fi
    sleep 1
  done
  log "超时：$app 未出现镜像拉取失败"
  return 1
}

rollout_status() {
  kubectl -n "$NAMESPACE" rollout status "deployment/$1" --timeout="${2:-600s}"
}

# 取某个 app 下使用指定完整镜像的 ReplicaSet 名称（多个时取修订版号最大的）
rs_name_of_image() {
  local app="$1" image="$2"
  kubectl -n "$NAMESPACE" get rs -l "app=$app" -o json \
    | python3 -c '
import json,sys
d=json.load(sys.stdin); img=sys.argv[1]; best=("",-1)
for rs in d["items"]:
    imgs=[c.get("image","") for c in rs["spec"]["template"]["spec"]["containers"]]
    if img not in imgs:
        continue
    rev=int(rs["metadata"].get("annotations",{}).get("deployment.kubernetes.io/revision","0") or 0)
    if rev>best[1]:
        best=(rs["metadata"]["name"],rev)
print(best[0])' "$image"
}

revision_of_image() {
  local app="$1" image="$2"
  kubectl -n "$NAMESPACE" get rs -l "app=$app" -o json \
    | python3 -c '
import json,sys
d=json.load(sys.stdin); img=sys.argv[1]; best=-1
for rs in d["items"]:
    imgs=[c.get("image","") for c in rs["spec"]["template"]["spec"]["containers"]]
    if img in imgs:
        rev=int(rs["metadata"].get("annotations",{}).get("deployment.kubernetes.io/revision","0") or 0)
        best=max(best,rev)
print(best if best>=0 else "")' "$image"
}

ensure_client() {
  if kubectl -n "$NAMESPACE" get pod "$CLIENT_POD" >/dev/null 2>&1; then
    return 0
  fi
  kubectl -n "$NAMESPACE" run "$CLIENT_POD" --image="$CLIENT_IMAGE" --restart=Never \
    --command -- sh -c 'sleep 7200' >/dev/null
  kubectl -n "$NAMESPACE" wait --for=condition=Ready "pod/$CLIENT_POD" --timeout=180s >/dev/null
  log "演练客户端已就绪：${CLIENT_POD}（${CLIENT_IMAGE}）"
}

client_sh() {
  kubectl -n "$NAMESPACE" exec "$CLIENT_POD" -- sh -c "$1"
}

# 经 Service 请求 40 次前端 /version.txt，统计新旧版本实际承载比例
sample_web_version() {
  local phase="$1"
  ensure_client
  log "采样前端版本分布（${phase}，40 次请求经 svc/web）"
  {
    echo "== $phase $(date '+%F %T')"
    client_sh 'for i in $(seq 1 40); do curl -s --max-time 3 http://web/version.txt; done' | sort | uniq -c
  } | tee -a "$EVID_DIR/traffic.log"
}

# 经 Service 请求登录配置接口 20 次，统计 HTTP 状态（验证发布过程中业务不中断）
sample_availability() {
  local phase="$1"
  ensure_client
  log "采样业务可用性（${phase}，20 次经 svc/web -> backend）"
  {
    echo "== $phase $(date '+%F %T')"
    client_sh 'for i in $(seq 1 20); do curl -s -o /dev/null -w "%{http_code}\n" --max-time 5 http://web/api/auth/login-config; done' \
      | sort | uniq -c
    echo "响应体：$(client_sh 'curl -s --max-time 5 http://web/api/auth/login-config' | head -c 160)"
  } | tee -a "$EVID_DIR/availability.log"
}

# 记录后端各 Pod 的版本标记
record_backend_versions() {
  local phase="$1"
  {
    echo "== $phase $(date '+%F %T')"
    for pod in $(kubectl -n "$NAMESPACE" get pods -l app=backend -o jsonpath='{.items[*].metadata.name}'); do
      printf '  %s -> %s\n' "$pod" "$(kubectl -n "$NAMESPACE" exec "$pod" -- cat /app/VERSION 2>/dev/null || echo '（读取失败）')"
    done
  } | tee -a "$EVID_DIR/version.log"
}

cmd_prepare() {
  log "构建演练标记镜像（以 1.0.0 为基础，仅追加版本标记，业务代码不变）"
  docker build -q -f deploy/k8s/canary/Dockerfile.backend.marker \
    --build-arg BASE_IMAGE=debt-audit-backend:1.0.0 --build-arg APP_VERSION="$STABLE_VERSION" \
    -t "debt-audit-backend:$STABLE_VERSION" . >/dev/null
  docker build -q -f deploy/k8s/canary/Dockerfile.backend.marker \
    --build-arg BASE_IMAGE=debt-audit-backend:1.0.0 --build-arg APP_VERSION="$CANARY_VERSION" \
    -t "debt-audit-backend:$CANARY_VERSION" . >/dev/null
  docker build -q -f deploy/k8s/canary/Dockerfile.web.marker \
    --build-arg BASE_IMAGE=debt-audit-web:1.0.0 --build-arg APP_VERSION="$STABLE_VERSION" \
    -t "debt-audit-web:$STABLE_VERSION" . >/dev/null
  docker build -q -f deploy/k8s/canary/Dockerfile.web.marker \
    --build-arg BASE_IMAGE=debt-audit-web:1.0.0 --build-arg APP_VERSION="$CANARY_VERSION" \
    -t "debt-audit-web:$CANARY_VERSION" . >/dev/null
  docker images --format '{{.Repository}}:{{.Tag}} {{.Size}}' \
    | grep -E "debt-audit-(backend|web):($STABLE_VERSION|$CANARY_VERSION)" | tee "$EVID_DIR/images.txt"
  log "标记镜像就绪"
}

cmd_deploy_stable() {
  log "部署基线（仓库清单）并切换到 $STABLE_VERSION 标记镜像"
  kubectl apply -k deploy/k8s >/dev/null
  kubectl -n "$NAMESPACE" rollout status statefulset/mysql --timeout=240s >/dev/null
  # 灰度前置：仅在本演练命名空间把后端临时扩为 2 副本并改为滚动更新。
  # 生产清单仍为 1 副本 + Recreate（原因见 docs/M11/02-K8s部署说明.md 第 6 节），本项差异在演练报告边界中说明。
  kubectl -n "$NAMESPACE" patch deployment backend --type=json -p \
    '[{"op":"replace","path":"/spec/replicas","value":2},
      {"op":"replace","path":"/spec/strategy","value":{"type":"RollingUpdate","rollingUpdate":{"maxSurge":1,"maxUnavailable":0}}}]' >/dev/null
  kubectl -n "$NAMESPACE" patch deployment web --type=json -p \
    '[{"op":"replace","path":"/spec/strategy","value":{"type":"RollingUpdate","rollingUpdate":{"maxSurge":1,"maxUnavailable":0}}}]' >/dev/null
  kubectl -n "$NAMESPACE" set image deployment/backend "backend=debt-audit-backend:$STABLE_VERSION" >/dev/null
  kubectl -n "$NAMESPACE" set image deployment/web "web=debt-audit-web:$STABLE_VERSION" >/dev/null
  rollout_status backend
  rollout_status web
  snap 01-stable
  sample_availability "基线（${STABLE_VERSION}）"
  sample_web_version "基线（${STABLE_VERSION}）"
  record_backend_versions "基线（${STABLE_VERSION}）"
}

# 等待某个 Deployment 的全部（非终止中）Pod 就绪；不用 kubectl wait，避免缩容瞬间 Pod 消失导致 NotFound 中断
wait_app_ready() {
  local app="$1" timeout="${2:-300}" i
  for i in $(seq 1 "$timeout"); do
    if kubectl -n "$NAMESPACE" get pods -l "app=$app" -o json 2>/dev/null | python3 -c '
import json,sys
d=json.load(sys.stdin)
pods=[p for p in d["items"] if not p["metadata"].get("deletionTimestamp")]
if not pods:
    sys.exit(1)
for p in pods:
    cs=p.get("status",{}).get("containerStatuses",[])
    if p["status"].get("phase")!="Running" or not cs or not all(c.get("ready") for c in cs):
        sys.exit(1)
sys.exit(0)'; then
      return 0
    fi
    sleep 1
  done
  log "超时：$app 存在未就绪的 Pod"
  return 1
}

# 等待灰度 ReplicaSet 创建（每 0.3s 轮询），用于在其就绪前暂停，锁定「旧副本全量 + 1 个灰度副本」状态
wait_rs_created() {
  local app="$1" image="$2" timeout="${3:-60}" i max
  max=$((timeout * 10 / 3 + 1))
  for ((i = 0; i < max; i++)); do
    if [ -n "$(rs_name_of_image "$app" "$image")" ]; then
      return 0
    fi
    sleep 0.3
  done
  log "超时：未创建灰度 ReplicaSet $app $image"
  return 1
}

# 灰度：暂停 Deployment → 切镜像 → 恢复 → 灰度副本创建后立即暂停，锁定 2 旧 : 1 新的灰度状态
cmd_canary() {
  log "开始灰度：切到 ${CANARY_VERSION}，灰度副本创建后立即暂停，保留 2 旧 : 1 新"
  kubectl -n "$NAMESPACE" rollout pause deployment/backend >/dev/null
  kubectl -n "$NAMESPACE" rollout pause deployment/web >/dev/null
  kubectl -n "$NAMESPACE" set image deployment/backend "backend=debt-audit-backend:$CANARY_VERSION" >/dev/null
  kubectl -n "$NAMESPACE" set image deployment/web "web=debt-audit-web:$CANARY_VERSION" >/dev/null
  kubectl -n "$NAMESPACE" rollout resume deployment/backend >/dev/null
  kubectl -n "$NAMESPACE" rollout resume deployment/web >/dev/null
  wait_rs_created backend "debt-audit-backend:$CANARY_VERSION"
  wait_rs_created web "debt-audit-web:$CANARY_VERSION"
  kubectl -n "$NAMESPACE" rollout pause deployment/backend >/dev/null
  kubectl -n "$NAMESPACE" rollout pause deployment/web >/dev/null

  # 暂停后等待灰度副本就绪；旧副本仍保留 2 个（maxUnavailable=0），不会出现 0 可用副本
  wait_one_new_ready backend "debt-audit-backend:$CANARY_VERSION"
  wait_one_new_ready web "debt-audit-web:$CANARY_VERSION"
  wait_app_ready backend
  wait_app_ready web

  log "灰度已暂停：后端 / 前端各保留 2 个旧副本与 1 个灰度副本"
  kubectl -n "$NAMESPACE" get deployment backend web \
    -o custom-columns='NAME:.metadata.name,REPLICAS:.spec.replicas,READY:.status.readyReplicas,AVAILABLE:.status.availableReplicas,PAUSED:.spec.paused' \
    | tee -a "$EVID_DIR/timeline.log"
  kubectl -n "$NAMESPACE" get rs -l app=backend -o wide | tee -a "$EVID_DIR/timeline.log"
  kubectl -n "$NAMESPACE" get rs -l app=web -o wide | tee -a "$EVID_DIR/timeline.log"
  snap 02-canary-paused
}

cmd_verify() {
  log "灰度观察：新旧版本流量比例与业务可用性"
  sample_web_version "灰度暂停（2 个 ${STABLE_VERSION} + 1 个 ${CANARY_VERSION}）"
  sample_availability "灰度暂停"
  record_backend_versions "灰度暂停（新旧后端并存）"
}

cmd_promote() {
  log "观察通过，全量发布 ${CANARY_VERSION}（后台持续采样业务可用性）"
  ensure_client
  client_sh 'for i in $(seq 1 120); do curl -s -o /dev/null -w "%{http_code}\n" --max-time 5 http://web/api/auth/login-config; sleep 1; done' \
    > "$EVID_DIR/availability-during-promote.log" 2>&1 &
  local probe_pid=$!
  kubectl -n "$NAMESPACE" rollout resume deployment/backend >/dev/null
  kubectl -n "$NAMESPACE" rollout resume deployment/web >/dev/null
  rollout_status backend
  rollout_status web
  sleep 3
  kill "$probe_pid" >/dev/null 2>&1 || true
  wait "$probe_pid" 2>/dev/null || true
  {
    echo "== 全量发布期间采样（每秒 1 次，最多 120 次）"
    sort "$EVID_DIR/availability-during-promote.log" | uniq -c
  } | tee -a "$EVID_DIR/availability.log"
  snap 03-promoted
  sample_web_version "全量（${CANARY_VERSION}）"
  sample_availability "全量（${CANARY_VERSION}）"
  record_backend_versions "全量（${CANARY_VERSION}）"
}

cmd_inject() {
  log "失败注入：后端镜像改为不存在的 tag $BROKEN_TAG"
  kubectl -n "$NAMESPACE" set image deployment/backend "backend=debt-audit-backend:$BROKEN_TAG" >/dev/null
  wait_image_pull_failure backend
  snap 04-inject-failed
  kubectl -n "$NAMESPACE" get pods -l app=backend -o wide | tee -a "$EVID_DIR/timeline.log"
  log "失败注入生效：新 Pod 拉取镜像失败，就绪副本仍由旧版本承载（maxUnavailable=0）"
  sample_availability "失败注入期间"
}

cmd_rollback() {
  local backend_rev web_rev
  backend_rev="$(revision_of_image backend "debt-audit-backend:$STABLE_VERSION")"
  web_rev="$(revision_of_image web "debt-audit-web:$STABLE_VERSION")"
  if [ -z "$backend_rev" ] || [ -z "$web_rev" ]; then
    log "未找到 ${STABLE_VERSION} 的修订版（backend=$backend_rev web=${web_rev}），无法回滚"
    exit 1
  fi

  log "回滚后端到修订版 ${backend_rev}（${STABLE_VERSION}）"
  kubectl -n "$NAMESPACE" rollout undo deployment/backend --to-revision="$backend_rev" >/dev/null
  rollout_status backend
  log "回滚前端到修订版 ${web_rev}（${STABLE_VERSION}）"
  kubectl -n "$NAMESPACE" rollout undo deployment/web --to-revision="$web_rev" >/dev/null
  rollout_status web

  snap 05-rolled-back
  kubectl -n "$NAMESPACE" rollout history deployment/backend | tee -a "$EVID_DIR/timeline.log"
  sample_availability "回滚完成（${STABLE_VERSION}）"
  sample_web_version "回滚完成（${STABLE_VERSION}）"
  record_backend_versions "回滚完成（${STABLE_VERSION}）"
}

cmd_status() {
  kubectl -n "$NAMESPACE" get deployment backend web -o wide
  kubectl -n "$NAMESPACE" get pods -o wide
  kubectl -n "$NAMESPACE" get rs -l app=backend \
    -o custom-columns='RS:.metadata.name,DESIRED:.spec.replicas,READY:.status.readyReplicas,REVISION:.metadata.annotations.deployment\.kubernetes\.io/revision'
}

cmd_cleanup() {
  kubectl -n "$NAMESPACE" delete pod "$CLIENT_POD" --ignore-not-found --wait=false >/dev/null 2>&1 || true
  if [ "$KEEP_NAMESPACE" != "true" ]; then
    kubectl delete namespace "$NAMESPACE" --ignore-not-found --wait=false >/dev/null
    log "已删除命名空间 $NAMESPACE"
  else
    log "保留命名空间 $NAMESPACE 供排查"
  fi
}

cmd_all() {
  cmd_prepare
  cmd_deploy_stable
  cmd_canary
  cmd_verify
  cmd_promote
  cmd_inject
  cmd_rollback
  snap 06-final
  cmd_cleanup
  log "演练完成，证据目录：$EVID_DIR"
}

case "${1:-all}" in
  prepare) cmd_prepare ;;
  deploy-stable) cmd_deploy_stable ;;
  canary) cmd_canary ;;
  verify) cmd_verify ;;
  promote) cmd_promote ;;
  inject) cmd_inject ;;
  rollback) cmd_rollback ;;
  status) cmd_status ;;
  cleanup) cmd_cleanup ;;
  all) cmd_all ;;
  *)
    echo "未知子命令：$1" >&2
    echo "可用：all|prepare|deploy-stable|canary|verify|promote|inject|rollback|status|cleanup" >&2
    exit 1
    ;;
esac
