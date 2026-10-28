#!/usr/bin/env bash
# ============================================================================
# 渠道商机管理平台 · MySQL 每日备份（优化路线图第 7 条）
#
# 用法：放到服务器 /opt/channel-sales/ 下，crontab 每天凌晨 3 点执行：
#   0 3 * * * /opt/channel-sales/backup-mysql.sh >> /opt/channel-sales/backup/backup.log 2>&1
#
# 读取同目录 .env 里的 DB_NAME / DB_USER / DB_PASSWORD（也兼容本项目的 DB_USERNAME / DB_ROOT_PASSWORD）；
# MySQL 在容器里时通过 docker exec 导出。
# 可用环境变量（或写进 .env）调整：
#   MYSQL_CONTAINER   MySQL 容器名，默认 channel-sales-mysql；设为空则直接用本机 mysqldump（需 DB_HOST/DB_PORT）
#   BACKUP_DIR        备份目录，默认 <脚本目录>/backup
#   KEEP_DAYS         每日备份保留天数，默认 7
#   KEEP_WEEKS        周日备份保留周数，默认 0（0 = 不做周日特殊保留，和普通备份一样只留 KEEP_DAYS 天）
#   KEEP_DEPLOY_VERSIONS  部署备份（backup/deploy-*）保留份数，默认 2
#   BACKUP_COPY_DIR   异地/另一块盘的目录（如挂载的对象存储、NAS），设置后每周日复制一份过去
#
# 备份文件：sales_platform-YYYYMMDD-HHMMSS.sql.gz；失败时退出码非 0 并在日志里写 FAILED。
# ============================================================================
set -euo pipefail

BASE_DIR="$(cd "$(dirname "$0")" && pwd)"
if [ -f "$BASE_DIR/.env" ]; then
  set -a
  # shellcheck disable=SC1091
  . "$BASE_DIR/.env"
  set +a
fi

DB_NAME="${DB_NAME:-sales_platform}"
# 兼容两种写法：DB_USER/DB_PASSWORD 或本项目 .env 的 DB_USERNAME/DB_ROOT_PASSWORD
DB_USER="${DB_USER:-${DB_USERNAME:-sales}}"
DB_PASSWORD="${DB_PASSWORD:-${DB_ROOT_PASSWORD:-}}"
MYSQL_CONTAINER="${MYSQL_CONTAINER-channel-sales-mysql}"
BACKUP_DIR="${BACKUP_DIR:-$BASE_DIR/backup}"
KEEP_DAYS="${KEEP_DAYS:-7}"
KEEP_WEEKS="${KEEP_WEEKS:-0}"
KEEP_DEPLOY_VERSIONS="${KEEP_DEPLOY_VERSIONS:-2}"

if [ -z "$DB_PASSWORD" ]; then
  echo "缺少数据库密码：请在 .env 里设置 DB_PASSWORD 或 DB_ROOT_PASSWORD" >&2
  exit 1
fi

mkdir -p "$BACKUP_DIR"
STAMP="$(date +%Y%m%d-%H%M%S)"
FILE="$BACKUP_DIR/${DB_NAME}-${STAMP}.sql.gz"
TMP="$FILE.part"

log() { echo "[$(date '+%F %T')] $*"; }

DUMP_ARGS=(--single-transaction --quick --routines --triggers --set-gtid-purged=OFF
           --default-character-set=utf8mb4 --no-tablespaces -u"$DB_USER" "$DB_NAME")

log "开始备份 $DB_NAME → $FILE"
if [ -n "$MYSQL_CONTAINER" ]; then
  docker exec -e MYSQL_PWD="$DB_PASSWORD" "$MYSQL_CONTAINER" mysqldump "${DUMP_ARGS[@]}" | gzip -c > "$TMP"
else
  MYSQL_PWD="$DB_PASSWORD" mysqldump -h"${DB_HOST:-127.0.0.1}" -P"${DB_PORT:-3306}" "${DUMP_ARGS[@]}" | gzip -c > "$TMP"
fi

# 校验：能解压，且以「Dump completed」结尾
if ! gzip -t "$TMP" || ! zcat "$TMP" | tail -n 1 | grep -q "Dump completed"; then
  rm -f "$TMP"
  log "FAILED 备份文件不完整"
  exit 1
fi
mv "$TMP" "$FILE"
SIZE="$(du -h "$FILE" | cut -f1)"
log "完成 $FILE（$SIZE）"

# 周日的备份复制到异地目录
if [ -n "${BACKUP_COPY_DIR:-}" ] && [ "$(date +%u)" = "7" ]; then
  mkdir -p "$BACKUP_COPY_DIR"
  cp "$FILE" "$BACKUP_COPY_DIR/"
  log "已复制到 $BACKUP_COPY_DIR"
fi

# 清理：普通备份保留 KEEP_DAYS 天；KEEP_WEEKS>0 时周日的额外保留 KEEP_WEEKS 周
NOW="$(date +%s)"
for old in "$BACKUP_DIR"/"${DB_NAME}"-*.sql.gz; do
  [ -e "$old" ] || continue
  day="$(basename "$old" | sed -E 's/.*-([0-9]{8})-[0-9]{6}\.sql\.gz/\1/')"
  ts="$(date -d "$day" +%s 2>/dev/null || echo "$NOW")"
  age=$(( (NOW - ts) / 86400 ))
  weekday="$(date -d "$day" +%u 2>/dev/null || echo 0)"
  if [ "$KEEP_WEEKS" -gt 0 ] && [ "$weekday" = "7" ]; then
    [ "$age" -gt $(( KEEP_WEEKS * 7 )) ] && rm -f "$old" && log "清理 $old"
  else
    [ "$age" -gt "$KEEP_DAYS" ] && rm -f "$old" && log "清理 $old"
  fi
done

# 部署备份（backup/deploy-YYYYMMDD-HHMMSS/）只保留最近 KEEP_DEPLOY_VERSIONS 份
if [ "$KEEP_DEPLOY_VERSIONS" -gt 0 ]; then
  ls -1dt "$BACKUP_DIR"/deploy-*/ 2>/dev/null | tail -n +$(( KEEP_DEPLOY_VERSIONS + 1 )) | while read -r old; do
    [ -e "$old" ] || continue
    rm -rf "$old"
    log "清理部署备份 $old"
  done
fi
exit 0
