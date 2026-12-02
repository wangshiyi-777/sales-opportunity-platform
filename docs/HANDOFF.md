# 项目交接说明（供分析）

> 本文档用于把「渠道商机管理平台」整体交接给另一个 AI/工程师分析。包含背景、架构、数据模型、已实现能力、部署、测试与遗留问题。所有结论均基于仓库真实代码与实测。

## 1. 项目背景与目标

面向**渠道合作型软件项目**的内部经营管理系统。目标：让负责人和老板从一处看到每个商机机会的进展、下一步动作、对外报价、我方合同与应收回款，减少靠聊天记录和个人记忆追踪。

原始需求见 `docs/product/首期需求范围.md`，要点：

- **参与方按角色**建模（介绍人/渠道/最终客户/采购方/合同相对方/付款方），同一主体可多角色。
- **金额分口径**：我方成本 / 给渠道结算报价 / 渠道对外报价 / 客户预算 / 中标·客户合同额 / 本方合同应收 / 实际到账——不得用一个"项目金额"字段代替。
- **主流程**：商机→需求→方案→报价→招标谈判→客户/渠道合同→本方合同→交付与变更→验收/应收/回款→完结或丢单；且合同、交付、回款**并行**，不能被单一阶段字段掩盖。
- **首期自动提醒**（5 类）+ 阈值/渠道可配置，默认内部待办，外部消息需人工确认发送。
- **核心验收**：①商机详情完整时间线 ②区分渠道合同额/本方合同额/应收/到账并**按渠道汇总** ③定位未跟进/待催签/逾期/未确认变更并给出负责人与下一步 ④关键状态留痕、AI 草稿与采纳可追溯。

## 2. 技术栈与版本

| 层 | 技术 | 版本 |
|---|---|---|
| 后端 | 渠道商机管理平台 单体版（Spring Boot / MyBatis-Plus / MySQL / Redis / Quartz） | Spring Boot 4.1.0，JDK 25，revision `2026.06-jdk25-SNAPSHOT` |
| 前端 | Vue 3 + Vite + TypeScript + Element Plus | package version `2026.06-snapshot`，pnpm 10.6.2 |
| AI | 渠道商机管理平台 AI 模块（Spring AI 2.0.0 + 多平台模型） | 通过 `AiModelService` 取默认对话模型 |
| 部署 | Docker / Docker Compose + nginx + 1Panel | MySQL 8.4 / Redis 7 |

## 3. 仓库与部署信息

- **GitHub**：https://github.com/wangshiyi-777/sales-opportunity-platform （私有，`main` 分支）
- **测试服务器**：`110.40.203.68`（Ubuntu，腾讯云 VM-0-7-ubuntu；装有 1Panel + OpenResty，同机另有其它项目）
  - 前端：`/opt/1panel/www/channel-sales`（宿主路径，容器内 `/www/channel-sales`，属主 `ubuntu`）；**本站点 nginx** 配置在 `/opt/1panel/www/conf.d/channel-sales-test.conf`
  - 访问：`http://110.40.203.68:13712`（前端 + `/admin-api` 反代；域名 `sj.letoak.top:8443` 为正式站点，1Panel 站点）
  - 后端：监听 `127.0.0.1:48080`；部署目录 `/opt/channel-sales/`（root 属主，含 docker-compose、sql、备份脚本）
  - 数据库：独立库 `sales_platform`；Redis 复用、独立 database；MySQL 端口已改为非标 **23306**（防爆破）
  - 注意：前端产物直接放在 `/opt/1panel/www/channel-sales` 静态托管，**改前端只需替换该目录**（无需重启容器）；后端换 jar 才需重启
  - 权限缓存：改菜单/角色后要清 Redis 的 `user_role_ids`/`menu_role_ids`/`permission_menu_ids`/`role:*`，否则权限不生效

## 4. 目录结构

```
渠道商机管理平台/
├── backend/                      # 渠道商机管理平台 后端（已重命名为 sales-*）
│   ├── sales-framework/          # 框架 starter（web/security/mybatis/tenant/quartz/data-permission 等）
│   ├── sales-module-system/      # 账号、权限、组织、系统配置
│   ├── sales-module-infra/       # 文件、定时任务、代码生成
│   ├── sales-module-bpm/         # 审批流程
│   ├── sales-module-ai/          # AI 模块（模型/知识库/工作流）
│   ├── sales-module-channel/     # ★ 本项目核心业务模块（8 域 29 表）
│   ├── sales-server/             # 启动模块（打包 fat jar）
│   ├── sql/mysql/                # 建表/菜单/字典/权限/定时任务/AI 表 等 SQL
│   └── script/                   # 校验与回归脚本
├── web-admin/                    # Vue3 管理端
│   ├── src/views/channel/        # ★ 渠道业务页面（29 个资源）
│   ├── src/api/channel/          # 渠道 API 封装
│   └── public/m/index.html       # ★ 移动端 H5（AI 对话）
├── docs/                         # 产品/架构/AI/开发文档
└── deploy/server/                # 服务器部署产物（compose/nginx/.env.example/README）
```

## 5. 数据模型（8 域 29 表，统一 `channel_` 前缀）

| 业务域 | 表 |
|---|---|
| 参与方 | `channel_party`、`channel_party_contact` |
| 商机 | `channel_opportunity`、`channel_opportunity_party`、`channel_opportunity_member`、`channel_follow_up`、`channel_requirement`、`channel_event` |
| 方案报价 | `channel_solution_version`、`channel_solution_item`、`channel_quote_version`、`channel_quote_item` |
| 合同 | `channel_contract`、`channel_contract_party`、`channel_contract_relation`、`channel_contract_adjustment` |
| 交付变更 | `channel_project`、`channel_project_scope`、`channel_change`、`channel_change_item`、`channel_acceptance` |
| 应收回款 | `channel_receivable_plan`、`channel_receipt`、`channel_receipt_allocation` |
| 待办提醒 | `channel_reminder_rule`、`channel_task`、`channel_notification_draft` |
| 业务助手 | `channel_ai_run`、`channel_ai_tool_call` |

要点：所有业务表含审计字段、逻辑删除 `deleted`、`tenant_id`（业务 DO 继承 `TenantBaseDO`）；金额统一 `DECIMAL(18,2)` + `BigDecimal`；仅逻辑关联无物理外键；关键表含 `lock_version` 乐观锁。详见 `docs/architecture/业务模块与数据模型.md`。

## 6. 后端架构与核心逻辑

- 包根：`com.company.sales.module.channel`
- **守卫/规则集中**：
  - `service/ChannelBusinessGuard.java`：租户解析（`ChannelTenantContext`）、金额校验、权限、数据可见性 SQL、乐观锁、事件留痕、核销金额、附件归属等
  - `service/ChannelBasicDataGuard.java`：基础数据（负责人/主体/联系人/规则引用）校验
  - `framework/permission/ChannelDataPermissionRule.java`：数据权限规则（父商机权限传递到子资源）
  - `framework/tenant/ChannelTenantContext.java`：租户关闭时回退 0（本地/单租户可用）
- **核心业务服务**：商机/跟进/需求、方案报价（`ChannelProposalService`）、合同（`ContractServiceImpl`）、交付变更（`ChannelDeliveryService`）、合同调整（`ChannelContractAdjustmentService`）、应收到账核销、提醒（`ChannelReminderService`）、看板（`ChannelDashboardService`）、助手（`ChannelAssistantService`）、移动端（`ChannelMobileService`）
- **状态机**：商机阶段、需求、方案/报价、合同、项目、变更、验收、应收计划、到账、核销、待办、外部消息、AI——完整迁移规则见架构文档「状态与确认动作」
- **并发与事务**：核销/冲销在事务中按固定顺序 `SELECT ... FOR UPDATE` 锁定；幂等键（request_key/dedup_key）唯一约束；乐观锁条件更新
- **金额口径**：三层报价（成本/结算/对外，任一为 NULL 则汇总为 NULL，不把 NULL 当 0）；合同调整允许负数但有效额不得为负或小于已核销；应收不得超有效合同额
- **事件留痕**：业务状态变化同事务写 `channel_event`，商机详情统一时间线

## 7. 前端

- `web-admin/src/views/channel/` 29 个资源页面 + `components/`（通用组件）
- 通用组件：`useChannelNames`（外键名称解析）、`useChannelFormat`（金额/日期）、`useChannelTableHeight`（表头固定）、`useChannelColumns` + `ChannelColumnSetting`（列显隐）、`ChannelStatusDialog`（状态迁移）、`ChannelUploadFile`（附件）、各 `*Select`（远程搜索选择器）、`ChannelPartySelect`（按商机+角色过滤）、`FormDrawer`（表单抽屉：标题「动作 · 对象」+ 底部保存/取消）、`EmptyState`（空状态：一句话 + 一个按钮）
- 商机详情抽屉 `OpportunityDetailDrawer.vue`：11 个标签页（概览含金额摘要卡 + 跟进/需求/方案/报价/合同/变更/验收/应收/到账核销 + 时间线 + AI 助手）
  - **动态路由匹配坑（2026-11-27 修复）**：`routerHelper.ts` 原来用 `modulesRoutesKeys.findIndex(ev => ev.includes(route.component))` 模糊匹配后端菜单的 `component`。当菜单是 `channel/project/detail`、而同目录有 `channel/project/detail/ProjectXxxPanel.vue` 子组件时，会先命中子面板，页面被渲染成那个弹窗组件 → **整页空白**。已改为「先精确匹配 `<component>.vue` / `<component>/index.vue`，都不中才回退前缀包含」（`findRouteModuleIndex`）。今后在某个页面同目录下新建子组件目录不会再踩这个坑。
- 交互：搜索折叠、列显隐、表头固定、状态彩色标签、金额右对齐、空状态、附件上传预览、时间线美化
- **移动端 H5**：`web-admin/public/m/index.html`（单文件，随 dist 发布在 `/m/`），登录 + AI 对话 + 项目卡片 + 已收未收

### 7.1 界面优化批 1（全局规则与外壳，2026-11-19 完成）

- **外壳收敛**：`app.ts` 关掉多页签/面包屑/页脚（`tagsView/breadcrumb/footer = false`）；顶栏只留「搜索 / 助手 / 提醒 / 头像」，`openSetting`、全屏、尺寸、多语言收进头像下拉（`UserInfo.vue` 的 el-dropdown）；业务助手从右下角悬浮改到顶栏，面板打开时**把主内容推窄**（`html.agent-open` + flex，不再覆盖抽屉/分页）。
- **金额与时间统一**：全站唯一入口 `useChannelFormat.ts`。`formatWan`（≥1 万写万，数字与单位用**不换行空格**）、不足 1 万写整数元；`formatAmountWan`（输入框旁实时换算）；`formatAmount`（文字版/对账单，空值 `—`）；`formatDateTime`（今年 `MM-DD HH:mm`、跨年 `YYYY-MM-DD`）。百分比 / 字节 / token 类不算金额，保留各自写法。
- **暗色**：`views/channel/dev/dev.scss` 的 `--dev-*` 全部映射到 `var(--el-*)`，语义色走 `--el-color-*-dark-2` / `-light-9`，浅色/暗色自动适配；`styles/index.scss` 加全局 `:focus-visible` 焦点框（鼠标点击不再留蓝框）。
- **验收**：`交付截图/批 1/`（工作台/项目/渠道/复盘/设置/研发空间/手机版，亮 + 暗）。截图取自线上测试站（见 §10）。

## 8. 已实现功能清单

| 能力 | 状态 | 说明 |
|---|---|---|
| 参与方/商机/跟进/需求 | ✅ | 增删改查、状态机、多角色参与方、协作授权 |
| 方案报价（版本化） | ✅ | 存草稿/发送/确认，三层金额，明细快照 |
| 合同 | ✅ | 增改、状态迁移、参与方、上下游对应关系、签署校验 |
| 合同调整 | ✅ | 存草稿/确认，金额边界校验 |
| 交付/变更/验收 | ✅ | 项目状态机、范围基线、变更确认、验收触发应收 |
| 应收/到账/核销 | ✅ | 应收计划、到账确认/作废、部分或多期核销、冲销 |
| 定时风险提醒 | ✅ | `ChannelReminderJob`（@TenantJob 逐租户；单租户直接扫描），Quartz 调度 |
| 经营看板 | ✅ | `/channel/dashboard/summary`：商机/金额/风险/按渠道汇总 |
| 外部消息审批发送 | ✅ | 草稿→批准（记录确认人+正文哈希）→发送；取消 |
| AI 业务助手 | ✅ 规则引擎可用；大模型链路已接入但未端到端验证 | 跟进建议、经营摘要、沟通纪要、方案助手；采纳时校验商机/助手/发起人且只能采纳一次；`ai_run`/`ai_tool_call` 留痕 |
| 移动端 H5 | ✅ | 首页（我的待办/今天该跟进/我负责的金额）、商机搜索与详情、表单记跟进、完成待办；令牌自动刷新 |
| 移动端 AI 对话 | ✅ | 查询直接返回；记跟进/新增商机/发送方案报价草稿只生成预览，用户确认后经 `/channel/mobile/confirm` 执行；不支持确认方案报价 |
| 真实大模型调用 | ⚙️ 待配模型 | 在「AI 大模型」配置默认对话模型后启用，未配置时回退规则引擎 |

## 9. 关键接口（节选）

- 业务 CRUD：`/channel/<resource>/{create,update,delete,get,page,export-excel}`
- 动作：合同 `change-status/link-party/link-relation`、到账 `confirm/void`、核销 `allocate/reverse`、验收 `confirm`、变更 `save-draft/change-status`、方案/报价 `save-draft/change-status`、提醒 `task/scan`
- 看板：`GET /channel/dashboard/summary`
- 通知草稿：`POST /channel/notification-draft/{create,update,change-status}`
- 助手：`POST /channel/assistant/{follow-up-advice,business-summary,meeting-minutes,adopt-requirements,solution-draft,adopt-solution}`
- 移动端：`POST /channel/mobile/chat`、`GET /channel/mobile/projects`
- 开票：`POST /channel/invoice/{save-draft,issue,void}`、`GET /channel/invoice/{get,page}`（按应收计划开票，可部分开票；待开票+已开票占用计划额度）
- 链路查询：`GET /channel/pipeline/query?type=unsigned_contract|signed_not_invoiced|invoiced_not_received|overdue_receivable|stale_opportunity|pending_sign|unplanned_receivable`
- 链路状态：`GET /channel/opportunity/chain-status?ids=`（列表页合同/开票/回款进度）
- 业务助手 Agent：`POST /channel/agent/pipeline/run`（SSE）、`GET /channel/agent/pipeline/reconnect`、`GET /channel/agent/pending`、`POST /channel/agent/confirm`（Spring AI 工具调用版，降级规则）
- **AgentScope 运行层（移植自 manju，推荐）**：`backend/sales-module-agent`
  - `POST /channel/agent/pipeline/run`（SSE 流式）、`/continue`、`/reconnect`（断点续传）、`/cancel`
  - `POST /channel/agent/pipeline/confirm`（工具审批）、`/confirm/expire`、`GET /pipeline/status`、`/pipeline/running`
  - 事件日志 + 幂等投影、持久化确认状态机（WAITING_CONFIRMATION）、工具契约指纹、运行租约/所有权

## 9.4 三价与电信欠款

- 每个项目三个价格：成本价（我们报的开发成本）、约定价（电信约定给我们的价）、合同价（已签本方合同有效金额）。商机上的 `cost_price` / `agreed_price` 优先，未填时取最新确认报价的「我方成本」/「给渠道结算价」
- 开发成本差额 = 成本价 − 约定价；实际收款差额 = 约定价 − 合同价；两项分开汇总。正数计入欠款，负数单独列出、不抵扣
- 电信还款（`channel_debt_repayment`）只冲减欠款总额，不分摊到项目；还欠 = 两项正差额合计 − 已还
- 计入范围：已赢单或已有已签本方合同的项目（丢单不计）
- 接口：`/channel/debt/{summary,projects,repayment/list,repayment/create,repayment/delete}`；三价任意阶段可改：`PUT /channel/opportunity/update-prices`
- 页面：开票回款 →「电信欠款」；看板「电信还欠」卡片；商机详情概览三价条；H5 首页「电信还欠」
- 链路查询新增：`won_not_signed`（电信已签/赢单但本方合同未签）、`signed_not_received`（已签未收完款）
- 助手：`query_debt`、`update_opportunity_prices`、`register_debt_repayment`
- 回款通道与通道费（路线图第 64 条）：季总是回款通道，不是项目归属方；「太仓电信/季总」项目归太仓电信、回款通道为季总；结算方式「甄选」即经季总。季总扣的通道费记在 `channel_collection_fee`，单独留存不计欠款：签约时扣（contract）从实际收款差额中扣除，回款时扣（receipt）从未收中扣除。接口 `/channel/debt/fee/*`、`/channel/debt/collection-channels`、`PUT /channel/opportunity/update-settlement`；助手写工具 `register_collection_fee`
- 补齐缺价格（路线图第 2 条）：计入范围内缺有效成本价或约定价的项目会让欠款少算。`/channel/debt/missing-prices`、`/channel/debt/prices-batch`、`/channel/debt/exempt`；商机 `debt_exempt=1`（须写原因）的不计欠款也不提示；助手只读工具 `query_missing_prices`
- 留存利润（路线图第 65 条）：电信多给我们、存在我们公司的钱 = 原表 `retained_profit`，否则约定价 − 成本价的正数部分（实时算）；手工支出/补记在 `channel_retained_profit_entry`；余额不抵扣欠款；`/channel/debt/retained*`，助手 `register_retained_profit`
- 价格凭证（路线图第 8 条）：`channel_price_evidence`，`/channel/evidence/*`，强弱 文件>邮件>聊天>纪要>口头；欠款项目带约定价最强凭证；助手 `record_price_evidence`
- 对账单（路线图第 1 条）：`ChannelStatementService` 生成冻结快照 `channel_debt_statement.snapshot`；状态 draft/sent/confirmed/disputed/void；对方确认日期供诉讼时效使用；前端 `debt/StatementDrawer.vue`、`StatementView.vue`（打印样式在 `statementStyle.ts`）
- 按渠道看：项目按主渠道（`primary_channel_party_id`）归属，「太仓电信/季总」这类合并行算到主渠道；还款可指定渠道，未指定的归「未指定渠道」只冲总额。接口 `/channel/debt/by-channel`，`summary`/`projects` 支持 `channelPartyId`；页面顶部渠道切换；`query_debt` 支持 `channelName` 并返回 `byChannel`

## 9.46 收拾系统（路线图第 7 条）

- 菜单：升级脚本 20261018 隐藏「工作流程」和框架自带外链（只改 visible）
- 密钥加密：`PrefixedEncryptTypeHandler`（`enc:` 前缀，明文兼容）用于 `afv_api_config.api_key/proxy_password/app_secret` 与 `ai_api_key.api_key`；启动时 `ApiKeyEncryptionMigration` 加密现有明文；密钥 `MYBATIS_ENCRYPTOR_PASSWORD`，首次部署后不要再改
- 备份：`backend/script/backup/backup-mysql.sh`、`restore-mysql.sh`，用法见 `deploy/server/README.md`

## 9.44 研发闭环（商机 → 项目 → 开发 → Codeup → AI Review → 验收 → 开票 → 回款）

方案见 `docs/product/研发闭环方案.md`，分三期，每期单独提交、单独评审，前一期通过后再开始下一期。

**第一期（已实现，不依赖 Codeup）**
- 项目加 `need_dev`（是否定开）、`internal`（内部项目，不参与经营统计）、`dev_status_text`（原表「公司进展」原文）、`source`（excel/manual/convert）；
  `opportunity_id`、`baseline_solution_version_id` 允许为空，约束「只有 internal=1 才能没有商机」（`ck_project_opportunity`）
- 内部项目可见范围：负责人本人、或有 `channel:project-dev:query` 权限的人（`ChannelBusinessGuard.internalProjectVisibility`，数据权限规则与 `channel_task` 同款处理）
- Excel 导入自动建项目：公司签约且有已签本方合同时，商机下没有项目就新建、有就更新；「开发模式」含「定开」标记定开；
  「公司进展」→ 项目状态（已完成/已验收/已上线 → accepted；开发中/实施中/测试中 → delivering；未开始/待开发 → planned），
  走现有状态机只往前推，走不动（例如还没通过终验）就停在上一状态；「将新建项目 / 项目状态 A → B」写进导入结果与导入记录，可随导入撤回
- 手工转项目：`POST /channel/project/convert?opportunityId=`（幂等，已有项目直接返回；写 `opportunity_converted_to_project` 事件）；
  商机列表赢单行有「转项目」按钮（权限 `channel:project:create`）
- 内部项目：`POST /channel/project/create-internal?name=&ownerUserId=`
- 验收接上回款：验收通过时把该验收触发的、没填到期日的应收计划到期日填为「验收日 + 账期天数」（已有行为，见 `recordAcceptanceResult`）；
  新增提醒类型 `accepted_not_invoiced`（项目已验收，但按验收付款的那一期还没开足票），复用现有规则表、待办箱与静默
- AI 导入同样适用：标准结构加 `devMode`、`devStatus`（取原表原文，识别与写入都用规则行的值）

**第二期 2a（已实现）**
- 表：`channel_dev_setting`（每租户一条）、`channel_dev_repository`（仓库目录，`uk_dev_repository(tenant_id, codeup_repository_id)`）、`channel_dev_sync_log`
- 研发设置页面 `channel/devsetting/index`（菜单挂系统设置下，权限 `channel:dev-setting:query/update`）：Codeup 连接（域名 / 组织 ID / 令牌）、
  AI Review（开关、默认分支直接推送、每日 token 上限、默认审查要点）；令牌 **AES 加密存储**（`enc:` 前缀，兼容明文历史值），
  接口只返回打码值，提交打码值不修改、清空表示删除；「测试连接」调一次列出代码库并返回能看到几个仓库
- `CodeupClient`（只读，中心版路径带组织 ID `/oapi/v1/codeup/organizations/{organizationId}/...`）：列出代码库，翻页读 `x-total-pages`
- `ChannelDevRepositoryService`：全量同步（`POST /channel/dev-repository/sync`）与增量同步（按最近活动时间倒序，早于上次同步就停）；
  按 `codeup_repository_id` upsert，全量同步时没出现的标 `remote_deleted`（本地保留不删）；新仓库 `match_status=unanalyzed`
- 代码仓库页面 `channel/devrepository/index`（研发目录下，权限 `channel:project-dev:query/update`）：按状态页签 + 关键词筛选、仓库名可跳 Codeup、同步按钮
- 权限：`channel:project-dev:query` 同时用于内部项目的可见范围（见 9.44）

**第二期 2b（已实现）**
- 表：`channel_dev_repo_analysis`（`uk_dev_analysis(tenant_id, repository_id, head_sha)`，每仓库保留最近 3 份）、`channel_dev_repo_match`（`uk_dev_match(tenant_id, repository_id, candidate_type, candidate_id)`）
- `CodeupClient` 补：文件树（`files/tree?type=RECURSIVE`）、文件内容（base64 解码）、最近提交、head sha
- `ChannelDevRepoAnalysisService`：不克隆仓库，按需取「基本信息 + 文件树（过滤依赖与二进制）+ 关键文件（README/依赖清单/路由菜单/配置）+ 最近 50 条提交」，
  控制约 80KB，**先脱敏**（密钥/令牌/密码/AccessKey/私钥块/连接串密码）再送模型；
  **防编造**：功能依据必须命中文件树、客户名必须在送去的原文里出现过，否则丢掉；新仓库分析完 `match_status` → `pending`；每个仓库保留最近 3 份历史
- `ChannelDevRepoMatchService`：候选 = 所有项目 + 「公司签约但还没有项目」的商机；规则分（名称包含、拼音首字母如 tcdx↔太仓电信、客户/渠道命中、AI 客户线索命中）粗筛前 20 → 交 AI 判定；
  重推时清掉未确认的旧推荐；**确认匹配**会把商机先转项目再挂仓库，挂内部项目时状态为 `internal`；另有搁置 / 忽略 / 重新分析
- 接口：`/channel/dev-repository/{detail,analyze,analyze-pending,suggest,confirm,mark}`
- 页面：代码仓库页加「详情」抽屉（分析报告按模块展开、依据文件可跳 Codeup、匹配推荐可确认匹配）与行内操作

**第二期 2c（已实现）**
- 表：`channel_dev_commit`（`uk_dev_commit(tenant_id, repository_id, sha)`）、`channel_dev_change_request`（`uk_dev_cr(tenant_id, repository_id, cr_id)`）、`channel_dev_member_map`（`uk_dev_member_map(tenant_id, author_email)`）
- `CodeupClient` 补：列出提交（支持 since）、列出合并请求
- `ChannelDevCommitService`：只同步 `matched`/`internal` 的仓库；提交按 sha 幂等，合并请求按 cr_id upsert；
  提交人邮箱先查手工映射（`channel_dev_member_map`），再按系统用户邮箱自动匹配；同步完更新 `last_commit_synced_at` 并写同步日志
- 接口：`/channel/dev-repository/{sync-commits,commits,change-requests,by-project}`
- 提醒：新增 `dev_stale`（交付中的定开项目超过阈值天数没有提交，默认 14 天；没挂仓库或没有提交也算停滞），复用规则表/待办箱/静默
- 页面：代码仓库页加「同步提交」按钮，详情抽屉加「提交与合并请求」区块
- 说明：项目详情的「研发」页签后端接口（`by-project`）已就绪，前端页签待补

**第三期（已实现）**
- 表：`channel_ai_review_task`（任务与报告合一，`uk_ai_review(tenant_id, repository_id, change_request_id, head_sha)`）、
  `channel_ai_review_issue`（`uk_ai_review_issue(tenant_id, task_id, fingerprint)`）；`channel_project` 加 `review_rules`（项目级审查要点，覆盖默认）
- `CodeupClient` 补 `compare(from,to)` 取差异
- `ChannelAiReviewService`：
  - 建任务：合并请求创建或 head_sha 变化时，同一 head_sha 只审一次；只审已匹配（含内部项目）仓库
  - 送模型前：过滤生成文件/锁文件/二进制 → 按行数限 2000 行（超出标 `skipped` 并说明）→ **脱敏**（复用仓库分析的脱敏规则，记录替换处数）
  - 调用 `ChannelLlmClient` 的 **120 秒超时**重载；输出固定 JSON（summary + issues）
  - **防编造**：文件不在差异里的问题直接丢掉；行号不在改动范围的降一级并标注「位置不确定」
  - **已修复判定**：同一合并请求出新版本时按指纹比对，上一版有、这一版没有的自动标 `fixed`
  - **费用上限**：当日 token 用量超过 `daily_token_budget` 时新任务顺延（标 `skipped`）
  - 失败重试最多 3 次（未到 3 次回 `pending`）
- 接口：`/channel/ai-review/{create,run,run-pending,tasks,issues,issue/handle}`；采纳/驳回（要填原因）/标记已修复用 `channel:ai-review:feedback`
- 页面：仓库详情抽屉的合并请求行加「AI 审查」，展示结论与问题并可采纳/驳回/已修复
- 说明：回写 Codeup 评论按方案不做；项目「研发」页签、经营侧联动（第 6 节其余项）与定时任务待补

**研发闭环：定时任务与配置（2026-11-03）**
- 定时任务（`channel-business-job-dev.sql` 注册，启动后调 `POST /admin-api/infra/job/sync`）：
  `channelDevRepoSyncJob` 仓库增量同步每 30 分钟、`channelDevCommitSyncJob` 提交与合并请求同步每 10 分钟、
  `channelDevAnalyzeJob` 分析队列每 5 分钟 2 个、`channelAiReviewJob` 审查队列每 5 分钟 2 个
- 必须配置环境变量 `CHANNEL_DEV_TOKEN_KEY`（32 字节）：令牌用 AES-CBC 加密存储，没配就不允许保存/读取令牌
- 接入点域名只允许 `*.aliyuncs.com`
- Codeup 时间是 UTC，入库统一转东八区；传给 Codeup 的 `since` 用 `yyyy-MM-ddTHH:mm:ssZ`

**研发闭环：评审问题第二批（2026-11-03）**
- 长事务：全量同步仓库、批量分析、批量审查、单次分析/审查都不再包大事务；调模型放在事务外，状态用条件 UPDATE 先抢占
- 开发停滞口径：最近活跃 = 最近一次提交 **或** 最近一次合并请求更新（功能分支没合并也不算停滞）
- 匹配推荐：始终把规则分最高的 20 个交给 AI；已确认的推荐不被重推覆盖；客户/渠道字段修正
- 仓库分析：三段预算（文件树 20KB / 关键文件 40KB / 提交 5KB），文件树超预算按目录聚合；
  关键文件补 Controller（只取类名与映射路径）、菜单初始化 SQL、页面标题/多语言、.env
- 数据权限：`channel_dev_repository` 等研发表纳入规则——已匹配按所属商机，未匹配只对有 `channel:project-dev:query` 的人可见
- 脱敏补 JSON 写法（`"password": "xxx"`）
- 第一期收尾：导入建项目写导入记录（撤回时一并撤掉项目与交付范围）；预览只在确实会变时才写变化说明；
  原表标「已完成/已上线」但系统没有终验时，导入结果列出「需补验收」，确认页可一键补验收（注明来源 Excel）并推到已验收

**研发闭环：经营侧联动（2026-11-03，方案第 6 节）**
- 风险分加两个因素：开发停滞天数（封顶 30 天，权重 0.15）、未关闭 blocker 数（封顶 5 个，权重 0.10）；
  原四项权重相应下调（停留 0.25 / 欠款 0.30 / 承诺 0.10 / 画像 0.10），常量写在 `ChannelProjectRiskService` 顶部并注明
- 商机列表「卡了几天」：没有欠款卡点时，显示「开发停滞 N 天」（`OpportunityInsightRespVO.devStaleDays/openBlockers`）
- 待办新增 `review_blocker`（blocker 问题打开超过阈值天数，默认 3 天），复用规则表/待办箱/静默
- 项目进入验收时若有未关闭 blocker：记 `accept_with_blockers` 事件，**只提醒不拦截**
- 回款台账汇总加「交付中」段（按验收付款、项目还没验收的应收金额 + 项目数）；经营看板「钱走到了哪一步」在签约与开票之间插入「交付中」
- 经营看板加研发小卡片：交付中项目数、本周提交数、未处理 blocker 数
- 业务助手新增只读工具 `project_dev_progress`（某项目研发进展：状态、是否定开、挂的仓库、最近提交、未处理 blocker）
- 商机详情加「研发」页签：该商机下项目挂的仓库与最近提交（接口 `/channel/dev-repository/by-opportunity`）

**研发闭环：第三轮评审修复（2026-11-03）**
- 定时任务（无登录用户）不再套研发数据权限：`devVisibility` 在没有登录用户时返回 `1=1`，
  否则未匹配/内部项目的仓库会被挡掉，导致重复插入撞唯一约束、分析队列全部「找不到」
- 合并请求送审收紧：只审 `opened` 状态；仓库首次同步跳过 7 天内没有更新的；`review_enabled` 关掉就不建任务
- 匹配候选的客户角色 `customer` → `end_customer`（之前永远为空）
- 分析完自动生成匹配推荐；新建项目后对待匹配仓库重跑一遍「仅规则」推荐（`resuggestPendingRuleOnly`）；
  代码仓库页加勾选与「批量确认匹配」（取每个仓库规则分最高的一条）
- 用量口径统一到 `ChannelDevSettingService.overBudget()`：按 `update_time`（完成时间）统计、包含被清理的历史记录；
  模型不返回用量时按字符数估算（约 2 字符 1 token），额度才动得起来
- 风险分：不适用的因素（没挂仓库时的开发停滞/blocker）不参与计算，按适用因素权重之和**重新归一化**，
  非定开项目不再整体降分；没挂仓库的定开项目 `devStaleDays` 留空、`devNeedRepo=true`，商机列表显示「未挂仓库」
- 三类新提醒补齐前端中文名与处理动作（`riskActions.ts` 的 `RISK_META`/`RISK_ACTIONS`）与字典数据；
  处理动作分别是去开票 / 打开研发页签 / 看代码仓库问题
- 助手工具 `project_dev_progress` 加研发查看权限校验 + 商机可见范围（内部项目只对有权限的人可见）
- 看板研发小卡片与「交付中」金额套商机可见范围并按「负责人」筛选，与回款台账口径一致
- 内部项目的 blocker 单独按项目负责人进待办（`internalBlockerRisks`）

**研发闭环：第四轮评审修复（2026-11-03）**
- 自动推荐加系统身份入口 `suggestAsSystem`：分析任务（定时、无登录用户）调用它，之前因权限校验失败被吞掉，等于没推荐
- 看板负责人筛选修错列：未处理严重问题子查询的负责人条件改用别名 `p2.owner_user_id`
- 批量确认收紧：优先用 AI 选中的那条（置信度 ≥ 0.8）；没有 AI 判定时规则分 ≥ 60 才确认；其余跳过并回报「跳过几个」
- 合并请求送审状态判断放宽：不是 merged/closed 就算打开（只认 opened 太脆）
- 导入重推推荐改为整批结束后只跑一次（原先每建一个项目跑一遍，几十个项目重复几十遍）
- 用量统计改用新增的 `finished_time`（完成时间）字段，避免清理旧记录时当天多算一次

**研发闭环：第五轮评审修复（2026-11-03）**
- 合并请求接口按官方文档改：列表用**组织级路径 + `projectIds` 过滤**（`/organizations/{org}/changeRequests`），不再传 `state=all`；
  编号字段用 `localId`；状态**精确匹配** `MERGED`/`CLOSED` 才算结束（`TO_BE_MERGED` 是待合并，不能跳过）
- head sha：列表/详情都没有，改为取**源分支最新一次提交**（`/commits?refName={源分支}&perPage=1`）；
  差异比较改成「**目标分支 → 源分支**」，不再用空 sha
- 合并请求返回样例在 debug 日志里打一次（`listChangeRequests`），冒烟时用来核对字段名
- 批量确认：仓库记 `ai_judged`（AI 判定为「都不是」也算）——已判定的仓库**只看 AI 结论**，AI 说都不是就跳过；
  规则分兜底只用在 AI 没跑过的仓库（额度用完、调用失败）
- `channel_dev_repository` 加 `ai_judged`（见 `channel-business-upgrade-20261102.sql`）

**研发闭环：第六轮评审修复（2026-11-03）**
- 推荐不再改已匹配/已忽略/已搁置/内部项目的状态：只有原状态是「待分析 / 待匹配」才置为「待匹配」，
  其余只更新 `ai_judged`；否则对已匹配的仓库点「重新分析 / 重新推荐」会把它打回待匹配、掉出提交同步与 AI Review
- 分析完自动推荐同样只对「待分析 / 待匹配」的仓库做；已匹配的重新分析只更新分析报告
- 合并请求：已结束（`MERGED`/`CLOSED`）的不再取源分支 head sha（源分支往往已删，避免每 10 分钟白调一次、白记错误日志）

**研发闭环：代码仓库调整（2026-11-03，方案六节全部实现）**
- §1 匹配推荐：推荐带候选完整信息（名称/客户/渠道/阶段/金额/签约日/已挂仓库）、AI 选中置顶、AI「都不是」提示；
  同组仓库（`channel_dev_repo_group`，同代码组 + 名称去角色后缀）互相 +60 分并一起挂；列表加四列 + 按角色/状态页签；
  批量确认先预览；手动挂/解除；候选上限 20 条；推荐 AI 判定计额度并写 `channel_ai_run`
- §2 分析：`analysis_status`（none/queued/running/done/failed）+ `analysis_attempts`；只有新仓库自动入队、自动最多 2 次；
  手动「分析」异步入队 + 轮询；首次自动 8 万字符 / 手动 12 万；分析完把项目类型落成角色
- §2A 运行记录：`channel_dev_run_log` 记录每次运行（类型/触发/操作人/状态/进度/结果/耗时/用量/子记录/AI 调用），
  90 天清理；代码仓库页状态栏；「研发 → 运行记录」页；分析失败也写 `channel_ai_run`；同步全部仓库改为异步 + 进度轮询
- §3 浏览：分支/文件（懒加载树）/提交/差异，实时读 Codeup 不入库 + 60 秒缓存；`channel:dev-code:view` 与
  `channel:dev-code:secret`；敏感文件默认打码、看原文留事件；大文件/二进制/图片分别处理；提交详情用「父提交→本提交」比较
- §4 项目/商机侧：研发页签按角色分组 + 挂仓库
- §5 评审修复：审查队列系统身份、提交增量往前推 7 天、已修复判定改行号区间、测试连接改请求体、head 核对与卡住恢复

## 9.45 Excel 项目进展导入
- 导入校验（路线图第 20 条）：金额单位与收款大于开票提示；疑似同名提示，确认后记入 `channel_name_alias`，导入时先换成规范名称再算识别键；列出表里已没有的项目，可批量标记丢单
- 导入批次与撤回（路线图第 3 条）：真正导入时按执行顺序记下写入的每一项（`ImportJournal` → `channel_import_change`），并记导入前后欠款；`ChannelImportBatchService` 只允许撤回最近一次，导入后又改过的商机视为冲突可跳过；撤回作废的记录会改编码/幂等键（`~rv批次号`）避免再次导入撞唯一键
- 备注时间线（路线图第 63 条）：`RemarkTimeline` 把备注拆成「日期 + 内容」，签约/中标/开票/收款日期用于合同签署日、赢单时间、开票日期、到账日期；每条有内容的记为一次跟进；识别存疑的不用于日期和金额，可在导入结果中修正（`channel_import_remark_fix`），下次导入按修正处理；扣点、年费、付款条款、欠款说法作为线索列出，不自动入账

- 入口：商机列表「导入 Excel」（权限 `channel:opportunity:import`）；先预览（不写数据），确认后执行；每行独立事务
- 识别同一项目：`归属 | 客户名称 | 项目名称`（去空白）存于 `channel_opportunity.import_key`，可反复导入，已导入的按表更新
- 列对应：归属→渠道（「太仓电信/季总」两个都挂为渠道，第一个为主渠道）；客户名称→最终客户（「无」不建）；报价金额/成本报价→成本价；约定金额→约定价；
  公司签约金额→本方合同（已签）；电信签约金额→渠道/客户合同（已签，仅赢单）；商机状态/电信商机状态：签约→赢单，作废→不导入（已导入过的改为丢单）；
  其余：有报价→报价阶段、无报价→需求沟通、开发完成/已完成→招标谈判；最新进展+备注→跟进（内容相同不重复记）；开发模式/状态/结算方式写入备注
- 金额列（万元）×1 万；开票金额、收款金额（元）按与系统已开票/已收的差额补登（发票号「原表未记录」、日期为导入当天，自动建一期「全款（Excel 导入）」应收计划，里程碑触发不算逾期）
- 历史合同无签署凭证：直接记为已签署，备注与时间线注明「Excel 导入」；已导入的合同金额随表更新，手工录入的合同不改动只提示
- 不回退：系统阶段比表中靠后不回退；系统已丢单不自动重开；开票/收款多于表中、超过合同额都只提示
- 不导入的工作表：培育中心、短信服务费（`EXCLUDED_SHEETS`）

## 9.5 业务助手 Agent（对话驱动，AgentScope Pipeline）

- 入口：管理端右下角悬浮「业务助手」侧栏（任意页面；打开商机详情时自动带上当前商机）；H5 `/m/` 的「助手」页。两端都走同一套接口
- 运行层：`sales-module-agent`（AgentScope 2.0，事件日志 + 断点续传 + 持久化确认）。对话：`POST /channel/agent/pipeline/run`（SSE）；后续输出与断线重连：`GET /channel/agent/pipeline/reconnect?runId&afterSequence`；停止：`POST /channel/agent/pipeline/cancel`
- 服务端固定 Agent 为 `channel_assistant`、审批策略为 DEFAULT：只读工具自动执行，写工具一律暂停等确认；客户端不能指定其他 Agent、提示词、模型或 FULL_ACCESS
- 模型：`afv_api_config` / `afv_ai_model` 的默认对话模型（`agent-model-seed.sql` 默认 DeepSeek，复用 `ai_api_key` 的密钥）
- 工具（`sales-module-channel/.../agent/tool/`）：
  - 只读：query_pipeline、search_opportunities、get_opportunity、list_receivable_plans、search_parties、business_summary、list_my_tasks、list_project_progress、query_receivables
  - 写：create_opportunity（按名称匹配/新建客户、渠道、介绍人，情况记为首条跟进）、add_follow_up、create_requirement、change_opportunity_stage、register_receipt（只登记为待核验）、register_invoice（按应收计划登记待开票）、complete_task
- 确认流程：SSE 出现 `controlType=USER_CONFIRM_REQUIRED` → 前端 `GET /channel/agent/pending?runId&replyId` 展开可编辑卡片 → `POST /channel/agent/confirm`（每个工具调用 approved + 修改过的字段）→ 前端用 reconnect 接收后续输出
- 字段修改与幂等：确认接口只接受卡片里可编辑的字段，写入台账 `channel_agent_tool_exec`；工具执行时合并，按 runId + toolCallId 只执行一次（重放直接返回结果），业务写入与台账在同一事务，失败记 failed 可重试；到账/开票的 request_key 由同一调用派生
- 工具在异步线程执行，`AbstractChannelTool` 用 ToolExecutionContext 的 userId 重建登录态，租户取 `channel.agent.tenant-id`（默认 0）；权限、数据范围、状态校验都在正式 Service 中，与手工操作一致
- 部署：nginx 对 `/admin-api/channel/agent/pipeline/` 关闭缓冲（`deploy/server/nginx.conf`），后端也返回 `X-Accel-Buffering: no`
- 已下线：旧的 `/channel/agent/chat`（Spring AI 工具回调 + 规则回退）。原因：victools 锁定 4.38 后 Spring AI 工具回调不可用

## 10. 部署

- 本地：见仓库根 `README.md`（SQL 导入顺序：`channel-sales.sql` → `channel-business*.sql` → `ai-business.sql` → `quartz.sql` → `channel-business-job.sql` → `channel-business-job-a6.sql`）
- 服务器：`deploy/server/`（docker-compose.yml + nginx.conf + .env.example + README）
  - 后端容器 `channel-sales-server`（temurin:25-jre，jar 挂载，127.0.0.1:48081）
  - 前端容器 `channel-sales-web`（nginx，对外 9000，反代 `/admin-api`）
  - 复用 `projecthub-net` 网络与 mysql/redis 别名
- 更新流程：本地 `bash backend/script/verify-all.sh` 校验通过 → `mvn -pl sales-server -am -DskipTests package` + `pnpm build:prod`（产物 `dist-prod`）→ 备份当前 jar/dist → **执行增量 SQL**（见下）→ scp 覆盖 → `docker compose up -d --force-recreate`
- 增量 SQL：从旧版本升级，依次执行 `ai-business.sql`、`channel-business-upgrade-20261014.sql`、`channel-business-upgrade-20261015.sql`、`agent-module.sql`、`agent-model-seed.sql`、`channel-business-upgrade-20261016.sql`、`channel-business-upgrade-20261017.sql`、`channel-business-upgrade-20261018.sql`、`channel-business-upgrade-20261019.sql`、`channel-business-upgrade-20261020.sql`、`channel-business-upgrade-20261021.sql`、`channel-business-upgrade-20261022.sql`、`channel-business-upgrade-20261023.sql`、`channel-business-upgrade-20261024-a1.sql`、`channel-business-upgrade-20261024-a2.sql`、`channel-business-upgrade-20261024-a3.sql`、`channel-business-upgrade-20261024-a4.sql`、`channel-business-upgrade-20261024-a5.sql`、`channel-business-upgrade-20261024-a6.sql`、`channel-business-upgrade-20261024-a7.sql`、`channel-business-upgrade-20261025.sql`、`channel-business-upgrade-20261025-ai-provider.sql`、`channel-business-upgrade-20261026.sql`、`channel-business-upgrade-20261027.sql`、`channel-business-upgrade-20261028.sql`、`channel-business-upgrade-20261029.sql`、`channel-business-upgrade-20261030.sql`、`channel-business-upgrade-20261031.sql`、`channel-business-upgrade-20261101.sql`、`channel-business-upgrade-20261102.sql`、`channel-business-upgrade-20261115.sql`（里程碑与收款节点）、`channel-business-upgrade-20261116-agent-account.sql`（后台智能体系统账号），以及 `channel-business-job-a6.sql`、`channel-business-job-dev.sql`、`channel-business-job-agent.sql`（均可重复执行）
> 已作废：`channel-business-upgrade-20261029-agent-task.sql`（10-30 的后台任务框架，代码未提交、后改为直接调用，已删除）
- 安全：后端必须以 `SPRING_PROFILES_ACTIVE=local,server` 启动（`server` 关闭 mock 登录、Druid、接口文档）；首次登录后修改 admin 密码
- 配置：`channel.agent.system-user-id: 226`（后台智能体的系统账号编号；单租户部署写 226，多租户可用 `channel.agent.system-user-ids: "1:226,..."` 按租户覆盖；没配后台任务会跳过）。该账号是**只读**账号（角色 `agent_system`，只挂 4 个查询类权限：`channel:ai-run:query`、`channel:assistant:query`、`channel:project-dev:query`、`channel:dev-code:view`），**不是超级管理员**。

## 11. 测试与验证

- 后端回归：`bash backend/script/check-channel-services.sh`（临时库跑集成用例）。当前 `ChannelBusinessMysqlTest` 89 个（87 绿）、`ChannelBusinessRulesTest` 5 绿，另含 `AfvAiGuardTest`、`GuardedChatModelTest`；2 个 Excel 导入用例因 §12 第 9 条的缺陷为红。
- 结构化输出规范化：`sales-module-agent` 下 `StrictJsonSchemaNormalizerTest`（8 个，纯逻辑无库），见 §9.5。
- 前端：`corepack pnpm@10.6.2 run ts:check`、`build:local`
- 已做过浏览器端到端实测（登录、增删改/状态迁移、核销/冲销/作废、看板、通知审批、AI 助手、移动端对话）

## 12. 遗留问题 / 待办

> 2026-11-04 更新：里程碑与收款节点、三类智能体接深度分析只读工具、发票/合同看图识别（图片 + PDF）、AI 供应商预设与模型能力目录（models.dev）、探测看图都已落地；`ChannelBusinessMysqlTest` 89/89、`ChannelBusinessRulesTest` 5/5 全绿。下列为**当前仍成立**的项。

> 2026-11-19 更新：**界面优化批 1（全局规则与外壳）已完成**（见 §7.1）——外壳收敛、金额/时间统一、暗色走 Element 变量、新增 `FormDrawer`/`EmptyState` 公共件；验收截图在 `交付截图/批 1/`。逐页把表单/空状态改用公共件留给批 3/4。另：本轮把线上测试站 `110.40.203.68:13712` 的前端 dist 更新到本版。

### 数据待补
1. **年度目标还没填数据**：`channel_annual_target` 表、`ChannelAnnualTargetService` 与页面都在，但尚未录入任何年度目标，年报 / 进度类页面因此为空。
2. **应收到期日待补**：欠款起算日已补齐（缺 0），但 13 期应收全部挂在「终验」上、终验未开始，到期日算不出来，首页「未来 3 个月要收的钱」因此为空；需补终验完成日或直接指定到期日。
3. **里程碑模板只有一套默认**：`channel_milestone_template` 目前只有默认「标准交付」，还没按项目类型维护多套模板。

### 功能未接 / 待验证
4. **看图识别待配模型验证**：调用链已通（图片走 `image`，盖章合同 PDF 走 `file`），但生产要配一个「多模态输入含 image（要读 PDF 合同还要含 file）」的模型才能真正识别；没配就降级为「上传 + 人工填写」，与旧行为一致。单文件上限 10MB。
5. **AI 能力仍有缺口**：催办助手外发文案、AI 上下文附件按商机权限过滤、方案助手的授权知识库等仍待完善。
6. **附件上传**：依赖 infra 文件存储配置（云存储密钥已清空），本地未实测真实上传。
7. **路由组 / 故障转移 / 配额**：平台只有单模型熔断（`channel_ai_breaker`），没有 magpie 那套「路由组 + 多账号故障转移 + 用量配额」。若要多供应商冗余，更现实的是把 magpie 当网关接进来。

### 已知缺陷
8. ~~旧列表页 URL 被重定向到「项目」~~ **已放开**（2026-11-04）：`legacyChannelRoutes.ts` 里「商机 / 合同与交付 / 钱 → /channel/project」「渠道与客户 → /channel/ledger」那批重定向已删；对应菜单也设为可见（商机管理 / 商机 / 合同管理 / 合同与交付 / 交付验收 / 开票回款 / 钱 / 回款台账 / 渠道与客户 / 电信欠款，含子页面）。旧独立列表页（如 `/channel/deal/opportunity`、`/channel/money/receivable`、`/channel/contract-delivery/contract`、`/channel/party-overview`、`/channel/debt`）已可正常访问与增删改。
9. **选模型不回退第一个启用模型**：`ChannelAgentLlmClient.currentModelName/currentModelBlocked` 只认 `default_model=1`，没标默认时返回空（旧行为是退而取第一个启用的）。需产品确认是否恢复回退。
10. **基础 schema 落后于增量脚本**：`sql/mysql/channel-business.sql` 还没有 `channel_milestone_template` 表，`channel_reminder_rule` 的 `ck_reminder_kind` 也不含 `milestone_due` / `milestone_overdue`（只有 `channel-business-upgrade-20261115.sql` 有）。新库若只从基础 dump 初始化会缺这两处；集成测试里已由测试用例临时补建表 / 补约束绕过。

### 安全与运维
11. **安全**：仓库含上游示例密钥（短信 key、RSA 私钥、示例密码）；默认 `admin/admin123`；线上为 HTTP 明文。私有仓库暂安全，转公开前须清理。
12. **测试覆盖**：后端已补里程碑状态机、收款节点触发与退回、里程碑提醒、结构化输出规范化；看板 / 通知审批 / AI 助手 / 移动端仍无自动化用例。
13. **服务器内存偏紧**（15G 已用 13G，有 4G swap）——沿用旧记录，未复核。

## 13. 关键约定与注意事项

- 多租户：业务表含 `tenant_id`；本地/单租户模式 `sales.tenant.enable=false`（数据落 tenant 0，`ChannelTenantContext` 回退 0；此时 `@TenantJob` 切面不注册，Job 以无上下文运行）
- 租户关闭时，AI 模块表（`ai_model`/`ai_api_key` 等 14 张）由 `ai-business.sql` 补充（`CREATE TABLE IF NOT EXISTS`，可重复执行）
- 金额未知用 NULL，不推算、不当 0
- 单据编码/版本号/幂等键唯一且不含 `deleted`（删除后不可复用）
- AI 只读分析，写操作须人工采纳；不生成正式金额、不直连数据库、不直接改合同/回款状态
- 事件表 `channel_event` 只增不改删

## 14. 常用命令

```bash
# 后端构建（本机 mvn 未安装，用 IDEA 内置 Maven；JDK 25）
cd backend && JAVA_HOME=$(/usr/libexec/java_home -v 25) \
  "/Applications/IntelliJ IDEA.app/Contents/plugins/maven/lib/maven3/bin/mvn" \
  -o -pl sales-server -am -DskipTests package

# 后端回归
bash backend/script/check-channel-services.sh

# 前端
cd web-admin && corepack pnpm@10.6.2 install --frozen-lockfile
corepack pnpm@10.6.2 run ts:check
corepack pnpm@10.6.2 run build:prod   # 产物在 dist-prod
```
