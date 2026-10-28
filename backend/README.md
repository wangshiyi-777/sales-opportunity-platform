# Backend

本目录为渠道商机管理平台后端，基于 渠道商机管理平台 单体版构建。

当前保留模块：

- `sales-module-system`：账号、权限、组织与系统配置
- `sales-module-infra`：文件、定时任务、代码生成等基础设施
- `sales-module-bpm`：审批与流程
- `sales-module-ai`：模型、知识库与 AI 能力
- `sales-module-channel`：渠道经营业务模块骨架，八个业务域及 29 张表设计

业务设计见 `../docs/architecture/业务模块与数据模型.md`；建表、提醒、字典和菜单 SQL 见 `sql/mysql/channel-business*.sql`。导入含中文的菜单/字典 SQL 时必须使用 `mysql --default-character-set=utf8mb4 ... < file.sql`；若已出现中文乱码，执行 `sql/mysql/channel-business-menu-repair.sql` 修复（可重复执行）。基础 CRUD 文件已使用原生代码生成器产出，生成说明见 `../docs/development/channel-codegen.md`；状态迁移、金额与核销规则仍需手工实现。模块依赖统一在根 `pom.xml` 和 `sales-server/pom.xml` 中维护。启动与本地环境说明见仓库根目录 `README.md`。

## 回归测试

一条命令运行渠道业务回归（含并发核销、租户隔离、状态机、金额与提醒规则）：

```bash
bash script/check-channel-services.sh
```

脚本会在本机已运行的 MySQL 容器（默认 `local-mysql8`，可用 `CHANNEL_TEST_MYSQL_CONTAINER` 指定）内创建临时库 `channel_service_test_*`，导入建表 SQL 后运行 `ChannelBusinessRulesTest` 与 `ChannelBusinessMysqlTest`，结束后自动删除临时库，不会写入现有开发库。Maven 自动探测：优先 `CHANNEL_MAVEN_BIN`，其次 PATH 中的 `mvn`，最后 IDEA 内置 Maven；未设置 `JAVA_HOME` 时自动使用 JDK 25。

> **测试容器的时区必须是 +08:00**（和线上一致）。默认镜像跑在 UTC，而应用里的日期用 Java 本地时间，
> 于是每天 00:00–08:00 这段，MySQL 的 `CURRENT_DATE` 会比 Java 的 `LocalDate.now()` 早一天，
> 涉及日期的用例会莫名差一天。容器起来后执行一次即可（或用 `TZ=Asia/Shanghai` 建容器）：
> `docker exec -i local-mysql8 sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot -e "SET GLOBAL time_zone = \"+08:00\";"'`

## 定时提醒任务

渠道风险提醒由 `ChannelReminderJob`（`@TenantJob`，逐租户扫描）定时执行，替代原先仅能手动触发的 `/channel/task/scan`。启用步骤：

1. 导入 Quartz 表结构：`mysql ... sales_platform < sql/mysql/quartz.sql`（Quartz JDBC JobStore 依赖 `QRTZ_*` 表）。
2. 导入任务注册：`mysql ... sales_platform < sql/mysql/channel-business-job.sql`（幂等，登记 `channelReminderJob`，默认每小时整点）。
3. 启动后端后同步一次任务：调用 `POST /admin-api/infra/job/sync`，或在「系统管理 → 定时任务」点击同步。
4. 可在「定时任务」页面调整 cron、启停，或点击「执行一次」手动触发。

任务以系统身份运行（无登录用户），事件操作人记为系统；扫描范围由租户维度隔离。
