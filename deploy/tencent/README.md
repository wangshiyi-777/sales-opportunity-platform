# 腾讯云 CVM 部署说明（实际架构）

> 本文档描述**线上实际在跑的架构**。早期方案里的「前端放 CloudBase 静态托管 + 本机 nginx 网关」没有采用，
> 改为：**1Panel 的 openresty 直接服务前端并反代后端**，一台 CVM 全包。

## 一、实际架构

| 部分 | 位置 | 说明 |
|---|---|---|
| 前端（含移动端 H5） | CVM 上的 1Panel openresty | 静态目录 `/opt/1panel/www/channel-sales`（容器内 `/www/channel-sales`），站点配置在 `/opt/1panel/www/conf.d/` |
| 后端 | Docker 容器 `channel-sales-server` | 镜像 `channel-sales-server:with-git`（带 git，深度分析要用），只监听 `127.0.0.1:48080` |
| MySQL / Redis | 容器 `channel-sales-mysql` / `channel-sales-redis` | **不映射宿主机端口**，只在 `backend` 网络内可达 |
| 数据库 | 库 `sales_platform`，用户 `root` | 密码在 `.env` 的 `DB_ROOT_PASSWORD` |
| 入口 | 1Panel openresty（宿主机进程/容器） | 承担 80 / 443 / 8443 / 13712，见下方端口表 |
| 证书 | 1Panel 证书库（Let's Encrypt，DNS 验证，自动续期） | 由 `sync-cert.sh` 同步到 openresty 的 ssl 目录 |

compose 里还有一个 `gateway` 服务，**默认不启动**（加了 `profiles: ["gateway"]`）——它会抢 80/443，和 1Panel 冲突。需要时用 `docker compose --profile gateway up -d`。

## 二、访问地址与端口

| 地址 | 说明 |
|---|---|
| **`https://sj.letoak.top:8443`** | 正式入口（域名 + Let's Encrypt 证书） |
| `http://110.40.203.68:13712` | IP 直连兜底（HTTP） |
| `https://sj.letoak.top`（443） | 配置已监听，**等 ICP 备案通过后自动可用**，不用改配置 |
| `http://sj.letoak.top`（80） | 被腾讯云备案拦截页拦掉，**备案前不可用** |

安全组需要放行：`22`（SSH）、`80`、`13712`、`8443`。**不要**放行 3306 / 6379。

> 大陆 CVM 未备案时，**按域名访问 80/443 会被腾讯云拦截**（返回 `dnspod.qcloud.com/static/webblock.html`），
> 所以临时用 8443。直接用 IP 访问 80 不受影响。

## 三、目录结构

```
/opt/channel-sales/
├── app/sales-server.jar          后端产物（挂进容器）
├── repos/                        代码仓库本地副本（深度分析用，容器内 /opt/channel-sales/repos）
├── sql/                          全部 SQL（含 channel-business-upgrade-*.sql）
├── backup/                       数据库备份 + 部署备份 + 全量 Excel 备份（backup/excel/）
├── certs/ certbot-webroot/       早期网关方案残留，现在没用到
├── docker-compose.yml
├── docker-compose.override.yml   只给 server 加 127.0.0.1:48080 映射
├── Dockerfile.server             构建 channel-sales-server:with-git
├── backup-mysql.sh / restore-mysql.sh
└── sync-cert.sh                  从 1Panel 证书库同步证书 + reload openresty

/opt/1panel/www/
├── channel-sales/                前端产物（挂进 openresty 容器为 /www/channel-sales）
└── conf.d/
    ├── sj-letoak.conf            域名站点：80 跳转 + 443/8443 静态前端 + /admin-api 反代
    └── channel-sales-test.conf   IP:13712 兜底站点

/opt/1panel/apps/openresty/openresty/conf/
├── http.d/00-limit-req.conf      limit_req_zone（只能放 http 级）
└── ssl/sj.letoak.top/            证书文件（由 sync-cert.sh 写入）
```

## 四、部署流程

### 1. 构建产物（本地）

```bash
cd backend
JAVA_HOME=$(/usr/libexec/java_home -v 25) mvn -pl sales-server -am -DskipTests package

cd ../web-admin
corepack pnpm@10.6.2 install --frozen-lockfile
corepack pnpm@10.6.2 run build:prod          # 产物 dist-prod
```

### 2. 先备份（重要）

```bash
TS=$(date +%Y%m%d-%H%M%S)
sudo mkdir -p /opt/channel-sales/backup/deploy-$TS
sudo docker exec channel-sales-mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysqldump -uroot \
  --single-transaction --default-character-set=utf8mb4 sales_platform' \
  | sudo tee /opt/channel-sales/backup/deploy-$TS/sales_platform-$TS.sql >/dev/null
sudo gzip -f /opt/channel-sales/backup/deploy-$TS/sales_platform-$TS.sql
sudo cp -a /opt/channel-sales/app/sales-server.jar /opt/channel-sales/backup/deploy-$TS/
sudo cp -a /opt/1panel/www/channel-sales /opt/channel-sales/backup/deploy-$TS/www.bak
```

### 3. 上传并切换

```bash
# 后端
rsync -e ssh backend/sales-server/target/sales-server.jar root@<host>:/tmp/new.jar
sudo mv /tmp/new.jar /opt/channel-sales/app/sales-server.jar
sudo chown root:root /opt/channel-sales/app/sales-server.jar && sudo chmod 644 /opt/channel-sales/app/sales-server.jar

# 前端（原子替换，避免半截目录）
rsync -a --delete -e ssh web-admin/dist-prod/ root@<host>:/tmp/www-new/
sudo mv /opt/1panel/www/channel-sales /opt/1panel/www/channel-sales.prev
sudo mv /tmp/www-new /opt/1panel/www/channel-sales
sudo chmod -R a+rX /opt/1panel/www/channel-sales

# 重启后端（只重建 server，不动数据库）
cd /opt/channel-sales && sudo docker compose up -d server
```

### 4. 增量 SQL

`backend/sql/mysql/` 下的 `channel-business-upgrade-*.sql` 按日期顺序执行，**可重复执行**：

```bash
sudo docker exec -i channel-sales-mysql sh -c \
  'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot sales_platform' \
  < /opt/channel-sales/sql/channel-business-upgrade-20261104.sql
```

### 5. 新增了 Job 时同步定时任务

`infra_job` 里有记录但 Quartz 里没有触发器时，Job 永远不会跑。补一次：

```bash
curl -X POST https://sj.letoak.top:8443/admin-api/infra/job/sync -H "Authorization: Bearer <token>"
```

## 五、HTTPS 与证书

证书由 **1Panel 管理**（网站 → 证书，Let's Encrypt DNS 验证，自动续期）。但 1Panel 只把证书部署到
「1Panel 创建的网站」，而本站点是**手工 conf**，所以用 `sync-cert.sh` 把证书从 1Panel 的库里
同步到 openresty 的 ssl 目录：

```bash
sudo /opt/channel-sales/sync-cert.sh sj.letoak.top
```

cron 每天 03:30 跑一次，**续期后自动生效**（不会 90 天后过期）。

站点配置里 8443 和 443 是**同一个 server 块**的两个 listen：8443 现在可用，443 等备案下来自动可用。

## 六、备份

| 内容 | 保留 | 位置 |
|---|---|---|
| 数据库全量备份 | **7 天** | `backup/sales_platform-YYYYMMDD-HHMMSS.sql.gz` |
| 部署备份（jar + 前端 + 库） | **最近 2 份** | `backup/deploy-YYYYMMDD-HHMMSS/` |
| 全量 Excel 备份 | **最近 8 份** | `backup/excel/渠道全量备份-YYYYMMDD-HHMMSS.xlsx` |

全量 Excel 备份是数据库备份之外的第二道保险：系统打不开时，手上也有一份能看的账。
由 `channelExcelBackupJob` 每周日 00:05 自动导一份（Quartz，登记在 `infra_job`），
也可以在「设置与其他 → 导入与备份」里手动导、下载。落地目录由容器环境变量
`CHANNEL_EXCEL_BACKUP_DIR` 指定（默认 `/opt/channel-sales/backup/excel`，挂在宿主机 `./backup` 上）。

cron（root）：

```cron
0 3 * * *  /opt/channel-sales/backup-mysql.sh >> /opt/channel-sales/backup/backup.log 2>&1
30 3 * * * /opt/channel-sales/sync-cert.sh    >> /opt/channel-sales/backup/cert-sync.log 2>&1
```

`backup-mysql.sh` 的参数都可用环境变量覆盖：`KEEP_DAYS`（默认 7）、`KEEP_WEEKS`（默认 0，不做周日特殊保留）、
`KEEP_DEPLOY_VERSIONS`（默认 2）、`BACKUP_COPY_DIR`（配了就每周日复制一份到异地）。

恢复演练：

```bash
sudo /opt/channel-sales/restore-mysql.sh backup/sales_platform-<时间>.sql.gz   # 默认恢复到新库核对
```

## 七、Docker 日志限制

三个容器都设了 `max-size=20m`、`max-file=3`（单容器最多 60MB），`/etc/docker/daemon.json` 也加了同样的
全局默认值（对以后新建的容器生效）。改 `daemon.json` 后**没有重启 docker 守护进程**，所以已有的
1Panel 容器仍是旧设置（它的日志量很小，nginx 日志走 bind mount，不占 docker 日志）。

## 八、已知问题

1. **附件上传不可用**：`infra_file_config` 里 `master=1` 的那条（id=35）是占位配置
   （`endpoint=http://www.baidu.com`、bucket `1`、密钥为空）。要接真实存储（腾讯云 COS / MinIO / 本地盘）后
   在「系统管理 → 文件配置」里改并设为默认。
2. **管理员密码仍是默认 `admin123`**，站点已对公网开放，建议尽快修改。
3. **未备案**：按域名访问 80/443 被拦截，临时用 8443。
4. `deploy/tencent/nginx.conf` 是早期网关方案的配置，**当前没有用到**（gateway 服务默认不启动）。

## 九、回滚

```bash
cd /opt/channel-sales
sudo docker compose down                    # 停栈（数据卷保留）
sudo cp backup/deploy-<时间>/sales-server.jar.bak app/sales-server.jar
sudo docker compose up -d
# 前端同理：把 backup/deploy-<时间>/www.bak 换回 /opt/1panel/www/channel-sales
```

数据库回滚用 `restore-mysql.sh`，**先恢复到新库核对**，确认无误再覆盖正式库。

## 十、安全注意

- `SPRING_PROFILES_ACTIVE` 必须是 `local,server`。只用 `local` 会开启 mock 登录，任何人可用
  `Authorization: Bearer test1` 冒充 1 号用户。
- `MYBATIS_ENCRYPTOR_PASSWORD` 首次部署前定好，之后**不要改**，否则已加密的 AI 密钥无法解密。
- AI 密钥（`afv_api_config.api_key`）是加密存储的，读取要用同一个 `MYBATIS_ENCRYPTOR_PASSWORD` 解密。
- 登录接口有每 IP 每分钟 10 次的限流（`http.d/00-limit-req.conf`）。
- openresty 只放行 `/admin-api/` 反代与前端静态文件，`/actuator`、`/druid` 不从公网暴露。
