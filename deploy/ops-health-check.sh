#!/usr/bin/env bash
# 轻量线上健康巡检（只读、可反复运行、全程不打印任何密钥/密码）
#
# 用法：
#   bash deploy/ops-health-check.sh
#
# 连接约定与 deploy/deploy-live.sh 保持一致：
#   CHANNEL_DEPLOY_HOST  默认 110.40.203.68
#   CHANNEL_DEPLOY_KEY   默认 $HOME/.ssh/id_ed25519_channel_prod
#   登录用户             优先 ubuntu（sudo），其次 root
#
# 每项输出 PASS / WARN / FAIL；全部无 FAIL 时退出 0，否则退出非 0。
set -uo pipefail

HOST="${CHANNEL_DEPLOY_HOST:-110.40.203.68}"
SSH_KEY="${CHANNEL_DEPLOY_KEY:-$HOME/.ssh/id_ed25519_channel_prod}"
SSH_OPTS=(-o BatchMode=yes -o StrictHostKeyChecking=accept-new -o ConnectTimeout=10)
if [[ -f "$SSH_KEY" ]]; then
  SSH_OPTS+=(-i "$SSH_KEY")
fi

REMOTE_USER=""
SUDO=""
if ssh "${SSH_OPTS[@]}" "ubuntu@${HOST}" "true" >/dev/null 2>&1; then
  REMOTE_USER="ubuntu"
  SUDO="sudo"
elif ssh "${SSH_OPTS[@]}" "root@${HOST}" "true" >/dev/null 2>&1; then
  REMOTE_USER="root"
  SUDO=""
else
  echo "FAIL  无法免密 SSH 连上 ${HOST}（已尝试 ubuntu/root，密钥 ${SSH_KEY}）"
  exit 1
fi
REMOTE="${REMOTE_USER}@${HOST}"

FAIL_COUNT=0
WARN_COUNT=0

pass() { echo "PASS  $*"; }
warn() { echo "WARN  $*"; WARN_COUNT=$((WARN_COUNT + 1)); }
fail() { echo "FAIL  $*"; FAIL_COUNT=$((FAIL_COUNT + 1)); }

remote_probe="$(cat <<'REMOTE_PROBE'
sd() { if [ "${SD:-}" = "sudo" ]; then sudo "$@"; else "$@"; fi; }
echo "HTTP_PC=$(curl -s -o /dev/null -w '%{http_code}' --max-time 8 https://sj.letoak.top:8443/ || true)"
echo "HTTP_M=$(curl -s -o /dev/null -w '%{http_code}' --max-time 8 https://sj.letoak.top:8443/m/ || true)"
echo "HTTP_API=$(curl -s -o /dev/null -w '%{http_code}' --max-time 8 https://sj.letoak.top:8443/admin-api/system/auth/get-permission-info || true)"
echo "HTTP_13712=$(curl -s -o /dev/null -w '%{http_code}' --max-time 8 http://127.0.0.1:13712/ || true)"

for c in channel-sales-server channel-sales-mysql channel-sales-redis; do
  state="$(sd docker inspect -f '{{.State.Status}}' "$c" 2>/dev/null || echo unknown)"
  health="$(sd docker inspect -f '{{if .State.Health}}{{.State.Health.Status}}{{else}}none{{end}}' "$c" 2>/dev/null || echo unknown)"
  key="$(echo "$c" | tr '-' '_' | tr 'a-z' 'A-Z')"
  echo "CONT_${key}_STATE=${state}"
  echo "CONT_${key}_HEALTH=${health}"
done

DF_PCT="$(df -P / | tail -1 | awk '{print $5}' | tr -d '%')"
echo "DISK_PCT=${DF_PCT}"
echo "MEM_AVAIL=$(free -m | awk '/^Mem:/{print $7}')"
echo "MEM_TOTAL=$(free -m | awk '/^Mem:/{print $2}')"

BACKUP_DIR="/opt/channel-sales/backup"
TODAY_STAMP="$(date +%Y%m%d)"
echo "NOW_EPOCH=$(date +%s)"
latest="$(sd sh -c "ls -1t ${BACKUP_DIR}/sales_platform-*.sql.gz 2>/dev/null | head -1" || true)"
echo "BACKUP_FILE=${latest}"
if [ -n "$latest" ]; then
  echo "BACKUP_BYTES=$(sd stat -c %s "$latest" 2>/dev/null || echo 0)"
  echo "BACKUP_MTIME=$(sd stat -c %y "$latest" 2>/dev/null | cut -d. -f1 || echo unknown)"
  echo "BACKUP_MTIME_EPOCH=$(sd stat -c %Y "$latest" 2>/dev/null || echo 0)"
fi
# 当天失败残片（凌晨备份中途失败会留下 20 字节 .part）
echo "BACKUP_PART_TODAY=$(sd sh -c "ls -1 ${BACKUP_DIR}/*${TODAY_STAMP}*.sql.gz.part 2>/dev/null" | wc -l | tr -d ' ')"
# backup.log 最后 3 行是否含 error/denied/FAILED（大小写不敏感；'=' 换 ':' 防止破坏 KEY=VALUE 解析）
echo "BACKUP_LOG_BAD=$(sd sh -c "tail -n 3 ${BACKUP_DIR}/backup.log 2>/dev/null" | grep -Eic 'error|denied|FAILED' 2>/dev/null || true)"
echo "BACKUP_LOG_LAST=$(sd sh -c "tail -n 1 ${BACKUP_DIR}/backup.log 2>/dev/null" | tr '=' ':' | tr '\n' ' ' || true)"

echo "FAIL2BAN_ACTIVE=$(systemctl is-active fail2ban 2>/dev/null || echo unknown)"
echo "FAIL2BAN_SSHD=$(sd fail2ban-client status sshd 2>/dev/null | grep -E 'Currently banned|Total banned' | paste -sd';' - || echo unavailable)"

NGX_LOG="/opt/1panel/apps/openresty/openresty/log/access.log"
TODAY="$(date +%d/%b/%Y)"
YDAY="$(date -d yesterday +%d/%b/%Y 2>/dev/null || date -v-1d +%d/%b/%Y)"
N5="$(sd awk -v t="${TODAY}" 'index($4,t)>0 { if ($9 ~ /^5[0-9][0-9]$/ && ($7 ~ /^\/$/ || $7 ~ /^\/admin-api\// || $7 ~ /^\/m\// || $7 ~ /^\/assets\// || $7 ~ /^\/upload\//)) c++ } END { print c+0 }' "${NGX_LOG}" 2>/dev/null || echo unknown)"
Y5="$(sd awk -v y="${YDAY}" 'index($4,y)>0 { if ($9 ~ /^5[0-9][0-9]$/ && ($7 ~ /^\/$/ || $7 ~ /^\/admin-api\// || $7 ~ /^\/m\// || $7 ~ /^\/assets\// || $7 ~ /^\/upload\//)) c++ } END { print c+0 }' "${NGX_LOG}" 2>/dev/null || echo unknown)"
echo "NGINX_5XX=${N5}"
echo "NGINX_5XX_YDAY=${Y5}"
SRV_LOG="$(sd docker inspect -f '{{.LogPath}}' channel-sales-server 2>/dev/null || true)"
if [ -n "$SRV_LOG" ]; then
  S5="$(sd tail -n 20000 "${SRV_LOG}" 2>/dev/null | grep -c -E '(status|Status)[=": ]+5[0-9][0-9]' || true)"
  echo "SERVER_5XX=${S5:-0}"
else
  echo "SERVER_5XX=unknown"
fi
REMOTE_PROBE
)"

echo "======== 线上健康巡检 -> ${REMOTE} ========"
probe_out="$(printf '%s' "$remote_probe" | ssh "${SSH_OPTS[@]}" "$REMOTE" "SD='${SUDO}' bash -s" 2>&1)"
probe_rc=$?
if [[ $probe_rc -ne 0 ]]; then
  echo "FAIL  远端采集执行失败（rc=${probe_rc}）"
  printf '%s' "$probe_out" | sed 's/^/      /'
  echo ""
  echo "======== 巡检中止：无法采集 ========"
  exit 1
fi

get() { printf '%s' "$probe_out" | awk -F'=' -v k="$1" '$1==k{sub(/^[^=]*=/,"");print;exit}'; }

echo "---- 1) 公网可用性 ----"
code_pc="$(get HTTP_PC)"; code_m="$(get HTTP_M)"; code_api="$(get HTTP_API)"; code_13712="$(get HTTP_13712)"
[ "$code_pc" = "200" ] && pass "PC 首页 https://sj.letoak.top:8443/ -> 200" || fail "PC 首页 -> ${code_pc:-无响应}（期望 200）"
[ "$code_m" = "200" ] && pass "H5 /m/ -> 200" || fail "H5 /m/ -> ${code_m:-无响应}（期望 200）"
if [ "$code_api" = "200" ]; then
  pass "API get-permission-info -> 200"
else
  fail "API get-permission-info -> ${code_api:-无响应}（期望 200）"
fi
if [ "$code_13712" = "301" ] || [ "$code_13712" = "308" ]; then
  pass "明文入口 13712 -> ${code_13712}（跳 HTTPS）"
else
  fail "明文入口 13712 -> ${code_13712:-无响应}（期望 301）"
fi

echo "---- 2) 容器状态 ----"
for key in CHANNEL_SALES_SERVER CHANNEL_SALES_MYSQL CHANNEL_SALES_REDIS; do
  state="$(get "CONT_${key}_STATE")"
  health="$(get "CONT_${key}_HEALTH")"
  name="$(echo "$key" | tr 'A-Z_' 'a-z-')"
  if [ "$state" != "running" ]; then
    fail "${name} 状态=${state:-未知}（期望 running）"
  elif [ "$health" = "unhealthy" ]; then
    fail "${name} running 但 health=unhealthy"
  elif [ "$health" = "healthy" ]; then
    pass "${name} running / healthy"
  else
    pass "${name} running（未配置健康检查 health=${health:-none}）"
  fi
done

echo "---- 3) 磁盘与内存 ----"
disk_pct="$(get DISK_PCT)"
if [[ "$disk_pct" =~ ^[0-9]+$ ]]; then
  if [ "$disk_pct" -ge 90 ]; then
    fail "根分区 / 使用率 ${disk_pct}%（>=90%）"
  elif [ "$disk_pct" -ge 80 ]; then
    warn "根分区 / 使用率 ${disk_pct}%（80-89%）"
  else
    pass "根分区 / 使用率 ${disk_pct}%（<80%）"
  fi
else
  warn "根分区使用率无法读取"
fi
mem_avail="$(get MEM_AVAIL)"; mem_total="$(get MEM_TOTAL)"
echo "      内存：总量 ${mem_total:-?}MB / 可用 ${mem_avail:-?}MB"
if [[ "$mem_avail" =~ ^[0-9]+$ ]] && [ "$mem_avail" -lt 200 ]; then
  warn "可用内存偏低（${mem_avail}MB < 200MB）"
else
  pass "内存可用摘要已输出"
fi

echo "---- 4) 备份文件 ----"
b_file="$(get BACKUP_FILE)"; b_bytes="$(get BACKUP_BYTES)"; b_mtime="$(get BACKUP_MTIME)"
b_epoch="$(get BACKUP_MTIME_EPOCH)"; now_epoch="$(get NOW_EPOCH)"
b_part="$(get BACKUP_PART_TODAY)"; b_log_bad="$(get BACKUP_LOG_BAD)"; b_log_last="$(get BACKUP_LOG_LAST)"
backup_fail=0
if [ -z "$b_file" ]; then
  fail "未找到 /opt/channel-sales/backup/sales_platform-*.sql.gz"
  backup_fail=1
elif [[ "${b_bytes:-0}" =~ ^[0-9]+$ ]] && [ "$b_bytes" -gt 0 ]; then
  if [[ "$b_epoch" =~ ^[0-9]+$ ]] && [[ "$now_epoch" =~ ^[0-9]+$ ]] && [ "$b_epoch" -gt 0 ]; then
    age_h=$(( (now_epoch - b_epoch) / 3600 ))
    if [ "$age_h" -gt 26 ]; then
      fail "库备份过旧：$(basename "$b_file") 已 ${age_h} 小时（>26h）| ${b_bytes} 字节 | ${b_mtime}"
      backup_fail=1
    else
      pass "库备份 $(basename "$b_file") | ${b_bytes} 字节 | ${b_mtime} | ${age_h} 小时前"
    fi
  else
    warn "库备份 $(basename "$b_file") | ${b_bytes} 字节 | 无法计算备份时间差"
  fi
else
  fail "库备份存在但为空：$(basename "$b_file")（${b_bytes:-?} 字节）"
  backup_fail=1
fi
# 当天失败残片：凌晨备份中途失败会留下 20 字节 .part，残留本身就是「今天没备成功」的铁证
if [[ "$b_part" =~ ^[0-9]+$ ]] && [ "$b_part" -gt 0 ]; then
  fail "存在当天 *.sql.gz.part 失败残片 ${b_part} 个（备份中途失败）"
else
  pass "无当天 *.sql.gz.part 失败残片"
fi
# backup.log 最后 3 行出现 error/denied：备份失败或权限被拒
if [[ "$b_log_bad" =~ ^[0-9]+$ ]] && [ "$b_log_bad" -gt 0 ]; then
  if [ "$backup_fail" -eq 1 ]; then
    fail "backup.log 最后 3 行含 error/denied（备份失败/被拒）：${b_log_last:-?}"
  else
    warn "backup.log 最后 3 行含 error/denied：${b_log_last:-?}"
  fi
else
  pass "backup.log 最后 3 行无 error/denied（末行：${b_log_last:-空}）"
fi

echo "---- 5) 安全防护 ----"
f2b="$(get FAIL2BAN_ACTIVE)"
[ "$f2b" = "active" ] && pass "fail2ban active" || fail "fail2ban 状态=${f2b:-未知}（期望 active）"
f2bs="$(get FAIL2BAN_SSHD)"
if [ -n "$f2bs" ] && [ "$f2bs" != "unavailable" ]; then
  pass "sshd jail：${f2bs}"
else
  warn "sshd jail 状态不可读"
fi

echo "---- 6) HTTP 5xx（仅本应用路径 /、/upload、/admin-api、/m、/assets，扫描器探测不计）----"
n5="$(get NGINX_5XX)"; y5="$(get NGINX_5XX_YDAY)"; s5="$(get SERVER_5XX)"
echo "      今日 nginx 5xx=${n5:-?} | 昨日 nginx 5xx=${y5:-?} | channel-sales-server 5xx=${s5:-?}"
if [[ "$n5" =~ ^[0-9]+$ ]]; then
  if [ "$n5" -gt 0 ]; then
    warn "今日 nginx 有 ${n5} 条 5xx（本应用路径）"
  else
    pass "今日 nginx 无 5xx（本应用路径）"
  fi
else
  warn "今日 nginx 5xx 无法统计（日志缺失或 awk 失败：${n5:-unknown}）"
fi
if [[ "$s5" =~ ^[0-9]+$ ]]; then
  if [ "$s5" -gt 0 ]; then
    warn "channel-sales-server 日志有 ${s5} 条 5xx"
  else
    pass "channel-sales-server 日志无 5xx"
  fi
else
  warn "channel-sales-server 5xx 无法统计（${s5:-unknown}）"
fi

echo "======== 汇总：FAIL=${FAIL_COUNT} WARN=${WARN_COUNT} ========"
if [ "$FAIL_COUNT" -gt 0 ]; then
  exit 1
fi
exit 0

