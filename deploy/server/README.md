# 服务器部署说明

单机 Docker 部署：前端（nginx 静态 + 反代）+ 后端（Spring Boot jar），复用宿主已有的 MySQL / Redis。

## 目录结构

```
/opt/channel-sales/
├── docker-compose.yml     # 本目录 docker-compose.yml
├── nginx.conf             # 本目录 nginx.conf
├── .env                   # 本目录 .env.example 复制并修改
├── app/sales-server.jar   # 后端产物（mvn -pl sales-server -am -DskipTests package）
└── dist/                  # 前端产物（pnpm run build:prod，产物在 web-admin/dist-prod）
```

## 步骤

1. 准备数据库：在已有 MySQL 中创建独立库与用户（不影响同实例其它项目）：

   ```sql
   CREATE DATABASE IF NOT EXISTS sales_platform CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
   CREATE USER IF NOT EXISTS 'sales'@'%' IDENTIFIED BY '<DB_PASSWORD>';
   GRANT ALL PRIVILEGES ON sales_platform.* TO 'sales'@'%';
   FLUSH PRIVILEGES;
   ```

2. 导入 SQL（务必 `--default-character-set=utf8mb4`）。全新库按顺序：`ruoyi-vue-pro.sql` → `channel-business*.sql`（含 `channel-business-upgrade-20261014.sql`、`channel-business-upgrade-20261015.sql`）→ `ai-business.sql` → `quartz.sql` → `channel-business-job.sql` → `channel-business-job-a6.sql` →（可选，对话式助手）`agent-module.sql` → `agent-model-seed.sql`（复用 `ai_api_key` 中的密钥）。已建库升级时只补跑可重复执行的脚本即可（`channel-business-upgrade-*.sql` 按日期顺序，2026-10-24 的按 a1～a7 顺序；定时任务另跑 `channel-business-job-a6.sql`）。

3. 构建产物：后端 `mvn -pl sales-server -am -DskipTests package`；前端 `pnpm run build:prod`（输出 `web-admin/dist-prod`）。

4. 放置文件到 `/opt/channel-sales/`（`app/`、`dist/`、`docker-compose.yml`、`nginx.conf`、`.env`）。

5. 复用现有容器网络（示例为 `projecthub-net`，MySQL/Redis 有别名 `mysql`/`redis`）：

   ```bash
   docker network create projecthub-net   # 若已存在可跳过
   cd /opt/channel-sales && docker compose up -d
   ```

6. 首次启动后同步定时任务：`POST /admin-api/infra/job/sync`（或在「系统管理 → 定时任务」点击同步）。

7. 访问 `http://<服务器IP>:<WEB_PORT>`（默认 9000，需在防火墙放行）。

## 备份与恢复

1. 把 `backend/script/backup/backup-mysql.sh`、`restore-mysql.sh` 放到 `/opt/channel-sales/`，`chmod +x`。
2. 在 `.env` 里确认 `DB_NAME`、`DB_USER`、`DB_PASSWORD`、`MYSQL_CONTAINER`（MySQL 容器名，如 `projecthub-mysql`）。
3. 先手动跑一次：`/opt/channel-sales/backup-mysql.sh`，确认 `backup/` 下出现 `sales_platform-日期-时间.sql.gz`。
4. 加定时任务（`crontab -e`）：

   ```
   0 3 * * * /opt/channel-sales/backup-mysql.sh >> /opt/channel-sales/backup/backup.log 2>&1
   ```

   普通备份保留 30 天，周日的保留 12 周；设置 `BACKUP_COPY_DIR` 后每周日另存一份到该目录（建议是另一块盘或挂载的网盘）。
5. 恢复演练（上线后做一次）：`./restore-mysql.sh backup/<文件>.sql.gz` 默认恢复到新库 `sales_platform_restore`，
   核对商机、合同、回款数量与正式库一致后 `DROP DATABASE sales_platform_restore`。真要覆盖正式库时先停后端，再显式写库名 `sales_platform`。
   `sales` 用户没有建库权限时，先用 root 建好 `sales_platform_restore` 并授权。

## 安全要求（上线前必须完成）

- 后端使用 `SPRING_PROFILES_ACTIVE=local,server`：`server` 叠加配置（`application-server.yaml`）关闭 mock 登录、Druid 控制台和接口文档。**不要只用 `local`**——`local` 开启了 `sales.security.mock-enable`，任何人可用 `Authorization: Bearer test1` 冒充 1 号用户。
- 首次登录后立即修改 `admin` 默认密码（系统管理 → 用户管理）。
- AI 密钥加密：首次部署含「密钥加密」的版本前，在 `.env` 设置 `MYBATIS_ENCRYPTOR_PASSWORD`（16 位随机串）；后端启动时会把库里明文的 AI 密钥加密。之后不要再改这个值。
- 验证码目前关闭（移动端 H5 暂不支持验证码），nginx 已对 `/admin-api/system/auth/login` 做每 IP 每分钟 10 次的限流。
- 对公网开放前建议加 HTTPS（1Panel 可直接签发证书并反代 9000 端口）或用安全组限制来源 IP。

## 说明

- 与同实例其它项目隔离：使用独立数据库 `sales_platform`、独立 Redis database 索引。
- 后端仅监听 `127.0.0.1:48081`，对外只暴露前端端口；`/admin-api` 由 nginx 反代到后端。
- 若启用多租户（`sales.tenant.enable=true`），前端需相应开启租户并逐租户扫描定时任务。
