#!/usr/bin/env bash
# 全自动安全部署脚本（本地构建 → 远端备份 → 原子替换前后端 → 增量 SQL/清权限缓存 → 健康检查失败自动回滚）
# 用法：
#   bash deploy/deploy-live.sh            # 自动按最近一次 commit 改动范围决定发前端、后端或全量（加 --all 强制全量）
#   bash deploy/deploy-live.sh --all      # 强制前后端全量构建并部署上线
#   bash deploy/deploy-live.sh --fe       # 仅构建并发布前端（含 /m/，约 15 秒零停机）
#   bash deploy/deploy-live.sh --be       # 仅构建并发布后端 jar
set -euo pipefail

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

# 解析部署模式
MODE="${1:-auto}"
DEPLOY_FE=0
DEPLOY_BE=0
SQL_FILES=""

if [[ "$MODE" == "--all" ]]; then
  DEPLOY_FE=1
  DEPLOY_BE=1
elif [[ "$MODE" == "--fe" ]]; then
  DEPLOY_FE=1
elif [[ "$MODE" == "--be" ]]; then
  DEPLOY_BE=1
else
  # auto：对比当前 HEAD（及未提交区）判断前后端改动；若都不中则全量发
  changed="$( { git show --name-only --pretty="" HEAD 2>/dev/null || true; git diff --name-only HEAD 2>/dev/null || true; } | sort -u )"
  if echo "$changed" | grep -q '^web-admin/'; then
    DEPLOY_FE=1
  fi
  if echo "$changed" | grep -q '^backend/'; then
    DEPLOY_BE=1
  fi
  SQL_FILES="$(echo "$changed" | grep -E '^backend/sql/mysql/channel-business-upgrade-.*\.sql$' || true)"
  if (( DEPLOY_FE == 0 && DEPLOY_BE == 0 )); then
    DEPLOY_FE=1
    DEPLOY_BE=1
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
echo "🚀 [开始部署 -> ${REMOTE}] 时间戳=${TS} 前端=${DEPLOY_FE} 后端=${DEPLOY_BE}"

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

# 2) 远端创建备份目录（仅保留最近 3 份 deploy-auto-* 避免塞满磁盘）
echo "🛡️ [2/4] 远端备份当前运行产物..."
rsh "${SUDO} mkdir -p /opt/channel-sales/backup/deploy-auto-${TS} && \
  if [ -f /opt/channel-sales/app/sales-server.jar ]; then ${SUDO} cp -a /opt/channel-sales/app/sales-server.jar /opt/channel-sales/backup/deploy-auto-${TS}/sales-server.jar; fi && \
  if [ -d /opt/1panel/www/channel-sales ]; then ${SUDO} cp -a /opt/1panel/www/channel-sales /opt/channel-sales/backup/deploy-auto-${TS}/www.bak; fi && \
  ls -1dt /opt/channel-sales/backup/deploy-auto-* 2>/dev/null | tail -n +4 | xargs -r ${SUDO} rm -rf"

# 3) 若有新增/修改的增量升级 SQL，先备份库再幂等导入
if [[ -n "$SQL_FILES" ]]; then
  echo "🗄️ [2.5/4] 检测到增量 SQL 变更，先备份数据库并执行 SQL..."
  rsh "${SUDO} docker exec channel-sales-mysql sh -c 'MYSQL_PWD=\"\$MYSQL_ROOT_PASSWORD\" mysqldump -uroot --single-transaction --default-character-set=utf8mb4 sales_platform' | gzip > /tmp/db-${TS}.sql.gz && ${SUDO} mv /tmp/db-${TS}.sql.gz /opt/channel-sales/backup/deploy-auto-${TS}/"
  NEED_CLEAR_PERM_CACHE=0
  while IFS= read -r sql_rel; do
    [[ -z "$sql_rel" || ! -f "$repo_root/$sql_rel" ]] && continue
    echo "   -> 执行增量 SQL: $sql_rel"
    ssh "${SSH_OPTS[@]}" "$REMOTE" "${SUDO} docker exec -i channel-sales-mysql sh -c 'MYSQL_PWD=\"\$MYSQL_ROOT_PASSWORD\" mysql -uroot --default-character-set=utf8mb4 sales_platform'" < "$repo_root/$sql_rel"
    if grep -Eq 'system_menu|system_role' "$repo_root/$sql_rel"; then
      NEED_CLEAR_PERM_CACHE=1
    fi
  done <<< "$SQL_FILES"
  if (( NEED_CLEAR_PERM_CACHE == 1 )); then
    echo "   -> 检测到菜单/角色变更，清理 Redis 权限缓存..."
    rsh "${SUDO} docker exec channel-sales-redis sh -c 'redis-cli --scan --pattern \"*role*\" | xargs -r redis-cli del; redis-cli --scan --pattern \"*menu*\" | xargs -r redis-cli del' >/dev/null 2>&1 || true"
  fi
fi

# 4) 发布前端（原子目录切换，零半截状态）
if (( DEPLOY_FE == 1 )); then
  echo "🌐 [3/4] 同步并原子切换前端静态产物 (/opt/1panel/www/channel-sales)..."
  rsh "rm -rf /tmp/www-new-${TS} && mkdir -p /tmp/www-new-${TS}"
  rsync -az --delete -e "ssh ${SSH_OPTS[*]}" "$repo_root/web-admin/dist-prod/" "${REMOTE}:/tmp/www-new-${TS}/"
  rsh "${SUDO} chmod -R a+rX /tmp/www-new-${TS} && \
    ${SUDO} rm -rf /opt/1panel/www/channel-sales.prev && \
    if [ -d /opt/1panel/www/channel-sales ]; then ${SUDO} mv /opt/1panel/www/channel-sales /opt/1panel/www/channel-sales.prev; fi && \
    ${SUDO} mv /tmp/www-new-${TS} /opt/1panel/www/channel-sales"
fi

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
    rsh "if [ -f /opt/channel-sales/backup/deploy-auto-${TS}/sales-server.jar ]; then \
      ${SUDO} cp -a /opt/channel-sales/backup/deploy-auto-${TS}/sales-server.jar /opt/channel-sales/app/sales-server.jar && \
      cd /opt/channel-sales && ${SUDO} docker compose up -d --force-recreate server; \
    fi"
    exit 1
  fi
fi

# 6) 最终站点端到端 HTTP 200 验收
FE_CODE="$(rsh "curl -s -o /dev/null -w '%{http_code}' --max-time 5 http://127.0.0.1:13712/ || true")"
M_CODE="$(rsh "curl -s -o /dev/null -w '%{http_code}' --max-time 5 http://127.0.0.1:13712/m/ || true")"
API_CODE="$(rsh "curl -s -o /dev/null -w '%{http_code}' --max-time 5 http://127.0.0.1:13712/admin-api/system/auth/get-permission-info || true")"

if [[ "$FE_CODE" != "200" || "$M_CODE" != "200" || ( "$API_CODE" != "200" && "$API_CODE" != "401" ) ]]; then
  echo "❌ [线上验收异常] PC=${FE_CODE}, H5=/m/=${M_CODE}, API=${API_CODE}" >&2
  exit 1
fi

echo "✅ [线上部署与验收全绿] PC=${FE_CODE} | H5(/m/)=${M_CODE} | API=${API_CODE} | 可直接打开 https://sj.letoak.top:8443 或 http://${HOST}:13712 查看最新效果！"
