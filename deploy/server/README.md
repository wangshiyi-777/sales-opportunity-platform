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

2. 导入 SQL（务必 `--default-character-set=utf8mb4`）：依次 `ruoyi-vue-pro.sql`、`channel-business*.sql`、`quartz.sql`、`channel-business-job.sql`。

3. 构建产物：后端 `mvn -pl sales-server -am -DskipTests package`；前端 `pnpm run build:prod`（输出 `web-admin/dist-prod`）。

4. 放置文件到 `/opt/channel-sales/`（`app/`、`dist/`、`docker-compose.yml`、`nginx.conf`、`.env`）。

5. 复用现有容器网络（示例为 `projecthub-net`，MySQL/Redis 有别名 `mysql`/`redis`）：

   ```bash
   docker network create projecthub-net   # 若已存在可跳过
   cd /opt/channel-sales && docker compose up -d
   ```

6. 首次启动后同步定时任务：`POST /admin-api/infra/job/sync`（或在「系统管理 → 定时任务」点击同步）。

7. 访问 `http://<服务器IP>:<WEB_PORT>`（默认 9000，需在防火墙放行）。

## 说明

- 与同实例其它项目隔离：使用独立数据库 `sales_platform`、独立 Redis database 索引。
- 后端仅监听 `127.0.0.1:48081`，对外只暴露前端端口；`/admin-api` 由 nginx 反代到后端。
- 若启用多租户（`sales.tenant.enable=true`），前端需相应开启租户并逐租户扫描定时任务。
