#!/usr/bin/env bash
# 全自动安全部署脚本（本地构建 → 远端备份 → 原子替换前后端 → 增量 SQL/清权限缓存 → 健康检查失败自动回滚）
# 用法：
#   bash deploy/deploy-live.sh            # 自动按最近一次 commit 改动范围决定发前端、后端或全量（加 --all 强制全量）
#   bash deploy/deploy-live.sh --all      # 强制前后端全量构建并部署上线（同时执行未执行过的增量 SQL）
#   bash deploy/deploy-live.sh --fe       # 仅构建并发布前端（含 /m/，约 15 秒零停机）
#   bash deploy/deploy-live.sh --be       # 仅构建并发布后端 jar（同时执行未执行过的增量 SQL）
#   bash deploy/deploy-live.sh --be --yes-sql # 同上，但待执行 SQL > 5 时不交互确认（CI 用）
#   bash deploy/deploy-live.sh --sql-init --before YYYYMMDD # 【一次性】把文件名日期 < 截止日 的历史增量 SQL 标记为「已执行」（只标记、不执行）
#   bash deploy/deploy-live.sh --sql-list # 只列出「尚未执行」的增量 SQL，不做任何改动
#
# SQL 台账（F-19）：脚本在线上库维护一张幂等记录表 channel_sql_migration_log(file_name, checksum, executed_at)，
#   每次部署把所有符合规则的 SQL 与台账比对，按文件名顺序执行「未执行过」的；执行失败立即停止部署并保留本次备份。
#
# 【首次启用/上线步骤】（务必照做，否则会漏执行或误标记）：
#   1) 先初始化台账：`bash deploy/deploy-live.sh --sql-init --before 20261211`
#      —— 只把 20261211 之前的历史 SQL 标记为「已执行」（它们历史上都已在线上跑过），
#         20261211 当天及之后的 SQL（security / kpi-week-sign 等）**保持未执行**。
#   2) 再正常部署：`bash deploy/deploy-live.sh --be`（或 --all）
#      —— 台账里未执行的 20261211 及之后 SQL 会被真正执行，执行成功才记账。
#   --sql-init 必须显式传 --before，防止把还没上线的新 SQL 误标成已执行。
#   backend/sql/mysql/manual/ 下的文件永不自动执行/记账，按运维手册人工执行。
#   【铁律】增量 SQL 必须向后兼容且可重跑——它们在「新 jar 启动前」执行，老代码要能跑在新结构上。
#   待执行 SQL > 5 时必须交互确认（或加 --yes-sql）；已执行 SQL 内容变更会告警并中止（不自动重跑）。
set -euo pipefail
# F-20：远端 mysqldump 走 SSH 管道时，任一环节失败都要能被本地捕获，避免把空/截断的备份当成成功。
set -o pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$repo_root"

HOST="${CHANNEL_DEPLOY_HOST:-110.40.203.68}"
SSH_KEY="${CHANNEL_DEPLOY_KEY:-$HOME/.ssh/id_ed25519_channel_prod}"
SSH_OPTS=(-o BatchMode=yes -o StrictHostKeyChecking=accept-new -o ConnectTimeout=10)
if [[ -f "$SSH_KEY" ]]; then
  SSH_OPTS+=(-i "$SSH_KEY")
fi

# 自动探测可用的 SSH 登录用户（优先 ubuntu + sudo，其次 root）
REMOTE_USER=""
SUDO=""
if ssh "${SSH_OPTS[@]}" "ubuntu@${HOST}" "true" >/dev/null 2>&1; then
  REMOTE_USER="ubuntu"
  SUDO="sudo"
elif ssh "${SSH_OPTS[@]}" "root@${HOST}" "true" >/dev/null 2>&1; then
  REMOTE_USER="root"
  SUDO=""
else
  echo "❌ [部署失败] 无法免密 SSH 连上 ${HOST}（已尝试 ubuntu/root，密钥 ${SSH_KEY}）" >&2
  exit 1
fi
REMOTE="${REMOTE_USER}@${HOST}"

rsh() {
  ssh "${SSH_OPTS[@]}" "$REMOTE" "$@"
}

# 远端「待清缓存」标记目录：Redis 清理失败时落标记，下次部署开头补做，避免被永久跳过（P1-13）。
REDIS_MARK_DIR="/opt/channel-sales/.redis-cache-pending"

# 清理指定前缀的 Redis key。成功返回 0；失败落标记并返回非 0。
#   $1 = 标记名（perm / token）  $2.. = redis 通配前缀
clear_redis_cache() {
  local mark="$1"; shift
  local patterns=("$@")
  local rc=0
  for pat in "${patterns[@]}"; do
    # 逐前缀清理，任一失败即整体失败（不吞错）。
    # P2：redis-cli 在 NOAUTH 等错误下返回码仍为 0，必须严格比对 PONG 才算连通；
    # 容器内只有 sh（无 bash），故不用 bash -o pipefail，而是在远端 sh 里把 scan 分成两步：
    # 先 --scan 落到临时文件并检查退出码，再逐 key del 并检查退出码，任一非 0 即整体失败。
    if ! rsh "${SUDO} docker exec ${REDIS_CONTAINER} sh -c 'set -e
      ping_out=\$(redis-cli -n ${REDIS_DATABASE} ping)
      [ \"\$ping_out\" = \"PONG\" ] || { echo \"redis ping != PONG (got: \$ping_out)\" >&2; exit 3; }
      tmp=\$(mktemp)
      if ! redis-cli -n ${REDIS_DATABASE} --scan --pattern \"${pat}\" > \"\$tmp\"; then
        rm -f \"\$tmp\"; exit 4
      fi
      while IFS= read -r k; do
        [ -n \"\$k\" ] || continue
        redis-cli -n ${REDIS_DATABASE} del \"\$k\" >/dev/null || { rm -f \"\$tmp\"; exit 5; }
      done < \"\$tmp\"
      rm -f \"\$tmp\"'"; then
      echo "❌ [Redis 清理失败] ${pat}" >&2
      rc=1
    fi
  done
  if (( rc == 0 )); then
    # 成功后顺手清掉该标记（若存在）
    rsh "${SUDO} rm -f ${REDIS_MARK_DIR}/${mark}.pending" >/dev/null 2>&1 || true
    return 0
  fi
  # 失败：落标记，下次部署补做；本次仍按「失败即中止」处理
  # 重定向必须在 root 下执行（目录属 root 755），否则 ubuntu 用户写不进去
  if ! rsh "${SUDO} sh -c 'mkdir -p ${REDIS_MARK_DIR} && date > ${REDIS_MARK_DIR}/${mark}.pending'" >/dev/null 2>&1; then
    echo "⚠️ 写入 Redis 待清标记失败（${mark}），下次部署不会自动补做，请手工清理对应缓存" >&2
  fi
  return 1
}

# 补做上次遗留的「待清缓存」标记（部署开头调用）。
retry_pending_redis_clear() {
  local perm_mark token_mark
  perm_mark="$(rsh "${SUDO} sh -c 'ls ${REDIS_MARK_DIR}/perm.pending 2>/dev/null'" || true)"
  token_mark="$(rsh "${SUDO} sh -c 'ls ${REDIS_MARK_DIR}/token.pending 2>/dev/null'" || true)"
  if [[ -n "$perm_mark" ]]; then
    echo "♻️ [补做] 上次未完成的权限缓存清理（role/user_role_ids/menu_role_ids/permission_menu_ids）..."
    clear_redis_cache "perm" "role:*" "user_role_ids:*" "menu_role_ids:*" "permission_menu_ids:*" || true
  fi
  if [[ -n "$token_mark" ]]; then
    echo "♻️ [补做] 上次未完成的登录令牌缓存清理（oauth2_access_token:*）..."
    clear_redis_cache "token" "oauth2_access_token:*" || true
  fi
}

# 解析部署模式：取第一个「非 --yes-sql/-y」的参数（使 --yes-sql 位置无关）
MODE="auto"
for _arg in "$@"; do
  case "$_arg" in
    --yes-sql|-y) continue ;;
    *) MODE="$_arg"; break ;;
  esac
done

# 远端 MySQL / Redis 容器名（可用环境变量覆盖）
MYSQL_CONTAINER="${CHANNEL_MYSQL_CONTAINER:-channel-sales-mysql}"
REDIS_CONTAINER="${CHANNEL_REDIS_CONTAINER:-channel-sales-redis}"
# Redis 逻辑库号：默认 0；多库场景可用 CHANNEL_REDIS_DATABASE 覆盖（P2-4）
REDIS_DATABASE="${CHANNEL_REDIS_DATABASE:-0}"
DB_NAME="${CHANNEL_DB_NAME:-sales_platform}"
BACKUP_ROOT="/opt/channel-sales/backup"

# ---------------------------------------------------------------------------------------------------
# SQL 台账工具（F-19）
# ---------------------------------------------------------------------------------------------------
# 【铁律】所有「增量 SQL」必须向后兼容且可重跑：它们会在新 jar 启动前执行（脚本先跑 SQL 再发布后端），
#   所以老版本代码必须仍能在这批 SQL 之后的库结构上正常运行。
#
# 参与「自动按台账执行」的文件规则（相对仓库根，均要求幂等、可重跑）：
#   - channel-business-upgrade-*：业务增量升级脚本
#   - channel-fix-*：修数/修补脚本
#   - agent-module-upgrade-*：Agent 模块增量升级脚本（information_schema 守卫式，幂等）
# 不纳入自动执行（需人工确认时机，--sql-list 会单列「需人工执行」）：
#   - backend/sql/mysql/manual/**：需人工在特定时机执行的脚本（例如 nginx 下发后的 URL 改写 SQL），
#     **永远不自动跑**，也不在台账里记账；按运维手册人工执行。
#   - backend/sql/mysql/agent-module.sql：走 DELIMITER 存储过程 + 无 IF NOT EXISTS 的 ALTER，
#     只对「全新空库」整体成立，重复执行会报 duplicate column；需人工处理。
#   - backend/sql/mysql/channel-batch-seed-* / agent-model-seed：种子数据，依赖现网密钥等数据状态，
#     不随常规部署自动执行。
SQL_GLOB_UPGRADE="backend/sql/mysql/channel-business-upgrade-*.sql"
SQL_GLOB_FIX="backend/sql/mysql/channel-fix-*.sql"
SQL_GLOB_AGENT="backend/sql/mysql/agent-module-upgrade-*.sql"
# 显式排除目录：manual/ 下任何文件都不自动执行、不记账
SQL_EXCLUDE_DIR="backend/sql/mysql/manual/"

# 需人工执行（不自动跑），单列出来供 --sql-list 提示
list_manual_sql() {
  { compgen -G "$repo_root/backend/sql/mysql/manual/*.sql" || true
    compgen -G "$repo_root/backend/sql/mysql/agent-module.sql" || true
    compgen -G "$repo_root/backend/sql/mysql/channel-batch-seed-*.sql" || true
    compgen -G "$repo_root/backend/sql/mysql/agent-model-seed.sql" || true
  } | sed "s#^$repo_root/##" | sort -u
}

# 规则 SQL 路径（绝对）：按「文件名中的日期」再按「文件名」排序（同一天内再按字典序稳定排序）
rule_sql_abs_sorted() {
  local files
  files="$( { compgen -G "$repo_root/$SQL_GLOB_UPGRADE" || true
              compgen -G "$repo_root/$SQL_GLOB_FIX" || true
              compgen -G "$repo_root/$SQL_GLOB_AGENT" || true
            } | grep -v "^${repo_root}/${SQL_EXCLUDE_DIR}" )"
  [[ -z "$files" ]] && return 0
  # 每行前缀一个排序键：<日期 或 99999999> TAB <basename>
  while IFS= read -r abs; do
    [[ -z "$abs" ]] && continue
    local d
    d="$(basename "$abs" | grep -oE '(19|20)[0-9]{6}' | head -1)"
    [[ -z "$d" ]] && d="99999999"
    printf '%s\t%s\n' "$d" "$abs"
  done <<< "$files" | sort -t$'\t' -k1,1 -k2,2 | cut -f2-
}

# 相对仓库根路径
list_rule_sql() {
  local abs
  while IFS= read -r abs; do
    [[ -z "$abs" ]] && continue
    echo "${abs#"$repo_root"/}"
  done <<< "$(rule_sql_abs_sorted)"
}

file_checksum() {
  # 只取文件内容摘要，供台账比对（已执行文件内容变化 → 告警，不自动重跑）
  shasum -a 256 "$repo_root/$1" | awk '{print $1}'
}

# 统一的「在库上执行」包装：成功返回 0，失败返回非 0（调用方据此中止）
# 用法：mysql_exec < file 或 echo ... | mysql_exec
mysql_exec() {
  rsh "${SUDO} docker exec -i ${MYSQL_CONTAINER} sh -c 'MYSQL_PWD=\"\$MYSQL_ROOT_PASSWORD\" mysql -uroot --default-character-set=utf8mb4 ${DB_NAME}'"
}
mysql_query() {
  rsh "${SUDO} docker exec -i ${MYSQL_CONTAINER} sh -c 'MYSQL_PWD=\"\$MYSQL_ROOT_PASSWORD\" mysql -uroot -N -B --default-character-set=utf8mb4 ${DB_NAME}'"
}

# 在库内建台账表（幂等）。返回 0/1；失败时调用方应中止（不要在普通部署里静默建表后继续）。
ensure_sql_ledger() {
  mysql_exec <<'SQL'
CREATE TABLE IF NOT EXISTS `channel_sql_migration_log` (
  `id`          bigint       NOT NULL AUTO_INCREMENT COMMENT '编号',
  `file_name`   varchar(512) NOT NULL COMMENT '已执行的 SQL 相对路径',
  `checksum`    varchar(64)  NOT NULL DEFAULT '' COMMENT '文件内容 SHA-256，内容变更时告警不重跑',
  `executed_at` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '执行时间',
  `source`      varchar(32)  NOT NULL DEFAULT 'deploy' COMMENT 'deploy=真实执行，init-mark=初始化标记',
  `note`        varchar(255) NULL COMMENT '说明',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sql_migration_file` (`file_name`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='增量 SQL 执行台账（deploy-live.sh 维护）';
SQL
}

# 读台账（每行：file_name<TAB>checksum）。失败返回非 0（命令替换里 set -e 不生效，必须显式判）。
ledger_rows() {
  mysql_query <<'SQL'
SELECT file_name, checksum FROM channel_sql_migration_log;
SQL
}

# 台账行数；失败返回非 0
ledger_count() {
  local n
  n="$(mysql_query <<'SQL'
SELECT COUNT(*) FROM channel_sql_migration_log;
SQL
)" || return 1
  echo "$n"
}

# 返回「未执行」的 SQL（每行一个相对路径），按日期+文件名顺序。
# 关键：台账读取失败必须返回非 0，绝不能被当成「台账为空 → 全部待执行」。
pending_sql_files() {
  local all executed names
  all="$(list_rule_sql)"
  [[ -z "$all" ]] && return 0
  executed="$(ledger_rows)" || {
    echo "❌ [台账] 读取 channel_sql_migration_log 失败（SSH/MySQL 异常），已中止，避免把历史 SQL 误判为待执行" >&2
    return 1
  }
  # 台账已录名字集合（basename，去重）
  names="$(cut -f1 <<< "$executed" | sort -u)"
  local rel fname
  while IFS= read -r rel; do
    [[ -z "$rel" ]] && continue
    fname="$(basename "$rel")"
    if ! grep -qxF "$fname" <<< "$names"; then
      echo "$rel"
    fi
  done <<< "$all"
}

# 检查「已执行文件内容是否被改动」：改动则告警并中止（不自动重跑）。
# 台账 file_name 存 basename，checksum 存执行时的 SHA-256。
verify_executed_checksums() {
  local executed rel fname want have drift=0
  executed="$(ledger_rows)" || { echo "❌ [台账] 读取失败，无法校验已执行 SQL 内容" >&2; return 1; }
  [[ -z "$executed" ]] && return 0
  while IFS= read -r rel; do
    [[ -z "$rel" ]] && continue
    fname="$(basename "$rel")"
    want="$(awk -F'\t' -v n="$fname" '$1==n{print $2; exit}' <<< "$executed")"
    # 只校验本仓库规则 SQL 里出现的、且台账有记录的
    if [[ -n "$want" ]]; then
      have="$(file_checksum "$rel")"
      if [[ "$want" != "$have" ]]; then
        echo "❌ [SQL 已变更] $rel 已在线上执行过，但文件内容与执行时不同（台账 checksum=${want:0:12}…，当前=${have:0:12}…）。" >&2
        echo "   已执行的增量 SQL 不应再改内容；如需修数请新增一个 channel-fix-*.sql，而不是改旧文件。已中止部署。" >&2
        drift=1
      fi
    fi
  done <<< "$(list_rule_sql)"
  return $drift
}

# 记录一条已执行（真实执行）。--sql-init 的标记走 mark_sql_init。
mark_sql_executed() {
  local rel="$1" sum="$2" note="${3:-}"
  local fname; fname="$(basename "$rel")"
  mysql_exec <<SQL || return 1
INSERT INTO channel_sql_migration_log(file_name, checksum, executed_at, source, note)
VALUES ('${fname//\'/\'\'}', '$sum', NOW(), 'deploy', '${note//\'/\'\'}')
ON DUPLICATE KEY UPDATE checksum=VALUES(checksum), executed_at=NOW(), source='deploy', note=VALUES(note);
SQL
}

# --sql-init 标记：只标记、不执行；INSERT IGNORE 保证不覆盖「真实执行」记录
mark_sql_init() {
  local rel="$1" sum="$2" note="${3:-}"
  local fname; fname="$(basename "$rel")"
  mysql_exec <<SQL || return 1
INSERT IGNORE INTO channel_sql_migration_log(file_name, checksum, executed_at, source, note)
VALUES ('${fname//\'/\'\'}', '$sum', NOW(), 'init-mark', '${note//\'/\'\'}');
SQL
}

# 从文件名里取日期前缀（如 channel-business-upgrade-20261211-security.sql → 20261211）
sql_file_date() {
  basename "$1" | grep -oE '(19|20)[0-9]{6}' | head -1
}

# --sql-init：把「文件名日期早于截止日」的现有规则 SQL 标记为已执行（只标记、不执行内容）。
# 必须显式传 --before YYYYMMDD：只标记日期 < 截止日的文件，截止日及之后的 SQL 保持「未执行」，
# 留给后续正常部署真正执行，避免把「还没上线的新 SQL」也误标成已执行。
sql_init() {
  local before="${1:-}"
  if [[ -z "$before" ]]; then
    echo "❌ [sql-init] 必须显式传截止日期，例如：bash deploy/deploy-live.sh --sql-init --before 20261211" >&2
    echo "   原因：只把「文件名日期早于截止日」的历史 SQL 标记为已执行；截止日及之后（如 20261211）的 SQL" >&2
    echo "   必须留给正常部署真正执行，不能被 init 误标成已执行。" >&2
    return 1
  fi
  if ! [[ "$before" =~ ^[0-9]{8}$ ]]; then
    echo "❌ [sql-init] 截止日期格式应为 YYYYMMDD（如 20261211），收到：${before}" >&2
    return 1
  fi
  echo "📒 [sql-init] 只把文件名日期 < ${before} 的历史 SQL 标记为「已执行」（只写台账、不执行 SQL 内容）..."
  ensure_sql_ledger || { echo "❌ [sql-init] 建台账失败" >&2; return 1; }
  local rel date count=0 skipped=0
  while IFS= read -r rel; do
    [[ -z "$rel" ]] && continue
    date="$(sql_file_date "$rel")"
    if [[ -z "$date" ]]; then
      echo "   ⏭️  跳过（文件名无日期，不自动标记）: $rel"
      skipped=$((skipped + 1))
      continue
    fi
    if [[ "$date" -lt "$before" ]]; then
      mark_sql_init "$rel" "$(file_checksum "$rel")" "init-mark-before-${before}" || { echo "❌ [sql-init] 标记失败: $rel" >&2; return 1; }
      echo "   -> 已标记: $rel"
      count=$((count + 1))
    else
      echo "   ⏭️  保留待执行（日期 ${date} ≥ ${before}）: $rel"
      skipped=$((skipped + 1))
    fi
  done <<< "$(list_rule_sql)"
  echo "✅ [sql-init] 完成：标记 ${count} 个、保留 ${skipped} 个待执行（日期 ≥ ${before}）。"
  echo "   下一步：正常执行 bash deploy/deploy-live.sh --be（或 --all），让日期 ≥ ${before} 的 SQL 真正执行。"
}

# 台账表是否存在。
#   返回 0 = 表存在；
#   返回 1 = 查询成功但表不存在（台账未初始化）；
#   返回 2 = 查询失败（SSH/MySQL 异常，无法判断是否存在，不能当成「未初始化」）。
ledger_table_exists() {
  local out rc
  # 命令替换失败时 set -e 会直接退出，这里用 || 显式捕获返回值，映射为 2
  out="$(mysql_query <<SQL 2>/dev/null
SELECT COUNT(*) FROM information_schema.tables
WHERE table_schema = '${DB_NAME}' AND table_name = 'channel_sql_migration_log';
SQL
)" || { return 2; }
  out="$(printf '%s' "$out" | tr -d '[:space:]')"
  # 空或非纯数字输出说明查询没真正返回计数（例如连接错误但退出码为 0），按「查询失败」处理
  if ! [[ "$out" =~ ^[0-9]+$ ]]; then
    return 2
  fi
  if [[ "$out" == "0" ]]; then
    return 1   # 查询成功但表不存在 → 台账未初始化
  fi
  return 0     # 表存在
}

# --sql-list：列出未执行（并单列「需人工执行」）
sql_list() {
  local pending
  # 只读列出，不建表（避免在没初始化过的地方悄悄建空表）；台账不存在时提示先 init
  if ! ledger_count >/dev/null 2>&1; then
    echo "⚠️ [sql-list] 台账表不存在或读取失败。若首次启用，请先执行：--sql-init --before YYYYMMDD" >&2
  fi
  pending="$(pending_sql_files)" || { echo "❌ [sql-list] 读取台账/待执行列表失败" >&2; return 1; }
  if [[ -z "$pending" ]]; then
    echo "✅ [sql-list] 无待执行 SQL（台账已是最新）。"
  else
    echo "📋 [sql-list] 尚未执行的增量 SQL（按执行顺序）："
    echo "$pending" | sed 's/^/   - /'
  fi
  local manual; manual="$(list_manual_sql)"
  if [[ -n "$manual" ]]; then
    echo "🖐️  需人工执行（不随常规部署自动跑）："
    echo "$manual" | sed 's/^/   - /'
  fi
}

if [[ "$MODE" == "--sql-init" ]]; then
  # 解析 --before YYYYMMDD（必须显式给，否则 sql_init 拒绝）；遍历全部参数，位置无关
  SQL_INIT_BEFORE=""
  prev=""
  for _a in "$@"; do
    case "$_a" in
      --before=*) SQL_INIT_BEFORE="${_a#--before=}" ;;
      *) [[ "$prev" == "--before" ]] && SQL_INIT_BEFORE="$_a" ;;
    esac
    prev="$_a"
  done
  if ! sql_init "$SQL_INIT_BEFORE"; then
    exit 1
  fi
  exit 0
fi
if [[ "$MODE" == "--sql-list" ]]; then
  sql_list
  exit 0
fi

DEPLOY_FE=0
DEPLOY_BE=0
RUN_SQL=0
YES_SQL=0

# --yes-sql：待执行 SQL 数 > 5 时免交互确认（非交互环境 CI 可用）
for arg in "$@"; do
  [[ "$arg" == "--yes-sql" || "$arg" == "-y" ]] && YES_SQL=1
done

if [[ "$MODE" == "--all" ]]; then
  DEPLOY_FE=1
  DEPLOY_BE=1
  RUN_SQL=1
elif [[ "$MODE" == "--fe" ]]; then
  DEPLOY_FE=1
elif [[ "$MODE" == "--be" ]]; then
  DEPLOY_BE=1
  RUN_SQL=1
else
  # auto：对比当前 HEAD（及未提交区）判断前后端改动；若都不中则全量发
  changed="$( { git show --name-only --pretty="" HEAD 2>/dev/null || true; git diff --name-only HEAD 2>/dev/null || true; } | sort -u )"
  if echo "$changed" | grep -q '^web-admin/'; then
    DEPLOY_FE=1
  fi
  if echo "$changed" | grep -q '^backend/'; then
    DEPLOY_BE=1
  fi
  # 只要后端要发，就有 SQL 待核对（真正执行哪些由台账决定，而不是只看 HEAD 改了哪个文件）
  if (( DEPLOY_BE == 1 )); then
    RUN_SQL=1
  fi
  if (( DEPLOY_FE == 0 && DEPLOY_BE == 0 )); then
    DEPLOY_FE=1
    DEPLOY_BE=1
    RUN_SQL=1
  fi
fi

# 解析 Maven 与 JDK 25
resolve_maven() {
  if [[ -n "${CHANNEL_MAVEN_BIN:-}" ]]; then echo "$CHANNEL_MAVEN_BIN"; return; fi
  if command -v mvn >/dev/null 2>&1; then command -v mvn; return; fi
  local idea_mvn="/Applications/IntelliJ IDEA.app/Contents/plugins/maven/lib/maven3/bin/mvn"
  if [[ -x "$idea_mvn" ]]; then echo "$idea_mvn"; return; fi
  echo "❌ 未找到 Maven" >&2; exit 1
}

TS="$(date +%Y%m%d-%H%M%S)"
echo "🚀 [开始部署 -> ${REMOTE}] 时间戳=${TS} 前端=${DEPLOY_FE} 后端=${DEPLOY_BE} SQL=${RUN_SQL}"

# 0) 补做上次遗留的 Redis 缓存清理标记（P1-13）
retry_pending_redis_clear

# 1) 本地构建
if (( DEPLOY_FE == 1 )); then
  echo "📦 [1/4] 本地构建 Web 管理端与 /m/ 生产包 (dist-prod)..."
  (cd "$repo_root/web-admin" && pnpm run build:prod)
  if [[ ! -f "$repo_root/web-admin/dist-prod/index.html" ]]; then
    echo "❌ 前端构建产物 web-admin/dist-prod/index.html 不存在！" >&2
    exit 1
  fi
fi

if (( DEPLOY_BE == 1 )); then
  echo "📦 [1/4] 本地打包后端 sales-server.jar..."
  MVN_BIN="$(resolve_maven)"
  if [[ -z "${JAVA_HOME:-}" ]] && [[ -x /usr/libexec/java_home ]]; then
    export JAVA_HOME="$(/usr/libexec/java_home -v 25 2>/dev/null || true)"
  fi
  (cd "$repo_root/backend" && "$MVN_BIN" -q -pl sales-server -am -DskipTests -Dnet.bytebuddy.experimental=true package)
  if [[ ! -f "$repo_root/backend/sales-server/target/sales-server.jar" ]]; then
    echo "❌ 后端打包产物 sales-server.jar 不存在！" >&2
    exit 1
  fi
fi

# 2) 远端创建部署备份目录（前端产物备份 deploy-auto-*，仅保留最近 3 份避免塞满磁盘）
#    F-20：数据库备份单独放在 deploy-db-auto-*，与前端备份分开，保留最近 10 份。
echo "🛡️ [2/4] 远端备份当前运行产物..."
rsh "${SUDO} mkdir -p ${BACKUP_ROOT}/deploy-auto-${TS} && \
  if [ -f /opt/channel-sales/app/sales-server.jar ]; then ${SUDO} cp -a /opt/channel-sales/app/sales-server.jar ${BACKUP_ROOT}/deploy-auto-${TS}/sales-server.jar; fi && \
  if [ -e /opt/1panel/www/channel-sales ]; then ${SUDO} cp -aL /opt/1panel/www/channel-sales ${BACKUP_ROOT}/deploy-auto-${TS}/www.bak; fi && \
  ls -1dt ${BACKUP_ROOT}/deploy-auto-* 2>/dev/null | tail -n +4 | xargs -r ${SUDO} rm -rf"

# 3) 增量 SQL：按台账执行未执行过的脚本（先做可靠库备份 → 逐条执行 → 成功后记账）
if (( RUN_SQL == 1 )); then
  # 台账读取失败绝不能当成「空台账」。先读一次行数，失败即中止（P0-2）。
  if ! LEDGER_COUNT="$(ledger_count)"; then
    # 用 information_schema.tables 计数区分两种情形：
    #   1) 查询成功且表不存在 → 台账未初始化，提示先 --sql-init；
    #   2) 查询失败 → SSH/MySQL 异常，按故障中止（绝不能当成「未初始化」静默放行）。
    # 该分支在函数外的顶层执行，不能用 local；且 set -e 下要显式用 || 捕获返回值。
    tbl_rc=0
    ledger_table_exists || tbl_rc=$?
    if (( tbl_rc == 1 )); then
      echo "❌ [台账未初始化] channel_sql_migration_log 不存在。首次启用请先执行：" >&2
      echo "   bash deploy/deploy-live.sh --sql-init --before YYYYMMDD" >&2
      echo "   再正常部署；本次不执行任何 SQL，避免把全部历史 SQL 当待执行重跑。" >&2
    else
      echo "❌ [台账] 读取 channel_sql_migration_log 失败（SSH/MySQL 异常），无法判断台账状态，已中止 SQL 阶段" >&2
    fi
    exit 1
  fi
  if [[ "$LEDGER_COUNT" == "0" ]]; then
    echo "❌ [台账为空] channel_sql_migration_log 存在但 0 行。首次启用请先执行：" >&2
    echo "   bash deploy/deploy-live.sh --sql-init --before YYYYMMDD" >&2
    echo "   再正常部署；本次不执行任何 SQL，避免把全部历史 SQL 当待执行重跑。" >&2
    exit 1
  fi
  # 已执行文件内容变化 → 告警并中止（不自动重跑）（P1-3）
  verify_executed_checksums || { echo "❌ [SQL 校验失败] 存在已执行 SQL 内容被改动，已中止部署" >&2; exit 1; }

  PENDING_SQL="$(pending_sql_files)" || { echo "❌ [台账] 计算待执行 SQL 失败，已中止" >&2; exit 1; }
  PENDING_COUNT=0
  [[ -n "$PENDING_SQL" ]] && PENDING_COUNT="$(printf '%s\n' "$PENDING_SQL" | grep -c . )"

  # 待执行 > 5 时要求交互确认（或 --yes-sql）（P0-2）
  if (( PENDING_COUNT > 5 )) && (( YES_SQL == 0 )); then
    if [[ -t 0 ]]; then
      echo "⚠️  本次有 ${PENDING_COUNT} 个待执行 SQL："
      printf '%s\n' "$PENDING_SQL" | sed 's/^/   - /'
      read -r -p "确认全部执行？(yes/NO 或加 --yes-sql 免交互) " ans
      if [[ "$ans" != "yes" ]]; then
        echo "已取消（未执行任何 SQL）。" >&2
        exit 1
      fi
    else
      echo "❌ [需确认] 待执行 SQL 有 ${PENDING_COUNT} 个（>5），非交互环境请加 --yes-sql 显式确认。" >&2
      exit 1
    fi
  fi

  # 只有真正有「待执行」的 SQL 时才备份库、才动作，避免每次无 SQL 部署都 dump
  if [[ -n "$PENDING_SQL" ]]; then
    echo "🗄️ [2.5/4] 检测到 ${PENDING_COUNT} 个待执行增量 SQL，先在远端做可靠库备份，再按台账逐条执行..."
    DB_BACKUP_DIR="${BACKUP_ROOT}/deploy-db-auto-${TS}"
    DB_BACKUP="${DB_BACKUP_DIR}/${DB_NAME}-${TS}.sql.gz"
    # P0：备份目录 /opt/channel-sales/backup 属主 root:root 755，ubuntu 用户的 shell 无法直接 `> 写`。
    #   必须让「重定向本身」在 root 下执行（${SUDO} sh -c 'gzip > file'）：sudo 只提升前面那条命令是没用的，
    #   因为 `| gzip > f` 的重定向由当前(ubuntu) shell 打开文件 → Permission denied。
    #   校验（test -s / gzip -t）同样放在 root 下，确保校验的是远端真实文件。
    rsh "set -o pipefail; ${SUDO} mkdir -p '${DB_BACKUP_DIR}' && \
      ${SUDO} docker exec ${MYSQL_CONTAINER} sh -c 'MYSQL_PWD=\"\$MYSQL_ROOT_PASSWORD\" mysqldump -uroot --single-transaction --default-character-set=utf8mb4 ${DB_NAME}' | ${SUDO} sh -c 'gzip > \"${DB_BACKUP}\"' && \
      ${SUDO} test -s '${DB_BACKUP}' && ${SUDO} gzip -t '${DB_BACKUP}'" \
      || { echo "❌ [库备份失败] 远端 mysqldump/gzip/校验任一环节失败，已中止部署（不动数据库）" >&2; exit 1; }
    DB_BACKUP_BYTES="$(rsh "${SUDO} stat -c %s '${DB_BACKUP}' 2>/dev/null || ${SUDO} wc -c < '${DB_BACKUP}'" || echo "?")"
    echo "   -> 远端库备份就绪：${DB_BACKUP}（${DB_BACKUP_BYTES} 字节）"
    # 只保留最近 10 份库备份（远端对正确目录清理；清理也需 ${SUDO}，因为目录/文件属 root）
    rsh "${SUDO} sh -c 'ls -1dt ${BACKUP_ROOT}/deploy-db-auto-* 2>/dev/null | tail -n +11 | xargs -r rm -rf'" || true

    NEED_CLEAR_PERM_CACHE=0
    NEED_CLEAR_TOKEN_CACHE=0
    while IFS= read -r sql_rel; do
      [[ -z "$sql_rel" || ! -f "$repo_root/$sql_rel" ]] && continue
      echo "   -> 执行增量 SQL: $sql_rel"
      if ! ssh "${SSH_OPTS[@]}" "$REMOTE" "${SUDO} docker exec -i ${MYSQL_CONTAINER} sh -c 'MYSQL_PWD=\"\$MYSQL_ROOT_PASSWORD\" mysql -uroot --default-character-set=utf8mb4 ${DB_NAME}'" < "$repo_root/$sql_rel"; then
        echo "❌ [SQL 执行失败] $sql_rel —— 已停止部署，未执行后续文件；数据库备份保留在 ${DB_BACKUP}" >&2
        echo "   修复后可用 --sql-list 查看剩余待执行项，必要时先从备份恢复。" >&2
        exit 1
      fi
      # 成功才记账（source=deploy）
      mark_sql_executed "$sql_rel" "$(file_checksum "$sql_rel")" "deploy-${TS}" \
        || { echo "❌ [记账失败] $sql_rel 已执行但写台账失败，请人工核对台账后再继续" >&2; exit 1; }
      if grep -Eq 'system_menu|system_role' "$repo_root/$sql_rel"; then
        NEED_CLEAR_PERM_CACHE=1
      fi
      if grep -Eq 'system_oauth2_access_token|system_oauth2_refresh_token|system_users' "$repo_root/$sql_rel"; then
        NEED_CLEAR_TOKEN_CACHE=1
      fi
    done <<< "$PENDING_SQL"
    if (( NEED_CLEAR_PERM_CACHE == 1 )); then
      echo "   -> 检测到菜单/角色变更，清理 Redis 权限缓存..."
      # R9-11/P0-2：按 RedisKeyConstants 真实前缀精确清理（role / user_role_ids / menu_role_ids /
      # permission_menu_ids），不再用宽匹配 *role*/*menu* 误删无关键；失败落「待清缓存」标记，重跑时补做。
      clear_redis_cache "perm" \
        "role:*" "user_role_ids:*" "menu_role_ids:*" "permission_menu_ids:*" || true
    fi
    if (( NEED_CLEAR_TOKEN_CACHE == 1 )); then
      echo "   -> 检测到账号/令牌变更，清理 Redis 登录令牌缓存（oauth2_access_token:*）..."
      clear_redis_cache "token" "oauth2_access_token:*" || true
    fi
  else
    echo "🗄️ [2.5/4] 无待执行增量 SQL（台账已是最新），跳过库备份。"
  fi
fi

# 4) 发布前端（R9-11：release 目录 + symlink 原子切换，零半截状态）
#    线上 openresty 容器挂载关系（已只读 SSH 核实）：宿主 /opt/1panel/www -> 容器 /www。
#    nginx root=/www/channel-sales，因此软链目标必须写容器视角的相对路径 channel-sales-releases/<TS>
#    （相对软链 = 相对软链所在目录 /www 解析到 /www/channel-sales-releases/<TS>，宿主侧同样落在
#     /opt/1panel/www/channel-sales-releases/<TS>，宿主与容器都能解析）。
#
#    首次迁移：线上 /opt/1panel/www/channel-sales 目前是真实目录。发布时若发现它不是软链，
#    先把现目录整体 mv 成 channel-sales-releases/initial-<TS>，再建软链指向新 release，
#    全程只多一次 rename，切换前老站点始终可访问（老目录仍在，回滚可指回）。
FE_SWITCHED=0
FE_SWITCHED_TS=""
FE_OLD_TARGET=""
RELEASES_DIR="/opt/1panel/www/channel-sales-releases"
FE_LINK="/opt/1panel/www/channel-sales"
if (( DEPLOY_FE == 1 )); then
  echo "🌐 [3/4] 同步并原子切换前端静态产物 (/opt/1panel/www/channel-sales)..."
  rsh "rm -rf /tmp/www-new-${TS} && mkdir -p /tmp/www-new-${TS}"
  rsync -az --delete -e "ssh ${SSH_OPTS[*]}" "$repo_root/web-admin/dist-prod/" "${REMOTE}:/tmp/www-new-${TS}/"
  # 切换前记录旧软链目标（容器视角相对路径），回滚直接用它；不是软链则留空。
  FE_OLD_TARGET="$(rsh "${SUDO} sh -c 'if [ -L ${FE_LINK} ]; then readlink ${FE_LINK}; fi'" || true)"
  # 一次 SSH 会话内完成：落位 release → 首次迁移真实目录 → 相对软链 rename 单步替换。
  # 失败自愈（P2-3）：若在「移走真实目录后、软链 rename 完成前」出错，把 initial 目录挪回原位，
  # 避免 channel-sales 短暂缺失导致线上 404。
  rsh "set -e; \
    ${SUDO} mkdir -p ${RELEASES_DIR} && \
    ${SUDO} chmod -R a+rX /tmp/www-new-${TS} && \
    ${SUDO} rm -rf ${RELEASES_DIR}/${TS} && \
    ${SUDO} mv /tmp/www-new-${TS} ${RELEASES_DIR}/${TS} && \
    ${SUDO} sh -c ' \
      if [ -d ${FE_LINK} ] && [ ! -L ${FE_LINK} ]; then mv ${FE_LINK} ${RELEASES_DIR}/initial-${TS}; fi; \
      if ! { ln -sfn channel-sales-releases/${TS} ${FE_LINK}.tmp-${TS} && mv -Tf ${FE_LINK}.tmp-${TS} ${FE_LINK}; }; then \
        if [ ! -e ${FE_LINK} ] && [ -d ${RELEASES_DIR}/initial-${TS} ]; then mv ${RELEASES_DIR}/initial-${TS} ${FE_LINK}; fi; \
        exit 1; \
      fi'"
  FE_SWITCHED=1
  FE_SWITCHED_TS="${TS}"
  # 只保留最近 5 个 release，但绝不删除当前生效目标、本次新版本与首次迁移旧目录。
  rsh "${SUDO} sh -c 'cur=\$(readlink ${FE_LINK} 2>/dev/null | sed \"s#^channel-sales-releases/##\"); \
    cd ${RELEASES_DIR} && ls -1dt */ 2>/dev/null | tail -n +6 | \
    while read -r d; do d=\${d%/}; [ \"\$d\" = \"\$cur\" ] && continue; [ \"\$d\" = \"${TS}\" ] && continue; \
      case \"\$d\" in initial-*) continue;; esac; rm -rf \"\$d\"; done'" || true
fi

# 前端回滚：把软链指回切换前记录的旧目标（切换前 readlink 已取，容器视角相对路径）。
# 若旧目标为空（首次迁移前本就不是软链），把软链指回首次迁移保留下来的 initial-<TS>（老目录）。
rollback_frontend() {
  rsh "${SUDO} sh -c 'prev=\"${FE_OLD_TARGET}\"; \
    if [ -z \"\$prev\" ] && [ -d ${RELEASES_DIR}/initial-${TS} ]; then prev=channel-sales-releases/initial-${TS}; fi; \
    if [ -n \"\$prev\" ]; then ln -sfn \"\$prev\" ${FE_LINK}.rollback && mv -Tf ${FE_LINK}.rollback ${FE_LINK}; fi'" || true
}

# 前端验收失败兜底：把软链切回旧目标，避免把 404 的软链留在线上（P0-1）。
frontend_rollback_if_bad() {
  if (( FE_SWITCHED == 1 )); then
    echo "↩️ 前端验收异常，回滚软链至上一版/旧目录..." >&2
    rollback_frontend
  fi
}
# 5) 发布后端并轮询健康检查（失败自动回滚！）
if (( DEPLOY_BE == 1 )); then
  echo "⚙️ [3/4] 上传后端 jar 并重启 channel-sales-server 容器..."
  rsync -az -e "ssh ${SSH_OPTS[*]}" "$repo_root/backend/sales-server/target/sales-server.jar" "${REMOTE}:/tmp/sales-server-${TS}.jar"
  rsh "${SUDO} mv /tmp/sales-server-${TS}.jar /opt/channel-sales/app/sales-server.jar && \
    ${SUDO} chown root:root /opt/channel-sales/app/sales-server.jar && \
    ${SUDO} chmod 644 /opt/channel-sales/app/sales-server.jar && \
    cd /opt/channel-sales && ${SUDO} docker compose up -d --force-recreate server"

  echo "🩺 [4/4] 等待后端服务启动就绪（最长 75 秒）..."
  BE_OK=0
  for i in $(seq 1 25); do
    code="$(rsh "curl -s -o /dev/null -w '%{http_code}' --max-time 3 http://127.0.0.1:48080/admin-api/system/auth/get-permission-info || true")"
    if [[ "$code" == "200" || "$code" == "401" ]]; then
      BE_OK=1
      break
    fi
    sleep 3
  done

  if (( BE_OK == 0 )); then
    echo "❌ [严重] 新后端 75 秒内未就绪，立即自动回滚至上一版本 jar！" >&2
    rsh "if [ -f ${BACKUP_ROOT}/deploy-auto-${TS}/sales-server.jar ]; then \
      ${SUDO} cp -a ${BACKUP_ROOT}/deploy-auto-${TS}/sales-server.jar /opt/channel-sales/app/sales-server.jar && \
      cd /opt/channel-sales && ${SUDO} docker compose up -d --force-recreate server; \
    fi"
    # R9-11：后端回滚时若本次也发布了前端，必须把前端一并回滚到上一版 release，避免前后端版本错配
    if (( FE_SWITCHED == 1 )); then
      echo "↩️ 同步回滚前端软链至上一版 release..." >&2
      rollback_frontend
    fi
    exit 1
  fi
fi

# 6) 最终站点端到端 200 验收
# F-10：13712 已改为 301 跳 HTTPS，这里不能再期待 200。改为：
#   - 前端/H5/API 走 https://sj.letoak.top:8443（线上真实入口，证书有效）
#   - 另验 13712 对公网请求返回 301（跳转到 HTTPS）
FE_CODE="$(rsh "curl -s -o /dev/null -w '%{http_code}' --max-time 8 https://sj.letoak.top:8443/ || true")"
M_CODE="$(rsh "curl -s -o /dev/null -w '%{http_code}' --max-time 8 https://sj.letoak.top:8443/m/ || true")"
API_CODE="$(rsh "curl -s -o /dev/null -w '%{http_code}' --max-time 8 https://sj.letoak.top:8443/admin-api/system/auth/get-permission-info || true")"
REDIRECT_CODE="$(rsh "curl -s -o /dev/null -w '%{http_code}' --max-time 8 http://127.0.0.1:13712/ || true")"

if [[ "$FE_CODE" != "200" || "$M_CODE" != "200" || ( "$API_CODE" != "200" && "$API_CODE" != "401" ) ]]; then
  echo "❌ [线上验收异常] PC=${FE_CODE}, H5=/m/=${M_CODE}, API=${API_CODE}" >&2
  # P0-1：前端 200 异常也把软链切回旧目标，避免把 404/坏软链留在线上
  frontend_rollback_if_bad
  exit 1
fi
# 13712 -> 301 已正式生效（deploy/tencent/channel-sales-test.conf 已下发，13712 永久 301）。
# 明文入口必须只回 301/308；一旦再返回 200，说明明文直连又漏了，属安全回归，直接阻断部署。
if [[ "$REDIRECT_CODE" != "301" && "$REDIRECT_CODE" != "308" ]]; then
  if [[ "$REDIRECT_CODE" == "200" ]]; then
    echo "❌ [线上验收异常] 13712 明文入口重又返回 200（安全回归）：请确认 /opt/1panel/www/conf.d/channel-sales-test.conf 已下发并 reload。" >&2
  else
    echo "❌ [线上验收异常] 13712 明文入口应为 301，实际 ${REDIRECT_CODE}" >&2
  fi
  exit 1
fi

echo "✅ [线上部署与验收全绿] PC=${FE_CODE} | H5(/m/)=${M_CODE} | API=${API_CODE} | 13712→${REDIRECT_CODE} | 请打开 https://sj.letoak.top:8443 查看最新效果！"
