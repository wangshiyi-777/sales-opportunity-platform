#!/usr/bin/env bash
# ============================================================================
# 从备份恢复 MySQL（优化路线图第 7 条）
#
# 用法：./restore-mysql.sh <备份文件.sql.gz> [目标库名]
#   目标库名默认 sales_platform_restore（先恢复到新库核对，确认无误再切换），
#   要直接覆盖正式库请显式写 sales_platform，并先停掉后端。
# 读取同目录 .env 的 DB_USER / DB_PASSWORD；MYSQL_CONTAINER 同 backup-mysql.sh。
# 恢复用户需要有建库权限；没有时先用 root 建好目标库并授权。
# ============================================================================
set -euo pipefail

BASE_DIR="$(cd "$(dirname "$0")" && pwd)"
if [ -f "$BASE_DIR/.env" ]; then
  set -a
  # shellcheck disable=SC1091
  . "$BASE_DIR/.env"
  set +a
fi

FILE="${1:?用法：$0 <备份文件.sql.gz> [目标库名]}"
TARGET="${2:-sales_platform_restore}"
DB_USER="${DB_USER:-sales}"
DB_PASSWORD="${DB_PASSWORD:?缺少 DB_PASSWORD}"
MYSQL_CONTAINER="${MYSQL_CONTAINER-projecthub-mysql}"

[ -f "$FILE" ] || { echo "找不到 $FILE"; exit 1; }
gzip -t "$FILE"

if [ "$TARGET" = "${DB_NAME:-sales_platform}" ]; then
  read -r -p "将覆盖正式库 $TARGET，确认后端已停止？输入 yes 继续：" answer
  [ "$answer" = "yes" ] || { echo "已取消"; exit 1; }
fi

run_mysql() {
  if [ -n "$MYSQL_CONTAINER" ]; then
    docker exec -i -e MYSQL_PWD="$DB_PASSWORD" "$MYSQL_CONTAINER" mysql --default-character-set=utf8mb4 -u"$DB_USER" "$@"
  else
    MYSQL_PWD="$DB_PASSWORD" mysql -h"${DB_HOST:-127.0.0.1}" -P"${DB_PORT:-3306}" --default-character-set=utf8mb4 -u"$DB_USER" "$@"
  fi
}

START=$(date +%s)
echo "CREATE DATABASE IF NOT EXISTS \`$TARGET\` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;" | run_mysql
zcat "$FILE" | run_mysql "$TARGET"
echo "恢复完成：$FILE → $TARGET，用时 $(( $(date +%s) - START )) 秒"
echo "核对示例：SELECT COUNT(*) FROM $TARGET.channel_opportunity WHERE deleted=0;"
