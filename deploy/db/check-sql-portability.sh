#!/usr/bin/env bash
# T11-08 国产数据库（达梦 / 金仓）SQL 可移植性扫描：
# 统计运行时代码与迁移脚本中的 MySQL 专有写法，输出清单供适配与验收核对。
# 用法：deploy/db/check-sql-portability.sh [输出文件]
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"
OUT="${1:-/tmp/debt-audit-sql-portability.txt}"
JAVA_DIRS=(
  "server/debt-audit-platform-management/src/main/java"
  "server/debt-audit-core/src/main/java"
  "server/debt-audit-operations/src/main/java"
  "server/debt-audit-ai-management/src/main/java"
  "server/debt-audit-open-api/src/main/java"
)
XML_DIRS=(
  "server/debt-audit-platform-management/src/main/resources/mapper"
  "server/debt-audit-core/src/main/resources/mapper"
  "server/debt-audit-operations/src/main/resources/mapper"
  "server/debt-audit-ai-management/src/main/resources/mapper"
  "server/debt-audit-open-api/src/main/resources/mapper"
)
MIG_DIR="server/debt-audit-server/src/main/resources/db/migration"

scan_count() {
  local pattern="$1" dir="$2" glob="$3"
  { grep -rniE "$pattern" "$dir" --include="$glob" 2>/dev/null || true; } | wc -l | tr -d ' '
}

scan() {
  local label="$1" pattern="$2" dir="$3" glob="$4"
  printf '%-46s %s\n' "$label" "$(scan_count "$pattern" "$dir" "$glob")"
}

scan_runtime() {
  local label="$1" pattern="$2" dir
  local hits=0
  for dir in "${JAVA_DIRS[@]}"; do
    hits=$((hits + $(scan_count "$pattern" "$dir" "*.java")))
  done
  for dir in "${XML_DIRS[@]}"; do
    hits=$((hits + $(scan_count "$pattern" "$dir" "*.xml")))
  done
  printf '%-46s %s\n' "$label" "$hits"
}

{
  echo "# 专项债券项目 AI 智能审核（智能体）SQL 可移植性扫描"
  echo "# 生成时间：$(date '+%Y-%m-%d %H:%M:%S')"
  echo
  echo "== 运行时代码（Java + Mapper XML，MySQL 专有写法，目标 0）"
  scan_runtime "IFNULL()" "ifnull\("
  scan_runtime "DATE_FORMAT()" "date_format\("
  scan_runtime "HOUR()" "hour\(create_time\)"
  scan_runtime "DATE()" "date\(create_time\)"
  scan_runtime "GROUP_CONCAT()" "group_concat\("
  scan_runtime "多参数 CONCAT()" "concat\([^)]*,[^)]*,[^)]*\)"
  scan_runtime "LIMIT 拼接（.last）" "\.last\(\"limit"
  echo
  echo "== 迁移脚本（MySQL DDL，需按厂商工具转换）"
  printf '%-46s %s\n' "脚本数量" "$(find "$MIG_DIR" -name '*.sql' | wc -l | tr -d ' ')"
  scan "AUTO_INCREMENT" "auto_increment" "$MIG_DIR" "*.sql"
  scan "ENGINE= / CHARSET" "engine[[:space:]]*=|charset" "$MIG_DIR" "*.sql"
  scan "字段 COMMENT" "comment '" "$MIG_DIR" "*.sql"
  scan "TINYINT / DATETIME" "tinyint|datetime" "$MIG_DIR" "*.sql"
  scan "INSERT IGNORE" "insert ignore" "$MIG_DIR" "*.sql"
  scan "ON DUPLICATE KEY UPDATE" "on duplicate key update" "$MIG_DIR" "*.sql"
  scan "反引号标识符" '`' "$MIG_DIR" "*.sql"
  echo
  echo "== 说明"
  echo "1. 运行时代码中的 date/hour/date_format 已改为 ANSI 写法或 Java 侧格式化；"
  echo "   group_concat、多参数 concat、.last(\"limit\") 仍需达梦 / 金仓开启 MySQL 兼容模式。"
  echo "2. 迁移脚本为 MySQL DDL，国产库部署需用达梦 DTS / 金仓 KDTS 转换并人工复核；"
  echo "   或由 DBA 预建 schema 后以 spring.flyway.enabled=false 启动。"
  echo "3. 本扫描仅提示，不作为构建阻断；每次改动 SQL 后重新执行并更新适配说明。"
} | tee "$OUT"

echo
echo "扫描结果已写入：$OUT"
