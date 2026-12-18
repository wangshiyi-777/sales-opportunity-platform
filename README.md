# 商机项目管理平台

面向渠道合作型软件项目的内部经营管理系统。首期围绕商机跟进、需求/方案迭代、分层报价、合同催签、项目变更和回款提醒建设，并在业务流程中嵌入 AI 助手。

## 技术底座

- 后端：渠道商机管理平台 单体版（Spring Boot、MyBatis-Plus、MySQL、Redis、BPM）
- Web 管理端：Vue 3、Vite、TypeScript、Element Plus
- AI：沿用 渠道商机管理平台 AI 模块的 Spring AI 能力；参考 `manju` 的 AgentScope Agent 注册、受限工具和人工确认模式，按需引入，不复制视频创作业务和整套 Agent 实现
- 首期部署：Docker Compose；移动端及企业微信/钉钉入口后续增加

## 目录

- `backend/`：独立重命名后的 渠道商机管理平台 后端源码
- `web-admin/`：Vue 3 管理端源码
- `docs/product/`：已知业务范围和首期需求
- `docs/architecture/`：架构决策与系统边界
- `docs/ai/`：AI 智能体接入与安全约束
- `deploy/`：后续环境配置与部署文件

## 首期范围

1. 商机、最终客户、渠道/介绍人按参与角色建模；同一参与方可在不同项目中承担不同角色。
2. 方案、功能清单和报价保留版本；区分我方成本、渠道对外价、客户预算/合同额、本方结算额及实际回款。
3. 合同分别跟踪客户/渠道合同与本方合同；合同签署后生成应收计划和催办任务。
4. 项目交付期间用变更单记录新增需求、影响、评估、报价及确认。
5. 提供停滞商机、待签合同、逾期回款和变更未确认看板。

## 当前状态

渠道商机管理平台 的 CRM 模块已移除。现已新增 `sales-module-channel` 业务模块，按八个业务域完成 29 张 MySQL 表与完整业务实现；详见 [业务模块与数据模型](docs/architecture/业务模块与数据模型.md) 与 [代码生成说明](docs/development/channel-codegen.md)。

已完成：商机/跟进/需求/方案报价/合同/交付变更/应收回款的核心业务与状态机、金额核销（含冲销）、按租户的**定时风险提醒**、**经营看板**（含按渠道汇总）、**外部消息审批发送**、**业务助手**（跟进/经营摘要/沟通纪要/方案助手，接 渠道商机管理平台 AI 默认对话模型，写操作人工采纳，`ai_run`/`ai_tool_call` 留痕）；前端已完成闭环集成与交互美化。回归测试：`bash backend/script/check-channel-services.sh`。

## 本地启动

1. 准备 JDK 25、MySQL 8、Redis 及 Maven 3.9+。
2. 创建 `sales_platform` 数据库并导入 SQL。**务必使用 `--default-character-set=utf8mb4`**，否则菜单/字典中文会乱码：

   ```shell
   cd backend/sql/mysql
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-sales.sql   # 基础数据
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business.sql # 业务建表
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-status-width.sql
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-init.sql # 默认提醒规则（按目标租户修改顶部租户编号，开发租户默认 1）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-menu.sql   # 菜单
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-actions.sql # 按钮权限
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-dict.sql    # 字典
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261014.sql # 增量：账期、外部消息审批权限（可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261015.sql # 增量：开票模块、菜单收敛（可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261016.sql # 增量：业务助手写操作台账（可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261017.sql # 增量：三价与电信欠款（可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261018.sql # 增量：优化路线图阶段一（回款通道与通道费等，可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261019.sql # 增量：优化路线图阶段二（对账、凭证、留存利润、承诺、时效，可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261020.sql # 增量：优化路线图阶段六：收款闭环（可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261021.sql # 增量：优化路线图阶段三：接单把关（可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261022.sql # 增量：优化路线图阶段四：看利润和将来（可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261023.sql # 增量：优化路线图阶段五：更省事（可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261024-a1.sql # 增量：优化路线图第 28/9/54/23/45/22 条（可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261024-a2.sql # 增量：优化路线图阶段七/八：接单谈判与经营洞察（可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261024-a3.sql # 增量：优化路线图第 32/49/12/51/52/42 条（可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261024-a4.sql # 增量：优化路线图阶段八：看清经营（可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261024-a5.sql # 增量：优化路线图口径与交接（可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261024-a6.sql # 增量：优化路线图阶段九：省心与对外（可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261024-a7.sql # 增量：优化路线图阶段二遗留：诉讼时效提醒（可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261025.sql # 增量：菜单收拢，新功能并入原有页面（可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261025-ai-provider.sql # 增量：AI 供应商与模型管理菜单（需先执行 agent-module.sql，可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261026.sql # 增量：备注线索接入核心模块（可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261027.sql # 增量：回款台账/待办/渠道与客户菜单收拢（可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261028.sql # 增量：AI 导入草稿表（可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261029.sql # 增量：研发闭环第一期（项目字段/内部项目/验收未开票提醒，可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261030.sql # 增量：研发闭环第二期 2a（研发设置/代码仓库目录/菜单，可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261031.sql # 增量：研发闭环第二期 2b（仓库 AI 分析/匹配推荐表，可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261101.sql # 增量：研发闭环第二期 2c（提交/合并请求/成员映射表 + 开发停滞提醒，可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261102.sql # 增量：研发闭环第三期（AI Review 任务与问题表 + 项目级审查要点，可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-job-dev.sql # 增量：研发闭环定时任务注册（仓库/提交/分析/审查队列，可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261103.sql # 增量：代码仓库调整（运行记录/同组仓库/分析状态/权限，可重复执行）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261115.sql # 里程碑模板与付款触发
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261127-batch1-rbac.sql # 五类岗位与金额权限
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261128-batch2-finance.sql # 开票分摊、扣减与正式催收
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261129-batch3-change.sql # 变更评估与结算
   # 研发设置令牌加密密钥（32 字节，必配，否则不允许保存令牌）：CHANNEL_DEV_TOKEN_KEY=xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < ai-business.sql               # AI 模块基础表（14 张，业务助手/大模型所需）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < quartz.sql                   # 定时任务表（Quartz JDBC JobStore）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-job.sql      # 注册风险提醒定时任务
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-job-a6.sql   # 注册每日简报、招标公告（默认停用）定时任务
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < agent-module.sql             # Agent 运行层表（afv_*，业务助手必需）
   # 业务助手默认对话模型（DeepSeek，复用 ai_api_key 中的第一条启用密钥；需先在「AI 大模型 → API 密钥」配置密钥）
   mysql -uroot -p --default-character-set=utf8mb4 sales_platform < agent-model-seed.sql
   ```

   若菜单/字典已经乱码，执行修复脚本（先按 ASCII 条件清理渠道菜单、角色关联与渠道字典，再重新导入）：`mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-menu-repair.sql`。业务建表要求 MySQL 8.0.16+，DDL 仅首次执行，不覆盖旧表。
3. 按本地环境调整 `backend/sales-server/src/main/resources/application-local.yaml` 的数据库和 Redis 连接；文件中的示例密码仅供本地开发，部署前必须替换。
4. 后端在 `backend/` 执行 `SPRING_PROFILES_ACTIVE=local mvn -pl sales-server -am spring-boot:run`。首次启动后调用一次 `POST /admin-api/infra/job/sync`（或在「系统管理 → 定时任务」点击同步）以加载定时任务。
5. 前端在 `web-admin/` 执行 `corepack pnpm@10.6.2 install --frozen-lockfile` 和 `corepack pnpm@10.6.2 dev`；本地 API 地址默认 `http://localhost:48080`。

现有环境升级时，按顺序应用三批迁移，再发布本次完整版本的后端与 Web。迁移初始化标准角色，账号归属由系统管理员在对应租户内分配。Web 与移动端共用新版后端。

AI 模型需要在系统配置中添加密钥后启用。为避免继承样例云存储凭据，初始化 SQL 中的云存储密钥已清空，需要在部署环境重新配置。
