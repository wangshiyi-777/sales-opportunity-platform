#!/usr/bin/env bash
# ============================================================================
# 把 1Panel 证书库里的证书同步到 openresty 的 ssl 目录，供手工站点配置引用。
#
# 为什么需要它：1Panel 只把证书部署到「1Panel 创建的网站」；本站点是手工 conf，
# 所以证书续期（1Panel 自动续，存在它自己的库里）后要同步一次。用 cron 每天跑。
#
# 用法：/opt/channel-sales/sync-cert.sh [域名]，默认 sj.letoak.top
# ============================================================================
set -euo pipefail

DOMAIN="${1:-sj.letoak.top}"
# 容器把 /opt/1panel/apps/openresty/openresty/conf/ssl 挂到 /usr/local/openresty/nginx/conf/ssl
OUT_DIR="/opt/1panel/apps/openresty/openresty/conf/ssl/${DOMAIN}"
DB_DIR="/opt/1panel/db"

log() { echo "[$(date '+%F %T')] $*"; }

TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
cp "$DB_DIR/agent.db" "$TMP/agent.db"
[ -f "$DB_DIR/agent.db-wal" ] && cp "$DB_DIR/agent.db-wal" "$TMP/agent.db-wal" || true

mkdir -p "$OUT_DIR"
python3 - "$TMP/agent.db" "$DOMAIN" "$OUT_DIR" <<'PY'
import sqlite3, sys
db, domain, out = sys.argv[1], sys.argv[2], sys.argv[3]
conn = sqlite3.connect(db)
row = conn.execute(
    "SELECT pem, private_key, expire_date FROM website_ssls"
    " WHERE primary_domain = ? ORDER BY id DESC LIMIT 1", (domain,)).fetchone()
if not row or not row[0] or not row[1]:
    print("没找到证书：%s" % domain, file=sys.stderr)
    sys.exit(1)
with open(out + "/fullchain.pem", "w") as f:
    f.write(row[0])
with open(out + "/privkey.pem", "w") as f:
    f.write(row[1])
print("已同步 %s，到期 %s" % (domain, row[2]))
PY

chmod 644 "$OUT_DIR/fullchain.pem"
chmod 600 "$OUT_DIR/privkey.pem"

# 证书变了就热加载，没变就不折腾
if ! docker exec 1Panel-openresty-u1JA nginx -t >/dev/null 2>&1; then
  log "nginx 配置校验失败，跳过 reload"
  exit 1
fi
docker exec 1Panel-openresty-u1JA nginx -s reload >/dev/null 2>&1 && log "已 reload openresty"
