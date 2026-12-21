#!/usr/bin/env bash
# 把 init-admin.sh 生成的凭据（deploy/dify/.credentials.env）写入本系统参数配置 sys_param。
# 只读凭据文件、只写数据库，不打印任何密钥明文。
#
# 用法：
#   bash deploy/dify/apply-params.sh                  # 写入并启用 Dify 编排
#   ENABLE=false bash deploy/dify/apply-params.sh     # 只写参数，不打开 dify.enabled
#   MYSQL_CONTAINER=debt-audit-mysql MYSQL_DATABASE=debt_audit bash deploy/dify/apply-params.sh
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
CRED_FILE="$ROOT/deploy/dify/.credentials.env"
MYSQL_CONTAINER="${MYSQL_CONTAINER:-debt-audit-mysql}"
MYSQL_DATABASE="${MYSQL_DATABASE:-debt_audit}"
MYSQL_ROOT_PASSWORD="${MYSQL_ROOT_PASSWORD:-123456}"
ENABLE="${ENABLE:-true}"

[ -f "$CRED_FILE" ] || { echo "[dify] 未找到 ${CRED_FILE}，请先执行 init-admin.sh" >&2; exit 1; }

# shellcheck disable=SC1090
. "$CRED_FILE"

for k in DIFY_CONSOLE_BASE_URL DIFY_API_BASE_URL DIFY_APP_ID DIFY_API_KEY; do
  if [ -z "${!k:-}" ]; then
    echo "[dify] 凭据文件缺少 ${k}，请重跑 init-admin.sh" >&2
    exit 1
  fi
done

# 单引号转义，避免值里的特殊字符破坏 SQL
sql_quote() { printf "%s" "$1" | sed "s/'/''/g"; }

# 同源代理：默认开启，目标取控制台地址；Dify Web 未按子路径构建，故保留 /dify 前缀
PROXY_ENABLED="${PROXY_ENABLED:-true}"
PROXY_TARGET="${PROXY_TARGET:-$DIFY_CONSOLE_BASE_URL}"
PROXY_STRIP_PREFIX="${PROXY_STRIP_PREFIX:-false}"

# 自定义工具令牌：首次生成后写入凭据文件，后续复用
if [ -z "${DIFY_TOOL_TOKEN:-}" ]; then
  DIFY_TOOL_TOKEN="$(openssl rand -hex 24)"
  umask 077
  printf 'DIFY_TOOL_TOKEN=%s\n' "${DIFY_TOOL_TOKEN}" >>"$CRED_FILE"
  echo "[dify] 已生成工具令牌并写入凭据文件"
fi

SQL="
UPDATE sys_param SET param_value='$(sql_quote "$DIFY_CONSOLE_BASE_URL")' WHERE param_key='dify.console.base-url';
UPDATE sys_param SET param_value='$(sql_quote "$DIFY_API_BASE_URL")' WHERE param_key='dify.api.base-url';
UPDATE sys_param SET param_value='$(sql_quote "$DIFY_APP_ID")' WHERE param_key='dify.app.id';
UPDATE sys_param SET param_value='$(sql_quote "$DIFY_API_KEY")' WHERE param_key='dify.api.key';
UPDATE sys_param SET param_value='${ENABLE}' WHERE param_key='dify.enabled';
UPDATE sys_param SET param_value='${PROXY_ENABLED}' WHERE param_key='dify.proxy.enabled';
UPDATE sys_param SET param_value='$(sql_quote "$PROXY_TARGET")' WHERE param_key='dify.proxy.target';
UPDATE sys_param SET param_value='${PROXY_STRIP_PREFIX}' WHERE param_key='dify.proxy.strip-prefix';
UPDATE sys_param SET param_value='$(sql_quote "$DIFY_TOOL_TOKEN")' WHERE param_key='dify.tool.token';
UPDATE sys_param SET param_value='$(sql_quote "${DIFY_ADMIN_EMAIL:-}")' WHERE param_key='dify.console.username';
UPDATE sys_param SET param_value='$(sql_quote "${DIFY_ADMIN_PASSWORD:-}")' WHERE param_key='dify.console.password';
"

# 口令经 MYSQL_PWD 传入，不落在命令行参数里
printf '%s\n' "$SQL" | docker exec -i -e MYSQL_PWD="$MYSQL_ROOT_PASSWORD" "$MYSQL_CONTAINER" \
  mysql -uroot "$MYSQL_DATABASE"

echo "[dify] 参数已写入 sys_param（dify.enabled=${ENABLE}），密钥值不回显"
docker exec -i -e MYSQL_PWD="$MYSQL_ROOT_PASSWORD" "$MYSQL_CONTAINER" mysql -uroot "$MYSQL_DATABASE" -N -B -e \
  "SELECT param_key, IF(param_key IN ('dify.api.key','dify.tool.token','dify.console.password'), IF(param_value='','<空>','<已配置>'), param_value) FROM sys_param WHERE category='WORKFLOW' ORDER BY param_key"
