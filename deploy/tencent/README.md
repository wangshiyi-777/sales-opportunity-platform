# 腾讯云 CVM + CloudBase 部署说明

后端与数据库跑在**自有腾讯云服务器（CVM）**，前端（含移动端 H5）放在 **CloudBase 静态托管**，附件与备份走 **CloudBase 对象存储**。

## 为什么这样分工

| 部分 | 位置 | 理由 |
|---|---|---|
| 前端 + H5 | CloudBase 静态托管 | 自带 HTTPS 与 CDN，免运维；默认域名 `*.tcloudbaseapp.com` 平台已备案 |
| 附件 / 图片 | CloudBase 对象存储（COS） | CVM 与 COS 同属腾讯云，同地域可走内网，省流量且更快 |
| 数据库备份副本 | CloudBase 对象存储 | `backup-mysql.sh` 支持 `BACKUP_COPY_DIR`，异地留存 |
| 后端 + MySQL + Redis | 自有 CVM | 数据不出内网；`channel-sales-mysql` / `-redis` 不映射宿主机端口 |

后端不支持直接跑在 CloudBase：该环境只提供 PostgreSQL（CloudBase 的 MySQL 开通能力已下线），且不提供 Redis 托管，而本项目依赖 MySQL 专用 SQL 与 Redis。

## 前置条件

1. **ICP 备案（中国大陆 CVM 必做）**：CVM 在大陆地域时，域名通过 80/443 对外提供服务必须先完成备案，否则访问被拦截。路径：腾讯云控制台 → 备案 → 提交（需域名实名认证、CVM 购买时长 ≥3 个月且有公网 IP）。周期通常 1～20 个工作日。
   - 想跳过备案：把 CVM 换到中国香港或海外地域，或后端也不做公网暴露（本方案不采用）。
2. **域名解析**：把后端域名（如 `api.example.com`）A 记录指向 CVM 公网 IP。若还要给前端绑自定义域名，另配 `www.example.com` 指向 CloudBase。
3. **SSL 证书**：腾讯云 → SSL 证书 → 申请免费 DV 证书 → 下载 **Nginx** 格式，得到 `fullchain.pem` 与 `privkey.pem`。
4. **安全组**：放行 `22` / `80` / `443`。**不要**放行 3306、6379。
5. **CloudBase 环境**：`akku-d7g0qwexh26c9791a`（静态托管已开通）。

## 一、服务器准备

```bash
# 目录结构
mkdir -p /opt/channel-sales/{app,certs,certbot-webroot,sql,backup}
cd /opt/channel-sales

# 上传：docker-compose.yml、nginx.conf、.env
# 上传证书：certs/fullchain.pem、certs/privkey.pem
# 上传 SQL：backend/sql/mysql/ 下的 *.sql 全部放到 sql/
# 上传后端：本地构建产物 backend/sales-server/target/sales-server.jar → app/sales-server.jar

cp .env.example .env
vi .env            # 填 DB_ROOT_PASSWORD、MYBATIS_ENCRYPTOR_PASSWORD
vi nginx.conf      # 把两处 api.example.com 换成实际后端域名

# 生成加密密钥串
openssl rand -base64 24 | head -c 16
```

本地构建后端产物：

```bash
cd backend
JAVA_HOME=$(/usr/libexec/java_home -v 25) mvn -pl sales-server -am -DskipTests package
```

## 二、部署后端栈

```bash
cd /opt/channel-sales
docker compose up -d

# 看启动状态（mysql 健康检查通过后 server 才会起）
docker compose ps
docker compose logs -f server
```

启动顺序：`mysql` → 健康检查通过 → `redis` → `server` → `gateway`。

## 三、初始化数据库

在 `server` 启动**之前**或之后都可以（登录前必须完成）。`mysql` 容器起来后执行，注意必须带 `--default-character-set=utf8mb4`，否则菜单/字典中文乱码：

```bash
cd /opt/channel-sales
source .env

FILES="channel-sales.sql \
channel-business.sql channel-business-status-width.sql channel-business-init.sql \
channel-business-menu.sql channel-business-actions.sql channel-business-dict.sql \
channel-business-upgrade-20261014.sql channel-business-upgrade-20261015.sql \
channel-business-upgrade-20261016.sql channel-business-upgrade-20261017.sql \
channel-business-upgrade-20261018.sql channel-business-upgrade-20261019.sql \
channel-business-upgrade-20261020.sql channel-business-upgrade-20261021.sql \
channel-business-upgrade-20261022.sql channel-business-upgrade-20261023.sql \
channel-business-upgrade-20261024-a1.sql channel-business-upgrade-20261024-a2.sql \
channel-business-upgrade-20261024-a3.sql channel-business-upgrade-20261024-a4.sql \
channel-business-upgrade-20261024-a5.sql channel-business-upgrade-20261024-a6.sql \
channel-business-upgrade-20261024-a7.sql \
ai-business.sql quartz.sql channel-business-job.sql channel-business-job-a6.sql \
agent-module.sql agent-model-seed.sql"

for f in $FILES; do
  echo "==> $f"
  docker exec -i channel-sales-mysql \
    mysql --default-character-set=utf8mb4 -uroot -p"$DB_ROOT_PASSWORD" "$DB_NAME" < "sql/$f" || break
done
```

`channel-business-init.sql` 顶部有租户编号，单租户部署保持默认即可。

导入完成后同步定时任务（首次必须做一次）：

```bash
curl -X POST https://api.example.com/admin-api/infra/job/sync
```

## 四、构建并上传前端到 CloudBase

前端 `.env.tencent` 已建好，只需把 `VITE_BASE_URL` 换成实际后端域名：

```bash
cd web-admin
vi .env.tencent            # VITE_BASE_URL='https://api.example.com'
corepack pnpm@10.6.2 install --frozen-lockfile
corepack pnpm@10.6.2 run build:tencent   # 产物在 dist-prod
```

上传到 CloudBase 静态托管（二选一）：

- **控制台**：云开发 → 静态网站托管 → 上传 `web-admin/dist-prod` 目录全部文件到根目录。
- **命令行**：`npx @cloudbase/cli hosting deploy ./dist-prod / --envId akku-d7g0qwexh26c9791a`

上传后配置 SPA 路由回退（否则刷新子路由 404）：静态托管 → 设置 → 错误文档填 `index.html`，或加一条「404 → index.html」的路由规则。`/m/` 已随产物一起上传，无需单独配置。

访问 `https://akku-d7g0qwexh26c9791a-1322228310.tcloudbaseapp.com` 即可；绑自定义域名则额外在静态托管里绑定并上传证书。

## 五、把附件存储接到 CloudBase 对象存储

当前 `infra` 文件存储的云存储密钥是清空的，附件上传不可用。用 CloudBase 环境的 COS 桶接上：

1. 腾讯云访问管理（CAM）→ 新建子用户 → 只授权该 COS 桶的读写，拿到 `SecretId` / `SecretKey`（不要用主账号密钥）。
2. 系统管理 → 文件配置 → 新建，配置类型选「腾讯云 COS」：
   - `secretId` / `secretKey`：上一步的子用户密钥
   - `region`：`ap-shanghai`
   - `bucket`：`616b-akku-d7g0qwexh26c9791a-1322228310`
   - `domain`：`https://616b-akku-d7g0qwexh26c9791a-1322228310.tcb.qcloud.la`
3. 保存后点「测试」，再在「主配置」里把这一项设为默认。
4. 前端 `VITE_UPLOAD_TYPE=server`（走后端上传），无需改动。

## 六、数据库备份

```bash
cp backend/script/backup/backup-mysql.sh backend/script/backup/restore-mysql.sh /opt/channel-sales/
chmod +x /opt/channel-sales/*.sh
```

`.env` 里补两项（`backup-mysql.sh` 读取）：

```bash
MYSQL_CONTAINER=channel-sales-mysql
MYSQL_CONTAINER_PASSWORD=<与 DB_ROOT_PASSWORD 相同>
BACKUP_COPY_DIR=/opt/channel-sales/backup-offsite   # 再同步一份到 CloudBase COS
```

加定时任务：

```cron
0 3 * * * /opt/channel-sales/backup-mysql.sh >> /opt/channel-sales/backup/backup.log 2>&1
```

再把 `BACKUP_COPY_DIR` 定期同步到 COS（`coscmd` 或 `rclone`），保证备份不在同一台机器上。

## 验证清单

- [ ] `curl -I https://api.example.com/healthz` 返回 200
- [ ] 浏览器打开前端域名，Network 里 `/admin-api/...` 全部 200，无 mixed content 报错
- [ ] 登录页能出验证码（生产开启）；用 `admin` 登录后**立即改密码**
- [ ] 商机列表、看板、电信欠款页面数据正常
- [ ] 业务助手能流式输出（验证 SSE 未被缓冲）
- [ ] 上传一个附件，能在 COS 桶里看到对象
- [ ] `docker compose ps` 四个容器都是 healthy / running
- [ ] 手动跑一次备份脚本，`backup/` 下生成 `.sql.gz`

## 安全注意

- `SPRING_PROFILES_ACTIVE` 必须是 `local,server`。只用 `local` 会开启 mock 登录，任何人可用 `Authorization: Bearer test1` 冒充 1 号用户。
- `MYBATIS_ENCRYPTOR_PASSWORD` 首次部署前定好，之后改动会导致已加密的 AI 密钥无法解密。
- 仓库里含上游示例密钥（短信 key、RSA 私钥），上线前清理。
- nginx 只放行 `/admin-api/`，`/actuator`、`/druid` 不会从公网暴露。

## 回滚

```bash
cd /opt/channel-sales
docker compose down                 # 停栈（数据卷保留）
# 换回上一版 app/sales-server.jar
docker compose up -d
```

数据库回滚用 `restore-mysql.sh`，先恢复到新库核对，确认无误再覆盖正式库。
