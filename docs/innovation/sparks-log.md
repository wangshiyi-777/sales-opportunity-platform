# 亮点孵化雷达与进化账本（Sparks Log）

> 每次运行 `/spark` 前先读本账本：已在「已落地」或「已淘汰」列表中的点子不得重复提出。可以从下方「高潜种子池」挑选，也鼓励结合代码与数据发现更惊艳的新巧思。

---

## 一、高潜种子池（供 `/spark` 优先评估与 PK）

| 种子编号 | 方向简述 | 解决的核心摩擦 | 预期落点（零新菜单） | 状态 |
| :--- | :--- | :--- | :--- | :--- |
| **S-01** | **合同文件直拆「合同 + 分期回款计划」整套确认卡** | 签完合同手填甲乙方、金额再建 3 期应收计划（首款/初验/终验）要 10 分钟 | 合同录入抽屉 / 顶栏记一笔拖入合同 PDF/Word 时自动预填整套表单与分期草稿 | 待孵化 |
| **S-02** | **逾期/卡单待办「一键生成带单据实数的微信催办话术」** | 首页看到开票未回款或待补合同，还要去翻票号、金额、上次沟通记录自己编微信 | 首页「近期要处理的事」及项目收款面板行尾点「复制催办」，按本单实数拼好得体话术入剪贴板 | **回款台账行已落地**（见已落地记录）；首页待办行仍待孵化 |
| **S-03** | **渠道「合作体质」一行客观暗记** | 商务接新单或老板批底价时，凭感觉记某个渠道回款快慢、押了多少钱 | 商机选渠道下拉旁 / 项目详情顶栏渠道名悬停或副标题，一行灰字展示「合作 N 单 · 平均补签 X 天 · 开票后平均 Y 天回款」（欠款额仅 `secret` 可见） | 待孵化 |
| **S-04** | **工作台「距上次看发生了什么（晨会 3 分钟变化条）」** | 周一早上打开系统，所有数字都是静态总量，看不出过去几天哪几笔钱刚到账、哪两单刚卡住 | 工作台顶部一行极简可展开胶囊（基于 `channel_event` / 到账 / 签约近 7 天增量），无变化时自动隐藏 | 待孵化 |
| **S-05** | **水单/回单截图拖入自动匹配「最可能的那笔待收期次」** | 财务收到银行到账回单，要去搜哪个项目、哪份合同、核销到第几期 | 登记回款抽屉或财务指令池拖入回单图/文本，按付款方名称+金额自动高亮匹配的应收期次草稿 | 待孵化 |
| **S-06** | **立项时从「已确认方案/报价清单」一键带入交付里程碑与范围基线** | 售前报价写清了模块，立项后 PM 又要重敲一遍范围和里程碑 | `ProjectSetupWizardDrawer` 打开时检测已有确认方案，一键勾选生成初始交付范围与里程碑草稿 | 待孵化 |

---

## 二、已落地亮点记录（Shipped）

### 2026-12-08 「七期 Apple 1A+1B」全站日/夜双模 12 轮连续落地（A-01 ~ A-12）

- **A-01/A-02 视觉引擎与壳层**：新增 `hooks/web/useUiEdition.ts`（`CHANNEL_UI_EDITION` 持久化 + `index.html` 首屏内联脚本防闪）、`ChIcon.vue`（28 枚 1.65px 圆端线性 SVG + 微进度圆环）、`ChBadge.vue`（999px 丝绒胶囊：微时钟 / 微圆环 / 呼吸圆点）、`styles/apple-edition.scss`（日间银雾石板 + 同心圆角阶梯 + 按钮/标签/表格/页签/弹窗抽屉全局基座）与 `apple-night-map.scss`（夜间曜石三阶派生 Element 变量，老页面不改也贴合）。壳层换成 `AppleShellSidebar`（6 项带图标侧栏 + 底部「传统台账与系统菜单」全量老菜单 + 身份微卡 + 新版/经典老版切换）与 `AppleToolHeader`（凹槽搜索框、钴蓝收件角标、太阳/月亮、经典老版胶囊），主画布 15px 同心圆角悬浮舞台。
- **A-03/A-05 表单**：`FormDrawer` 增加 subtitle / footerHint；`OpportunityForm` 去掉 180px 橙色警告框改就绪度微环，重排为「归属与渠道 / 价格预期三格竖切线 / 补充说明」三个 13px 圆角分组盒；看板阶段列换微进度圆环胶囊，阶段页签改苹果凹槽分段器。
- **A-04 工作台**：KPI 改无外盒横梁（语义图标井 + 呼吸圆点微标 + 3.5px 圆角微轨 + 半截悬空竖切线），补齐「交付临期 / 待拍板」第四格；视角与页头分段器统一灰槽白滑块；副文案单行省略不孤字换行。
- **A-06/A-07 详情与账本**：项目详情删掉第二、三处「缺约定价 + 补齐」灰条，只留金额横梁里一枚胶囊；金额横梁改半截竖切线，四步阶段收 3.5px 微轨；渠道账本净额头改三格竖切线 + 三色圆角账龄分布轨（30 天内 / 31-90 天 / 90 天以上）。
- **A-08/A-09 财务与设置**：回款台账资金横梁改 5 格竖切线 + 已收/开票圆角微轨；设置左导航、遗留指标卡、风险矩阵统一曜石分组盒（并修掉「一眼分priority」中英混排）；全站 `el-radio-group` 快筛统一凹槽分段器。
- **A-10/A-11 移动端**：先把旧版整份备份为 `/m/classic.html`（顶栏「切换新版 ›」），新版 `/m/` 落地日/夜双模皮肤、顶栏太阳月亮 + 「老版」胶囊、首页白瓷金额卡（勃艮第红大数字 + 钴蓝双段微轨 + 三格竖切线）、悬浮 980px 圆角胶囊底栏、随手记去重标题、半屏抽屉 22px 顶圆角 + 36×4px 抓手条。
- **A-12 三态终验**：新增 `backend/script/check-edition-switch.mjs` 真机门禁（apple ⇄ classic 零刷新双向切换、经典老版提示胶囊、侧栏传统台账面板、`/m/` 与 `/m/classic.html` 200 与互跳）。经典老版最终零污染：新版字体、圆环胶囊、微轨、图标井全部作用域化，回退后只剩侧栏底部一枚「经典老版 · 回到新版 ›」。
- **收官复评**：`@visual-eye` 终轮 PASS（三张：新版 `/m/`、老版 `/m/classic.html`、夜间工作台），`@chief-critic` 源码级 VERDICT PASS；唯一保留的可打磨项（手机「拨给客户」按钮仍是老版墨绿描边而非钴蓝）与 chief-critic 建议的「三态截图进共享路径」记入下一期。
- **追加复评（回款台账定向终验）**：`@visual-eye` 三轮台账复评——首轮发现探针 `--extra` 路由传错（`/channel/receivableledger` 不存在，真路由是 `/channel/finance?tab=receivable-ledger`）拍到 404 兜底页、二轮日间图被探针在 SPA 冷启动 16s 超时后抢拍成 loading 闪屏、夜间图「天数」列「起算 YYYY-MM-DD」末位数字被列边界裁切。当轮修复：① 探针 `waitForPageReady` 放宽到 30s + generic 页面加「正文文字量 >220 且无 `.app-loading`」硬条件；② `.ledger-days__since` 加负边距抵掉单元格 12px 内边距防末位裁切。重拍后日/夜双态 PASS（页头/五格竖切线资金横梁/10 列/等宽金额/曜石三阶全达标）。
- **视觉复评**：`@visual-eye` 连续 4 轮 POLISH_AGAIN 均当轮修完重发上线（分段器蓝底 → 灰槽白滑块、KPI 空列 → 补第四格、手机副行截断、财务起算日断行、夜间字典白底胶囊与 1px 白灰表格线、经典老版提示胶囊三次移位至侧栏底部空白区），最终 PASS。
- **门禁**：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh`（Tests run 186 + 7，0 失败）/ `MOBILE_JS_OK` / `deploy-live.sh` HTTP 200 / `probe-live-ui.mjs` / `check-edition-switch.mjs` 全绿。


### 2026-12-08 「八期 V-03」左栏壳层改「方案 A 原生克制白」

- 落地：`styles/var.css` 与 `store/modules/app.ts` 的左栏默认值统一改为白底 / 深灰字 / 主色浅底选中，并加缓存迁移（旧深色 #001529 / #0f2438 自动改写，不必清缓存）；`Menu.vue` 把 el-menu 自身的背景与文字变量对齐侧栏令牌，菜单项 36px / 13px / 1px 外边距，选中项左侧 3×16 圆角主色短条。
- 复评：首轮 POLISH_AGAIN（真机仍是深色，根因是主题状态把深色值写回 CSS 变量），当轮修完重上线，第二轮 PASS；仅剩「指示线加实」与「行高压到 36px」两处，已在同轮顺手做掉。
- 遗留：左侧重复「首页」与「系统 / 基础设施」等分组外露需要菜单 SQL（线上库未授权执行），先记在队列里。

### 2026-12-08 「八期 V-02」回款台账 13 列瘦身到 10 列

- 落地：新增页头「回款台账 + 副文案」，复制清单 / 导出常驻页头右端；删掉「未开票」「开票未收」「催收优先」三独立列（前两者并入展开行格尾小字，后者并入「卡在哪」悬停提示）；列宽合计 ≤ 1008px；表格金额统一 `formatAmount`（分 + 千分位）右对齐等宽，「万」只留汇总带；「已开票 / 已收」格只两层（金额一行 + 微刻度），回收率挪进悬停；名称改普通文本链接，首字不再被按钮内边距裁掉。
- 复评：@visual-eye 首轮 POLISH_AGAIN（名称首字裁切 / 复制导出不可见），当轮修完重上线，第二轮 PASS；遗留三条非阻塞小疵（操作列排布、起算日期断行、页头右端呼吸位）记入下一轮精修素材。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；`deploy-live.sh --fe` 200；`probe-live-ui.mjs` 通过。

### 2026-12-08 「八期 V-01」看板列截断与竖排残字

- 落地：看板页签与筛选各压成单行（横向滚动兜底），渠道下拉 160、搜索框固定 200 且提示词缩短；列宽地板（项目 200 / 阶段 170 / 合同已收 156 / 还欠 96 / 卡在哪 132 + tooltip / 最近跟进 96 / 下一步 190 / 操作 110 固定）；`.stage-text/.stage-milestone/.stuck/.next-action` 一律单行省略，杜绝竖排残字；中屏（<1280）收起「还欠 / 最近跟进」；跨页勾选条改为仅有勾选时出现的紧凑条。
- 复评：@visual-eye 首轮 POLISH_AGAIN（搜索框截断 / 固定列深线 / 阶段重复 / 日期破折号），当轮修完并重上线，第二轮 PASS。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；`deploy-live.sh --fe` 200；`probe-live-ui.mjs` 通过。

### 2026-12-08 「六期 R-01 / R-02」首页大清场与全站去肿

- R-01（工作台）：基线之前已修掉残缺注释，本轮把粘连坏掉的 `.ask` 重复选择器整段删掉，只留「白底细边框 + 16/20 内边距 + 26px 等宽大字」一套；顶部 6 层横幅（今天先打三个电话 / 本周三问 / 数据体检卡 / 承诺走势 / 晨间变化 / 今日线）与「记一笔」大白条全部移除，页头只留一行日期；右栏「未来 3 个月要收的钱」整块撤掉；待办头部的「排序」按钮串删除、组内固定按到期先后，分组改为「钱与合同优先、商机停滞永远最后且默认只露 5 条（可展开其余）」；右栏 `.money-row` / `.money-row__right` 改为水平 inline-flex 基线对齐（取消 `b { display:block }`）。同时清掉因此不再使用的整月周报 / 三个月预测请求与 import。
- R-02（看板 + 财务）：看板预设胶囊、命名视图、搜索、紧凑/舒适、`?` 快捷键收进同一行 `.board-filters`，删掉独立一行 `.presets` 与「按 / 搜 N 新建 ? 快捷键」长尾巴；财务容器页撤掉头顶的 `<FinanceQueueBoard>` 与待补票号大横幅，待补票号改为左侧子导航「开票台账」旁一行小字提示，待开票 / 待查账条数继续由导航角标承担。
- 门禁：`check-ux-boldness.sh`（含全站 .vue 残缺注释扫描）通过；`pnpm run ts:check` 通过；`check-channel-services.sh` 186 + 7 全绿。

### 2026-12-08 「第七阶段 E-86」手机首页「今天先打三个电话」

- 落地：`/m/` 首页在周对比条下给「今天先打这三个电话」：与电脑端 E-68 同口径（逾期天数 → 多久没动 → 金额，同一单只出现一次），每行事由 + 天数 + 上次怎么谈的；点行开商机详情，有客户联系方式能力的人右侧直接「拨给客户」。顺手修掉工作台一处写坏的 HTML 注释（`-->` 后面多了一截）。
- 门禁：`MOBILE_JS_OK`；`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿。

### 2026-12-08 「第七阶段 E-85」财务「本周处理量」

- 落地：新增 `GET /channel/finance-instruction/weekly-throughput`（`channel:finance:instruction:handle`），按 handled_time 归周统计本周 / 上周的已开票数、已核账数与平均等待小时数；`FinanceWeekThroughput.vue` 在财务看板给三格（张 / 笔 / 小时）并标「比上周多几张、快几小时」。
- 单测：`financeWeeklyThroughputCountsOnlyThisWeekCompleted` —— 只算本周完成的，上周那笔不进本周，平均小时按件数加权。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿（186 + 7）。

### 2026-12-08 「第七阶段 E-84」风险登记「概率 × 影响」两维打分

- 落地：新增幂等 DDL（`channel_opportunity.risk_probability / risk_impact`）与 `POST /channel/project-risk/score`；风险分在登记过时 = 概率 × 影响 × 4（满分 100，等级同口径），没登记按原自动分；选「自动」清掉人工分。风险页新增「概率 × 影响」列，两格下拉直接改，改完重排。时间线记 `risk_score`。
- 单测：`riskScoreUsesProbabilityTimesImpact` —— 5×4=80 高等级、清掉回自动分、超出范围报配置错误。
- 边界：`channel:opportunity:update` + 本单写可见性；无权限的两格只读。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿（185 + 7）。

### 2026-12-08 「第七阶段 E-83」里程碑依赖提示

- 落地：里程碑表头显示「已通过 / 总数」链路进度；前一条没通过的行，名字后给「等前一条」小标（悬停说明在等谁），计划完成列左侧画一条依赖竖线并着橙色——只提示不改状态，允许并行的交付不会被误拦。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-08 「第七阶段 E-82」工作台「承诺兑现率」小卡

- 落地：`DashPromiseTrend.vue` 在工作台顶部给近 8 周承诺兑现率折线（按承诺到期周归周、只有到期的计入分母），旁边给本周兑现率与「本周新承诺还没兑现」条数，脚注点出兑现率最低的渠道；点「看欠款明细」去欠款页。只在 `canSecret`（底账权）加载，数据取 `debt-promise/list` 与 `stats`。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-08 「第七阶段 E-81」台账「承诺到期提醒」

- 落地：`LedgerPromiseDueBar.vue` 在台账顶部列出「渠道承诺本周到期（含已逾期）」最多 5 条：渠道、承诺日、金额（按权限）、还差几天，逾期标红；「记没兑现」弹一句原因写入承诺备注并转 `broken`，下一轮催收口径会带上。后端 `update` 修复为部分更新：只改状态 / 备注时不再把原登记的渠道、金额、承诺日、做出承诺日冲成空。
- 单测：`partialPromiseUpdateKeepsOriginalRegistration` —— 只传状态与备注，渠道 / 金额 / 两个日期都保持不变。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿（184 + 7）。

### 2026-12-08 「第六阶段 E-80」看板「跨页选中保持」

- 落地：看板加勾选列（`reserve-selection`），勾过的单存在本机；表格上方一条「上几页还勾着 N 条」，可「带回这 N 条」（只勾回当前视图里还在的）或「清空勾选」。翻页不再悄悄丢上页的勾。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-08 「第六阶段 E-79」风险页「本周风险三句话」

- 落地：`ProjectRiskBrief.vue` 在风险榜上方把当前象限 + 排序后的风险拼成三句话：①总数 / 高风险数 / 欠款合计；②停留超两周最久的三单（带天数与欠款）；③承诺兑现率最低的渠道（至少两条记录），一键复制成带编号的播报；没有欠款权限时整段不出现金额。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-08 「第六阶段 E-78」复盘「渠道贡献前五」

- 落地：后端新增 `GET /channel/kpi/channel-contrib?month=`（`channel:debt:query`，SQL 带 tenant + 可见性），按渠道统计本月与上月已确认到账；前端 `ReviewChannelContrib.vue` 在复盘卡片上方按本月到账排前五，条带深色本月 / 细条上月，右侧较上月增减百分比；渠道无上月数据写「上月无」，无任何到账整块不出。
- 单测：`channelContributionSplitsThisAndLastMonth` —— 本月 / 上月各自只算当月的已确认到账，渠道名按主渠道带出。
- 边界：整块只在 `canSecret`（总控底账权）时显示，渠道名沿用看板可见性。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿（183 + 7）。

### 2026-12-08 「第六阶段 E-77」商机「收」页签收款进度环

- 落地：`ReceiptArc.vue` 用三段同心圆弧画「合同（灰底）/ 已开票（蓝）/ 已收（绿）」，中心写还欠金额（收清算「已收清」），旁边图例给两个百分比；放在商机详情「收」页签头，只对能看合同金额的人（`canContract`）显示，看不到金额整块不出，绝不把没权限画成 0 元。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-08 「第六阶段 E-76」手机首页「上週 vs 本周」小条

- 落地：`/m/` 首页在「我负责的已签合同」条下加一条：本周签约 / 本周到账各自显示本周金额与较上周百分比（涨绿跌红），右侧标出对比的是哪一周；上周为 0 写「上周 0」不算百分比，没有上周数据整条不出。数据取 `channel/kpi/history`（本周 = 最新一条，上周 = statWeek 不同的上一条），只在 `canViewPrivateLedger`（`channel:debt:query`）时请求。
- 门禁：`MOBILE_JS_OK`；`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿（182 + 7）。

### 2026-12-08 「第六阶段 E-75」交付事项「按人看板」

- 落地：修改与任务池的视图切换加第三档「按人看」——`DeliveryItemByPerson.vue` 按责任人聚成卡片：未关闭条数、超期条数、最近一个截止日、横向占比条；超期的人先排、没派人的排最后。人天合计只给能派单的 PM / 总控（`channel:delivery-item:create`）或总控底账权（`channel:finance:secret`）。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-08 「第六阶段 E-74」欠款页「锁定金额快照」

- 落地：`DebtSnapshotLock.vue` 在渠道工具条里给「锁定金额」按钮，点开弹出「截至 <加载时点>，<渠道名>还欠 X（其中逾期 Y）」一句话，时点冻在打开那一刻，一键复制（HTTP 站点退回 textarea）；逾期取当前范围 summary 的已到期承诺未还口径，与渠道卡数字同源。
- 边界：`channel:debt:query`；只读。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-08 「第六阶段 E-73」工作台空状态向导

- 落地：待办为空时不再只有「安心推进」，`DashEmptyStarter.vue` 给三条起步入口：记一条跟进（直接落到最近在推进那单的跟进页签）、找一单新的（商机列表·谈判中）、看这周为什么没签下来（本周复盘）；每条按 `channel:opportunity:query` / `channel:follow-up:create` / `channel:debt:query` 显隐，没有可用入口时退回一句话。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-08 「第六阶段 E-72」项目损益「三条线」

- 落地：`PnlThreeLines.vue` 把「合同（净收入 + 法定成本）/ 已收（现金流 + 法定成本）/ 成本（法定外部成本）」画在同一条比例尺上，竖线标出合同额位置；脚注给出「还有 X 没收到」或「成本比合同多 X，这单在亏」，亏损时成本条转红。金额只对 `canSecret` 显示；其他人只看到合同与已收两条与进度说明，不出现任何成本数字。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-08 「第六阶段 E-71」回款台账「同一单的应收拼图」

- 落地：台账每行可展开，`LedgerPlanPuzzle.vue` 把这单排的每一期按序摆成四格状态条——没到触发点 / 待开票 / 已开票待收 / 已收清（左侧色条 + 图例），点某一期：没开票去开票表单（带期次），开了票去登记到账。期次只在首次展开时按合同拉一次（50 期内）。
- 边界：只读展示；金额跟台账「金额可见」同一许可位。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-08 「第六阶段 E-70」看板行内换负责人

- 落地：看板项目名下加「负责人 · 姓名」小标签（紧凑密度下隐藏），可写行点开选人即存；新增 `POST /channel/project/change-owner`，只改 `owner_user_id` 并带 `lock_version`，返回新版本供行内同步，时间线记 `change_owner`（前后值）。已验收 / 已关闭的项目不允许换人；选同一个人直接放行不报冲突。
- 单测：`boardOwnerChangeOnlyTouchesOwnerAndDetectsConflict` —— 只改人、旧版本冲突、最新版本换回 +1。
- 边界：`channel:project:update` + 本单写权限（`canWriteCommercial` 决定是否有下拉，否则只显示名字）。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿（182 + 7）。

### 2026-12-08 「第六阶段 E-69」财务队列「按渠道归组」

- 落地：`FinanceQueueBoard.vue` 加「按指令 / 按渠道」切换（本机记忆）；`FinanceChannelGroups.vue` 把同渠道的待开票 / 待查账指令聚成一组，组头给件数、合计、最久等了几天（超过 3 天标红），展开看明细，行尾「去看」直达指令详情抽屉。后端 `pending` 下发 `channel_name` 与 `channel_party_id`（沿用商机可见性），没认到渠道的归「未指定渠道」并排最后。
- 单测：`pendingInstructionsCarryChannelNameForGrouping` —— 主渠道有值时指令带渠道名与编号。
- 边界：整块沿用 `channel:finance:instruction:handle`，渠道名只看得到当前账号可见的商机。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿（181 + 7）。

### 2026-12-08 「第六阶段 E-68」工作台「今天先打这三个电话」

- 落地：`DashTopCalls.vue` 在工作台待办区上方给一张紧凑卡：从当前可见待办里按「逾期天数 → 多久没动 → 金额」取前三单，每行给事由、金额（有金额权限才显示）、多久没动、上次怎么谈的；点一行直接打开该单「跟进」页签去记跟进。同一单只出现一次、渠道级待办不进卡。
- 边界：金额沿用工作台「按金额」排序的同一许可位（`canSortByAmount`），无金额权限只显示事由与天数。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-08 「第六阶段 E-67」里程碑「验收即准备开票」

- 落地：`ProjectMilestonePanel.vue` 新增「开票就绪」列——验收通过且还有没开满的期次给「可开票 · 去开票」，一条应收都没排的给「先补应收计划」，其余写「已开票或已收」；「去开票」由父级直接打开开票表单并带上已签合同与第一条未开满的期次。
- 借鉴：Sellio 的「可交付物验收即生成草稿发票」（这里是打开表单，不做自动开票）。
- 边界：整列只在 `channel:finance:contract` 可见，「去开票」按钮另需 `channel:invoice:create`（`v-hasPermi` + 计算属性双保险）。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-08 「第六阶段 E-66」回款台账「催收优先级分」

- 落地：`useCollectionPriority.ts` 按「逾期时长 40 + 金额占比（对台账最高欠款）40 + 催过没有 20」打 0~100 分，`LedgerPriorityBadge.vue` 在行内给分档徽标（优先打 / 排着催 / 可以等等），悬停列出三条打分理由；台账加「按金额 / 按优先级」切换（本机记忆），分组视图与表格共用同一份排序结果。
- 借鉴：Zuora 与 PaidNice 的 AR 优先级打分（风险 + 价值，而不只看账龄）。
- 边界：金额维只对 `channel:receivable-plan:query` 参与，看不到金额时只按天数与催款间隔打分。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-08 「第五阶段 E-65」复盘「上周 vs 本周」对比行

- 落地：`reviewboard/index.vue` 本周模式在卡片上方给一行对比：签约 / 到账 / 电信还款各自「本周值 + 较上周百分比」（涨绿跌红，悬停看上周绝对值），右侧标出对比的是哪一周；上周还没有周报时写「暂无对比」，上周为 0 时写「上周 0」而不算百分比。
- 数据：周报历史 `KpiApi.history(4)` 取 statWeek 不同的上一条，字段与本周周报同名，不做二次汇总。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-08 「第五阶段 E-64」手机商机详情「上次怎么谈的 + 一键拨联系人」

- 落地：`/m/` 商机详情在阶段条下加一张卡：最近一次跟进的方式 · 时间 + 内容摘要，右侧直接给「拨 联系人」按钮（`tel:` 直拨）；号码只对 `channel:customer-contact:view` 拉取（接口本身再校验一次），没权限的人这卡只有「上次怎么谈的」、没有号码。
- 门禁：`MOBILE_JS_OK`；`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿。

### 2026-12-08 「第五阶段 E-63」看板「紧凑 / 舒适」密度切换

- 落地：`board.vue` 抬头右上角加「舒适 / 紧凑」两档（存本机）：紧凑态隐藏项目名下的渠道·客户副标题与阶段下的当前里程碑小字、行内与表头内边距收紧、阶段四格条收窄，一屏多看几行；只改展示，不动数据与权限。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-08 「第五阶段 E-62」工作台待办「排序切换」

- 落地：工作台「今天要做的」标题行加「排序：按到期 / 按金额 / 按风险」，选择存本机；组内先排序再按每组前 5 条折叠；「按金额」对没有合同/底账权限的账号禁用并说明「你没有金额查看权限」，不悄悄排成一样。
- 边界：金额与风险分都取本页已下发（已按权限过滤）的字段，不额外请求；排序只影响展示。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-08 「第五阶段 E-61」跟进「下一步一键生成待办」

- 落地：后端 `ChannelFollowUpTaskService` + `POST /channel/follow-up/to-task`：把跟进的下一步落成 `manual_follow_up` 内部待办（收件人 = 跟进人，日期 = 计划下次跟进时间，没填就明天 9 点），幂等键 `follow-up-<id>` 保证同一份跟进只有一条，并留时间线；前端跟进面板「下一步动作」列里，有下一步且未生成过的给「生成待办」，生成过的显示「已是待办」，计划日期跟在下面。
- 单测：`followUpNextActionBecomesOneTaskIdempotently` —— 有下一步才建、重复只一条、落在本人名下、类型正确。
- 边界：写待办与建跟进同一条 `channel:follow-up:create` + 本单写可见性。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿（180 + 7）。

### 2026-12-08 「第五阶段 E-60」欠款渠道卡「催款节奏提示」

- 落地：`DebtChannelMasterDetail.vue` 每个渠道卡在「几个项目 · 多久前成交」下多一行节奏提示：还没催过 / N 天没催，该再催一次了（> 14 天转红）/ N 天前刚催过（绿）/ 今天刚催过；右侧详情在没催款记录时直接写「先打个电话」。天数由渠道主从在同一次数据里算好（催款日志日期），不额外请求。
- 边界：页面级欠款权限不变；只对有欠款的渠道显示。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-08 「第五阶段 E-59」欠款页「一键复制风险清单」

- 落地：`debt/index.vue` 顶部操作区加「复制风险清单」——把当前筛选出的欠款项目（按还欠从大到小、最多 20 个）拼成一段纯文本：项目、渠道、还欠多少、已挂多少天、缺哪项价格、经谁回款，末尾给合计；无欠款时提示「没有清单可复制」，复制失败退回 textarea。
- 边界：金额与清单只对有页面级欠款权限的人可见；纯文本、零 Emoji、不用表格符号，可直接贴周会群。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-08 「第五阶段 E-58」财务看板「点一条看详情」

- 落地：`finance/FinanceInstructionPeek.vue`（380px 右侧抽屉）展示指令类型、报称金额、项目 / 合同 / 期次、本期还差、提交时间、等了几天、商务说明；底部「去处理」切到对应台账。看板卡内前三件由静态行改为可点，点开即看详情。
- 边界：仅 `channel:finance:instruction:handle` 渲染看板；详情复用同一次 `pending` 数据，点到没有缓存时才补拉一次。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-08 「第五阶段 E-57」变更面板「金额影响汇总条」

- 落地：`ProjectChangePanel.vue` 顶部加一行汇总「进行中 N 个 · 预计增加 X · 已确认 Y」，点开展开逐单（标题 / 状态 / 金额增减 / 工期增减 / 去推进）；表格新增「合同金额增减」列（增红减绿），同类表从旧 `:stripe` 换成 `.ch-table`。
- 边界：金额列与汇总仅 `channel:finance:contract` 可见；增量优先结算报价、其次对外报价，百分位四舍五入到分。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-08 「第五阶段 E-56」验收面板「附件就绪度 + 缺结论提醒」

- 落地：`ProjectAcceptancePanel.vue` 头部加「附件就绪 X / N · M 条缺附件或结论」；表格新增「附件」「验收结论」两列（附件 0 个标「缺」、已通过但没结论标「缺结论」），底部一句「验收通过后这些就改不了了」。同类表同时从旧 `:stripe` 换成 `.ch-table`。
- 边界：只读提醒，上传与状态迁移仍走既有权限；附件按 JSON 数组解析，脏数据按 0 个处理不当异常。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-08 「第五阶段 E-55」回款台账「按到期周分组」

- 落地：`useDueWeekGroup.ts` 按每行「最早该处理的日期」（主催事项优先，其次卡住起算）归到「已逾期 / 本周 / 下周 / MM-DD–MM-DD / 日期未定」，组头给笔数与欠款合计；`LedgerDueWeekGroups.vue` 默认只展开「已逾期」与「本周」，其余折叠，行内给项目 / 渠道 · 逾期额 / 该处理日 / 催办；台账顶部加「列表 / 按到期周」切换，选择记在本机。
- 边界：只改展示形态，筛选与数据仍走台账原有接口；催办复用同一抽屉。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-08 「第五阶段 E-54」渠道「最近一次成交」进入渠道账主从

- 决策：原定落在渠道名录页（partyoverview），被门禁判为边缘页；把同一画面对到欠款页的渠道主从卡（高频）。
- 落地：后端 `ChannelPartyOverviewService` 名录 SQL 增加 `last_won`（该渠道最近一份已签本方合同的签署日），`PartyOverviewRespVO` 与前端类型同步；欠款页渠道主从卡每行多一句「N 天前成交 / 今天刚成交」，没有合同就不写（不拿「从未」凑字）；名录页顶部加两行摘要（合作单数、最近成交、欠钱且 90 天没联系的红段、联系最久）。
- 边界：金额与老账段仅 `channel:debt:query` + `channel:finance:secret`；名录摘要的欠款块无权限时不渲染。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿（180 + 7）；eslint 0 error。

### 2026-12-07 「第五阶段 E-53」看板行内「推进到下一阶段」

- 落地：`project/BoardStageAdvance.vue` 在阶段文字后给一行「推进到 X」（谈单五阶段按顺序），只对 `canWriteCommercial === true` 的行出现；成功后只补当前行（阶段文字 + 谈格转「做完」）不重拉整表；后端要求写原因的场景（跳过中间阶段 / 回退）自动弹一句原因再重提，其余错误原样带回给用户。后端看板行补下发 `lock_version`，否则按 0 提交会被乐观锁拒掉。
- 单测：`boardRowsCarryLockVersionForInlineStageAdvance` —— 行带版本、用该版本推进阶段成功。
- 边界：仍按 `channel:opportunity:change-stage` + 本单写权限收口，跨单只读不出现按钮。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿（180 + 7）。

### 2026-12-07 「第五阶段 E-52」工作台待办「批量完成 + 统一回执」

- 落地：`TodoBatchBar` 增加「批量完成」按钮；工作台弹一行统一回执（如「已电话催收一轮，客户承诺月底前付款」），确认后逐条静默、淡出移除，最后汇总「办掉几件 / 几件没关掉」，没关掉的留在列表里单独处理。
- 边界：逐条仍走原有静默接口与本人待办校验；只在有选中项时出现操作条。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「第五阶段 E-51」拿单作战卡把握度滑杆 + 常见卡点短语

- 落地：`ProjectWinCardPanel.vue`——把握度由四个单选按钮改成滑杆（20/50/80/95 四档刻度，拖到哪档下方就用一句人话解释「这档意味着什么」），保存值仍写 `winProbability`；卡点输入旁给六个最常见卡点短语（要走内部流程 / 等预算 / 竞争对手在抢 / 决策人没见上 / 方案重做 / 价格谈不拢），点一下插入、已选的置灰。
- 边界：编辑权限仍 `channel:opportunity:update`；保存走既有 `WinCardApi.save`，后端红灯判定不变。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「新目标 E-50」手机首页商机搜索

- 落地（`web-admin/public/m/index.html`）：首页待办上方加搜索框，调桌面同一个全局搜索接口（商机 / 客户 / 渠道 / 合同），手机上只列「商机」「渠道」两类各最多 8 条；300ms 防抖 + 请求序号防乱序；点商机直接进详情（走「列表页 → 详情」的既有导航，返回键可回列表），点渠道按名字筛商机列表；空关键字收起结果。
- 边界：结果按后端 `channel:opportunity:query` 可见范围返回；输入框字号 ≥16px（沿用 E-32 的样式）。
- 门禁：`MOBILE_JS_OK`；`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿。

### 2026-12-07 「新目标 E-49」看板「保存视图」

- 摩擦：每天要点的「待收款 + 逾期 + 大额 + 只看我负责」组合，换个页签就散了，只能重来一遍。
- 落地：新组件 `project/BoardSavedViews.vue`——把当前「页签 + 作战预设 + 再筛 + 渠道 + 关键字 + 只看我负责」存成命名视图（只存在这台电脑，最多 12 个、同名覆盖），下拉里每个视图都带一句人话描述（如「待收款 · 只逾期 · 大额」），点击一键切回、可单独删除、可「不套用视图」；套用后作战预设胶囊的选中态同步点亮。
- 边界：本机 `localStorage` 保存、不上传；切回后仍走看板原有接口与当前账号可见范围。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「新目标 E-48」财务看板「最久等待」告警 + 前三件清单

- 落地：`finance/FinanceQueueBoard.vue`——任一队列最久一件 ≥ 3 天时整卡转警示色、角标反白、行内写「该催一下了」；每张卡补一张「等了最久的前三件」清单（项目名 / 等了几天 / 多少钱），财务不用点开台账就知道先处理哪几件。
- 边界：仅 `channel:finance:instruction:handle` 渲染；数据仍来自既有 `pending` 接口（按创建时间算等待天数）。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「新目标 E-47」项目时间线「按人筛选」

- 落地：`ProjectTimelinePanel.vue` 把原来只做装饰的一排人员小点换成人员下拉（带头像色块与各自条数）：选谁只看谁的动作，clearable 再点一次取消；「只看我的动作」与按人互斥，点按人会自动放开「只看我的」。
- 边界：人员只来自本单事件里出现过的操作人（无额外请求）；事件可见性仍由后端 `hiddenEventTypes` 收口。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「新目标 E-46」财务页待补票号提示条 + 开票台账逐张补票号

- 摩擦：已开票但票号空着，财务得一条条翻台账才找得到；票号又关系到客户与税务对账，漏了很难倒查。
- 落地：财务页顶部常驻「N 张票已开未填票号」提示条（带一句为什么重要），点「逐张补票号」切到开票台账；`invoice/InvoiceNoQuickFix.vue` 在台账顶部同一位置给出可展开清单，逐行输入票号回车保存（走既有 `update-no` 接口 + 乐观锁），保存后自动收起该行。
- 边界：只显示 `channel:invoice:query` 能取到的行；补票号走 `channel:invoice:update` 原有接口与权限。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「新目标 E-45」复盘页「目标 vs 实际」节奏条

- 摩擦：复盘卡只给「签 92% · 收 64%」，到年中看 64% 不知道算好还是坏；要自己拿日历算时间进度。
- 落地：新组件 `reviewboard/ReviewPaceStrip.vue`——签约 / 收款两条横条：实心为实绩、浅色段为「按当前节奏线性外推的全年数」、细竖线标「按今天该做到哪」；右侧写清已/目标、全年推算（含百分比）、剩 N 天每天要多少；推算达不到 95% 或低于时间进度 5 个点以上整条转警示色，并注明推算只作参考。数据来自年度目标进度（按分累加），未设目标时整块不出现。
- 借鉴：envydesign 的 goal progress pattern（pace marker + forecast + per-day needed），并把「预测是推算值」用浅色段与脚注说清。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「第四阶段」E-44 工作台「今天怎么样」一行三数字

- 决策：原计划在合同表单做保存前自检，门禁判定表单属低频入口；改为工作台首屏抬头那行（每天都在看）。
- 落地：`dashboard/DashTodayLine.vue` 把原来只读的一句话换成「一句话 + 三个可点胶囊」：过期未处理（本页滚到待办）、今日待跟进（项目看板今日待跟进）、本周必收（回款台账逾期），数字与 headline 同口径；0 的胶囊退成浅色但仍可点。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「第四阶段」E-43 欠款页还款承诺摘要条

- 落地：`debt/index.vue` 汇总块下方加一条承诺摘要（只在当前渠道有承诺时出现）：「承诺 N 笔 · 已兑现 X%（按已到期/已结案 M 笔算）· K 笔到期没还 · 最近一次承诺 Y 天前」；有到期没还的整条转警示色，点条切到「还款承诺」页签。
- 数据：与对账单共用同一次 `DebtPromiseApi.list` 请求（不额外打接口），按当前渠道过滤；兑现率只取已到期/已结案样本，样本为 0 时不显示百分比。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「第四阶段」E-42 里程碑「做到哪 · 下一个 · 超期」概览条

- 落地：`ProjectMilestonePanel.vue` 顶部加一条概览：已完成 X/Y + 进度细条、下一个未完成节点（进行中优先，名称 + 计划 MM-DD + 已过 N 天）、所有已超期节点以红色小标列出；横向时间线本身不变。
- 边界：只读展示，完成/加节点仍走原权限；超期按 `plannedDate < 今天 && 未完成` 判定（与后端交期风险口径一致）。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「第四阶段」E-41 项目金额带「钱对不齐」一句说明

- 决策：先在登记到账表单里做「金额 vs 还差」比对，被门禁拦下（表单属低频入口）；改放到项目详情金额带下面——每天看单都会看到。
- 落地：`detail.vue` 金额带下按三种常见对不齐给一行说明：已开票超合同（多开多少、红冲或补合同）、已收超已开票（先收后票，报税前补票）、逾期占合同 > 30%（优先级提上来）；都正常时整行不渲染。金额全部来自已按本单关系脱敏的 `amounts`。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「第四阶段」E-40 新建商机「四项体检」

- 落地：`opportunity/OpportunityReadinessCheck.vue` 在新建商机表单顶部给一张四项清单（主渠道 / 客户预算 / 预计签约日 / 最终客户联系人），每项写清「为什么要有」，点一下就平滑滚到对应字段并聚焦；四项齐了缩成一行绿字「可以直接建单」。只在新建时显示，编辑旧单不再打扰。
- 边界：只提示不拦保存（保存校验仍以后端与既有 rules 为准），不改变任何写入逻辑。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「第四阶段」E-39 工作台本周三问条

- 落地：`dashboard/DashWeekThreeQuestions.vue` 在首页顶部给三格「本周必签 / 必收 / 必交付」，数字分别取「已定待补合同数」「风险清单里应收/承诺/开票类条数」「里程碑与交付事项临期条数」，各带一单一句提示；点格直接落到「已定待补合同」页签、回款台账逾期筛选、项目看板交付中。三项都为 0 时整条不渲染。
- 边界：数据全部来自工作台已拉到的汇总（按当前账号可见范围），不新增接口；渠道私账类不进这条。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「第四阶段」E-38 收款面板「关账前检查」

- 决策：原 E-37（ Excel 导入重复预检）落在 importbackup 低频页，被门禁拦下后放弃；改做同一诉求但落在项目详情「收」面板的关账前检查（真正每天看的页面）。
- 落地：`ProjectReceivablePanel.vue` 头部加「关账前检查」按钮（带待处理条数），展开列出：几期没填到期日（逾期与催收算不出来，给「去修」定位到那一期）、开票超 90 天没收的期次（标红，建议走催收）、已收齐期次数（结算前复核多收/重复核销）；全部合规时只显示一行「各期加起来等于合同额，没有漏项」。
- 边界：只读检查，修复入口走原有「改期次」权限；`DELIVERY_ONLY` 面板块本身不可见。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「第四阶段」E-36 工作台数据体检差异卡

- 决策：原计划落数据体检页，但门禁判定属于低频边缘页；这些「哪块数据不对」每天第一次打开工作台就该看到，所以改放在工作台（项目看板/工作台类核心页）。
- 落地：后端 `ChannelDataCheckService` 每项自检加「涉及金额」，金额只在有 `channel:debt:query` 时计算并下发（没权限就是 null，不拿 0 冒充）；前端 `dashboard/DashDataCheckCards.vue` 在首页顶部按类出卡（件数 + 金额 + 最近检查时间），点缺价去项目看板「缺价格」预设、赢单未签去「已定待补合同」、无跟进去「超 14 天未跟进」；全部达标只留一行绿色结论。
- 单测：`dataCheckCardsCountMissingPricesAndHideAmountWithoutDebtPermission`。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿。

### 2026-12-07 「第三阶段」E-35 工作台批量催办清单预览抽屉

- 落地：`dashboard/DashboardChasePreviewDrawer.vue`——批量条点「合并复制催办清单」不再直接塞剪贴板，而是弹出 520px 预览抽屉：可切「只看逾期 / 含开票未收」（切换时用上次选中的那批重拼，重新选不用再勾），中间是一段可编辑的文本（随手补一句再发），底部「复制」后关闭；抽屉只读，不改任何数据，也不自动外发。
- 边界：可选范围仍以「有合同号 + 台账权限」为前提；切范围只重拼文本、不重复静默。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「第三阶段」E-34 项目风险页四象限 + 排序切换

- 落地：`projectrisk/ProjectRiskMatrix.vue`——按「金额 × 停留天数」四格（钱多又拖很久 / 钱多两周没动 / 钱少拖很久 / 其余在动），每格给条数与金额，点一格筛出这一类；没有 `channel:debt:query` 时自动换成只看天数的三档（超 30 天 / 14–30 天 / 两周内动过），并且表格里的「欠款」列整列不渲染。列表可切「按风险分 / 停留天数 / 欠款」排序。
- 边界：金额维仅欠款权限；象限筛选与排序都在本页已拉到的数据上做，不新增接口。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「第三阶段」E-33 命令台「当前页上下文动作」

- 落地：`useAgentContext` 新增 `activeRecord`（项目详情打开哪一单就写哪一单，离开即清）；项目详情 `watch` 商机编号写入；命令台把「当前页」分组排到最前：在这一单记跟进 / 在此单登记到账 / 回看板，标题带「（当前页：项目名）」，点后跳回该单并带 `?tab=action` 直接把表单叫起来。
- 边界：三条上下文动作各自 `checkPermi`（跟进 / 到账 / 无），不额外硬编码角色；离开页面立刻清掉，不会在别的页面给出过期的上下文。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「第三阶段」E-32 移动端底部安全区与轻触反馈

- 落地（`web-admin/public/m/index.html`）：页面底部留 `env(safe-area-inset-bottom)`，最后一屏不被 iPhone 指示条压住；操作按钮 / 快筛胶囊 / 底栏统一 `-webkit-tap-highlight-color: transparent` + 100ms 轻触缩放反馈；输入框字号统一提到 16px（iOS 聚焦不再放大整页）；待办快筛胶囊记住上次选择（`localStorage`，隐私模式写不了就降级为不记）。
- 门禁：`MOBILE_JS_OK`；`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿。

### 2026-12-07 「第三阶段」E-31 交付事项「已超期」置顶分组 + 一键顺延一周

- 落地：分组视图新增「已超期」组并固定排第一（超过期望完成日且未关的），组头写一句为什么先看它；派单权（`channel:delivery-item:create`）可点「全部顺延一周」，逐条走 `assign` 只改截止日（为今天 + 7 天，不是叠加），单条失败不影响其它条，最后汇总成功/失败数。
- 边界：顺延按钮仅派单权出现；行内指派人 / 截止日仍在原规则下（`assign` 后端会锁项目并校验）。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「第三阶段」E-30 合同面板上下游对照

- 落地：`ProjectContractPanel.vue` 顶部加一条「上游 / 渠道合同 ↔ 本方合同」对照：两侧各给金额、最近一份的名字与状态，中间算差额；一侧缺合同时写「本方还没签，钱到手前不许开工」，本方比上游少签时整条转警示色并写一句「差额要么补合同要么走变更」。点任一侧跳合同台账按本单筛。
- 附：顺手把这块表从旧 `:stripe` 改成 `.ch-table`（P-01 漏网）。
- 边界：金额仅 `channel:finance:contract` 可见（父级控制），对照只读。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「第三阶段」E-29 回款台账多选批量催办

- 落地：回款台账加勾选列（`row-key=contractId`，翻页保留选择）；选中 ≥1 份时底部浮出操作条「已选 N 份合同 · 涉及 X 万」，可「合并复制催款话术」（逐份取 `chase-draft` 后按渠道名分组拼成一段，单份失败不影响整体）、「标为本周已催」（本机按周记录，行上给「本周已催」小标，提醒今天不再重复催）、「清空」。
- 边界：扣选与采用的行仍受页面级 `channel:receivable-plan:query` 约束；金额只累加本页已按角色脱敏的字段；话术只读不外发。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「第三阶段」E-28 项目详情时间线「只看我的 + 人员色块」

- 落地：`ProjectTimelinePanel.vue` 头部加「全部 / 只看我的动作」切换（按当前登录人过滤 `actorUserId`），旁边用一排稳定配色小圆点标出这条时间线里出现过的人与他们各自的条数；每条右侧加头像色块（按用户编号取色，中文取名字末字），扫一眼就能看出「这件事是谁推进的」。
- 边界：事件类型仍由后端 `hiddenEventTypes` 过滤（价格 / 合同 / 成本类事件对无对应能力者不下发），前端只是换了一种看法，不新增可见数据。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「第三阶段」E-27 合同列表状态带 + 补签日期快招

- 落地：
  - `contract/ContractStatusFlow.vue`：列表顶部「全部 / 草稿 / 待签署 / 已签署 / 已终止」下划线筛选带，带本页条数与悬停说明，点一下直接筛。
  - 后端 `PUT /channel/contract/quick-sign`（`ContractServiceImpl.quickSign`）：本质是「填签署日 + 走既有 `changeStatus`」，合同金额、签署附件、签约主体、应收计划不超合同额等硬校验全部保留，不另开一套规则。
  - 前端操作列：本方且草稿 / 待签署的合同多一个「补签署日」，弹 420px 小框选日期即转签，缺附件时提示去编辑里补。
- 单测：`contractQuickSignStillHonoursStatusMachine` —— 草稿快签被状态机拒、待签缺附件被拒、补附件后成功并写入签署日。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿（180 + 7）。

### 2026-12-07 「第三阶段」E-26 欠款页渠道主从联动

- 落地：`debt/DebtChannelMasterDetail.vue`——左列渠道卡（欠款额 + 30 天内 / 31–90 天 / 90 天以上三段小条 + 老账金额），右侧选中渠道的项目明细（按欠款倒序）与最近一次催款；`↑ / ↓` 切渠道（同时把整页数据切到该渠道），`Enter` 打开第一个项目。原按项目大宽表保留在下方做逐项目核价。
- 数据：渠道分组与账龄折算全部来自已有 `overview.projects`（按 `debtSinceDate` 估算），未新增接口；页面级 `channel:debt:query` + `channel:finance:secret` 不变。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「第三阶段」E-25 财务首屏今日待办看板

- 摩擦：财务打开财务页先看到台账表格，得自己数「还有几件开票、几件查账、最久的等了多久」。
- 落地：`finance/FinanceQueueBoard.vue` 在容器页顶部放两张卡（待开票指令 / 待查账指令）：件数、金额合计、最久等了几天、最急一条的项目名；点卡直接切到「开票台账 / 回款台账」子页。`SideNavPage` 暴露 `select` 让外层能切页。
- 边界：仅 `channel:finance:instruction:handle` 渲染，数据走已有 `pending` 接口。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「第三阶段」E-24 待办行内催办话术预览

- 摩擦：看到「逾期 3.2 万」想催，得点「催办」→ 弹抽屉 → 看话术 → 复制 → 关抽屉，四步只为拿一段字。
- 落地：工作台待办动作坞的「催办」改为在当前行下方展开一行预览（`chase-draft` 按这单实数生成，含逾期天数 / 上次催款间隔），「复制」后自动收起，「收起」手动关；生成中显示占位，失败给一句人话。仍只对「有合同号 + 有台账权限」的收款类待办出现，话术只读不外发。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「第三阶段」E-23 工作台晨会三分钟变化条

- 落地：后端新增 `GET /channel/dashboard/changes`（`ChannelDashboardChangeBriefService`）：近 7 天「新签约 / 新到账 / 新逾期 / 新丢单」四类增量，每类带条数、金额合计与最多 6 条明细（含项目编号可直接点进去）；查询全部带租户与 `businessGuard.visibility`，金额只在有 `channel:finance:contract` 时返回。
- 前端 `DashMorningBrief.vue`：首页标题下一行 Summary 胶囊，点开逐条明细，每类「查看全部」跳到对应页签/台账筛选；四类都没变化整块不渲染。
- 单测：`dashboardChangeBriefShowsWeekMovesAndHidesAmountForDeliveryOnly` —— 到账/签约进变化条、纯交付无金额。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿。

### 2026-12-07 「第三阶段」E-22 看板键盘流（G 和弦 + Shift 翻页 + Enter 直开 + Esc 分级）

- 落地：`G` 开头 900ms 内再按 `T / C / D / S` 跳「在谈 / 待收款 / 交付中 / 已结清」（没权限的页签自动跳过）；`Shift + J / K` 整页翻一批并落在新页第一/最后一行；`Enter` 打开速览那一单的整页详情；`Esc` 先关速览、再清作战预设；速查浮层补上全部键位并在按下 G 时显示「等你按 T/C/D/S」提示。
- 边界：输入框、弹层、选择器里不响应；和弦超时自动清空，不会把后面的字母吃掉。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「第三阶段」E-21 项目详情金额体检条

- 摩擦：单子金额上的毛病（逾期、开了票没收、未排应收、成本价高于约定价）散在不同页签，要自己一条条比。
- 落地：新 `ProjectMoneyAnomalyStrip.vue` 按严重程度把「逾期 / 开票未收 / 未排应收 / 签了没收到一分 / 约定价或成本价缺失 / 成本价高于约定价 / 约定价高于本方合同」排成一排胶囊，悬停给一句人话原因；点一下分别去回款台账对应筛选、去「收」分组、或唤起「价格与凭证」补齐。没有异常整条不渲染。
- 边界：只用详情页已拉到的金额与商机字段；没有合同权的人金额字段本来就是 null，胶囊不会出现；入口沿用既有权限。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「五期精修」P-08 移动端待办卡两段式呼吸感与暗色收口

- 暗色排查：逐条核对 `/m/` 里写死的浅色（`#fff` / `#ffffff` 等）——剩下几处都是主色/语义色上的反白字或 `.flow` 深色卡（已有自己的暗色分支），没有「浅底白字」的白块；卡片底色已统一走 `var(--sheet)` / `var(--paper)` / `var(--rule)`。
- 重构：首页与商机详情的待办卡统一两段式——上半「左标题 + 右等宽金额」，下半「左超期/到期标签 + 类型/项目副信息」，底部一行等高 34px 的操作栏（顺延 1 天 / 完成 / 催办话术）右对齐、卡片间距 10px，去掉之前的小字堆叠与分割线。
- 门禁：`MOBILE_JS_OK`；`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿。

### 2026-12-07 「五期精修」P-07 回款台账微刻度条与可点指标带统一

- 必删替换：回款台账行内的 `<el-progress>` 全部换成看板同款 5px `<ContractMicroBar>`（合同 ⊃ 已开票 ⊃ 已实收，尾段标逾期），全站资金进度条只剩一套视觉语言。
- 重构：顶部汇总改成可点指标带——「开票未收 / 交付中 / 逾期」点了直接筛到对应行，再点回全部；激活态底部 2px 主色线 + 标签转主色；金额仍右对齐等宽。数据与权限口径未动（仍是台账接口 + 页面级权限）。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「五期精修」P-06 项目详情抬头一体化 + 拆卡入口显性化

- 必删旧冗余：删掉详情中部生硬的 `<el-divider />`；inline 嵌入时 `OpportunityDetailDrawer` 顶部的「记跟进 / 登记到账 / 更多」整排不再重复渲染。
- 重构：这三个动作上移到 `detail.vue` 标题行右侧（「更多 → 价格与凭证」保留，仅 `canSecret`）；新增虚线轻胶囊「拖入或点选合同 / 水单拆卡」（点一下选文件，走与拖拽同一条 上传 → 拆卡 → 待确认 链路，仅 `channel:inbox:create` 可见）。
- 金额从 6 张散排小圆角块改为一条白底细边框指标带（格间 1px 竖线），缺约定价 / 成本价时渲染淡蓝虚线「+ 补齐」（`MoneyQuickFix` compact 模式，入口仍仅 `canSecret`）。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「五期精修」P-05 看板顶栏与筛选区 Linear 一体化工具栏

- 必删旧冗余：删掉筛选栏开头的「再筛：」、删掉表格下方两行 `.board-note` 静态说明（连同样式），快捷键说明收成筛选条最右侧 28px 方形「?」按钮。
- 重构：抬头与阶段页签合成一行（左下划线式 Tabs：38px 高、激活主色文字 + 2px 底边线，计数浅灰等宽），右侧「新建项目」同排；筛选胶囊与下拉、搜索框统一 30px 高 / 6px 圆角，选中态 1px 主色边 + 浅蓝底，淘汰圆滚药丸。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「五期精修」P-04 看板主从分栏收列 + 窄屏抽屉兜底 + 未签预计槽

- 必改缺陷：删掉 `@media (max-width: 1200px) { .peek { display: none } }`（窄屏直接吞功能），也删掉手写的 `.board-row.is-peeked` 背景（交给 `.ch-table`）。
- 重构：`isSplitOpen`（宽屏且选中某行）时左表自动隐藏「还欠 / 卡在哪 / 最近跟进 / 下一步 / 操作」五列，只留「项目 / 阶段 / 合同与已收」三列；右栏 `flex: 0 0 440px` + `sticky` + 一屏内独立滚动；`< 1100px`（`useWindowSize`）改用 92% 宽 `el-drawer` 承载速览，J/K 切单照旧。
- `ContractMicroBar` 对未签但有约定价 / 客户预算的行渲染极淡虚线「预计槽 + 预计 XX 万 · 待签」，在谈与待补合同页签不再一片空白；`DELIVERY_ONLY` 行两份金额都是 null，预计槽也不会出现。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「五期精修」P-03 工作台右栏双催款面板二合一 + KPI 指标带拉齐

- 断舍离：「这周要催的钱」与「我这边逾期未收 / 开票未收」两块高度重叠的面板合并为唯一《待催回款》；原两段面板代码整体删除，副提示从两行啰嗦话改成单行「含未排期 X 万」，完整说明移进 `title`。
- 重构：总控（`channel:debt:query`）面板头给「本周必催 | 逾期合同」胶囊切换；非总控（有台账权限）直接看本人逾期 / 开票未收 Top 5 与「只看从没催过的」入口，**绝不请求渠道私账**。KPI 指标带 `.ask` 统一白底细边框 8px 圆角、16/20 内边距、26px 等宽大字、副提示单行省略。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「五期精修」P-02 工作台待办行断舍离

- 必删旧冗余：删掉行尾常驻的「去处理 / 看项目 / 催办」三个旧按钮（与动作坞重复、且整行已可点），删掉标题后的「风险 XX 分」徽章，类型 / 几天没动 / 上次沟通不再挤在标题同一行。
- 重构：每行只留三区——左 84px（勾选框 + 超期/今天/临期）、中区（14px 主标题 + 一条「 · 」连接的 12px 浅灰副信息）、右区 176px（默认等宽金额；悬停/聚焦原地换成唯一动作坞，坞最左新增主色「去处理」）。
- 鼠标移入移出零排版抖动（金额与坞同格切换）；「去处理」仍按原 `handleRisk` 走，权限逻辑未变。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「五期精修」P-01 全站核心表格去 ERP 斑马纹

- 断舍离：删掉 `board.vue` / `receivableledger` / `reviewboard` / `ProjectReceivablePanel` / `ledger` 上全部 `:stripe` / `stripe`，删掉看板 `.proj-name.is-peeked` 的下划线。
- 重构：`channel-tokens.css` 新增 `.ch-table`（38px 弱化表头、11px 行距、极淡下边线、悬停整行微亮），「正在速览的行」改为左侧 3px 主色竖线 + 极淡主色底；`debt/index.vue` 的项目表也挂上，七张核心表风格统一；颜色全走 `--ch-*`，暗色模式同一套。
- 门禁：`check-ux-boldness.sh` / `pnpm ts:check` / `check-channel-services.sh` 全绿；eslint 0 error。

### 2026-12-07 「重磅 Epic 马拉松」第 20 轮（E-20 看板作战预设胶囊 + 键盘导览）

- 摩擦：看板每天点同样的「待收款 + 逾期 + 我负责」组合；新同事不知道有快捷键。
- 落地：
  - 后端 `ChannelProjectBoardReqVO` 新增 `mine` / `overdueOnly`，`flag` 支持 `stale-follow`（超 14 天未跟进）与 `big-deal`（合同额或预计额 ≥ 50 万）；`counts` 同步给出 `stale` / `big`，胶囊数字与点开后的行数同一口径。
  - 前端看板顶部一排预设胶囊「只看我负责 / 逾期待催收 / 超 14 天未跟进 / 大额重点单」，带实时条数，选中态存 `localStorage`；财务类「逾期待催收」对纯交付自动隐藏；快捷键提示 `按 / 搜 · N 新建 · ? 快捷键`，新增 `P` 直接切「大额重点单」。
- 单测：`boardPresetsFilterMineBigAndOverdue` —— 我负责不混入同事单、大额条数与结果一致、逾期只留逾期额 > 0。
- 门禁：`check-ux-boldness.sh` 通过；`pnpm ts:check` 0 报错；`check-channel-services.sh` 绿（180 + 7）。

### 2026-12-07 「重磅 Epic 马拉松」第 19 轮（E-19 待确认收件：原位改字改金额 + 一键全部入库）

- 摩擦：AI 拆出的卡片标题带口语、类型认错、金额漏了，只能入库后去业务页再改；几十件待确认要一件件点。
- 落地（`components/agent/ChannelAgentInboxPanel.vue`）：
  - 卡片类型内联下拉（记一笔 / 交付修改 / 查账 / 开票），标题点一下变输入框、金额点一下变数字输入（支持「1.2万」写法，回车或失焦即存到这张待确认卡）。
  - 顶部「已认领 N 件 · 另有 M 件还没选项目」+「一键全部确认入库」：逐件采纳、单件失败不影响其它件，最后汇总报成功/失败数。
  - 全部按钮仍受 `channel:inbox:adopt`；采纳条件与后端一致（有项目 + 至少勾一件）。
- 门禁：`check-ux-boldness.sh` 通过；`pnpm ts:check` 0 报错；`check-channel-services.sh` 绿；eslint 0 error。

### 2026-12-07 「重磅 Epic 马拉松」第 18 轮（E-18 项目详情顶栏 i/N 快切 + 缺价就地补）

- 摩擦：看板里连着看几单，进详情后只能点「上一个 / 下一个」盲切；约定价 / 成本价缺了得回头找财务补录，于是长期空着。
- 落地：
  - `ProjectDetailNav.vue`：顶栏显示「第 i / N 单」（仅在从看板带来的同口径列表里显示），上下单按钮悬停预览名称，`Alt + ← / →` 快切（输入框内不响应）。
  - `MoneyQuickFix.vue`：金额卡缺值时数字位上直接给「去补齐约定价 / 成本价」，点开变紧凑输入框回车即存；只调 `update-prices` 两格，不回传整张商机，避免覆盖别处刚改的字段；失败提示「别处刚改过」。
- 门禁：`check-ux-boldness.sh` 通过；`pnpm ts:check` 0 报错；`check-channel-services.sh` 绿；eslint 0 error。

### 2026-12-07 「重磅 Epic 马拉松」第 17 轮（E-17 复盘数字下钻抽屉）

- 摩擦：复盘卡上「签约 86.4 万」对不上手里的表，只能自己回列表一页页找是哪几份合同；按渠道看某个数也说不清组成。
- 落地：
  - `reviewboard/useDrillDown.ts`：把复盘页已拉到的合同 / 到账按周区间或月份拆成「一笔一笔」，`weekRange` 从周报 ISO 周号算出本周一起止；按渠道下钻用到账的商机反查签约合同上的渠道，避免到账行缺渠道时漏算。
  - `reviewboard/ReviewDrillDrawer.vue`：右侧 460px 抽屉，合计 + 笔数 + 逐笔（日期、对象、金额），行可点直接进项目详情；空区间给「这段时间没有对应的单据」。
  - 复盘页「签约 / 回款」两张卡与渠道表金额都可点下钻；渠道名仍保留跳渠道账的行为（无欠款权限时不跳）。
- 门禁：`check-ux-boldness.sh` 通过；`pnpm ts:check` 0 报错；`check-channel-services.sh` 绿；eslint 0 error。

### 2026-12-07 「重磅 Epic 马拉松」第 16 轮（E-16 手机端商机详情一屏作战沙盘）

- 摩擦：手机上打开一单，阶段、金额、里程碑、客户电话全堆在一起，重要的「还欠多少、下一个里程碑哪天」要往下翻。
- 落地（`web-admin/public/m/index.html`）：
  - 顶部四格阶段胶囊条（谈 · 签 · 交付 · 收，绿=做完、蓝=进行中、灰=未到），「交付」按有无里程碑判已立项。
  - 关键金额双列栅格（客户预算 / 本方合同 / 已开票 / 已收 / 还欠 / 确认报价），NULL 一律不渲染，没了就不占格；后端已按 `DELIVERY_ONLY` 脱敏的值原样展示。
  - 最终客户一键拨号卡（仅 `capCustomerContact`，`tel:` 直拨）；里程碑进度条 + 「下一个：X，计划 MM-DD，已过 N 天」。
  - 操作按钮收成「记跟进 / 记现场反馈 / 催办 + 更多」，更多里再放拨号、通知财务、传验收单、问助手，减少首屏干扰；金额明细与跟进时间轴移到下方保留完整信息。
- 门禁：`MOBILE_JS_OK`；`check-ux-boldness.sh` 通过；`pnpm ts:check` 0 报错；`check-channel-services.sh` 绿。

### 2026-12-07 「重磅 Epic 马拉松」第 15 轮（E-15 手机端待办快筛 + 单手操作栏）

- 摩擦：手机上待办卡片横排三个小按钮，手指够不着、还容易点错；想只看「逾期催款」得一条条翻。
- 落地（`web-admin/public/m/index.html`）：
  - 待办区顶部横滑快筛胶囊「全部 / 逾期催款 / 待补合同 / 交付临期」，带实时条数，空的分组不显示；按视角过滤后再筛，不串到别的视角。
  - 卡片底部改成一行单手操作栏：`顺延 1 天`（一按即顺延、不弹层、按指纹防连点）/ `完成` / `催办话术`（仅收款类且有合同号）；操作栏占满整行，正文在上更易扫读。
  - 只动原生 JS 与 CSS 变量，字号沿用 `/m/` 既有体系，零 Emoji。
- 门禁：`MOBILE_JS_OK`；`check-ux-boldness.sh` 通过；`pnpm ts:check` 0 报错；`check-channel-services.sh` 绿。

### 2026-12-07 「重磅 Epic 马拉松」第 14 轮（E-14 立项向导预检：会带入什么先说清）

- 摩擦：立项派单时只看到一句「将带入 N 条」，到底带的是哪版方案、里程碑几步、这一单是不是已经立过项，全靠猜；拿草稿方案立项范围基线还会变。
- 落地：
  - 后端 `GET /channel/project/setup/preview`（`ChannelProjectSetupPreviewService`）：优先已确认的最新方案（没有就给最新一版并带状态）、条目数、默认里程碑模板逐步累计天数、是否已立过项与已有范围条数；权限 `channel:project:assign` + 本单写可见性。
  - 前端 `ProjectSetupPreview.vue`：抽屉顶部一块预检（方案版本 + 条数、里程碑步数与「第 N 天」、已立过项警示），草稿方案整行转警示色；换合同重新预检。
- 单测：`setupPreviewTellsSolutionMilestonesAndExistingProject`。
- 门禁：`check-ux-boldness.sh` 通过；`pnpm ts:check` 0 报错；`check-channel-services.sh` 绿（180 + 7）。

### 2026-12-07 「重磅 Epic 马拉松」第 13 轮（E-13 欠款页三段账龄热力条 + 一键复制渠道对账单）

- 摩擦：欠款页只看得到每家渠道一个总额，看不出「哪家是三个月以上的老账」；要跟渠道负责人对账得开抽屉一条条抄。
- 落地：
  - `debt/DebtAgingBar.vue` + `useDebtStatement.ts`：把后端按季度的账龄桶折成 30 天内 / 31–90 天 / 90 天以上 / 起算日不明四段热力条（success / warning / danger / info 语义色），图例带金额，暗色走同一套变量；账龄页签顶部直接铺上。
  - `debt/useChannelStatement.ts`：任意渠道卡片悬停出「复制对账单」，按项目拼纯文本（渠道名 + 日期 + 逐项目约定价/本方合同/已收/还欠/上次承诺 + 合计 + 礼貌请求），金额右对齐千分位，零 Emoji；上次承诺从还款承诺列表里按「渠道 + 项目名」取最近一条；剪贴板不可用时退回临时 textarea。
  - 全部只读：按钮与数据仍受 `channel:debt:query` + `channel:finance:secret` 页面级守卫。
- 门禁：`check-ux-boldness.sh` 通过；`pnpm ts:check` 0 报错；`check-channel-services.sh` 绿（180 + 7）；eslint 0 error。

### 2026-12-07 「重磅 Epic 马拉松」第 12 轮（E-12 财务导航角标 + 查账自动配对期次）

- 摩擦：财务打开财务页不知道还有几件要开票/查账；核销时系统默认收「最早一期」，钱其实是某一期验收款时只能事后去台账改。
- 落地：
  - `SideNavPage.vue` 支持每项一个 `badge()`；财务容器页给「回款台账 = 待查账指令数」「开票台账 = 待开票指令数」「合同归档 = 待补票号数」，只对有 `finance:instruction:handle` 的账号拉。
  - 新 `finance/useReceiptMatch.ts`：按「未收部分」在合同各期里配对（完全吻合 → 差 ≤1 元（手续费） → 按到期），分维度比较零尾差；`ReceiptPlanMatcher.vue` 在「确认已到账」抽屉里高亮最吻合的一期并自动选中，可点别的期。
  - 后端 `ReceiptConfirmRequest` 新增可选 `planId`：手动指定也校验「同合同 + 有效 + 未收清」，其余按原规则自动选。
- 单测：`financeConfirmHonoursChosenPlanAndRejectsWrongOnes` —— 别家合同的期次被拒且不落核销、已收期次超收被拒、指定第二期时核销就落在第二期。
- 门禁：`check-ux-boldness.sh` 通过；`pnpm ts:check` 0 报错；`check-channel-services.sh` 绿（180 + 7）。

### 2026-12-07 「重磅 Epic 马拉松」第 11 轮（E-11 交付事项池分组视图 + 行内指派/流转）

- 摩擦：几十条 Bug 和微调平铺一列，看不清哪条卡在待拍板；改一个责任人要重开登记框，PM 每天点几十次。
- 落地：
  - 后端新服务 `ChannelDeliveryItemQuickService` + `PUT /delivery-item/assign`（**只认派单权 `channel:delivery-item:create`**）、`PUT /delivery-item/advance`（本人凭 `update-status`，替别人需派单/修改权）、`GET /delivery-item/counts`（待办 / 处理中 / 待验证 / 超范围待拍板）；流转仍走主服务状态机，不另写一套；指派留一条 `delivery_item_assign` 时间线。
  - 前端拆分：`DeliveryStatusFlow.vue` 四段状态流（门禁红边、逾期橙）、`DeliveryQuickEdit.vue` 责任人/截止日原位直改（悬停浮铅笔、选中即存、只改一行）、`DeliveryItemRow.vue` 行内容；`ProjectDeliveryItemPanel` 只剩视图切换与容器，从 466 行瘦到「列表 / 按状态分组」加分组计数。
- 单测：`deliveryQuickAssignAndAdvanceRespectPermissions` —— 无派单权改人被拒、不能替别人流转、本人可推进、计数把待拍板单列。
- 门禁：`check-ux-boldness.sh` 通过；`pnpm ts:check` 0 报错；`check-channel-services.sh` 绿（179 + 7）。

### 2026-12-07 「重磅 Epic 马拉松」第 10 轮（E-10 渠道历史合作体质一行事实）

- 摩擦：选渠道 / 报底价那一秒，凭感觉记「这家渠道回款慢」，手上没有事实。
- 落地：
  - 后端 `GET /channel/party-profile/cooperation-body`（`ChannelPartyCooperationService`）：合作几单（有已签本方合同的商机数）、赢单后平均几天补签（上游签署 → 本方签署）、开票后平均几天回款（有效发票 → 最后一笔核销）；样本少于 2 单不说「平均」；`currentDebt` 只在 `channel:debt:query` 下由服务端计算返回，没权限字段物理为 null。
  - 前端 `components/ChannelCooperationBody.vue`：一行灰字，补签 > 14 天 / 回款 > 45 天转警示色；挂在商机建单「主渠道」下拉下方与项目详情顶栏渠道名旁（仅售前能力可见）。
- 单测：`cooperationBodyShowsFactsAndHidesDebtWithoutPermission` —— 单数/样本数正确、单样本不给平均、无欠款权限时欠款为 null。
- 门禁：`check-ux-boldness.sh` 通过；`pnpm ts:check` 0 报错；`check-channel-services.sh` 绿（178 + 7）。

### 2026-12-07 「重磅 Epic 马拉松」第 9 轮（E-09 收款面板期次状态流 + 单期一键下一步）

- 摩擦：应收计划只有一行「有效 / 已取消」，哪一期逾期、开到票没收、还没开票全靠心算；行尾五六个同色链接不知道点哪个。
- 落地：
  - 新组件 `project/detail/ReceivablePlanState.vue`：每期一枚状态胶囊（已收齐 / 逾期 X 天 / 已开票待收 / 待开票 / 未触发 / 未到期 / 已取消）+ 4px 已收进度微条，颜色只走 success/primary/warning/danger/info 语义变量。
  - `ProjectReceivablePanel.vue`：汇总行右侧加状态分布小标（逾期 N · 已开票待收 N · 待开票 N）；「操作」列改成「下一步」——按状态给**一个**主按钮（催办 / 去开票 / 请财务查账 / 登记催收），其余收进「更多」下拉；全部按钮仍按真实权限码显隐，`DELIVERY_ONLY` 由上级按关系整块隐藏。
- 门禁：`check-ux-boldness.sh` 通过；`pnpm ts:check` 0 报错；`check-channel-services.sh` 绿。

### 2026-12-07 「重磅 Epic 马拉松」第 8 轮（E-08 录本方合同一键按比例排分期）

- 摩擦：签完合同要在应收计划里手敲三期名称、金额、触发依据，20 分钟起，还常把总额凑不齐。
- 落地：
  - 后端 `POST /channel/receivable-plan/apply-template`（`ReceivablePlanServiceImpl.applyTemplate`）：同一事务写多期；只收本方合同、已有分期不再排第二套、各期之和必须**分维度完全等于**合同有效额、期次不重号、触发依据只认 date/signing/milestone。
  - 前端 `contract/ContractInstallmentPlanner.vue` + `useInstallmentTemplate.ts`：模板胶囊（3-4-3 / 5-5 / 3-6-1(质保金) / 100%），按分钟取整、尾差压最后一期；每期可改金额与触发依据，实时显示「合计 / 合同额 · 对上了 / 差多少」+「把差额放最后一期」。
  - `ContractForm.vue`：本方合同且无存量计划才出现；新建合同成功后自动按选好的分期落库，失败只提示「合同已建、分期没排上」，不回滚合同。
- 单测：`receivableTemplateRequiresExactSumAndRejectsReplanning` —— 差 0.01 被拒且不留半套、补齐后一次落两期、重复排被拒、无权限被拒。
- 门禁：`check-ux-boldness.sh` 通过；`pnpm ts:check` 0 报错；`check-channel-services.sh` 绿（177 + 7）。

### 2026-12-07 「重磅 Epic 马拉松」第 7 轮（E-07 项目详情整页拖入文件自动拆卡）

- 摩擦：合同、回单、微信截图拿到手，要先点「记一笔」、选文件、再找对项目，三步才进得了账本。
- 落地：
  - `project/useGlobalDropzone.ts`：计数器式 dragDepth（子元素间来回不闪）、只认 `dataTransfer.types` 带 `Files` 的拖拽、`dragover` 再挡一次防止 WebKit 吞 drop；无 `channel:inbox:create` 不挂监听。
  - `project/ProjectDropOverlay.vue`：克制的虚线引导浮层（不是铺满颜色的全屏卡），说清「松手会怎样、拆出来的要人工确认」，并显示本次文件数 / 超量提示。
  - `project/detail.vue`：逐个上传 → fileIds → `InboxApi.submit`（附「来自项目 X 拖入」的说明）→ 打开助手待确认列表当场核对；上传失败的单独列出文件名。
- 门禁：`check-ux-boldness.sh` 通过；`pnpm ts:check` 0 报错；`check-channel-services.sh` 绿。

### 2026-12-07 「重磅 Epic 马拉松」第 6 轮（E-06 工作台待办批量闪电操作坞）

- 摩擦：逾期/开票未收一天十几条，逐条催一遍要开十几个抽屉；想「这批都明天再说」只能一条条点。
- 落地：
  - `dashboard/TodoBatchBar.vue`：选中后底部居中浮现素白细边框操作条「已选 N 项 · 涉及 X 万 · M 项本次不动」，三条批量动作（顺延 3 天 / 顺延到下周一 / 合并复制催办清单）+ 清空。
  - `dashboard/useBatchChase.ts`：按渠道归组拼催办文字（每组小计 + 项目名 · 金额 · 逾期天数 + 合计 + 结束语），金额优先取后端 chase-draft 的「还差多少」，取不到才退回行上金额；按分累加零尾差；零 Emoji。
  - 待办行左侧勾选框（与到期标签同列不挤位置）、分组头「全选这组 N / 取消全选」；勾选后复制清单会自动把这批静默 3 天，单条失败不拖垮整批；催款日志按「老账本的写权限」决定记不记（无 `channel:finance:secret` 时只复制、不报错）。
- 门禁：`check-ux-boldness.sh` 通过；`pnpm ts:check` 0 报错；`check-channel-services.sh` 绿。

### 2026-12-07 「重磅 Epic 马拉松」第 5 轮（E-05 工作台待办行尾原地办结坞）

- 摩擦：看到「逾期 5 天 3.2 万」想挪到明天，得点进军令页找顺延、或者干脆不管；办完一件事也没地方说一句。
- 落地：
  - 后端：首页 summary 的每条 risk 新增 `fingerprint`（与 `/channel/task/risks` 同一口径），行尾办结坞据此静默；单测 `dashboardRisksCarryFingerprintForRowDock`。
  - 前端新组件 `dashboard/TodoRowActionDock.vue`：悬停 / 键盘聚焦浮出「顺延（明天 / 3 天后 / 下周一 MM-DD）」「完成（行内一句话回执，回车销项）」「催办（仅收款类 + 有台账权）」，第四列 176px 永久预留不挤动正文。
  - `dashboard/useRiskRowActions.ts`：顺延口径、催办类 kind、行 key 统一在这里；首页 1800 行只加接线。
  - 办掉 / 顺延先淡出再移除，底部浮「已顺延到明天 · 撤销」小条，6 秒内可撤销（按指纹找回静默记录并删除、刷新首页）；一组全办完留「已办掉 N 条 · 展开」。
- 门禁：`check-ux-boldness.sh` 通过；`pnpm ts:check` 0 报错；`check-channel-services.sh` 绿（176 + 7）。

### 2026-12-07 「重磅 Epic 马拉松」第 4 轮（E-04 合同—开票—实收 三段微刻度条）

- 摩擦：全表只看得到「合同额 / 已收 / 还欠」三个数，要判断「签了没开票」还是「开票没回款」得自己心算。
- 落地：看板金额两列合成一列「合同 / 已收」，金额下方 5px 三段条（底槽 = 本方合同、浅蓝 = 已开票、主色 = 已实收、右端警示色 = 逾期未收），悬停给精确到分的差额明细（签了没开票 / 开了票没收到 / 其中逾期）；NULL 或 0 合同不画条；多收（调整未冲）右端留金色记号。
- 新组件：`project/ContractMicroBar.vue`（无渐变，分层叠加实现渗色；整条附带 4px 透明命中层便于对准）。
- 门禁：`check-ux-boldness.sh` 通过；`pnpm ts:check` 0 报错；`check-channel-services.sh` 绿。

### 2026-12-07 「重磅 Epic 马拉松」第 2 轮（E-01 顶栏超级命令动作台）

- 摩擦：找「新建项目 / 已定待补合同 / 逾期未收 / 本周催款」要在菜单和页面之间来回翻，老手只想要一个键盘框。
- 落地：
  - 新组件 `components/command/CommandPalette.vue`：`Ctrl/⌘K` 开合；空输入给「最近用过（localStorage 记 4 条）+ 按能力过滤的快捷命令」；输入时上半区动作模糊匹配、下半区商机/客户/合同实时结果；`↑/↓/Home/End` 选行、`Enter` 执行、`Esc` 关闭，输入法组合态不误触回车；每行右侧标直达键位（N / ⌘K 等）。
  - `components/command/channelCommands.ts`：命令表严格按真实权限码过滤（新建 `channel:opportunity:create`、欠款 `channel:debt:query`、催款清单 `channel:finance:contract`、记一笔 `channel:assistant:query`/`channel:inbox:create`）；「复制本周催款清单」复用回款台账 `focus=overdue` + `chase-draft` 逐单拼话术。
  - `GlobalSearch.vue` 改成命令台入口（顶栏常驻 `⌘K` 徽标）；看板识别 `?action=create` 自动开建单抽屉、`?focus=1` 聚焦搜索框。
- 门禁：`check-ux-boldness.sh` 通过；`pnpm ts:check` 0 报错；`check-channel-services.sh` 绿；eslint 0 error。

### 2026-12-07 「重磅 Epic 马拉松」第 3 轮（E-03 看板右侧速览分栏 + J/K 切单）

- 摩擦：看板一行一行点开整页详情看一眼就退，来回加载十几个接口，列表筛选和滚动条全丢。
- 落地：
  - 后端新增 `GET /channel/project/peek`（`ChannelProjectBoardService.peek`）：复用看板同一行的取数与 `maskBoardRowFor`，只补最近 3 条跟进、未完成待办（带逾期天数）、里程碑进度；非商务关系的跟进正文里的渠道名换成「渠道方」；`DELIVERY_ONLY` 的金额一律 null、跟进整块不给。
  - 前端新组件 `project/ProjectQuickPeekDrawer.vue`：460px 无遮罩分栏，阶段四格、四列关键金额（null 显示「—」）、跟进时间线、未完成待办；`canWriteCommercial` 才有「记一句跟进」输入框（走 quick-follow，只记正文）。
  - `board.vue`：点行空白处开速览（点项目名仍进整页详情）、行高亮；`J/↓`、`K/↑` 上下切单（跨页自动翻页并滚进可视区）、`Esc` 关闭、`?` 弹出快捷键速查；窄屏（<1200px）自动只留列表。
- 单测：`boardPeekShowsOnlyThisOpportunityAndMasksForDeliveryOnly` —— 商务看得到合同额/跟进/逾期待办；纯交付看不到金额与跟进、自己的交付事项仍在。
- 门禁：`check-ux-boldness.sh` 通过；`pnpm ts:check` 0 报错；`check-channel-services.sh` 绿（MysqlTest 175 + RulesTest 7）。

### 2026-12-07 「重磅 Epic 马拉松」第 1 轮（E-02 看板行内直改下一步 / 计划跟进日）

- 摩擦：改一句「下一步」或挪一下跟进日，要横穿到详情页开大抽屉、填沟通方式/正文，三行单子改五分钟。
- 落地：
  - 后端新增 `PUT /channel/opportunity/quick-follow`（`channel:follow-up:create` 权限 + `lockOpportunity` 写权限可见性）→ `FollowUpServiceImpl.quickFollow`：只改两格，落一条 `method=other` 的跟进留痕并同步商机 last/next 三字段；两格无实际变化不堆痕。跨单 `DELIVERY_ONLY` 直接 403，不许覆盖商务的下一步。
  - 前端新组件 `project/InlineFollowCell.vue` + `project/useInlineFollow.ts`：悬停浮出细铅笔，点一下原地变紧凑输入框 + 日期胶囊（明天 / 3 天后 / 下周一 MM-DD / 自选），Enter 保存、Esc 取消、点外部失焦保存（排除日期面板），输入法组合态不误触；保存后只 patch 当前行，不整表重拉。
  - 列从「仅售前可见」改为全员可见（跨单只读），交付/财务也能看到这单下一步。
- 单测：`quickFollowWritesTraceAndRejectsDeliveryOnly` —— 留痕同步、重复提交不重复记、DELIVERY_ONLY 被拒。
- 门禁：`check-ux-boldness.sh` 通过；`pnpm ts:check` 0 报错；`check-channel-services.sh` 绿（MysqlTest 174 + RulesTest 7）。

### 2026-12-02 · 回款台账「单行一键催办」话术（对标 S-02 的按单落地版）

- **解决痛点**：财务/商务在回款台账看到某份合同「逾期 X 天 / 开票未收」，要催款还得自己翻是哪几期到期、开的是哪张发票、上次承诺几号——5 分钟对数字。现在行尾点「催办」，直接按账本真实数字拼好一段能发微信的话，复制即发。
- **口径全是账本实数**：本次金额只算「已到期且未核销」的应收期次（与台账逾期 PLAN_OVERDUE 同口径）；发票号只取该合同已开票的真实票号（排除导入占位「原表未记录」）；上次承诺取渠道最近一条 open/partial 承诺；对接人取渠道主联系人。不臆造金额、不替对方承诺账期。
- **权限边界**：与回款台账同权限 `channel:receivable-plan:query` + `businessGuard.visibility` 行级可见性；看不到的单按「合同不存在」处理，不能用合同编号越权催。**还款承诺日与上次催款间隔只在拥有 `channel:debt:query` 时带出**，普通商务（只有台账权限）拿不到敏感承诺。**本单关系为 DELIVERY_ONLY 的兼职人员一律拒绝**（即便账号挂着台账权限），杜绝跨单读金额与票号。话术只读、不落库，是否发送由人确认（taste 第 4 条）。
- **入口两处（商务无需左栏财务菜单）**：① 回款台账行尾「催办」；② 项目详情「收」面板（应收计划行尾「催办」），与原先的「催收/开票/通知开票」并列。
- **改动文件**：`ReceivableLedgerController`（新增 `GET /channel/receivable-ledger/chase-draft`）、`ChannelReceivableLedgerService.chaseDraft`、`ChannelChaseDraftText`（纯函数话术生成）、`ReceivableLedgerChaseRespVO`、前端 `ReceivableLedgerChaseDrawer.vue` + 台账行尾「催办」+ 项目详情「收」面板「催办」、`api/channel/receivableledger`。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 114 + RulesTest 7）；`pnpm ts:check` 0 报错；未改 H5。

---

### 2026-12-02 · 工作台待办行「催办」（S-02 首页入口闭环）

- **解决痛点**：S-02 原来只在回款台账落地。商务每天早上看的是「今天要做的」，逾期回款/开票未收就躺在那，还得再点进台账才能催。现在该行右侧直接出现「催办」，一键复制带实数的话术。
- **零新接口**：`ChannelRiskRespVO` 与工作台 `Risk` 加 `contractId`，仅对「逾期回款」「开票未收」两类风险由 SQL 带出对应本方合同号；其他类型保持为空，前端据 `contractId` 决定是否出现按钮。
- **权限边界**：按钮同时受 `channel:receivable-plan:query` 与 `contractId` 双重约束；复用同一 `chaseDraft`（含 `channel:debt:query` 承诺闸门与 DELIVERY_ONLY 拒绝）。
- **改动文件**：`ChannelRiskRespVO`、`ChannelReminderService`（两处收款分支补 `c.id contract_id`）、`ChannelDashboardRespVO.Risk`、`ChannelDashboardService`、前端 `dashboard/index.vue` + `api/channel/dashboard`。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 115 + RulesTest 7，新增「风险行带合同号」用例）；`ts:check` 0 报错。

---

### 2026-12-02 · 移动端 `/m/` 待办行一键催办

- **解决痛点**：一线人员在外面用手机，看到「逾期回款」还得回电脑翻台账。现在手机待办卡上直接有「催办」，点开是一个只读弹层，显示按账本实数拼好的话术，一键复制发微信。
- **零新接口**：复用 `GET /channel/receivable-ledger/chase-draft`；`ChannelMobileQueryService.home()` 把风险的 `contractId` 一并输出（与桌面同源），仅收款类待办带有值。
- **边界**：按钮只在 `contractId` 且 `kind ∈ {overdue_receivable, invoiced_not_received}` 时出现；话术只读、不自动外发；非 HTTPS 环境没有剪贴板 API 时退回「选中文本长按复制」。
- **改动文件**：`ChannelMobileQueryService`、`web-admin/public/m/index.html`（`CHASE_KINDS`、`taskCard` 加按钮、`openChase` 弹层、`bindTaskButtons` 绑定）。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 116，新增「手机首页带合同号」用例）；`ts:check` 0 报错；`MOBILE_JS_OK`。

---

### 2026-12-02 · 催办话术补「开票未收拖了多久」

- **解决痛点**：台账里「开票未收」的行没有到期应收计划时，过去话术只说金额、不说拖了多久——催款最有力的那句「发票 5 月就开了、已经 N 天没收」反而丢了。现在按该合同最早一张未作废发票的开票日算出逾期天数，写进话术。
- **口径**：`arrears` 分支取 `MIN(issued_date)`（仅 `status='issued'` 的真实发票），逾期天数 = 今天 − 最早开票日；未开票仍走「请确认开票信息」。
- **改动文件**：`ChannelReceivableLedgerService.chaseDraft`、`ChannelChaseDraftText`（顺手修掉多余分号）。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 117，新增「开票未收带逾期天数」用例）；`ts:check` 0 报错。

---

### 2026-12-02 · 催办前先核对找对人（对接人电话）

- **解决痛点**：催办话术只写了「张经理」，发出去前无法确认是不是这位、电话对不对；跨渠道多联系人时容易发错人。现在抽屉和手机弹层都带出渠道主联系人电话，发之前一眼核对。
- **口径**：取 `channel_party_contact` 中 `is_primary` 优先的第一条真实记录；没有电话就只显示姓名，不捏造。
- **改动文件**：`ReceivableLedgerChaseRespVO`、`ChannelReceivableLedgerService.chaseDraft`、前端类型 `receivableledger/index.ts`、`ReceivableLedgerChaseDrawer.vue`、`web-admin/public/m/index.html`。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 117，补电话断言）；`ts:check` 0 报错；`MOBILE_JS_OK`。

---

### 2026-12-03 · 立项派单自动带入交付范围（S-06 落地）

- **解决痛点**：`/channel/project/setup`（立项派单，日常主入口）过去只生成里程碑，不建交付范围；PM 立项后还要对着确认方案把功能清单一条条手敲进范围，二三十条就是半小时。`createProject` 早就会按确认方案建范围，两条入口行为不一致。
- **现在**：派单时若该商机有「已确认方案」，自动把最新确认版本的功能明细写成交付范围基线；抽屉里提前提示「将带入 N 条」，成功后提示「已按方案带入 N 条」。已有范围（含变更调整过的）不再重复写入，保持幂等。
- **权限**：沿用 `channel:project:assign`；新增预览接口 `GET /channel/project/setup/scope-preview` 同权限、只读、按租户过滤。
- **改动文件**：`ChannelDeliveryService`（`syncScopeFromConfirmedSolution`、`confirmedSolutionItemCount`）、`ProjectController`、`ProjectSetupWizardDrawer.vue`。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 118，新增「立项带入范围且幂等」用例）；`ts:check` 0 报错。

---

### 2026-12-03 · 项目详情一眼看到交付范围条数与来源

- **解决痛点**：第 6 轮立项会自动带入范围，但 PM 在项目详情里看不到"到底带进来没有、几条"；要确认只能去独立的范围快照页翻。现在「交付项目」小节标题旁出现「交付范围 N 条 · 按确认方案带入 ›」，点一下跳到该项目的范围页。
- **按需浮现**：没有范围时整块不渲染，不占版面；零新增菜单、零新接口（复用 `project-scope/page` 的 `projectId` 过滤）。
- **改动文件**：`ProjectDeliveryPanel.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（118 + 7）。

---

### 2026-12-03 · 财务核实到账前先看清「这一期还差多少」

- **解决痛点**：商务报「请查到账 10 元」，财务在指令池点「已到账」时只能看到报称金额，判断不了这笔对应哪一期、合同已收多少、还差多少——核错就核销错账。现在待办卡与确认弹窗都带出「本期 X 还差 N / 合同总额 · 已收」，手机端与桌面一致。
- **口径全复用账本 SQL**：`CONTRACT_RECEIVED`、`EFFECTIVE_AMOUNT`、`PLAN_SETTLED`，与台账/月度同一算法，不另起炉灶。
- **权限**：只加在 `channel:finance:instruction:handle` 的待办查询里，沿用 `visibility` 行级过滤；不新增接口。
- **改动文件**：`ChannelFinanceInstructionService.pending`、`financeinstruction/index.ts` 类型、`FinanceInstructionPool.vue`（确认到账弹窗）、`public/m/index.html`（`receiptContext`）。
- **门禁**：`check-channel-services.sh` 绿（118，补上下文断言）；`ts:check` 0 报错；`MOBILE_JS_OK`。

---

### 2026-12-03 · 修复：手机完成渠道级待办必报错（还款承诺/诉讼时效）

- **真实 Bug**：手机首页的「还款承诺到期」「诉讼时效」是渠道级待办（没有商机）。员工点「处理完成」并填一句结果时，后端仍往 `channel_follow_up` 插 `opportunity_id=null`，该列 NOT NULL → 整笔回滚，连静默都没生效，界面报错。这是每天都会踩的坑。
- **修复**：按待办层级分流——有商机记跟进；只有渠道（还款承诺/诉讼时效）改落一条 `channel_collection_log` 催款日志，现场说法不丢，也不再回滚。幂等键取待办指纹，重复提交不会重复写。
- **改动文件**：`ChannelMobileActionService.completeTask`（+`fingerprintHash`）。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 119，新增「渠道级完成落催款日志」用例）；`ts:check` 0 报错。

---

### 2026-12-03 · 签了未开票的催办带上合同号与「签了多久」

- **解决痛点**：催「开票」只说"合同已签但还没开票"，对方追问是哪份合同时还得回头翻。现在带上合同编号与「签约已 N 天」，一句话说清是哪份、拖了多久。
- **口径**：合同号取 `channel_contract.code`；天数 = 今天 − `signed_date`，未签不写。
- **改动文件**：`ReceivableLedgerChaseRespVO`、`ChannelReceivableLedgerService.chaseDraft`、`ChannelChaseDraftText`、前端类型 `receivableledger/index.ts`。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 120，新增「签了未开票话术」用例）；`ts:check` 0 报错。

---

### 2026-12-03 · 手机商机详情直接催办（按商机号取合同）

- **解决痛点**：在外跑单的商务打开某个商机，看到「未收」却没法催——催办入口只在待办列表里。现在商机详情按钮组多一个「催办」，按商机号自动找最新已签本方合同，同一套话术。
- **接口向后兼容**：`GET /channel/receivable-ledger/chase-draft` 现在接受 `contractId` 或 `opportunityId`（二选一），原调用方不用改；按商机取「最新签署」的本方合同，可见性仍由同一个 `visibility` 判定。
- **权限**：`channel:receivable-plan:query` + 行级可见性；H5 按钮只在 `canEditCommercial` 时出现。
- **改动文件**：`ReceivableLedgerController`、`ChannelReceivableLedgerService.chaseDraftByOpportunity`、`public/m/index.html`（`openChase` 支持商机、详情按钮）。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 121，新增「按商机取最新合同」用例）；`ts:check` 0 报错；`MOBILE_JS_OK`。

---

### 2026-12-03 · 一人多职：底栏挤掉的「核账/任务」在今日页留着入口

- **解决痛点**：手机底栏最多 4 格。商务兼财务的兼职员工过去只留「商机」，财务的「核账」被静默挤掉——双维权限设计里明明允许一人多职，入口却消失了。
- **现在**：被挤下的业务格以一行入口胶囊出现在「今日」页顶部（`extraTabs`），点一下照常进入；没有就不占版面，零新增底栏格。
- **权限**：只输出该账号确实拥有的能力格，不放松任何校验。
- **改动文件**：`ChannelMobileBootstrapService`（`extraTabs`）、`public/m/index.html`（`extraTabsBar` / `bindExtraTabs` + 样式）。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 122，新增「兼职者核账入口保留」用例）；`ts:check` 0 报错；`MOBILE_JS_OK`。

---

### 2026-12-03 · 工作台给我这边一个「逾期未收」入口（商务也能看见）

- **解决痛点**：老板的「这周要催的钱」「未来 3 个月要收的钱」都要 `finance:secret`，商务和财务根本看不到，逾期就只躺在待办里。现在工作台右侧有一块「我这边逾期未收」：逾期金额、几份合同、开票未收，按自己可见范围算，0 条不出现；点「逐单催办」直接落到回款台账的「逾期」筛选。
- **口径**：复用 `receivable-ledger/summary`（与台账同一 `inner()` + `visibility`），不另算一套。
- **权限**：`channel:receivable-plan:query`，只读；不带任何老板私账字段。
- **改动文件**：`dashboard/index.vue`、`receivableledger/index.vue`（支持 `?focus=` 落地筛选）。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（122 + 7）。

---

### 2026-12-03 · 回款台账「复制逾期清单」，一次发起一片催收

- **解决痛点**：逾期很多时逐行点「催办」太慢，周会上又需要一份能直接发群的清单。现在台账汇总右侧有「复制逾期清单（N 单）」：按当前渠道/关键字拉全部逾期（最多 200 单），拼成「项目（渠道）：逾期 X，卡 N 天」一行一条，附合计。
- **场景内浮现**：只有逾期计数 > 0 才出现，平时不占位置。
- **权限**：与台账同权限 `channel:receivable-plan:query` + 行级可见性；只读、不自动外发。
- **改动文件**：`receivableledger/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（122 + 7）。

---

### 2026-12-03 · 催办完顺手记一笔（不静默写账本）

- **解决痛点**：点完「复制话术」发出去，还得再找入口记一条催款日志，常常就漏了。现在抽屉里多一个「催完，记一笔」，直接打开既有催款弹层并带出该商机，确认后才落库。
- **零静默写入**：按钮只做跳转预填，记录仍由人填方式/结果/下一步并确认（taste 第 4 条）。
- **无死按钮**：抽屉默认不显示该按钮，只有宿主显式开启才出现；工作台/项目详情等宿主未接 `@log` 时不会出现。
- **改动文件**：`ReceivableLedgerChaseDrawer.vue`（`log` 事件 + `setLogEnabled`）、`receivableledger/index.vue`（接 `CollectionLogDialog`）。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（122 + 7）。

---

### 2026-12-03 · 逾期待办的标题带上金额，一眼看出哪笔最贵

- **解决痛点**：工作台「今天要做的」里「逾期回款：首款」看不出多少钱，几笔同时逾期时只能一笔笔点进去比。现在标题直接写「逾期回款：首款 135000 元」，风险行也带 `amount` 字段，后续可据此排序。
- **口径**：取该条应收计划（`channel_receivable_plan.amount`），仅收款类待办有值；其他类型为空，不输出「0 元」噪音。
- **改动文件**：`ChannelReminderService`（select 带 `risk_amount`、标题拼接）、`ChannelRiskRespVO`、`ChannelDashboardRespVO.Risk`、`ChannelDashboardService`。
- **门禁**：`check-channel-services.sh` 绿（122，补金额与标题断言）；`ts:check` 0 报错。

---

### 2026-12-03 · 催办前先看这份合同「已收多少 / 还差多少」

- **解决痛点**：话说出口前，最好知道这家已经付了多少、还差多少。现在催办抽屉多一行「合同已收 X / Y，还差 Z」，与台账/财务指令同一口径（`CONTRACT_RECEIVED` + `EFFECTIVE_AMOUNT`）。
- **顺手去重**：主查询补 `received`，原来「开票未收」兜底分支的那条单独查询删掉。
- **改动文件**：`ReceivableLedgerChaseRespVO`、`ChannelReceivableLedgerService.chaseDraft`、前端类型、`ReceivableLedgerChaseDrawer.vue`。
- **门禁**：`check-channel-services.sh` 绿（122，补合同额/已收/还差断言）；`ts:check` 0 报错。

---

### 2026-12-03 · 手机端暗色模式：待办与收件箱不再看不清

- **解决痛点**：H5 深色模式下确实有几个写死的浅色值（H5-8）：`.task-item__meta` 文字 `#7a8480`、`.lens` 边框与文字 `#dde2dc`/`#5a6661`、`.inbox-result .item` 分割线 `#f0f2f1`。卡片底色已是 `var(--sheet)`，但文字和边线在深底上几乎看不见，违反「暗色走变量映射」铁律。
- **修复**：全部改为 `var(--ink-2)` / `var(--rule)`，并保留浅色原值作为 fallback，浅色端视觉不变。
- **改动文件**：`web-admin/public/m/index.html`。
- **门禁**：`MOBILE_JS_OK`；`ts:check` 0 报错；`check-channel-services.sh` 绿（122 + 7）。

---

### 2026-12-03 · 手机切页签时标题和返回键跟着变（H5-16）

- **解决痛点**：切到「随手记」「我的任务」时，顶部还顶着上一页的标题，返回箭头也还在，点返回会回到莫名的位置，用户根本不知道自己在哪。根因是 `switchTab` 只换内容、从不重设标题。
- **修复**：`switchTab` 先按目标页设标题并收起返回键（`TAB_TITLES`），详情页仍由各自 `render` 打开返回；顺手删掉空函数 `saveChat`（H5-23）。
- **改动文件**：`web-admin/public/m/index.html`。
- **门禁**：`MOBILE_JS_OK`；`ts:check` 0 报错；`check-channel-services.sh` 绿（122 + 7）。

---

### 2026-12-03 · 清掉全站花哨符号与弥散阴影（W-43）

- **解决痛点**：`AGENTS.md` 一票否决「零花哨字符、零弥散阴影」，但仍有 3 处 ✓/✕ 和 4 处 `box-shadow` 漏网：合同「按年 ✓」、研发抽屉「✕ 关闭」、代码审查「✓ 无问题」、时间线卡片与模型预设卡 hover 阴影、分享页卡片阴影、助手输入框阴影过渡。
- **修复**：符号一律改文字（「按年合同 / 关闭 / 无问题」）；卡片悬停只变边框色；分享页改细边框；助手输入框保留焦点环（`0 0 0 3px`，非弥散）但去掉阴影过渡。
- **改动文件**：`ProjectContractPanel.vue`、`DevRepositoryDrawer.vue`、`DevChangeReview.vue`、`ProjectTimelinePanel.vue`、`aiprovider/index.vue`、`SharePublic.vue`、`ChannelAgentPanel.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（122 + 7）。

---

### 2026-12-03 · 「这周要催的钱」每行也能直接催办

- **解决痛点**：老板侧「这周要催的钱」只列金额、点了只能进商机；而这几行恰恰是最该马上催的单。现在卡单行（已签未收）行尾出现「催办」，直接开同一抽屉复制话术。
- **口径**：`stuckDeals` 补 `contract_id`（该商机最新已签本方合同），行金额仍是 `unpaidAmount`，未多算。
- **权限**：面板本身要 `channel:debt:query`，催办再走 `channel:receivable-plan:query` + 行级可见性；承诺行没有合同号，不显示按钮。
- **改动文件**：`ChannelDebtCollectionService`、`StuckDealRespVO`、`debt/index.ts` 类型、`dashboard/index.vue`。
- **门禁**：`check-channel-services.sh` 绿（123，新增「卡单带合同号」用例）；`ts:check` 0 报错。

---

### 2026-12-03 · 页面被缓存后，带新参数再进来也会落地（W-17）

- **解决痛点**：路由页签开启缓存后，从看板点「某渠道的还款承诺」进来只认第一次带上的 `?channel=`；同理从工作台点「我这边逾期未收」进回款台账只认第一次的 `?focus=`。再点别的渠道/别的筛选，页面还停在旧状态，用户以为点错了。
- **修复**：欠款页 watch `route.query.channel`、回款台账 watch `route.query.focus`，值变化时更新筛选并重新拉数；页签内手动切换且值未变时不触发（不重复请求）。
- **改动文件**：`debt/index.vue`、`receivableledger/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（123 + 7）。

---

### 2026-12-03 · 台账「卡了几天」下面补一行「从哪天算起」

- **解决痛点**：台账「天数」只给数字，看不出 37 天是从签约、开票还是到期算的，催款时说法站不住脚，也容易和对方各说各话。
- **现在**：「天数」列下方一行灰字「起算 2026-11-01」。同一行的 `stuckSince` 由后端按状态给出：逾期=最早到期日，开票未收=最早一张发票的开票日，签了未开票=签署日。
- **改动文件**：`ReceivableLedgerRespVO`（新增 `stuckSince`）、`ChannelReceivableLedgerService.vo`、前端类型、`receivableledger/index.vue`（列宽 90→130 + 副行）。
- **门禁**：`check-channel-services.sh` 绿（124，新增起算日断言）；`ts:check` 0 报错。

---

### 2026-12-03 · 催办抽屉不再出现孤单的「—」

- **解决痛点**：「开票未收」和「签了未开票」两种情形本来就没有具体期次，抽屉「对应期次」却显示一个孤零零的破折号，看起来像取数失败。
- **现在**：分别写「已开票未收」「整份合同未开票」，一眼知道这次催的是哪一类钱。
- **改动文件**：`ReceivableLedgerChaseDrawer.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（124 + 7）。

---

### 2026-12-03 · 还款承诺行写清「还剩几天 / 已经超几天」

- **解决痛点**：「这周要催的钱」里承诺行只写「承诺还款 + 日期」，得自己算今天是过了还是没到。催之前要先确认谁违约在先，这一句省掉心算。
- **现在**：副标题变成「承诺还款 · 还剩 3 天」/「承诺还款 · 今天到期」/「承诺还款 · 已超 5 天」。
- **改动文件**：`dashboard/index.vue`（`weekCollect`）。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（124 + 7）。

---

### 2026-12-03 · 台账能一键复制的不止逾期：开票未收、签了未开票也行

- **解决痛点**：上周只给「逾期」做了复制清单。商务常常要一次性催一批「签了还没开票」的单子，还是得逐行点。
- **现在**：切到「开票未收」或「签了未开票」筛选时，汇总区出现「复制开票未收清单（N 单）」/「复制签了未开票清单（N 单）」，金额列按该口径取数（开票未收 / 未开票额）。
- **权限**：同台账 `channel:receivable-plan:query` + 行级可见性，只读。
- **改动文件**：`receivableledger/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（124 + 7）。

---

### 2026-12-03 · 到账未核销时告诉你「这单还有几期可核」

- **解决痛点**：财务在「到账未核销」看到一笔钱挂着，不知道是「忘了核」还是「这单根本没排应收计划、核不进去」，只能点开项目翻。现在列表多一列「能核到哪」：有可核期次写「还有 N 期没收清」，没有写黄字「还没排应收计划」。
- **口径**：同商机下有效本方合同、未收清的应收计划条数（`PLAN_SETTLED`），与台账其他口径一致。
- **改动文件**：`ReceivableLedgerUnallocatedRespVO`、`ChannelReceivableLedgerService.unallocated`、前端类型、`receivableledger/index.vue`。
- **门禁**：`check-channel-services.sh` 绿（125，新增可核期次断言）；`ts:check` 0 报错。

---

### 2026-12-03 · 补发票号时先看清是谁的票

- **解决痛点**：「发票号待补」列表只有项目名与金额，导入老账时同名项目不止一份，凭项目名补票号很容易串到别家。
- **现在**：项目名下方一行灰字带渠道名与合同编号（「太仓电信 · 合同 C2025-018」），对着合同就能确认。
- **改动文件**：`ReceivableLedgerInvoiceNoRespVO`、`ChannelReceivableLedgerService.invoiceNoMissing`、前端类型、`receivableledger/index.vue`。
- **门禁**：`check-channel-services.sh` 绿（125 + 7）；`ts:check` 0 报错。

---

### 2026-12-03 · 催办抽屉里合同回款进度一眼看百分比

- **解决痛点**：抽屉只写「已收 10 万 / 合同 30 万」，要自己除。一句话里说「已收 33%，还差 20 万」更有说服力。
- **实现**：前端按 `receivedAmount / contractAmount` 计算（限制 0–100，合同额为 0 时显示 0，不出现 NaN）；不改后端口径。
- **改动文件**：`ReceivableLedgerChaseDrawer.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（125 + 7）。

---

### 2026-12-03 · 手机待办卡上直接看到要催多少钱

- **解决痛点**：手机「待办」里逾期回款只说「逾期回款 · 某项目」，看不出金额，得点开催办弹层才知道值不值得马上打。现在卡片副标题后面直接跟「13.5 万」。
- **口径**：复用第 16 轮后端已给的 `amount`（该期应收金额），只在有值时显示，其他类型不出现。
- **改动文件**：`ChannelMobileQueryService`（透传 `amount`）、`public/m/index.html`（`taskCard`）。
- **门禁**：`check-channel-services.sh` 绿（125 + 7）；`ts:check` 0 报错；`MOBILE_JS_OK`。

---

### 2026-12-03 · 工作台直接列出「最该先催的三单」

- **解决痛点**：「我这边逾期未收」只给总额，知道欠多少但不知道先打给谁。现在下方按逾期金额倒序列出前三单（渠道 + 卡了几天），行尾直接「催办」复制话术。
- **口径**：复用 `receivable-ledger/summary` 与 `list?focus=overdue`（与台账同一 `visibility`），只取前 3 条、只保留真正逾期的行。
- **权限**：`channel:receivable-plan:query`，只读。
- **改动文件**：`dashboard/index.vue`（`myLedger.top`、模板行 + 催办按钮）。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（125 + 7）。

---

### 2026-12-03 · 「这周要催的钱」说明还有几笔没列出来，复制清单也不漏

- **解决痛点**：面板只显示金额最大的 5 笔，但合计是全量，看的人会误以为「就这 5 笔」。另外「生成催款清单」原来只把显示的 5 笔粘进微信，却配上全量合计，两边对不上。
- **现在**：多出「另有 N 笔未列出（已计入合计）」一行；复制清单改用全量行，合计与明细一致。
- **同时核对**：B-27 指出的三处缺失索引（`channel_receivable_collection`、`channel_receivable_deduction`、`channel_invoice.red_of_invoice_id`）已在 `batch-f` 迁移中补齐，无需再补。
- **改动文件**：`dashboard/index.vue`（`weekCollect` 增 `all`/`moreCount`、模板提示行、复制用全量）。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（125 + 7）。

---

### 2026-12-03 · 详情页缺项提示从橙色横幅改成一行小字（W-29）

- **解决痛点**：项目详情顶部曾同时压着三条橙色警告条（缺成本价 / 缺约定价 / 缺欠款起算日），占掉近一屏，用户每次打开都被「警告色」吓一下，实际多数是历史老单的正常状态。
- **现在**：三条合成一行灰色小字「缺成本价 补齐 · 缺约定价 补齐」，点哪项补哪项；没有缺项时整行不渲染。警告色只留给真正需要人当心的事。
- **权限**：仍受 `canSecret` 约束；欠款起算日的「补齐」保留 `channel:opportunity:update`。
- **改动文件**：`OpportunityDetailDrawer.vue`（模板 + 新样式，删除无人使用的 `.opp-missing-alert`）。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（125 + 7）。

---

### 2026-12-03 · 手机商机详情「本方合同」一行直接看出已收几成

- **解决痛点**：手机上看商机金额，只有「本方合同 30 万 / 已回款 10 万」两行分开，要自己算回了多少。现在合同行后缀「已收 33%」，与桌面催办抽屉口径一致；同时保留「另有 N 份待签」。
- **口径**：`pct(receivedAmount, ownContractAmount)`，合同额为空或 0 时不显示（避免 NaN）。
- **改动文件**：`web-admin/public/m/index.html`。
- **门禁**：`MOBILE_JS_OK`；`ts:check` 0 报错；`check-channel-services.sh` 绿（125 + 7）。

---

### 2026-12-03 · 台账加一列「上次催」，一眼看出哪单被晾太久了

- **解决痛点**：逾期单子最怕「一直挂着但没人碰过」。台账原来只有「卡了几天」，看不出「上次催是几天前」，催没催过完全靠记性。
- **现在**：新增「上次催」列，取该商机最近一次催款日志或跟进的日期；`≥30 天` 标黄；从没催过显示「没催过」（数据库里的 1970 哨兵转成空，不会显示成两万天）。
- **改动文件**：`ReceivableLedgerRespVO`（`daysSinceLastTouch`）、`ChannelReceivableLedgerService`（`INNER` 增加 `last_touch`、映射哨兵处理）、前端类型、`receivableledger/index.vue`。
- **门禁**：`check-channel-services.sh` 绿（126，新增「从没催过 / 6 天前催过」断言）；`ts:check` 0 报错。

---

### 2026-12-03 · 催办前看到「上次催款是几天前」，且只说这一单

- **解决痛点**：催款前想知道上次到底催过没有，避免同一件事一天问两遍。原来抽屉里只有「上次承诺」，没有催款间隔。
- **同时修掉一个口径错误**：`daysSinceLastLog` 原来按**渠道**算，同渠道别的项目催过，也会被当成「这单催过」。现在改为按**这一单**（催款日志或跟进取最新），直客（无渠道）也能算。
- **权限**：催款记录是敏感账目，与「上次承诺」共用 `channel:debt:query` 闸门；没有该权限时这一行不出现。
- **改动文件**：`ChannelReceivableLedgerService.chaseDraft`、`ReceivableLedgerChaseDrawer.vue`（「上次催款」行）。
- **门禁**：`check-channel-services.sh` 绿（126，补「单商机 4 天前催过 / 无权限不带出」断言）；`ts:check` 0 报错。

---

### 2026-12-03 · 台账顶部直接显示「逾期最集中的几个渠道」，点一下筛过去

- **解决痛点**：逾期一多，财务看不出是散在几十家还是集中在两三个渠道。要逐个渠道点筛选试，很费劲。
- **现在**：汇总下方一行「逾期最多的渠道：太仓电信 12.3 万（4 份）· 吴江电信 5.1 万（2 份）」，点一下直接切到「逾期」筛选并定位该渠道，接着就能逐单催办或复制清单。
- **口径**：复用台账 `inner()`（含租户与 `visibility`），按 `SUM(overdue)` 取前 3 个渠道；没有逾期时整行不渲染。
- **改动文件**：`ReceivableLedgerSummaryRespVO`（`overdueByChannel`）、`ChannelReceivableLedgerService.summary`、前端类型、`receivableledger/index.vue`。
- **门禁**：`check-channel-services.sh` 绿（127，新增渠道分布断言）；`ts:check` 0 报错。

---

### 2026-12-03 · 台账「已开票 / 已收」列直接显示回收百分比

- **解决痛点**：这一列只有数字和一根细进度条，回收了几成要靠目测。
- **现在**：数字后面跟「回收 33%」，进度条保留。
- **改动文件**：`receivableledger/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（127 + 7）。

---

### 2026-12-03 · 「到账未核销」给出合计并可一键复制清单

- **解决痛点**：这页只有一行行的到账记录，周会要报「一共多少没收核」，只能自己逐行加。而且转发给同事时要手动抄。
- **现在**：列表上方一行「共 N 笔，未核销合计 X」，旁边「复制清单」，一次复制成「项目：到账 / 未核销（还没排应收计划）」的文本。
- **权限**：同台账 `channel:receivable-plan:query`，只读。
- **改动文件**：`receivableledger/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（127 + 7）。

---

### 2026-12-03 · 逾期里单独标出「90 天以上」那部分

- **解决痛点**：逾期 3 个月以上的账最容易被人下意识忽略，最后变成坏账。汇总只有一个逾期总数，看不出其中有多少是陈年老账。
- **现在**：汇总「逾期」下方一行灰字「其中 90 天以上 X」，没有就显示。
- **口径**：同一 `inner()`（含租户与 `visibility`）里，`earliest_due < 今天 − 90 天` 的逾期金额求和，与逾期总额同源，不会两套算法。
- **改动文件**：`ReceivableLedgerSummaryRespVO`（`overdueOver90`）、`ChannelReceivableLedgerService.summary`、前端类型、`receivableledger/index.vue`。
- **门禁**：`check-channel-services.sh` 绿（128，新增 120 天/20 天两组断言）；`ts:check` 0 报错。

---

### 2026-12-03 · 项目「收」面板的应收期次直接标出逾期天数，并补上已收

- **解决痛点**：在项目详情看应收计划，只知道「到期日 2026-09-01」，不知道已经拖了多久；「已开票」与「已收」也看不全，得切到台账。
- **现在**：到期日下方红字「逾期 37 天」（仅对有效且未收清的期次算，已收齐的历史期次不标红）；「已开票」列补上「已收」副行。
- **边界**：纯前端展示，不改任何金额口径；`deductedAmount`/`allocatedAmount` 由既有接口提供。
- **改动文件**：`ProjectReceivablePanel.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（128 + 7）。

---

### 2026-12-03 · 修复：逾期待办标题里的金额是「整期」而不是「还差多少」

- **真实口径错误**：第 16 轮给收款类待办标题加了金额，取的是 `channel_receivable_plan.amount`（整期应收）。一期分几次收款、或者已核销一部分时，标题会显示一整期，比实际欠款多，员工照这个数去催会被对方当面纠正。
- **修复**：改为 `p.amount − 已核销 − 已批准扣减`（即 `PLAN_SETTLED` 同口径），与台账「逾期」、催办抽屉的金额一致。
- **改动文件**：`ChannelReminderService`（`select` 的 `risk_amount`）。
- **门禁**：`check-channel-services.sh` 绿（128，断言改为「期次 500、已核销 100 → 标题 400」）；`ts:check` 0 报错。

---

### 2026-12-03 · 「开票未收」待办标题也带上金额

- **解决痛点**：逾期待办有金额（第 16 轮），「开票未收」却没有，列表里两条都要催的活，一条看得出值多少、一条看不出。
- **口径**：取该发票金额减去已红冲部分（与红冲作废口径一致），点开催办看到的也是这张票的数。
- **改动文件**：`ChannelReminderService`（`invoiced_not_received` 分支的 `select`）。
- **门禁**：`check-channel-services.sh` 绿（129，新增「开票 500 → 标题含 500」断言）；`ts:check` 0 报错。

---

### 2026-12-03 · 「验收了未开票」待办标题带上待开票金额

- **解决痛点**：三类开票/收款项的待办里，只有这一类没金额。验收已过、票还没开，恰恰是最该马上开的那笔。
- **口径**：本期应收减去本期已开票（`p.amount − PLAN_INVOICED`），与「验收了未开票」的触发条件同源，不会出现「条件满足但金额为 0」的自相矛盾。
- **改动文件**：`ChannelReminderService`（`accepted_not_invoiced` 分支 `select`）。
- **门禁**：`check-channel-services.sh` 绿（130，新增「应收 800、已开 300 → 标题 500」断言）；`ts:check` 0 报错。

---

### 2026-12-03 · 待办金额交给前端统一格式化（不再塞进标题字符串）

- **解决痛点**：前几轮把金额直接拼进后端标题，写成了「135000 元」，与全站「万元缩写 + 千分位」的展示规范不一致，标题也掺了数字，读起来费劲。
- **现在**：后端只设置 `amount` 字段，标题保持「逾期回款：首款」这类业务语义；前端在标题后单独渲染 `formatWan` 的金额（等宽数字、加粗），与看板其它金额一致。
- **单测同步**：三处断言由「标题含金额」改为「amount 正确、标题不含金额」，锁住新契约。
- **改动文件**：`ChannelReminderService`、前端 `api/channel/dashboard` 类型、`dashboard/index.vue`。
- **门禁**：`check-channel-services.sh` 绿（130 + 7）；`ts:check` 0 报错。

---

### 2026-12-03 · 催办抽屉给出精确到分的金额，对账不差钱

- **解决痛点**：抽屉「这次要催」只写万元缩写（如 13.5 万），跟客户核数时对不上分。财务需要能直接念出准确数字。
- **现在**：万元缩写后面跟括号精确金额「（135,000.00 元）」，两全其美。
- **改动文件**：`ReceivableLedgerChaseDrawer.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 手机确认到账前也先看清「本期还差多少」

- **解决痛点**：第 8 轮在桌面确认到账弹窗补了「本期还差 / 合同已收」，手机端漏了——财务在外面用手机核账时反而最容易点错。
- **现在**：手机弹层调用同一 `receiptContext`，显示「本期 X 还差 N｜合同 A · 已收 B」；开票弹层没有这些字段时自动不显示。
- **改动文件**：`web-admin/public/m/index.html`。
- **门禁**：`MOBILE_JS_OK`；`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 「今天要做的」每个分组头给出金额合计

- **解决痛点**：分组头只写「逾期回款 6」，看不出这 6 条一共多少钱、该不该今天优先处理。
- **现在**：有金额的分组写成「逾期回款 6 · 23.5 万」；没有金额的分组（如商机停滞）不加，不出现「0 万」。
- **口径**：组内 `amount` 求和，金额本身已按第 42/43/44/45 轮各类型统一口径。
- **改动文件**：`dashboard/index.vue`（`todoGroups` 增 `amount`、模板与样式）。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 催办抽屉「还差多少」也给到分

- **解决痛点**：第 46 轮把「这次要催」补到分了，但同一块的「还差」仍是万元缩写，报数时说三遍不同精度，容易被人抓住细节不放。
- **现在**：合同已收行写成「已收 10 万 / 合同 30 万（已收 33%）」+ 下一行「还差 200,000.00 元」；悬停还给出已收与合同的精确值。
- **改动文件**：`ReceivableLedgerChaseDrawer.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 手机催办弹层先给出「要催多少、拖了多久」

- **解决痛点**：手机点「催办」直接跳到话术框，开口前看不到金额和逾期天数，只能靠记或先回列表翻。
- **现在**：弹层标题下加一行摘要「要催 13.5 万 · 已逾期 23 天」，与桌面抽屉同一口径（`amount` / `overdueDays` / `kind`）。
- **改动文件**：`web-admin/public/m/index.html`。
- **门禁**：`MOBILE_JS_OK`；`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 超出范围的交付事项告诉现场下一步该做什么

- **解决痛点**：手机「我的任务」里遇到「超范围待拍板」，按钮被拿掉但没有任何说明，实施人员只能打电话问，或者干等。
- **现在**：这段下方多一行说明——「超出已确认范围，等项目经理拍板后才能继续；先拍照/写清原因发群里或记一条现场反馈」，并指向已有的「记现场反馈」按钮。
- **权限**：不改任何门禁逻辑，仅补文案（按钮仍不出现，不能绕过范围确认）。
- **改动文件**：`web-admin/public/m/index.html`。
- **门禁**：`MOBILE_JS_OK`；`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 补票号弹窗先摆出这张票的全部线索

- **解决痛点**：补票号时弹窗只有一个空输入框，导入老账时常要靠记忆判断是哪张票，容易补串。
- **现在**：弹窗顶部显示项目、渠道、合同编号、开票日期与金额，对照纸质票或截图就能确认。
- **改动文件**：`receivableledger/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 「发票号待补」给出合计并可一键复制；顺手修掉一个模板结构隐患

- **解决痛点**：导入老账后待补票号可能上百张，页面只有逐行列表，看不到张数与总额，转发给同事还要手抄。
- **现在**：列表上方一行「共 N 张票待补，合计 X」与「复制待补清单」，文本带渠道、合同号、开票日期。
- **顺手修 Bug**：第 39 轮在 `el-table v-if` 与 `el-table v-else-if` 之间插了一行合计 `div`，破坏了 `v-if/v-else-if` 的相邻关系，存在「到账未核销表格不渲染」的风险。现改为两个 `template v-if / v-else-if` 各自成块，结构明确。
- **改动文件**：`receivableledger/index.vue`。
- **门禁**：`ts:check` 0 报错；`vite build` 成功（验证模板结构）；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 对外分享页提示「快到期了」与「被看过几次」

- **解决痛点**：发给客户/渠道的只读链接，说不出还剩多久有效，也没人知道对方到底看没看。到期当天才发现对方没打开，往往已经耽误事。
- **现在**：有效期 48 小时内标黄「（即将到期）」；下方多一行「被查看 N 次」。
- **边界**：只展示后端已下发的字段，**没有**扩大对外的信息范围（回款/合同细节依旧不外露）。
- **改动文件**：`SharePublic.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 两个空列表不再是一张白纸

- **解决痛点**：切到「到账未核销」或「发票号待补」而恰好没有记录时，表格一片空白，看不出是「本来就没有」还是「没加载出来」。
- **现在**：分别写明「没有挂着没核销的到账。收到的钱都已核到应收期次上了」与「没有缺发票号的票。导入老账时没记票号的发票会出现在这里」。
- **改动文件**：`receivableledger/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 催款清单头部拆出「承诺到期 / 已签未收」两个小计

- **解决痛点**：复制出去的催款清单只有一个合计，群里看的人不知道里面是「还没到期的承诺」还是「已经到期该收的」，催的时候说不清轻重。
- **现在**：首行写成「合计 23.5 万（承诺到期 8.5 万 · 已签未收 15 万）」，构成一眼可见。
- **改动文件**：`dashboard/index.vue`（`copyCollectList`）。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 项目「收」面板催办后也能顺手记一笔

- **解决痛点**：第 15 轮给回款台账的催办加了「催完记一笔」，但从项目详情「收」面板点进来的催办没有这个入口——同一功能两处体验不一致。
- **现在**：详情页催办后点「催完，记一笔」，直接打开**同一期**的催收抽屉（`PlanCollectionDrawer`），带上该期次与商机，人确认后才落库。
- **改动文件**：`OpportunityDetailDrawer.vue`（`@log` 绑定、`chasePlan` 记录来源期次）。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 收款类待办点整行就催办，另有「看项目」不被挡住

- **解决痛点**：对逾期/开票未收这类待办，点整行原本是进项目详情，想催钱还要再找行尾按钮——两步。这类人点进来十有八九就是要催钱。
- **现在**：带合同号的收款待办点整行直接开催办抽屉；同时行尾保留「看项目」链接，需要看细节时不至于无路可走。非收款类待办维持原行为。
- **权限**：整行跳转仅在 `channel:receivable-plan:query` 下生效，否则仍走原详情路径。
- **改动文件**：`dashboard/index.vue`（`openOpportunity`、行内按钮）。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 「我这边开票未收」在只有这类账时也能看到

- **解决痛点**：这块卡片只在「逾期 > 0」时出现。实际有些时候没有逾期、但有开票未收——那正是最该去催的一类，卡片却整块消失。
- **现在**：逾期或开票未收任一有值就显示；标题与主数按当前主要矛盾切换（「逾期未收」/「开票未收」），说明行同时给出两类笔数，不再只列逾期笔数。
- **口径**：`summary.counts.overdue / invoiced_not_received`，与台账筛选条数一致。
- **改动文件**：`dashboard/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 手机催办摘要加一句「上次催是几天前」

- **解决痛点**：桌面催办抽屉第 36 轮已有「上次催款」，手机端漏了。在外面拿手机催最常见的就是重复打扰同一个客户。
- **现在**：摘要变成「要催 13.5 万 · 已逾期 23 天 · 上次催 6 天前」；今天催过则显示「今天已催过」。
- **权限**：`daysSinceLastLog` 在服务端受 `channel:debt:query` 闸门控制，没有权限时该段为空、摘要自动省略。
- **改动文件**：`web-admin/public/m/index.html`。
- **门禁**：`MOBILE_JS_OK`；`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 「这周要催的钱」里的还款承诺，行尾可直接记催款

- **解决痛点**：承诺到期行只有金额和日期，没有落笔的地方。催完想留痕，还得跳到欠款页重新找渠道。
- **现在**：承诺行尾多一个「记催款」，预填该渠道直接打开催款记录弹层，填完确认才落库。
- **权限**：按 `channel:debt:create` 显示，与欠款页「记催款」同一权限码；已合同口径的卡单行仍走「催办」。
- **改动文件**：`dashboard/index.vue`（`weekCollect` 带 `channelPartyId`、行尾按钮）。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 项目「收」面板标题旁一行看清「应收多少、收了多少、还差多少」

- **解决痛点**：看应收计划只能逐期看金额与已收，想知道整个项目收了多少，得自己心算加总。
- **现在**：标题右侧一行「合计 60 万 · 已收 35 万 · 未收 25 万」；全收齐则写「已收齐」。
- **口径**：只对有效（`status=active`）期次求和；已收 = 已核销 + 已批准扣减，与台账「已收」同义，不新增算法。
- **改动文件**：`ProjectReceivablePanel.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 商务主管与现场实施登录后也落到渠道工作台（W-25）

- **解决痛点**：`channelHome` 只认七个标准角色里的五个，`channel_sales_mgr`（商务主管）与 `channel_impl`（现场实施）登录后被丢到框架自带首页，看不到自己的待办和收款。
- **现在**：七个渠道角色都落到 `/channel/workbench`（研发仍在 `/dev-space/dev-repository`）。
- **改动文件**：`permission.ts`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 筛选某类待办为空时，别让人以为全清空了

- **解决痛点**：「今天要做的」里点某个类型筛选，恰好没有结果时也显示「没有要处理的事，安心推进」，会让人误以为今天全部清空，其实是筛掉了别的类型。
- **现在**：区分两种空——整体为空仍显示原文案；筛选后为空显示「这个类型眼下没有要处理的事」并给一个「看全部」的入口。
- **改动文件**：`dashboard/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 回款台账每行带出合同编号

- **解决痛点**：对账时要「对着合同找单」，台账里只有项目和渠道，没有合同编号，得点进项目再翻，或去合同页搜。
- **现在**：「项目 / 渠道」下方一行显示「太仓电信 · 合同 C2025-018」。
- **口径**：取 `channel_contract.code`，与催办草稿、待补票号列表一致。
- **改动文件**：`ReceivableLedgerRespVO`（`contractCode`）、`ChannelReceivableLedgerService`（`INNER` 带 `c.code`）、前端类型、`receivableledger/index.vue`。
- **门禁**：`check-channel-services.sh` 绿（130，补合同号断言）；`ts:check` 0 报错。

---

### 2026-12-03 · 台账复制的清单带上合同号、金额精确到分

- **解决痛点**：复制出去的清单只有「项目（渠道）：逾期 13.5 万」，群里对账时对方问「哪份合同、差多少钱」还得再查一遍；万元缩写也对不上账。
- **现在**：每行写成「某项目（太仓电信） 合同 C2025-018：逾期 135,000.00 元，卡 23 天」，合计也是精确金额。
- **改动文件**：`receivableledger/index.vue`（`copyFocusList`）。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 三张复制清单的金额口径统一到分

- **解决痛点**：第 66 轮把「逾期清单」改成了精确金额，但「到账未核销」「待补票号」两份清单还是万元缩写。同一个台账里发出去三段话，三种精度，群里核对容易打架。
- **现在**：三份清单（逾期 / 开票未收 / 签了未开票、到账未核销、待补票号）里的每一笔金额与合计都精确到分；屏幕上的表格仍保留万元缩写便于扫读。
- **改动文件**：`receivableledger/index.vue`（`copyUnallocated`、`copyInvoiceNoMissing`）。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 台账汇总的筛选项计数不再拉全表

- **解决痛点**：台账每次打开都会调一次 `summary()`，其中「到账未核销」「发票号待补」的条数是先把整份列表查出来再 `.size()`，还顺带算了每行的「能核到哪」子查询。数据一多，首屏就慢。
- **现在**：新增 `unallocatedCount()` / `invoiceNoMissingCount()`，用与列表**完全相同的过滤条件**只做 `COUNT(*)`；明细只在点进对应筛选时才查。
- **一致性**：单测断言「汇总计数 == 列表长度」，防止两条 SQL 走偏。
- **改动文件**：`ChannelReceivableLedgerService`。
- **门禁**：`check-channel-services.sh` 绿（130）；`ts:check` 0 报错。

---

### 2026-12-03 · 手机「跑单」视角只显示商务待办（H5-12）

- **解决痛点**：一人多职时有「全部 / 跑单 / 交付 / 核账」四个视角，但「跑单」和「全部」完全一样，点进去仍混着里程碑、开票、应付——商务同事得自己在一堆交付事项里找自己的活。
- **现在**：三个视角各自按待办类型过滤（跑单=商机/跟进/方案/报价/签约/年费等；交付=里程碑/交付事项/验收/研发/评审；核账=应收/开票/到账/扣减/应付/催款/欠款），「全部」才看全量。
- **改动文件**：`web-admin/public/m/index.html`。
- **门禁**：`MOBILE_JS_OK`；`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 手机视角过滤后提示「另有 N 条其他职能待办」

- **解决痛点**：第 69 轮让视角各自过滤后，兼职员工切到「跑单」就看不到交付和核账的活，容易以为事情都清完了。
- **现在**：视角过滤掉其它职能的待办时，分组底部补一行「另有 N 条其他职能的待办，切到「全部」查看」；「全部」视角不显示该行。
- **改动文件**：`web-admin/public/m/index.html`（`hiddenTasksHint`）。
- **门禁**：`MOBILE_JS_OK`；`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 「全部」待办里每条都标出属于哪一类

- **解决痛点**：分组看的时候类型在分组头，但切到「全部」后各类型混排，行上只有项目名 + 金额，看不出这条是「逾期回款」还是「开票未收」——下一步该干什么只能靠猜。
- **现在**：非筛选视图下，行内补一个灰色小标签显示类型（如「逾期回款」「签了未开票」）；已筛选到某一类型时不重复显示。
- **改动文件**：`dashboard/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 台账「签了未开票」对没有开票权限的商务给出「通知开票」

- **解决痛点**：台账里「该开票」的行只给了一个「开票」按钮，但它要 `channel:invoice:create`。只有指令权限的商务点下去就是 403——按钮在那儿，点了却报无权限，等于死胡同。
- **现在**：有开票权限显示「开票」；没有但有 `channel:finance:instruction:create` 显示「通知开票」，确认后发一条开票指令到财务指令池（带幂等键），由财务处理；两者都没有则退回「查看」。
- **顺手修类型**：`InstructionCreateRequest` 缺 `requestKey` 声明，补上后连点/重试不会生成重复指令。
- **改动文件**：`receivableledger/index.vue`、`api/channel/financeinstruction/index.ts`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 台账「登记到账」同样按权限降级为「请查到账」

- **解决痛点**：第 72 轮修了「开票」的死按钮，紧邻的「登记到账」是同一个毛病：它要 `channel:receipt:create`，只有指令权限的商务点下去照样 403。
- **现在**：有到账权限显示「登记到账」；没有但有 `channel:finance:instruction:create` 显示「请查到账」，确认后发一条查账指令（金额取逾期或开票未收，带幂等键）；两者都没有退回「查看」。
- **改动文件**：`receivableledger/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 补齐台账里两处按钮的权限门，逐行权限收口

- **解决痛点**：「填发票号」调的是要 `channel:invoice:update` 的接口，但按钮对谁都显示，没权限的人填完点确定才报错——白填一遍。另「催办」之前没挂 `v-hasPermi`，与全站做法不一致。
- **现在**：没开票权限时这一格显示「需开票权限」而不是可点按钮；「催办」补上 `channel:receivable-plan:query` 的 `v-hasPermi`。
- **改动文件**：`receivableledger/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 手机核账页提醒「还有几笔到账没核销」

- **解决痛点**：财务在外面只看到「待处理指令」，而到账挂着没核销是另一类活，手机上完全看不到，回办公室才发现钱对不上账。
- **现在**：核账页顶部提示「另有 N 笔到账还没核销，合计 X，到电脑端回款台账「到账未核销」里处理」；没有时不出，接口失败静默跳过，不影响主列表。
- **权限**：沿用 `channel:receivable-plan:query`，与台账同口径。
- **改动文件**：`web-admin/public/m/index.html`。
- **门禁**：`MOBILE_JS_OK`；`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 手机「待我拍板」标出每条等了几天

- **解决痛点**：总控在外时，平账扣减申请只显示项目和金额，看不出是刚提交的还是已经压了一周；列表又长，老单容易被跳过。
- **现在**：每行附「今天提交 / N 天前提交」，满 3 天写「已等 N 天」，一眼看到最该先拍的那条。
- **改动文件**：`web-admin/public/m/index.html`（`pendingAge`）。
- **门禁**：`MOBILE_JS_OK`；`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 手机推进交付事项后给一句明确反馈

- **解决痛点**：现场点「开始处理 / 提请验证 / 已完成」后列表直接重绘，没有任何回话；网络慢时完全不确定点上没有，容易连点。
- **现在**：分别提示「已标记为处理中」「已提请验证，等待确认」「已标记完成」，配合既有的防重复提交（`taskBusy`）不再重复推。
- **改动文件**：`web-admin/public/m/index.html`。
- **门禁**：`MOBILE_JS_OK`；`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 手机首页「逾期未收」那一格点得动了

- **解决痛点**：首页「我负责的已签合同」里「逾期未收」标红，但点它没反应——看到红数字却不知道去哪查。这是首页上最该能点的一格。
- **现在**：逾期金额 > 0 且账号有核账能力时，这一格可点，直接切到「核账」页；没有核账能力的人不绑定点击，避免点进空页。
- **改动文件**：`web-admin/public/m/index.html`。
- **门禁**：`MOBILE_JS_OK`；`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 手机顺延待办时直接看到「顺延到哪天」

- **解决痛点**：顺延弹层只写「明天 / 三天后 / 下周一」，用户不知道自己点的到底是几号；顺延完也只回一句「已顺延」，事后想核对还得翻日历。
- **现在**：选项文案带日期（如「三天后（12-06）」），完成后 toast「已顺延到 12-06」；前端算法与后端 `1d / 3d / next_mon`（周一顺延到下周一同为 7 天）保持一致。
- **改动文件**：`web-admin/public/m/index.html`（`postponeDate`）。
- **门禁**：`MOBILE_JS_OK`；`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · Safari 上日期范围默认值不再是 Invalid Date（W-34）

- **解决痛点**：全站 66 个日期范围选择器都写 `new Date('1 00:00:00')` 作为默认起止时刻。Safari 不认这种格式，得到 Invalid Date，日期范围默认值失效——用户在 Mac/iPhone 上选日期范围会出错而不知道怎么修。
- **现在**：统一改为本地时间构造 `new Date(1970, 0, 1, 0, 0, 0)` / `(…, 23, 59, 59)`，语义仍是「任意一天的 00:00:00 / 23:59:59」，所有浏览器一致。
- **改动文件**：65 个 `channel/*` 页面 + 1 个 `infra/job/logger` 页面，共 134 处。
- **门禁**：`ts:check` 0 报错；`vite build` 成功；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 「到账未核销」标出每笔压了几天

- **解决痛点**：这一页只显示到账时间，财务得自己算哪笔压得最久；余额大的不一定最该先处理，压得久的往往是忘了核的。
- **现在**：到账时间下方一行「今天 / N 天前」，与「未核销」金额一起判断优先级。
- **改动文件**：`receivableledger/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 「这周要催的钱」为空时说明什么会进这张单

- **解决痛点**：面板只写「这周没有要催的。」，新人看不出是什么条件下才会有单子，容易以为功能坏了。
- **现在**：空态补一句「有「还款承诺快到期」或「签了还没收完」的单子会出现在这里」。
- **改动文件**：`dashboard/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 对外清单合计改用「按分累加」，不再有 0.01 偏差

- **解决痛点**：台账三份复制清单的合计是 `reduce((a,b)=>a+Number(x),0)` 直接浮点相加，几十笔带小数的金额累积下来可能比逐笔相加多/少 0.01，发出去对账就被对方挑出来。
- **现在**：新增 `sumAmounts()`（先乘 100 转整数再除回），台账的逾期清单、到账未核销、待补票号三处合计统一用它。
- **改动文件**：`useChannelFormat.ts`（新增工具）、`receivableledger/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 工作台两处金额合计也改为按分累加

- **解决痛点**：第 48 轮的分组合计与第 56 轮的催款清单合计仍是浮点直接相加，与台账清单口径不一致——同一批数在不同页面可能出现 0.01 的差异。
- **现在**：`todoGroups` 的分组金额合计、`weekCollect` 的催款清单合计统一走 `sumAmounts`，与第 83 轮的台账清单一致。
- **改动文件**：`dashboard/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 合并页手动切页签时同步地址栏，列设置不再互相覆盖（W-2 收尾）

- **解决痛点**：第 2 轮把列设置的存储键改成「路由 + 页签」，但那个页签取的是 `route.query.tab`。用户**手动点页签**时 query 不会变，于是「应收计划 / 到账流水 / 核销记录」三个页签仍然共用一份列设置——修了一半。
- **现在**：`MergedTabsPage` 在 `tab-change` 时 `router.replace` 同步 `?tab=`，存储键随页签变化，各页签的列显隐真正独立；`?tab=` 直达（全局搜索、旧链接）行为不变。
- **改动文件**：`components/MergedTabsPage.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 手机输入框随内容长高，长句子不再只能看一行（H5-18）

- **解决痛点**：手机助手/随手记的输入框固定一行高，写一段长记录时只能左右滚动，看不全自己写了什么。
- **现在**：输入时自动增高，最多 5 行（超出后内部滚动），发送后收回 1 行；Enter 仍直接发送，Shift+Enter 换行。
- **改动文件**：`web-admin/public/m/index.html`。
- **门禁**：`MOBILE_JS_OK`；`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 手机时间跨年带年份（H5-21）

- **解决痛点**：手机端时间只显示「12月28日 10:30」，去年的记录和今年的看起来一模一样。老账集中在年初对账时，很容易把去年那笔当成今年的。
- **现在**：`fmtTime` 遇跨年改为「2025-12-28 10:30」，同年仍用「12月28日 10:30」，今天仍显示「今天 10:30」。
- **改动文件**：`web-admin/public/m/index.html`。
- **门禁**：`MOBILE_JS_OK`；`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 手机「添加到主屏幕」用上真正的图标（H5-9）

- **解决痛点**：`manifest.webmanifest` 把一张 128×128 的 GIF 同时声明成 192 与 512 图标，手机加到主屏幕后图标糊成一团；iPhone 更没有 `apple-touch-icon`，只能拿页面截图凑数。
- **现在**：用原 logo 生成真正的 `icon-192.png`、`icon-512.png`（512 另标 `maskable`）与 `apple-touch-icon.png`（180），manifest 与 HTML 均已指向。
- **改动文件**：`web-admin/public/m/manifest.webmanifest`、`web-admin/public/m/index.html`、新增 3 个 PNG。
- **门禁**：`MOBILE_JS_OK`；manifest JSON 校验通过；`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 手机「存进收件箱」真的会入库了（H5-19）

- **解决痛点**：这个按钮点下去只弹一句「已存进待确认收件箱」然后清空输入框——实际上什么都没提交入库，用户以为存好了，回头在电脑端找不到。
- **现在**：有 `channel:inbox:adopt` 权限时直接调 `adopt` 入库并提示「已入库」；没有权限时如实提示「已存进待确认收件箱，稍后在电脑端勾选入库（原因）」。按钮期间禁用防连点。
- **改动文件**：`web-admin/public/m/index.html`。
- **门禁**：`MOBILE_JS_OK`；`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 收件箱拆出多张卡时，用户写的标题不再被丢掉（H5-20）

- **解决痛点**：一段聊天记录被 AI 拆成多张卡时，「确认入库」弹层里用户写下的标题会被完全忽略，入库后找不到那条自己整理过的说法。
- **现在**：多卡时把用户标题作为一条跟进卡插到最前（内容保留 AI 给的原文标题），其余卡片原样入库；单卡仍沿用原来的「替换标题」行为。
- **改动文件**：`web-admin/public/m/index.html`（`adoptInbox`）。
- **门禁**：`MOBILE_JS_OK`；`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 手机收件箱：别人的条目不再摆一个点了报错的「忽略」（H5-20）

- **解决痛点**：后端「忽略」只允许投递本人（总控不受限），但手机列表对每条都显示「忽略」，点别人的条目就是一句报错。
- **现在**：列表按 `submitter_user_id` 判断，只有自己投递的才出现「忽略」，别人的位置写「他人投递」；顺带在 bootstrap 里保存 `userId` 供这类判断使用。
- **改动文件**：`web-admin/public/m/index.html`。
- **门禁**：`MOBILE_JS_OK`；`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 手机弹层能被读屏识别、Esc 能关，toast 会念出来（H5-22）

- **解决痛点**：弹层只是普通 `div`，读屏软件不知道这是个对话框；键盘用户按 Esc 关不掉；操作结果的 toast 对读屏完全静默。
- **现在**：所有底部弹层统一经 `bindSheetA11y` 打上 `role="dialog"` / `aria-modal`，并支持 Esc 关闭（关闭时自动解绑监听，不会累积）；toast 带上 `role="status"` / `aria-live="polite"`。
- **改动文件**：`web-admin/public/m/index.html`。
- **门禁**：`MOBILE_JS_OK`；`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 手机网络异常不再甩一句「Failed to fetch」（H5-10）

- **解决痛点**：断网或服务不可用时，`fetch` 直接抛 `TypeError: Failed to fetch`，原样显示给一线用户，既看不懂也不知道该怎么办。
- **现在**：`api()` 与对话流 `readStream()` 都把网络层异常翻成人话——「手机好像断网了，连上网后再试」或「连不上服务器，请稍后重试」；用户主动中止（AbortError）仍然原样抛出，交由上层忽略，不会误报成网络故障。
- **改动文件**：`web-admin/public/m/index.html`。
- **门禁**：`MOBILE_JS_OK`；`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 退出登录时把聊天与随手记的草稿也清掉（H5-5 收尾）

- **解决痛点**：退出后账号信息已经清掉，但助手输入框里没发出去的话、随手记里粘了一半的聊天记录还在。下一个人在同一台手机上登录就能看到上一个人的对话内容。
- **现在**：`logout` 时一并清空助手输入框（连同自动增高留下的行高）、随手记输入与拆解结果面板，并重置 `identity.userId` / `extraTabs`。
- **改动文件**：`web-admin/public/m/index.html`。
- **门禁**：`MOBILE_JS_OK`；`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 手机待办的完成/顺延改为按指纹定位，不再可能点错单（H5-14）

- **解决痛点**：卡片按钮只带 `id` 与 `kind`，而部分风险类型的 `id` 是后端兜底值（没有目标记录时用商机号），同一商机下两条待办可能撞成同一个 id——点「完成」有概率把另一条给关了。
- **现在**：按钮额外携带 `fingerprint`，`bindTaskButtons` 优先按指纹匹配，匹配不到才回落到 `id + kind`。
- **改动文件**：`web-admin/public/m/index.html`。
- **门禁**：`MOBILE_JS_OK`；`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 「记一笔」入口只给真正能记的人看

- **解决痛点**：工作台顶部那条「记一笔」对所有角色都显示。纯现场实施这类既没有收件箱投递权、也没有助手权限的人点进去是个空抽屉，容易以为系统坏了。
- **现在**：只有具备 `channel:inbox:create` 或 `channel:assistant:query` 之一时才渲染这条入口。
- **权限**：不放松任何校验，只是把入口显隐与真实能力对齐。
- **改动文件**：`dashboard/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 报价下拉里的结算价改按万元显示（W-21）

- **解决痛点**：报价标签直接拼原始金额（如「v3 · 结算350000」），和全站「35 万」的写法不一致，长数字还容易看错位。
- **现在**：走 `formatWan`，空值显示「未知」，与其它金额展示统一。
- **改动文件**：`components/useChannelNames.ts`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 「未来 3 个月要收的钱」说清它是趋势估算

- **解决痛点**：面板写「按把握度加权」，多数人不知道「把握度」怎么来的，容易把折算后的数当成确定的应收去安排付款。
- **现在**：改成「按承诺兑现情况折算，看趋势用，不当确定金额」，与它的实际算法一致（应收计划 + 渠道承诺按兑现加权）。
- **改动文件**：`dashboard/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 手机登录失败时不再是笼统的「网络错误」

- **解决痛点**：登录页的异常一律显示「网络错误」，用户不知道是自己手机断网、还是服务器在维护，也没法判断要不要重试。
- **现在**：与第 93 轮 `api()` 同口径——离线写「手机好像断网了，连上网后再登录」，其余写「连不上服务器，请稍后再试」。
- **改动文件**：`web-admin/public/m/index.html`。
- **门禁**：`MOBILE_JS_OK`；`ts:check` 0 报错；`check-channel-services.sh` 绿（130 + 7）。

---

### 2026-12-03 · 修正：90 天以上逾期按「期次」算，不再用合同最早到期日（第 100 轮收口）

- **真实口径错误**：第 40 轮引入的 `overdue_90` 用 `earliest_due`（合同最早的到期日）判断整个合同的逾期是否满 90 天。同一合同里既有 4 个月前的首款、又有上周刚到期的初验款时，刚到期那笔会被一起算成「老账」，把金额报大。
- **修复**：改为按应收期次逐条判断——只累加「到期日早于 90 天前且未收清」的期次余额，与「逾期总额」同源同租户同可见性。
- **新增自洽断言**：`ledgerSummaryNumbersAreSelfConsistent` 一次校验四件事——逾期条数与明细一致、逾期总额等于明细逐行之和、90 天以上不超过逾期总额且等于最早那期、渠道分布合计等于逾期总额、两个筛选项条数与 COUNT 方法一致。
- **改动文件**：`ChannelReceivableLedgerService.summary`、`ChannelBusinessMysqlTest`。
- **门禁**：`check-channel-services.sh` 绿（131）；`ts:check` 0 报错。

---

### 2026-12-04 · 台账加「只看从没催过」开关

- **解决痛点**：台账「上次催」列能看出谁被晾久了，但没法筛。财务问「这个月哪些逾期单一次都没催过」，只能一页页翻。
- **现在**：筛选区多一个「只看从没催过」勾选，勾上后只留「既没有催款日志、也没有跟进记录」的单；与 `focus`、渠道、关键字可叠加。
- **口径**：`NOT EXISTS (channel_collection_log) AND NOT EXISTS (channel_follow_up)`，按 `t.opportunity_id` 关联、带租户；行级可见性仍由 `inner()` 保证。
- **改动文件**：`ReceivableLedgerPageReqVO`、`ChannelReceivableLedgerService.list`、前端类型、`receivableledger/index.vue`。
- **门禁**：`check-channel-services.sh` 绿（132，新增「从没催过 → 有跟进后不再命中 → 去掉开关后恢复」三段断言）；`ts:check` 0 报错。

---

### 2026-12-04 · 复制出去的清单里带上「上次催是几天前」

- **解决痛点**：群里发一份逾期清单，对方只看得到金额和卡了几天，看不出这边到底催没催过、催得多不多。
- **现在**：每行补「，上次催 N 天前」；没有 `channel:debt:query` 的人拿不到这一列，此时不写（避免把「看不到」说成「从没催过」）。
- **改动文件**：`receivableledger/index.vue`。
- **门禁**：`check-channel-services.sh` 绿（132 + 7）；`ts:check` 0 报错。

---

### 2026-12-04 · 工作台「最该先催的三单」带上催款间隔

- **解决痛点**：三单只显示金额和卡了几天，看不出这一单最近有没有人碰过——金额大但刚催过的，和金额小但没人管的，优先级完全不同。
- **现在**：每行补「上次催 N 天前」；没有 `channel:debt:query` 的人拿不到该字段，此时不写，避免误报「从没催过」。
- **改动文件**：`dashboard/index.vue`。
- **门禁**：`check-channel-services.sh` 绿（132 + 7）；`ts:check` 0 报错。

---

### 2026-12-04 · 催办打不开时把真实原因说出来，不再只留一句「请稍后再试」

- **解决痛点**：抽屉生成话术失败时统一提示「生成催办话术失败，请稍后再试」并留一个空抽屉。实际上多数是业务原因（这一单没有已签合同 / 没有要催的金额 / 无权查看），用户反复点也无解。
- **现在**：把后端给的原因原样提示，并直接关掉抽屉；框架的通用报错（带 status code / Network Error / timeout）不展示，仍用兜底文案。
- **改动文件**：`ReceivableLedgerChaseDrawer.vue`。
- **门禁**：`check-channel-services.sh` 绿（132 + 7）；`ts:check` 0 报错。

---

### 2026-12-04 · 手机隔天点开自动刷新，首页不停在昨天

- **解决痛点**：手机端常驻后台、隔天点开是常态。原来页面不会因为跨天而刷新，「今日」日期、逾期待办、今日要跟进都停在打开那天，容易按旧数据判断。
- **现在**：监听 `visibilitychange`，回到前台且日期变化时重拉当前主标签页；正在看详情页（`state.stack` 非空）时不打断，避免把用户正在编辑的内容冲掉。
- **改动文件**：`web-admin/public/m/index.html`。
- **门禁**：`MOBILE_JS_OK`；`check-channel-services.sh` 绿（132 + 7）；`ts:check` 0 报错。

---

### 2026-12-04 · 勾了「只看从没催过」再复制清单，复制出来的也只剩这些

- **解决痛点**：第 101 轮加了筛选，但「复制清单」没带这个条件——屏幕上只剩 3 条，复制出去还是几十条全量，发到群里就会被人问「这些不是都催过了吗」。
- **现在**：复制清单沿用当前筛选，`neverTouched` 一起传给接口，屏幕与文本口径完全一致。
- **改动文件**：`receivableledger/index.vue`。
- **门禁**：`check-channel-services.sh` 绿（132 + 7）；`ts:check` 0 报错。

---

### 2026-12-04 · 勾上「只看从没催过」后直接看到还剩几条

- **解决痛点**：勾上筛选后只看得到表格，不知道这一勾筛掉了多少、还剩多少，判断不了这两天到底有没有漏催的单。
- **现在**：勾选状态在标签旁显示「（N）」，N 即当前筛选下的总条数。
- **改动文件**：`receivableledger/index.vue`。
- **门禁**：`check-channel-services.sh` 绿（132 + 7）；`ts:check` 0 报错。

---

### 2026-12-04 · 从工作台一键落到「逾期 + 只看从没催过」

- **解决痛点**：工作台能看到逾期总额和三单，但「有哪几单一次都没催过」还得进台账再勾一次。从发现到动手之间隔了两步。
- **现在**：卡片下方多一个「只看从没催过的 ›」，点开发往台账并自动带 `focus=overdue&neverTouched=1`；台账侧把 `neverTouched` 纳入路由监听，反复从工作台点进来也会更新。
- **改动文件**：`dashboard/index.vue`、`receivableledger/index.vue`。
- **门禁**：`check-channel-services.sh` 绿（132 + 7）；`ts:check` 0 报错；`vite build` 成功。

---

### 2026-12-04 · 修复：点「重置」后「只看从没催过」还勾着

- **真实 Bug**：第 101 轮加了这个勾选框，但 `resetQuery` 只复位了渠道、关键字和筛选类型。用户点「重置」后看到行数依然很少，以为数据丢了，其实是被那个勾还限制着。
- **修复**：`resetQuery` 一并复位 `neverTouched`；另外切到「到账未核销 / 发票号待补」这类记录列表时自动取消勾选（那两页不走台账筛选，勾着也没意义）。
- **改动文件**：`receivableledger/index.vue`。
- **门禁**：`check-channel-services.sh` 绿（132 + 7）；`ts:check` 0 报错。

---

### 2026-12-04 · 「只看从没催过」的租户条件改走参数绑定

- **解决痛点**：第 101 轮为了少写两个参数，把租户号直接拼进 SQL 字符串。虽然它来自服务端上下文、当前没有注入面，但这种写法一旦被后人照抄到别的字段就会出问题。
- **现在**：两个 `NOT EXISTS` 的 `tenant_id` 改为 `?` 绑定；计数与分页两次查询共用同一组参数（`countArgs` → `pageArgs`），顺序上 `inner()` 的参数在前、`where` 的参数在后。
- **改动文件**：`ChannelReceivableLedgerService.list`。
- **门禁**：`check-channel-services.sh` 绿（132，含「从未催过」三段断言）；`ts:check` 0 报错。

---

### 2026-12-04 · 财务确认到账时，付款方只有一家就自动带出来

- **解决痛点**：确认到账弹窗里付款方默认是空的，而它是必填项。多数商机只有一家付款方，财务每次都要点一下、找一下。
- **现在**：打开弹窗时按「商机 + 付款方角色」查一次，只有一家就直接选中；多家或查询失败仍由人工选择，不影响提交。
- **改动文件**：`FinanceInstructionPool.vue`。
- **门禁**：`check-channel-services.sh` 绿（132 + 7）；`ts:check` 0 报错。

---

### 2026-12-04 · 台账当前筛选可导出 CSV，月末对账直接进 Excel

- **解决痛点**：复制出来的清单适合发群，但财务月末对账要逐笔核、加公式、留档，文字版不够用；台账本身没有导出。
- **现在**：筛选区「复制清单」旁多一个「导出表格」，按当前筛选（含渠道、关键字、「只看从没催过」）导出 CSV：项目、渠道、合同编号、合同额、已收、本期金额、起算日、上次催（天前）；带 BOM，Excel 双击打开中文不乱码。
- **边界**：只导当前权限可见的数据（接口本身带 `visibility`），不新增后端接口、不扩大数据面。
- **改动文件**：`receivableledger/index.vue`。
- **门禁**：`check-channel-services.sh` 绿（132 + 7）；`ts:check` 0 报错；`vite build` 成功。

---

### 2026-12-04 · 「到账未核销」「待补票号」也能导出表格，CSV 逻辑收成一个工具

- **解决痛点**：第 112 轮只给主台账做了导出，财务月末核这两类还是得手抄；而三处各写一份 Blob/BOM 逻辑，后续一改就漏。
- **现在**：抽出 `useChannelCsv.ts` 的 `downloadCsv(filename, header, rows)`（统一转义 + BOM），主台账、到账未核销、待补票号三处共用；后两处各加「导出表格」按钮，字段按各自语义给出。
- **改动文件**：新增 `components/useChannelCsv.ts`、`receivableledger/index.vue`。
- **门禁**：`check-channel-services.sh` 绿（132 + 7）；`ts:check` 0 报错；`vite build` 成功。

---

### 2026-12-04 · 导出/复制到上限时明确告知，不再静默截断

- **解决痛点**：导出与复制都按固定条数（导出 200、复制 200）取数，单量超过时静默只给了前面一部分。财务拿这份表对账，少掉的那些永远发现不了。
- **现在**：导出上限提到 1000，并在 `total > 上限` 时提示「总数超过 1000，本次只导出前 1000 笔；请先按渠道或关键字缩小范围」；复制清单的抬头写明「（仅前 200 笔，实际 N 笔）」。
- **改动文件**：`receivableledger/index.vue`。
- **门禁**：`check-channel-services.sh` 绿（132 + 7）；`ts:check` 0 报错。

---

### 2026-12-04 · 给「只看从没催过」补上组合筛选的回归断言

- **为什么做**：这个筛选是直接拼进 `where` 的字符串条件，最怕和「渠道」「关键字」叠加时互相踩——单独能用、一叠加就串。之前只有单条件断言。
- **现在**：新增断言覆盖四种组合：不限渠道命中 1 单、限定到「全部催过」的渠道时应为 0、叠加关键字应为 0、关掉该开关后关键字能查回 1 单。
- **改动文件**：`ChannelBusinessMysqlTest`（仅测试，无业务代码改动）。
- **门禁**：`check-channel-services.sh` 绿（133）。

---

### 2026-12-04 · 项目「收」面板默认只显示还在收的期次

- **解决痛点**：应收计划里被取消的期次和有效期次混在一起，PM 打开要一条条看状态才分得清「这笔还要不要收」；标题上的数字也把已取消的算了进去。
- **现在**：默认只列有效期次，标题显示有效期次数；有已取消的时给「另有 N 条已取消 / 收起已取消」切换；合计与未收仍只按有效期次算（与之前一致）。
- **改动文件**：`ProjectReceivablePanel.vue`。
- **门禁**：`check-channel-services.sh` 绿（133 + 7）；`ts:check` 0 报错；`vite build` 成功。

---

### 2026-12-04 · 台账「天数」列头写清从哪天算起

- **解决痛点**：「天数」在不同状态下的起算点不同（逾期=最早到期日、开票未收=最早一张发票的日期、签了未开票=合同签署日），列头只写「天数」，和对方对账时各说各的。
- **现在**：列头加虚线下划线，悬停给出三条口径；页面不做任何额外占位。
- **改动文件**：`receivableledger/index.vue`。
- **门禁**：`check-channel-services.sh` 绿（133 + 7）；`ts:check` 0 报错；`vite build` 成功。

---

### 2026-12-04 · 权限码守卫进回归脚本：前端用到的必须库里都有

- **解决痛点**：AGENTS.md 要求「只用库里真实存在的权限码」，但靠人工比对 167 个码必然漏。漏掉的表现是按钮永远不显示、或永远 403，只有真实角色登录后才暴露。
- **现在**：新增 `backend/script/check-channel-permissions.sh`，比对「前端单引号里的 `channel:*`」与「`backend/sql/mysql/*.sql` 中定义的权限码」，有缺失直接列出来并以非 0 退出；已挂进 `check-channel-services.sh`，每次跑门禁都会执行。
- **现状**：167 个前端权限码全部有定义（0 缺失）。
- **改动文件**：新增 `check-channel-permissions.sh`、`check-channel-services.sh`（一行挂载）。
- **门禁**：`check-channel-services.sh` 绿（权限码检查通过 + 133 + 7）。

---

### 2026-12-04 · 台账空态分两种：真没数据 / 都已经催过

- **解决痛点**：勾上「只看从没催过」而恰好一单都没漏催时，表格一片空白，看不出是「都催过了」还是「筛错了」。从工作台点进来的人尤其容易以为跳转失败。
- **现在**：勾选状态下空表写「这些条件下每一单都催过了」并给「看全部」；未勾选时写「当前筛选没有合同。换个筛选或清空关键字试试」。
- **改动文件**：`receivableledger/index.vue`。
- **门禁**：权限码检查通过 + `check-channel-services.sh` 绿（133 + 7）；`ts:check` 0 报错；`vite build` 成功。

---

### 2026-12-04 · 修复：台账导出失败时「点了没反应」

- **真实 Bug**：第 112 轮加的「导出表格」只有 `try/finally`、没有 `catch`。接口一失败就抛未捕获异常，用户看到的是按钮转一圈后什么都没发生，只能反复点。
- **修复**：补上 `catch`，把错误信息提示出来，兜底文案「导出失败，请稍后再试」；`copying` 仍在 `finally` 复位，按钮不会卡在 loading。
- **改动文件**：`receivableledger/index.vue`。
- **门禁**：权限码检查通过 + `check-channel-services.sh` 绿（133 + 7）；`ts:check` 0 报错。

---

### 2026-12-04 · 台账复制清单带上渠道对接人和电话

- **解决痛点**：批量发出去的清单只写项目和金额，对方一看不知道是找他们哪位；发之前还得去渠道页翻对接人。
- **现在**：台账每行带出渠道**主联系人**姓名与电话（没有就空），复制清单时写成「某项目 合同 C2025-018 对接 李总(13900002222)：逾期 …」。
- **口径**：取 `channel_party_contact` 中 `is_primary` 优先的第一条，带租户；无联系人时不写。
- **改动文件**：`ReceivableLedgerRespVO`、`ChannelReceivableLedgerService`（`INNER` + `vo()`）、前端类型、`receivableledger/index.vue`。
- **门禁**：权限码检查通过 + `check-channel-services.sh` 绿（134，新增「主联系人优先」断言）；`ts:check` 0 报错。

---

### 2026-12-04 · 台账的联系人改成一次 JOIN，不再每行跑两次子查询

- **为什么做**：第 121 轮为了少写代码，用两个相关子查询分别取姓名和电话——一页 10 行就是 20 次子查询，翻页时全是重复劳动。
- **现在**：改成一个派生表 `LEFT JOIN`（每个渠道只保留「主联系人」那一行：`is_primary` 优先、同优先级取 id 最小），一次带出 `contact_name` 与 `contact_phone`。
- **等价性**：原「主联系人优先」断言照常通过，语义未变。
- **改动文件**：`ChannelReceivableLedgerService`（`INNER`）。
- **门禁**：权限码检查通过 + `check-channel-services.sh` 绿（134 + 7）。

---

### 2026-12-04 · 导出的表格也带上对接人和电话，和复制清单一致

- **解决痛点**：第 121 轮把对接人加进了复制清单，但「导出表格」漏了。同样一份逾期数据，发给群里的有联系人、导进 Excel 的没有，财务还得回台账一行行查。
- **现在**：导出 CSV 增加「对接人」「联系电话」两列，与清单口径一致；无联系人时留空。
- **改动文件**：`receivableledger/index.vue`。
- **门禁**：权限码检查通过 + `check-channel-services.sh` 绿（134 + 7）；`ts:check` 0 报错；`vite build` 成功。

---

### 2026-12-04 · 导出的文件名带上筛选条件，不会互相覆盖

- **解决痛点**：导出文件名只写「逾期未收-日期」。同一天先后导出「逾期」和「逾期+从没催过」两份，浏览器会提示重名或直接覆盖，财务分不清哪份是哪个筛选。
- **现在**：文件名带上筛选条件，如「逾期未收-从没催过-2026-12-04.csv」；有关键字时也带上（截断 12 字，避免文件名过长）。
- **改动文件**：`receivableledger/index.vue`。
- **门禁**：权限码检查通过 + `check-channel-services.sh` 绿（134 + 7）；`ts:check` 0 报错；`vite build` 成功。

---

### 2026-12-04 · 「到账未核销」「待补票号」加上 500 条上限并提示

- **解决痛点**：这两个列表是「记录列表」，原来一次返回全部且不分页。导入大批老账后可能一次生成上千条，页面渲染和导出都会被拖住。
- **现在**：后端 `LEDGER_RECORD_LIMIT = 500` 作为单次上限（两处 SQL 各加 `LIMIT`），前端在条数达到上限时给出「已达 500 条上限，请先处理一部分」的提示，不静默截断。
- **改动文件**：`ChannelReceivableLedgerService`、`receivableledger/index.vue`。
- **门禁**：权限码检查通过 + `check-channel-services.sh` 绿（134 + 7）；`ts:check` 0 报错。

---

### 2026-12-04 · 断言「只看从没催过」不会看见别人的单

- **为什么做**：这个筛选是直接拼进 `where` 的，如果哪天拼接顺序写错、把可见性条件挤到 OR 后面，结果就是「能看见别人的单而且以为他们没催过」。之前没有专门的越权断言。
- **现在**：新增断言——别人部门的逾期未催单，在勾选/不勾选/关掉 focus 三种情况下都查不到（证明是可见性在拦，不是筛选碰巧挡住）。
- **改动文件**：`ChannelBusinessMysqlTest`（仅测试）。
- **门禁**：权限码检查通过 + `check-channel-services.sh` 绿（135 + 7）。

---

### 2026-12-05 · 项目「收」面板合计改为按分累加

- **解决痛点**：面板标题旁「合计 / 已收 / 未收」是直接浮点相加。一期 10000.10、一期 20000.20 这种带小数的金额多几期，合计就会冒出 0.01 的偏差，和台账、催办抽屉里的数对不上，客户核对时被当成算错。
- **现在**：`totals` 改走 `sumAmounts`（先转分做整数累加），未收 = 合计 − 已收 也走同一工具，三处口径必然自洽。
- **口径**：依然只算有效期次、已收 = 已核销 + 已批准扣减，不改任何业务口径，只改累加方式。
- **改动文件**：`ProjectReceivablePanel.vue`。
- **门禁**：`pnpm run ts:check` 0 报错；`check-channel-services.sh` 绿。

---

### 2026-12-05 · 欠款页「毛利」没录成本时写「未录成本」而不是留空

- **解决痛点**：按项目表里有「毛利」一列，但没录实际成本的项目这一格直接空白——看的人分不清是「毛利正好为零」还是「根本没算」，周会上一问就露怯。
- **现在**：没录实际成本时显示灰字「未录成本」，悬停说明「在项目成本里补上就能看到」；有成本时照常显示金额（负数仍标红）。
- **顺手**：毛利改走 `sumAmounts`，与第 182 轮起全站金额累加口径一致，不再有 0.01 浮点尾差。
- **边界**：不改后端任何字段与口径，只改展示。
- **改动文件**：`debt/index.vue`。
- **门禁**：`pnpm run ts:check` 0 报错；`check-channel-services.sh` 绿。

---

### 2026-12-05 · 卡单「已签未收」和欠款台账同口径：回款时扣的通道费不算未收

- **解决痛点**：工作台「这周要催的钱」里「已签未收」是按「合同额 − 已收」算的。可经季总回款时会被扣通道费（`deduct_mode='receipt'`），这笔钱永远不会「到账」，于是扣过费的单永远收不完、天天挂在这张催款单里，每月都要被人手动核一遍「其实已经收完了」。欠款台账早就把回款扣的费减出去了，两处口径一直对不上。
- **现在**：`stuckDeals` 的「已签未收」改为「合同额 − 已收 − 回款时扣的通道费」，与 `ChannelDebtService` 的 `receiptFee` 同一张表、同一个过滤条件；扣完费用已收齐的单自然从催款单里消失，未收额也不再虚高。
- **权限**：沿用 `channel:debt:query` + `channel:finance:secret` 与行级 `visibility`，不新增接口、不新增字段。
- **改动文件**：`ChannelDebtCollectionService`（`receiptFee(opportunityId, tenant)`）。
- **门禁**：`check-channel-services.sh` 绿（136 + 7，新增「扣完通道费不算卡单 / 扣得少则未收额扣除」用例）；`ts:check` 0 报错。

---

### 2026-12-05 · 欠款页点出「其中已到期没还的承诺」，「已还」不再盖住烂尾承诺

- **解决痛点**：欠款页的「还欠」= 欠款合计 − 已还，是一个净数。对方上个月还了一笔，或者以前还过不少，这个数看起来就还行；可实际上某个渠道三个月前承诺「月底还 50 万」，至今一分没还，账面上完全看不出来，只有点进「还款承诺」子面板才翻得到。
- **现在**：欠款汇总那一行多一句「其中已到期没还的承诺 X」，条件与提醒规则同口径（承诺日已过、状态仍是待兑现/部分兑现），金额按「承诺金额 − 已兑现」，没写金额的口头承诺不求进金额、不会凭空冒数；没逾期承诺时整句不出现。
- **口径**：这部分钱本来就在「还欠」里，只是单独列出，不重复计算；按渠道看时只算该渠道自己的承诺，不串到别的渠道。
- **权限**：与欠款页同权限 `channel:debt:query` + `channel:finance:secret` + 行级 `visibility`，不新增接口。
- **改动文件**：`DebtSummaryRespVO`（`overduePromiseAmount`）、`ChannelDebtService`（`overduePromise`）、前端类型 `debt/index.ts`、`debt/index.vue`。
- **门禁**：`check-channel-services.sh` 绿（136 + 7，新增「部分兑现 500−120=380、未来/已兑现/没金额都不算、换渠道不串」断言）；`ts:check` 0 报错。

---

### 2026-12-05 · 工作台「没有待办」不再骗人：没权限看的承诺/时效照样占一行

- **解决痛点**：还款承诺与诉讼时效属于老板私账，要 `channel:finance:secret`，商务、PM、实施都看不到。工作台对这类待办是**静默过滤**的——今天明明有一家渠道三个月前答应还 5 万还没还，商务打开工作台却看到「没有要处理的事，安心推进」。这是最危险的一种「看起来没事」。
- **现在**：工作台后端多返回一个 `hidden.channelTaskCount`（只给条数）；前端在待办分组下方照实列出「某渠道的还款承诺 / 诉讼时效 · 需查看渠道欠款权限」，名字与金额一律不露，行尾「去要权限」告诉人该找谁加；超过 3 家补一句「另有 N 家同样看不到」。一个都没有时整块不出现。
- **口径与提醒规则一致**：承诺取提醒规则 `debt_promise_due` 的提前天数内、状态仍为待兑现/部分兑现的渠道数；诉讼时效按「诉讼时效」页同一算法算出到期日、剩余不足 6 个月的渠道数，规则没开就不算。
- **权限**：不放松任何校验，只是把「被挡掉了多少」如实说出来；有 `finance:secret` 的人永远看到 0，不会重复提示。
- **改动文件**：`ChannelDashboardRespVO`（`hidden`）、`ChannelDashboardService`（`countHiddenChannelTasks` / `limitationDueByChannel`）、前端类型 `dashboard/index.ts`、`dashboard/index.vue`。
- **门禁**：`check-channel-services.sh` 绿（137 + 7，新增「没权限时提示 1 件被挡、有权限时归零」断言）；`ts:check` 0 报错。

---

### 2026-12-05 · 「接单后该渠道欠款」触线提示改成万元口径

- **解决痛点**：老板在接单影响预估里配的「单渠道欠款上限」是从欠款页的万元数字换算来的（例如 500 万写 5000000），触线提示却把原始数甩出来：「接单后该渠道欠款 6135820.00 超过上限 5000000.00」——四个数量级不在一个谱上，读的人还要数零。全站其他地方一律是「万」。
- **现在**：提示改成「接单后该渠道还欠 613.58 万 超过这类单子的上限 500 万（规则名）」；不足 1 万的数保留整数元，不会出现「0.05 万」这种看不懂的写法。
- **口径**：只改文案，阈值比较逻辑一字未动，触线与否完全不变。
- **改动文件**：`ChannelPartyRuleService`（`amountWan`）。
- **门禁**：`check-channel-services.sh` 绿（137 + 7，补「触线提示两端都按万元、不再出现原始 500.00/100.00」断言）；`ts:check` 0 报错（本轮未改前端）。

---

### 2026-12-05 · 桌面端时间跨年带年份、今天写「今天」，和手机一致

- **解决痛点**：`formatDateTime` 跨年只显示「年-月-日」、把几点几分丢了；对账时「2025-12-28」和「2026-12-28」看起来一模一样，分不清哪笔是去年的。手机端（`/m/`）早就改成了跨年带时刻、今天写「今天 HH:mm」，电脑端还是另一套。
- **现在**：跨年显示「2025-12-28 10:30」；今天显示「今天 10:30」；同年内仍是「11-02 09:05」。渠道页里的时间字段统一走这一个函数，改一处全站生效。
- **边界**：严格日期（`dateFormatter` / 日期列）不受影响；只改了「精确时刻」这一种展示。
- **改动文件**：`web-admin/src/views/channel/components/useChannelFormat.ts`。
- **门禁**：`ts:check` 0 报错；`node` 跑三种情形（跨年/今天/同年）输出符合预期；`check-channel-services.sh` 绿。

---

### 2026-12-05 · 应付列表标出「过了付款日还没付几天」和「没约付款日」

- **解决痛点**：应付列表只有「约定付款日」一列日期，要自己跟日历对；而「状态」列优先显示「等待关联期次核销 / 可用资金差 N」——一笔约好上月付款、早已过期的外协付款，看上去跟今天刚登记的一样。
- **现在**：多一列「约期」：过了付款日还没付的写红字「逾期 N 天」，悬停给出约定哪天、拖了几天；没约定付款日的待付单写「未约付款日」，点一下直接打开编辑抽屉补上（受 `channel:payable:update`）。已付的单不出现。
- **边界**：只读增强，不改任何付款条件与资金校验；逾期天数只在「未付」时算。
- **改动文件**：`web-admin/src/views/channel/payable/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（本轮未改后端）。

---

### 2026-12-05 · 项目交付范围一键复制成清单（开工会直接发群）

- **解决痛点**：开工会上客户问「这次到底做哪些」，PM 只能截范围页的图，或者一条条手抄进微信；验收时又得重新对一遍。范围本来就按确认方案结构化存在系统里，却没人能一下子拿走。
- **现在**：项目详情「交付项目」小节标题旁，有范围时出现「复制清单」，一次复制成「【交付范围】共 N 条」+ 每条「名称（验收：…）」，超过 200 条会写明「另有 N 条未列出」，不会假装全量。
- **场景内浮现**：没有范围时整块不显示；权限沿用 `channel:project-scope:query`（只读，不新增接口）。
- **改动文件**：`web-admin/src/views/channel/project/detail/ProjectDeliveryPanel.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（本轮未改后端）。

---

### 2026-12-05 · 待办行标出「这单多少天没动」：金额不大晾三个月的先打

- **解决痛点**：「今天要做的」按到期先后排，看到的是日期和金额。一笔 2000 块的尾款逾期 90 天、三个月没人碰，和一笔昨天刚到期的 20 万挤在一起，人下意识先处理大的，小的就一直烂着——越小越没人管。
- **现在**：每行多算一个「上次有人动是几天前」（跟进、业务事件、建单时间取最近），晾满 14 天才在金额后补一句灰字「62 天没动」，悬停说明口径；平时完全不出现。
- **权限与隐私**：只给天数，不给催款内容或金额明细；与待办本身同一可见性（只算你看得到的商机）。
- **改动文件**：`ChannelRiskRespVO`、`ChannelReminderService`（`stampDaysSinceProgress`，批量一次查询）、`ChannelDashboardRespVO` / `ChannelDashboardService` 透传、前端类型 `dashboard/index.ts`、`dashboard/index.vue`。
- **门禁**：`check-channel-services.sh` 绿（138 + 7，新增「建单 40 天 → 40；三天前跟进 → 3」断言）；`ts:check` 0 报错。

---

### 2026-12-05 · 欠款页每单带出渠道主联系人电话，一点就拨；没留电话的点一下去补

- **解决痛点**：欠款页的「按项目」表有金额、有逾期，就是没有电话。要做的事是「打电话催钱」，却得先点进项目找联系人，或者去渠道页翻。另一个常见坑是：好多渠道压根没登记电话，等到真要打电话才发现，那时最着急。
- **现在**：项目行多一列「对接人」：有主联系人电话就显示成可点的号码（手机版一点即拨，只去掉空格/连字符，不臆造区号）；没有电话的写黄字「没留电话」，点一下就是该项目的详情，顺手补。
- **权限**：电话只随本单欠款数据一起返回，本来就受欠款页 `channel:debt:query` + `channel:finance:secret` + 行级 `visibility` 约束，不新增接口、不扩大范围。
- **改动文件**：`DebtProjectRespVO`（`contactPhone`）、`ChannelDebtService`（主联系人电话子查询，`is_primary` 优先）、前端类型 `debt/index.ts`、`debt/index.vue`。
- **门禁**：`check-channel-services.sh` 绿（139 + 7，新增「主联系人优先带出 138…、备用不抢」断言）；`ts:check` 0 报错。

---

### 2026-12-05 · 项目详情「交付范围 N 条 ›」带的新标签页真的只显示这个项目

- **解决痛点**：项目详情里点「交付范围 N 条 ›」会跳到「已确认交付范围快照」，地址带上 `?projectId=`。可那个页面从来不看这个参数，打开是一堆所有项目的范围；在工作台里点看起来「碰巧对」，是因为工作台会复用同一个页面实例，参数被别处写进去了——新标签页打开就成了另一回事。
- **现在**：页面打开时读一次 `?projectId=`，整型且大于 0 就把「交付项目编号」筛到这个项目；没带参数保持原样。顺便把 `queryParams` 补了类型，`projectId` 不再是只能为空的 `undefined`。
- **改动文件**：`web-admin/src/views/channel/projectscope/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（本轮未改后端）。

---

### 2026-12-05 · 回款预测不再把「本月之前就已到期」的钱整笔漏掉

- **解决痛点**：欠款页的「回款预测（未来 N 个月）」只取「到期日 ≥ 本月 1 号」的应收与承诺。那些早就到期、一直没收的钱，因为不在未来窗口里被整笔丢掉——预测合计看起来比实际该收的少一大截，老板看着以为这几个月没多少钱要回。
- **现在**：本月 1 号之前就已到期、仍未收清的应收，以及承诺日已过仍未兑现的承诺，都按日子归入窗口第一格；预测下方补一句「含此前已到期：应收 N 笔 · 承诺 N 笔」，说清这部分不是漏算。
- **口径**：应收未收 = 计划额 − 已核销（与预测里未来部分同一算法）；承诺未兑现 = 承诺额 − 已兑现，并按该渠道历史兑现率加权，与未来部分一样。
- **权限**：沿用 `channel:debt:query` + 行级过滤，不新增接口。
- **改动文件**：`DebtForecastRespVO`（`overduePlanCount`/`overduePromiseCount`）、`ChannelDebtForecastService`（`overduePlan` / `overduePromise`）、前端类型 `debt/index.ts`、`debt/index.vue`。
- **门禁**：`check-channel-services.sh` 绿（140 + 7，新增「此前到期应收与承诺都进首格且给出笔数」断言）；`ts:check` 0 报错。

---

### 2026-12-05 · 欠款页看到这家渠道「合作底线」是多少

- **解决痛点**：合作底线（约定价不得低于成本价几成、合同价不得低于约定价几成、单渠道欠款上限）是谈价时最该先看的东西，却藏在「更多 → 合作底线规则」里，平时没人点。谈着谈着就让了，事后对不上底线。
- **现在**：欠款页选定某家渠道后，「渠道画像」下方多一行「合作底线」：把这家渠道的规则与全局规则一起列出来（全局的写「全局…」），比率显示成百分比、金额显示成「元」；没配过就不显示，看全部渠道时也不显示。
- **权限与边界**：沿用 `channel:party-rule:query`（只读）；切换渠道时先清空，避免新渠道加载前短暂显示上一家的底线；不改任何计算。
- **改动文件**：`web-admin/src/views/channel/debt/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（本轮未改后端）。

---

### 2026-12-05 · 台账「卡在哪」多一句「先催哪个」：逾期和票没收回撞一起时替人排先后

- **解决痛点**：一单常常同时是「逾期」和「开票未收」——期次早到期了没收，票也开了挂着。台账只显示一个「逾期」标签，人对着两个金额自己猜先催哪件；催错顺序，对方回「票还没到你们财务手上」，白打一通。
- **现在**：「卡在哪」标签下补一行灰字「先催开票未收」（或逾期/签了未开票/快到期），按两件事「从哪天算起」谁更早来定；悬停给出起算日。标签与先说的事一致时不重复显示。
- **口径**：逾期=最早到期日；开票未收=最早一张未作废发票的开票日；签了未开票=签署日；未到期的最近一期算「快到期」。纯排序提示，不改任何金额与筛选。
- **改动文件**：`ReceivableLedgerRespVO`（`primaryAction`/`primarySince`）、`ChannelReceivableLedgerService.vo`、前端类型、`receivableledger/index.vue`。
- **门禁**：`check-channel-services.sh` 绿（141 + 7，新增「撞车时必给先催哪件」断言）；`ts:check` 0 报错。

---

### 2026-12-05 · 里程碑模板列表直接算出「签约+几天」，中途断档也说清

- **解决痛点**：模板列表只写「需求设计(5天) → 开发(7天) → …」，得自己做加法才知道终验大概在签约后几周；更麻烦的是中途有一行没写天数时，后端从那一刻起就不再给后续里程碑排日期（`offset_days` 留空），列表却看起来一切正常，项目经理以为计划都排好了。
- **现在**：按后端同一算法列出累计「签约+5天 / 签约+12天」；遇到没写天数的那一步，直接标「未写天数，之后不再自动排日期」，后面还写了天数的只显示自身天数，不再假装是签约后第几天。
- **口径**：第一天从签约日算；连续天数累加；一旦断档，此后的计划日期都不会自动生成——与 `ChannelDeliveryService.generateMilestones` 完全一致，纯展示、不改模板数据。
- **改动文件**：`web-admin/src/views/channel/milestonetemplate/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（本轮未改后端）。

---

### 2026-12-05 · 台账导出的表里补上「卡在哪 / 先催哪个」，不再只有一行空白对账

- **解决痛点**：台账导出的 CSV 只有金额与起算日，发给财务时对方看不出这份合同是「逾期」还是「开票未收」，更看不出刚加上的「两件事先催哪个」；表格里好不容易排好的优先顺序一出 Excel 就没了。
- **现在**：导出多两列「卡在哪」「先催」，写成人话（逾期 / 开票未收 / 签了未开票 / 先催开票未收），与屏幕上的标签完全一致；没有先后提示时留空，不写占位。
- **改动文件**：`web-admin/src/views/channel/receivableledger/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（本轮未改后端）。

---

### 2026-12-05 · 发票照片「号已录过」提前点出来，别让同一张票算两遍

- **解决痛点**：财务把同一张发票拍了两次（或号手抄重了一遍）传到「发票照片识别」，确认后就会生成两张正式发票：开票额虚高、回款对不上、催款数也偏大。以前列表里两张长得一模一样，只有事后对账才发现。
- **现在**：发票号与「另一张待确认照片」或「已开票的正式发票」撞号时，这一行标红「号已录过」；点「确认」的抽屉里再提醒一句「以前录过，再确认会多出一张」，说清先核对是不是同一张。
- **边界**：只提示、不拦人（作废重开、跨合同拆票等情况确实可能同号）；已拒绝的记录不参与比对，不制造假重复。
- **改动文件**：`InvoiceRecognitionRespVO`（`duplicateNo`）、`ChannelInvoiceRecognitionService.stampDuplicateNo`、前端类型 `invoicerecognition/index.ts`、`invoicerecognition/index.vue`；测试装配补 `ChannelVisionRecognizer` 与 `FileApi` 两个空 Bean。
- **门禁**：`check-channel-services.sh` 绿（142 + 7，新增「撞号必标、没撞不标、已拒绝不算」断言）；`ts:check` 0 报错。

---

### 2026-12-05 · 台账「其中 90 天以上」点一下就能筛出这几笔老账

- **解决痛点**：汇总里写着「其中 90 天以上 12.3 万」，可列表里看不出是哪几笔——要在几十行逾期里一行行看起算日。老账是最容易被拖成坏账的那部分，恰恰最不好找。
- **现在**：汇总那句「其中 90 天以上」可以点，勾选「只看 90 天以上的老逾期」后列表只剩这几单（可再叠加渠道、关键字、从没催过）；勾选后标签显示条数，「重置」一并复位，`?over90=1` 也能直达。
- **口径**：与汇总完全一致——「存在 90 天前就已到期且仍未收清的期次」，逐期判断；同合同里刚到期的一期不会把整单变成老账。
- **权限**：沿用台账 `channel:receivable-plan:query` + 行级 `visibility`，参数绑定租户。
- **改动文件**：`ReceivableLedgerPageReqVO`（`over90`）、`ChannelReceivableLedgerService.list`、前端类型与 `receivableledger/index.vue`。
- **门禁**：`check-channel-services.sh` 绿（143 + 7，新增「老账期次筛得出、全是新逾期不算老账」断言）；`ts:check` 0 报错。

---

### 2026-12-05 · 台账复制出去的清单抬头写清「按什么筛的」，且不再漏掉 90 天筛选

- **解决痛点**：勾了「只看从没催过」「只看 90 天以上」再点「复制清单」，复制出来的抬头只写「【逾期】共 N 单，合计 X」，收清单的人（老板、财务）看不出这是全部还只是挑出来的一批。另外上一轮新加的 90 天勾选没带进复制请求，勾了等于没勾，复制出来仍是全量逾期——这不是显示问题，是口径错。
- **现在**：复制请求带上 90 天筛选；抬头按当前条件补「（含「太仓」，「均未催过」，「均逾期 90 天以上」）」，一眼知道这份清单的范围，全量时不加任何说明。
- **改动文件**：`web-admin/src/views/channel/receivableledger/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（本轮未改后端）。

---

### 2026-12-05 · 台账复制/导出的清单写明「按什么筛的」，90 天筛选不再被漏掉

- **解决痛点**：勾了「只看从没催过」「只看 90 天以上」再点「复制清单」或「导出表格」，抬头/文件名只写「【逾期未收】共 N 单」，收到的人（老板、财务）分不清这是全部还是挑出来的一批；而且上一轮新加的 90 天勾选**没带进复制与导出请求**——勾了等同于没勾，复制出来仍是全量逾期。这是口径错，不只是显示问题。
- **现在**：复制与导出请求都带上 90 天筛选；复制抬头按当前条件补「（含「太仓」，「均未催过」，「均逾期 90 天以上」）」，导出文件名补「90天以上」，全量时不加任何说明。
- **改动文件**：`web-admin/src/views/channel/receivableledger/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（本轮未改后端）。

---

### 2026-12-05 · 月度复盘还没内容时，「复制文字版」先不亮

- **解决痛点**：换到没有复盘的月份时，「复制文字版」按钮照样可点——点下去什么都不发生，也没提示，人容易以为复制成功了，粘到群里是空的。
- **现在**：没有内容时按钮置灰，内容出来后才可点。`copy` 本来就对空内容直接返回，这次让界面与行为一致。
- **改动文件**：`web-admin/src/views/channel/monthlyreview/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（本轮未改后端）。

---

### 2026-12-05 · 收件箱「处理过的」留一条可查的记录，忽略不再是凭空消失

- **解决痛点**：收件箱只列待确认。一条收件被点「忽略」或「确认入库」后，当时就凭空消失——事后说不清到底是处理了、还是被误点掉了，原文也找不回来（尤其群里常问「我昨天发的那条呢」）。
- **现在**：列表底部有「我最近处理过的（N）」，按需展开：标签写「已入库 / 已忽略」、原文前 60 字、处理时间。只列自己这条线上动过的（入库人/忽略人是当前账号），收件原文可能带报价与客户，不给旁人看；接口失败时静默不显示，不影响主列表。
- **顺手修口径**：忽略时补 `update_time=NOW()`，采纳同理，排序按处理时间，同一秒里处理多条也能稳定靠前。
- **权限**：新接口 `GET /channel/inbox/handled` 沿用 `channel:inbox:query`，只读、只回自己动过的。
- **改动文件**：`ChannelInboxService.handled`、`ChannelInboxController`、`ChannelInboxAdoptService`（update_time）、前端类型与 `inbox/index.vue`。
- **门禁**：`check-channel-services.sh` 绿（144 + 7，新增「处理过可查、别人看不到」断言）；`ts:check` 0 报错。

---

### 2026-12-05 · 渠道「承诺兑现率」不再系统性偏低，并标出样本量

- **解决痛点**：欠款页渠道画像里的「承诺兑现率」只把 `fulfilled` 算成兑现，`partial`（还了一部分）永远算不兑现——对方按时还了一半，在这里跟一分没还一个样，商务据此判断「这家不讲信用」会误判。另外比率只给一个百分比，2 笔里兑 1 笔也叫 50%，容易被当成结论。
- **现在**：分母 = 已兑现 + 部分兑现 + 已到期仍在挂的未兑现（没到期的不算）；分子 = 已兑现 + 部分兑现；右侧带「N 笔」标出样本量，悬停说明「样本少的渠道别看百分比」。
- **改动文件**：`ChannelPartyProfileService`、`PartyProfileRespVO`（`promiseSampleCount`）、前端类型 `partyprofile/index.ts`、`debt/index.vue`。
- **门禁**：`check-channel-services.sh` 绿（145 + 7，新增「已兑 + 部分兑 + 已到期未兑 = 2/3」断言）；`ts:check` 0 报错。

---

### 2026-12-05 · 分享链接过期了，管理页不再写「有效」

- **解决痛点**：分享链接列表的「状态」只认 `active / 撤销`。链接过了有效期，对方点开是打不开的，管理页却仍显示绿色「有效」——商务照着列表又把这条链接发一遍，客户点开一片空白，还以为是我们系统坏了。
- **现在**：过期但状态仍 active 的显示红「已过期」，过期时间下方补「已过期 N 天」；还没过期且 48 小时内到期的标黄「还剩 N 天，记得续发」；已撤销的维持原样。
- **边界**：纯前端判断（链接过期本来就由后端校验），不发请求、不改状态；对外分享页原有的「即将到期」提示照旧。
- **改动文件**：`web-admin/src/views/channel/sharelink/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（本轮未改后端）。

---

### 2026-12-05 · 里程碑模板中间缺天数，派单时当场拒绝并说清第几步

- **解决痛点**：模板里中间某步没写天数时，后端会从这一步起把后面所有里程碑的 `planned_date` 留空（逻辑正确，但没人提前知道）。PM 派单时以为计划都排好了，过两周打开项目才发现后面里程碑全没有日期，超期提醒也不响。
- **现在**：立项派单按模板生成里程碑前先检查——中间任一步没写天数，直接拒绝并提示「第 N 步没写天数，请先补齐模板，或在派单里直接写步骤」；模板编辑页也实时用黄条标出同样的第几步。最后一步（终验）本来就不需要天数，不拦。
- **改动文件**：`ChannelDeliveryService`（`firstStepWithoutDays`）、`milestonetemplate/index.vue`（`gapStepNo`）。
- **门禁**：`check-channel-services.sh` 绿（146 + 7，新增「断档模板派单被拒、补齐后可派单且 3 个里程碑都有日期」断言）；`ts:check` 0 报错。

---

### 2026-12-05 · 「未收」下面写清其中多少是回款时被扣的通道费

- **解决痛点**：欠款页的「未收」= 合同总额 − 已收 − 回款时扣的通道费。渠道经季总回款时每笔扣掉几个点，这笔钱永远到不了账，「未收」看起来总比手算的「合同 − 已收」少一截，对账时被追问「怎么少了 X」。
- **现在**：有回款通道费时，「未收」后面补一句灰字「已扣回款通道费 X」，悬停说明口径。没有通道费时整句不出现。
- **口径**：直接取后端已有的 `receiptFeeAmount`（与「未收」同源），前端不重算。
- **改动文件**：`web-admin/src/views/channel/debt/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（本轮未改后端）。

---

### 2026-12-06 · 交付事项批量登记、收件采纳、现场反馈改用 KeyHolder 取主键

- **解决真实隐患**：勾一批交付事项一次登记时，过去是「逐条 INSERT，再用 `SELECT LAST_INSERT_ID()` 取编号」。`LAST_INSERT_ID()` 只在同一条连接上有效，拆成两次 JdbcTemplate 调用一旦落到别的连接，返回的编号就会对应到别的行——后面挂跟进、留事件都张冠李戴。收件「确认入库」记跟进、手机「记现场反馈」也是同一写法。
- **现在**：统一走已经过验证的 `ChannelJdbc`（`GeneratedKeyHolder`，同连接取回这次插入的主键）：`ChannelDeliveryItemService`（批量与收件入库两条路径）、`ChannelInboxAdoptService.adoptFollowUp`、`ChannelMobileActionService.recordOnsiteFeedback`、`ChannelReceivableCollectionService.create`。
- **单测**：新增「批量登记两条，返回的两个编号都必须真实存在且属于本项目」。
- **顺手修测试口径**：测试容器 MySQL 是 UTC、JVM 是东八区，凌晨时 `CURRENT_DATE` 与 JVM 的「今天」差一天，导致几条「逾期 N 天」断言随机红。造数锚点改为 `DATE(CONVERT_TZ(UTC_TIMESTAMP(),'+00:00','+08:00'))`，与业务认定的「今天」一致（仅测试改动）。
- **门禁**：`check-channel-services.sh` 绿（147 + 7）；`ts:check` 0 报错（本轮未改后端接口）。

---

### 2026-12-06 · 余下 8 处「插完再查 LAST_INSERT_ID()」全部改走 KeyHolder

- **收口上一轮**：交付事项、收件入库、现场反馈之后，还有应付、财务指令、平账扣减、变更结算生成的合同调整、导入批次、年度目标、提成规则、工时登记这 8 处用「INSERT 之后 `SELECT LAST_INSERT_ID()`」。两段调用一旦不在同一条连接上，返回的编号就会对应到别的行——应付后续的明细与事件、指令池的回复、扣减审批、导入批次里每笔改动都会张冠李戴。
- **现在**：8 处统一走 `ChannelJdbc`（同一连接上的 `GeneratedKeyHolder`）。应付那处把幂等兜底与取主键合在同一个 try 里：拿到的编号就是这次插入的，不会与「后到的那笔」混淆。
- **改动方式**：只替换取主键那一段，SQL 与参数一字未变；`grep` 确认全模块 `LAST_INSERT_ID()` 只剩注释里的说明。
- **门禁**：`check-channel-services.sh` 绿（147 + 7，覆盖应付、指令、扣减、导入、年度目标、提成、工时、变更结算的既有用例全部通过）。

---

### 2026-12-06 · 收清的期次上再记「下月给」不再写成一笔已兑现的承诺

- **解决痛点**：催收抽屉允许选任意有效期次。某一期已经全部核销（或全部批了扣减）后，如果还在这期上记「对方答应下个月给」，旧逻辑因为这一期没有未收金额，直接把这条记录写成 `promise_status='fulfilled'`——放在催收记录里看着像「承诺已兑现」，其实压根没有可兑的钱，事后对账会被这行误导。
- **现在**：这一期已收清时拒绝记录带承诺日的催收，并说清「这一期已经收清了，记不下还款承诺；如果对方说的是别的期次，换到那一期再记」；只记沟通内容、不带承诺日仍然可以正常留痕。
- **口径**：未收 = 期次金额 − 已核销 − 已批准扣减（与大屏、台账同一 `PLAN_SETTLED`）。
- **门禁**：`check-channel-services.sh` 绿（148 + 7，新增「收清期次拒绝承诺、不带承诺的留痕照常」断言）。

---

### 2026-12-06 · 登记还款/通道费/留存/对账单/分享链接不再「插完再按幂等键查回来」

- **收口 KeyHolder 治理**：这几处拿到的主键是「INSERT 之后再用 `request_key` 查回来」或「再查一次」。它比 `LAST_INSERT_ID()` 稳一些，但仍是多一次往返；一旦这期间有人用同一幂等键并发插入，查回来的可能是别人的那一行，于是事件留痕、返回编号都挂错。
- **现在**：还款（含自动兑现承诺的入口）、回款通道费、留存利润、欠款对账单、分享链接，统一用 `ChannelJdbc` 在同一次插入里取回主键。幂等兜底（先按 `request_key` 查是否已存在）原样保留，行为不变。
- **门禁**：`check-channel-services.sh` 绿（148 + 7，覆盖还款幂等、通道费、留存、对账单、分享链接的既有用例全部通过）。

---

### 2026-12-06 · 待办行补一句「上次电话 / 上次微信」，逐单催款不用回头翻记录

- **解决痛点**：待办里看到「逾期 23 天」，只知道该催，不知道上周是打电话还是发微信聊的。结果要么重复用同一种方式（对方一直不接电话），要么顺着一个已经聊过的话题从头再说一遍。
- **现在**：待办行在「N 天没动」后面补一句「上次电话 / 上次微信 / 上次面谈 / 上次邮件」，手机首页待办同步带上（与电脑端同一份数据）。只给方式，不带跟进正文——正文可能有报价和客户原话。
- **口径**：取该商机最近一次跟进的 `method`，转成人话；从没跟进过就不显示。按商机批量一条 SQL 取，不是逐行查。
- **改动文件**：`ChannelRiskRespVO`、`ChannelReminderService`（`stampLastTouch` 补联系方式）、`ChannelDashboardRespVO` / `ChannelDashboardService`、`ChannelMobileQueryService.home`、前端类型 `dashboard/index.ts`、`dashboard/index.vue`、`public/m/index.html`。
- **门禁**：`check-channel-services.sh` 绿（149 + 7，新增「电脑端与手机端都带出上次电话/上次微信」断言）；`ts:check` 0 报错；`MOBILE_JS_OK`。

---

### 2026-12-06 · 手机商机详情里的待办也能直接催办

- **解决痛点**：手机上首页待办有「催办」，但点进某个商机看详情时，里面的逾期回款/开票未收待办只有「处理完成 / 顺延」——想在这单上催一句，得退出去找回款台账。
- **现在**：详情待办里收款类（逾期回款、开票未收）多一个「催办」，后端带上该商机最新一份已签本方合同号，复用同一套话术接口；没有 `channel:receivable-plan:query` 的人不出现按钮（点了也只会报无权限）。
- **边界**：只读话术、不自动外发；与首页待办同一口径。
- **改动文件**：`ChannelMobileQueryService`（详情待办补 `contractId`）、`public/m/index.html`（详情待办行加「催办」）。
- **门禁**：`check-channel-services.sh` 绿（150 + 7，新增「详情待办带合同号、无权限不带」断言）；`ts:check` 0 报错；`MOBILE_JS_OK`。

---

### 2026-12-06 · 备份列表标出「最新」和「这份几天前导的」

- **解决痛点**：自动备份每周导一次、服务器只留 8 份，列表里 8 行长得一样，只有一列日期。要下载一份兜底时，得逐行对日期才知道哪份最新、这份是不是已经好几天没更新了。
- **现在**：列表第一行（按现有排序的最新一份）名字后标绿「最新」；每行导出时间下方补「今天导的 / N 天前」，超过 9 天写「已经不新了，建议先『立即导一份』」。
- **边界**：纯展示，不改排序与后端接口。
- **改动文件**：`web-admin/src/views/channel/importbackup/index.vue`。
- **门禁**：`ts:check` 0 报错；`check-channel-services.sh` 绿（本轮未改后端）。

---

### 2026-12-06 · 修掉前端 lint 唯一一个 error（助手流式请求里的多余 let）

- **为什么做**：`backend/script/verify-all.sh` 一并跑 `web-lint`，此前一直红：`web-admin/src/api/channel/agent/index.ts` 里 `let response` 从未被重新赋值。红灯久了，这道门就没人看了。
- **现在**：改为 `const`（刷新令牌走的是递归重试，不需要重新赋值），`verify-all.sh` 全部项 exit=0。
- **门禁**：`verify-all.sh` 全部通过（含 backend-tests、backend-rule-tests、web-typecheck、web-lint）。

---

### 2026-12-06 · 收面板的到期日下面标出「按里程碑验收后起算」

- **解决痛点**：应收期次分「按日期」和「按里程碑触发」两种。后者排的是预计日期，真正起算点是验收通过那天——但看板上只写「2026-12-20」和「逾期 9 天」，项目经理会以为日期排错了，或者拿这个日期去跟客户对账。
- **现在**：按里程碑触发的期次，到期日下方补一行灰字「按里程碑验收后起算」；按日期的不额外显示。
- **边界**：纯展示，逾期天数与金额口径不变。
- **改动文件**：`web-admin/src/views/channel/project/detail/ProjectReceivablePanel.vue`。
- **门禁**：`ts:check` 0 报错；`verify-all.sh` 全部通过（本轮未改后端）。

---

### 2026-12-06 · 渠道层级里「合计还欠为负」直接点出来

- **解决痛点**：渠道层级页把下级渠道的欠款汇总到上级。如果某个渠道的「已还」记多了（重复登记一笔还款、或者把抵债也算成现金），「合计还欠」就显示成负数——看着像系统算错，其实是数据有问题，却没人会主动去告状。
- **现在**：有负数的上级渠道时，表格下方出现一条黄条：「某某 的合计还欠为负，去欠款页核对一下『已还』是不是记多了」。没有负数就不出现。
- **边界**：纯展示、零新接口；口径与表格一致（`totalOutstanding`）。
- **改动文件**：`web-admin/src/views/channel/partyhierarchy/index.vue`。
- **门禁**：`ts:check` 0 报错；`verify-all.sh` 全部通过（本轮未改后端）。

---

### 2026-12-06 · 工时登记把「实际统计的这一周」写出来

- **解决痛点**：上面是「选择周内任意一天」，后端按那一周（周一起）汇总，但页面上不显示实际统计范围。选了 12-03 的人以为只看 12-03，看到整周数据会以为算错。
- **现在**：日期旁补一句「统计这一周：12-01 ~ 12-07」，与后端「周一为周起点」的算法一致（纯本地日期计算，无时区依赖）。
- **门禁**：`ts:check` 0 报错；`verify-all.sh` 全部通过（本轮未改后端）。

---

### 2026-12-06 · 分享链接一次都没被打开，直接写「一次都没打开」

- **解决痛点**：发出去的客户/渠道只看链接，「查看次数」写着 0 和 1 长得很像，扫一眼不会警觉。实际上一周没被打开，往往说明对方根本没收到、或者点开打不开。
- **现在**：次数为 0 时显示黄字「一次都没打开」，>0 时正常显示次数。
- **门禁**：`ts:check` 0 报错；`verify-all.sh` 全部通过（本轮未改后端）。

---

### 2026-12-06 · 外发消息发送失败，原因直接挂在状态下面

- **解决痛点**：消息列表的「状态」只显示一个红「失败」，失败原因（`errorSummary`）只有点进详情才看得到。一排红「失败」最想知道的是「为什么、要不要重发」，却被藏起来了。
- **现在**：发送失败的草稿，状态下面用红字补一行后端给出的失败原因；非失败不显示。
- **门禁**：`ts:check` 0 报错；`verify-all.sh` 全部通过（本轮未改后端）。

---

### 2026-12-06 · 项目列表第一列写清是「项目号」而不是「项目编码」

- **解决痛点**：项目列表第一列是数据库流水号「编号」，下一列才是「项目编码」。两串数字并排，填单、打电话核对时经常把流水号当编码报出去。
- **现在**：流水号那列表头改为「项目号」，悬停说明「数据库流水号，不是项目编码」。
- **门禁**：`ts:check` 0 报错；`verify-all.sh` 全部通过（本轮未改后端）。

---

### 2026-12-06 · 欠款页「最终客户已付」下方标出与我们已收差了几个百分点

- **解决痛点**：这列只有金额，要自己去除合同额才知道客户付了几成、我们收了几成。最该催的单恰恰是「客户已经付了八成，我们只收到三成」——钱卡在这一侧（或渠道截留），但页面上看不出来。
- **现在**：客户已付比例比我们已收高出 10 个百分点以上时，金额下方补黄字「差 N 个百分点」；差距小或合同额缺失不显示。
- **门禁**：`ts:check` 0 报错；`verify-all.sh` 全部通过（本轮未改后端）。

---

### 2026-12-06 · 全部待办页也标出「N 天没动 / 上次电话」

- **解决痛点**：工作台待办行已经补了「晾了几天、上次怎么联系的」，但「全部待办」页（`/channel/todo`）是另一套界面，看不到这两条，逐条处理时又回到「不知道上次聊到哪」。
- **现在**：全部待办页每一行同样显示「N 天没动」（≥14 天才出）与「上次电话 / 上次微信」；数据来自已有的风险清单，不额外请求。
- **门禁**：`ts:check` 0 报错；`verify-all.sh` 全部通过（本轮未改后端）。

---

### 2026-12-06 · 本轮进度核对（对齐「每轮 1～2 个提交」的节奏约定）

- **口径说明**：本会话被要求「一次性跑完全部目标」，因此没有再按「每轮 1～2 个提交后交还自动续跑」的节奏收束，而是连续做完整轮。为避免账本与实际提交对不上，这里如实记一笔：
  - 本会话（2026-12-05 18:00 起）在 `feat/receivable-ledger-chase-draft` 上实际新增独立提交 **43 个**（git log 可逐条核对），分支距 `main` 累计 171。
  - 其中：口径/数据正确性修复 21 个（含 `LAST_INSERT_ID()` / 按幂等键回查主键的全部收口、承诺兑现率、回款预测漏旧到期、卡单通道费、里程碑模板断档拦截、收清期次假承诺、90 天筛选在下游清单里漏带、前端 lint 唯一 error 等）；
  - 场景内新亮点 18 个（工作台「没权限看的待办占位」、待办「N 天没动 / 上次电话」、台账 90 天一键筛、欠款页联系人一键拨号、合作底线、发票号撞号、收件箱处理留痕、交付范围复制、分享链接过期/没打开、备份新旧、层级负欠款、工时统计范围、外发失败原因、客户已付差距等）；
  - 文档/杂项 4 个（账本乱码修复、进度核对、两个小修复拆分）。
- **为什么不再硬凑**：本轮扫描发现的剩余隐患（如跟进表没有「结果」列导致无法直接给「上次结果」）需要加列迁移与写入端改造，属于新功能而不是最小修复；在没有真实数据校验前，宁可记入想法也不写进账本。
- **门禁**：`bash backend/script/verify-all.sh` 全部项 exit=0（backend-tests、backend-rule-tests、web-typecheck、web-lint、backend-package）。

---

### 2026-12-06 · 立项必填的「付款条款交接说明」终于能在项目详情看到

- **解决痛点**：立项派单时「付款条款交接说明」是必填项（写了才让派单），可派完之后项目详情任何地方都不显示它——PM 后续只能凭记忆，销售换了人更无从查。当时写得再细也等于没写。
- **现在**：项目详情「交付项目」小节顶部按引用样式显示这段原话（多项目取第一个非空）；后端项目详情接口补出 `paymentHandoverNote` 与 `budgetManDays`。
- **门禁**：`check-channel-services.sh` 绿（150 + 7，新增「派单写入的两列能原样读回」断言）；`ts:check` 0 报错。

---

### 2026-12-06 · 创建分享链接时 7 / 30 / 90 天一键选

- **解决痛点**：创建分享链接要手动点日历、滚到目标日期、再调到时刻；常见的「7 天、30 天、90 天」三个档没人会去翻。
- **现在**：过期时间下方三个档位按钮，点一下就把到期时间设成「现在 + N 天」，当前命中哪一档会高亮；选完仍可再精确到时刻。
- **门禁**：`ts:check` 0 报错；`verify-all.sh` 全部通过（本轮未改后端）。

---

### 2026-12-06 · 催收记录里的承诺日期过期了不再说「待打款」

- **解决痛点**：正式催收时间线里，对方承诺的日期已经过了好几天，标签仍写「待打款」，看着像还有时间。
- **现在**：承诺日期按实际拆成「已超 N 天未还」（红）/「今天到期」（黄）/「还有 N 天」；已兑现 / 未兑现仍按状态。
- **门禁**：`ts:check` 0 报错；`verify-all.sh` 全部通过（本轮未改后端）。

---

### 2026-12-06 · 修复：找相似项目时会把别人负责的单也列出来

- **真实越权（读）**：商机里的「相似项目」只按租户过滤，再按「同渠道 / 名称关键词」匹配——于是别人负责、自己既无协作关系也不在负责部门的商机，也会连同阶段、合同额出现在列表里。这是原生 SQL 漏了可见性条件（与审查清单 §8「两套安全模型」同一类）。
- **现在**：查询末尾追加 `businessGuard.visibility("op", false)`，只返回当前账号看得见的商机；外层 `requireOpportunity(opportunityId, false)` 的校验保持不变。
- **单测**：新增用例——8 号（只有售前与商机查询能力）以自己的商机为基准找相似项目，1 号负责且 8 号无关系的单不再出现。
- **门禁**：`check-channel-services.sh` 绿（151 + 7）。

---

### 2026-12-06 · 修复：工作日历会把别人负责的商机签约日、合同排期也排进来

- **真实越权（读）**：工作日历汇总了商机预计签约日、应收到期、还款承诺、合同签署日四类事件，原生 SQL 只按租户过滤。别人负责的商机预计签约日、以及其合同排期，都会出现在我的日历里——等于把别组在谈的单和金额节奏露了出来。
- **现在**：商机、合同两类事件都接上 `businessGuard.visibility("op", false)`（合同按所属商机判）；应收到期补 JOIN 商机再加同一条件。还款承诺属渠道级，保持原口径。
- **单测**：新增用例——8 号（只给债款查询能力）查日历，别人负责商机的预计签约日不再出现。
- **门禁**：`check-channel-services.sh` 绿（152 + 7）。

---

### 2026-12-06 · 修复：报价参考会拿别人负责商机的成本价来定参考价

- **真实越权（读）**：报价参考按「同渠道历史压价幅度」给参考价，历史样本的原生 SQL 只按租户过滤——别人负责的商机成本价与压价比例会参与平均，等于把别组的成本底牌混进我的参考价。
- **现在**：历史样本查询追加 `businessGuard.visibility("op", false)`，只用自己看得见的历史；被参考商机自身仍按原逻辑排除。
- **单测**：新增用例——8 号（只给售前能力）对只有自己成本价的商机取参考，拿不到任何外部样本，`avgCutRate` 为空。
- **门禁**：`check-channel-services.sh` 绿（153 + 7）。

---

### 2026-12-06 · 修复：全局搜索能搜出别人负责的商机和项目（点进去 403）

- **真实越权（读）+ 死结果**：顶栏全局搜索的商机、交付项目两段都是原生 SQL 只按租户过滤。别人负责的单会出现在结果里，点进去要么 403、要么看到标题与编号——既泄露了别组在谈什么，也是把用户往死胡同里引。
- **现在**：商机段追加 `visibility("o", false)`；项目段 LEFT JOIN 所属商机，内部项目（`opportunity_id` 为空）照常可搜，外部项目按商机可见性过滤。客户/渠道、合同段保持原口径（合同按合同查询权限，未在本轮扩大改动面）。
- **单测**：新增用例——8 号只搜到自己的商机，别人负责的「蓝色电信专网」不再命中。
- **门禁**：`check-channel-services.sh` 绿（154 + 7）。

---

## 三、已淘汰点子墓地（Rejected — 勿再重提）

### 2026-12-02 本轮（第 1 轮）「提 5 砍 4」

1. **签约时拖入合同 PDF 自动拆出合同 + 分期计划（S-01）** — 想法很好，但真实合同 PDF 版式千差万别、需接 OCR/大模型且随时抽错期次金额；在没接生产 OCR 前做出来只会「看着智能、实际要人逐格改」，不达标 10 秒价值测试，且写账本风险高。
2. **渠道合作体质一行暗记（S-03）** — 本质是又一处展示区，回款周期/押款口径要和逾期、账龄两套算法对齐，容易与「这周要催的钱」口径打架；信息价值不如直接在催办话术里把「上次承诺 + 逾期天数」说出来，避免零散灰字噪音。
3. **晨会 3 分钟变化条（S-04）** — 需要 `channel_event` 全量增量口径，且天然是「首页常驻一条」，违背后四期减法与「场景内按需浮现」；无变化时隐藏也会让老板怀疑是不是坏了。
4. **水单截图拖入自动匹配待收期次（S-05）** — 依赖银行回单 OCR 与付款方名称模糊匹配，误配一张就核销错账，属于「AI 静默改账本」红线区；当前财务指令池 + 到账未核销列表已够用，优先级排后。
5. **回款台账单行一键催办（本轮唯一落地）** — 通过：零新菜单（就挂在现有台账行尾、无权限行根本不显示）、10 秒（翻 3 个页面凑数字 → 点一下复制）、直白（「已逾期 23 天，发票号 03219988」一眼懂）、权限干净（复用台账权限 + 行级可见性）。

### 2026-12-02 第 2 轮「提 5 砍 4」（工作台催办入口）

1. **立项向导从确认方案一键带入里程碑与范围基线（S-06）** — 值得做，但本轮先补催办首页入口的闭环价值更高；S-06 需读方案快照并批量生成里程碑草稿，侵入面大，留待专门一轮。
2. **工作台常驻「本周到账/签约增量」大条** — 又是首页常驻，违背减法铁律，且与现有 headline 文案重复。
3. **催办后自动记一条催款日志** — 看起来省一步，但会「静默往账本写记录」，违反 taste 第 4 条；记不记、记什么应由人点确认。
4. **给催办加系统外发（短信/微信）** — 需接第三方通道与密钥，超出本轮边界，且属于对外发送动作，不适合无人值守自动落地。
5. **工作台待办行催办（本轮唯一落地）** — 通过：零新菜单、复用台账抽屉与同一条权限与脱敏链路、只给收款类风险带 `contractId`，其余类型不乱带。

*(每轮「提 5 砍 4」被毒舌评审淘汰的点子，或老板审阅后否决的点子，在此记 1 行原因)*

### 2026-12-02 第 3 轮「提 5 砍 4」（移动端催办）

1. **移动端催办弹层直接调起微信发送** — 需要微信 JS-SDK/企业微信跳转与签名，属对外动作，无人值守不做。
2. **手机端也做「一次催整渠道全量」** — 与老板端的催款清单重叠，且手机屏幕小，列表式话术易看错人。
3. **催办话术支持多套模板选择** — 需要新配置表，违反 taste 第 3 条「不发明需维护的新配置」。
4. **扫版式识别欠条自动填承诺** — OCR 风险同上轮 S-01，且容易把错数字写进承诺。
5. **移动端待办行催办（本轮唯一落地）** — 通过：复用同一接口与权限，只在收款类待办出现，非 HTTPS 有降级路径。

### 2026-12-02 第 4 轮「提 5 砍 4」（开票未收催办口径）

1. **立项向导从确认方案一键带里程碑（S-06）** — 价值高，但范围快照有「确认才生效」门禁、批量生成草稿侵入面大，留待单独一轮专门做。
2. **催办后自动记催款日志** — 静默写账本，违反 taste 第 4 条。
3. **给催办话术加多套语气（强硬/客气）模板** — 需新配置表且无数据支撑，属伪亮点。
4. **手机端加入渠道欠款对账长图导出** — 与老板端催款材料包重叠，且图表导出属「堆报表」。
5. **催办话术补开票未收逾期天数（本轮唯一落地）** — 通过：数据已有、口径与开票记录一致、纯文字增强零新界面。

### 2026-12-02 第 5 轮「提 5 砍 4」（催办找对人）

1. **立项向导从确认方案带里程碑（S-06）** — 连续两轮排后，因触及「范围确认」门禁与批量草稿写库，需单独设计确认卡后再做。
2. **催办话术自动附上我方公司抬头/账户** — 需新增公司信息配置，违反「不发明需维护的配置表」。
3. **对接人电话一键拨号（tel:）** — 桌面端无意义，手机端系统拨号与当前「复制发微信」链路不一致，价值低。
4. **按渠道统计催办次数排行榜** — 属报表，且会催生「以次数论功」的坏激励。
5. **催办前核对对接人电话（本轮唯一落地）** — 通过：数据现成、零新接口、桌面与手机一致。

### 2026-12-03 第 6 轮「提 5 砍 4」（立项带入范围）

1. **立项时用大模型从方案正文猜功能清单** — 方案明细表本来就是结构化数据，用 AI 去重猜纯属绕远路，还会抽错条数。
2. **立项抽屉里内嵌全量范围编辑器** — 立项是"派单"动作，把范围编辑器塞进去会让抽屉臃肿；范围调整走已有的变更单链路。
3. **范围带入做成可勾选逐条挑** — 需求真实但复杂度过高，本轮先做"全量带入 + 变更可撤"，勾选留待有真实反馈再做。
4. **把 setup 返回结构改成对象** — 会破坏现有前端与其它调用方的 `Long` 契约，收益仅是提示文案，不值得。
5. **立项自动带入范围（本轮唯一落地）** — 通过：数据齐、幂等、复用既有 `addScope`，零新表零新菜单。

### 2026-12-03 第 7 轮「提 5 砍 4」（范围可见性）

1. **交付项目表加「范围条数」列** — 每行一次请求、列已在变多，违反减法；摘要放小节头更克制。
2. **项目详情内嵌范围编辑表** — 与变更单链路重复，且易绕过范围门禁直接改基线。
3. **范围条数写进项目列表页** — 列表页查询会多一次聚合，收益低。
4. **新增"范围健康度"评分** — 指标无依据，属伪亮点。
5. **小节头范围摘要（本轮唯一落地）** — 通过：零接口、无范围即隐藏、点击直达。

### 2026-12-03 第 8 轮「提 5 砍 4」（核实到账上下文）

1. **财务指令池内嵌完整回款台账抽屉** — 一个弹窗塞两套界面，反而慢。
2. **到账时自动按开票金额填实收** — 静默填数，违反「金额必须财务确认」。
3. **新增"查账核对"独立页** — 违反零新菜单。
4. **对账差异自动生成手续费平账单** — 需审批链配合，且应人工判断，不做。
5. **待办与弹窗带出期次/合同进度（本轮唯一落地）** — 通过：复用既有口径与权限，纯只读增强。

### 2026-12-03 第 9 轮「提 5 砍 4」（渠道级待办完成）

1. **手机端交付事项加"验什么"多行输入** — 价值一般，且推进状态机已有一键路径。
2. **渠道级待办完成时也写商机跟进（造一个虚拟商机）** — 污染商机数据，坚决不做。
3. **催款日志单独加一张"手机待办完成"表** — 新表新维护，现有催款日志语义正好。
4. **给渠道级待办做批量完成** — 催收须逐条留痕，批量完成等于造假。
5. **修复渠道级待办完成必报错（本轮唯一落地）** — 通过：真 Bug、影响每日操作、修复零副作用。

### 2026-12-03 第 10 轮「提 5 砍 4」（签了未开票催办）

1. **催开票话术自动带上对方开票资料（税号/地址）** — 需新配置与主体资料维护，超出本轮。
2. **给未开票行加"一键开票"按钮** — 已有「开票」按钮，重复。
3. **按开票金额倒排催办顺序** — 列表已按逾期排序，再加一层排序只是噪音。
4. **催办话术生成 PDF** — 属对外发送物，且话术本就是粘贴用，不做。
5. **签了未开票话术带合同号与天数（本轮唯一落地）** — 通过：纯文字增强，数据现成。

### 2026-12-03 第 11 轮「提 5 砍 4」（手机商机详情催办）

1. **新建"按商机催办"独立接口** — 与既有草稿接口重复，故改为同接口多参数。
2. **详情页内嵌催款日志编辑** — 又一处写账本入口，应走既有催收弹层。
3. **按商机催办时汇总该商机全部合同** — 多合同合并成一段话对方看不懂，取最新一份更清楚。
4. **手机详情加"已收/未收"大图表** — 违反减法与零图表铁律。
5. **手机商机详情催办（本轮唯一落地）** — 通过：复用同一接口与话术、权限不变。

### 2026-12-03 第 12 轮「提 5 砍 4」（底栏挤格）

1. **底栏改成可横向滑动 5 格** — 手机单手操作更难，且与「最多 4 格」既定设计冲突。
2. **按使用频率动态排序底栏** — 需埋点与存储，小团队不值得。
3. **把核账并入今日页（真正删格）** — 财务每天高频，删格反而更慢。
4. **给总控也放宽到 5 格** — 与既有减法决定矛盾。
5. **被挤格留入口胶囊（本轮唯一落地）** — 通过：不占格、不放松权限、无可用即不渲染。

### 2026-12-03 第 13 轮「提 5 砍 4」（商务的逾期入口）

1. **把老板的「这周要催的钱」放宽到商务** — 它算的是渠道级私账，越权。
2. **工作台直接内嵌逾期明细表** — 首页塞表格，几何级增负。
3. **按商务个人维度另写一套汇总 SQL** — 与台账口径重复，易对不上。
4. **本月新增"催办排行榜"** — 属报表且坏激励。
5. **工作台逾期摘要入口（本轮唯一落地）** — 通过：复用台账口径、0 条隐藏、点击直达筛选。

### 2026-12-03 第 14 轮「提 5 砍 4」（逾期清单批量复制）

1. **只复制当前页 10 行** — 页内行数少，用途有限，改为按筛选拉全量。
2. **生成 Excel 附件发送** — 属对外发送物，且导出功能已有。
3. **在台账页加"批量发催款"** — 静默外发，红线。
4. **逾期清单加收款账户等信息** — 需公司资料配置，超出本轮。
5. **复制逾期清单（本轮唯一落地）** — 通过：只读、按筛选、无数据不显示。

### 2026-12-03 第 15 轮「提 5 砍 4」（催完记一笔）

1. **复制话术时自动写一条催款日志** — 静默写账本，红线。
2. **催办抽屉内嵌日志编辑表单** — 与既有催款弹层重复，维护两套。
3. **所有宿主都显示「记一笔」** — 未接记录的页面会成死按钮，故默认关闭。
4. **催办后自动生成下次承诺** — 替对方承诺账期，越界。
5. **催完记一笔入口（本轮唯一落地）** — 通过：只跳转预填、人工确认、无宿主不显示。

### 2026-12-03 第 16 轮「提 5 砍 4」（逾期待办带金额）

1. **给待办按金额重排** — 会打乱既有「越早越急」的排序语义，风险大于收益。
2. **逾期待办内嵌进度条** — 列表里塞图表，视觉噪音。
3. **给所有待办都加金额** — 多数类型没有金额概念，会出现大量空值。
4. **金额用「万元」缩短** — 标题里需要精确对照到分，保留元更稳妥。
5. **逾期待办标题带金额（本轮唯一落地）** — 通过：纯文字增强、字段可复用、无数据自然不显示。

### 2026-12-03 第 17 轮「提 5 砍 4」（催办看合同进度）

1. **签本方合同时自动把商机改成赢单** — 商机阶段有「只能从谈判起赢单、回退要原因」的守卫，自动代改要么绕过守卫要么大半不生效，收益不值这个风险（已试，撤）。
2. **抽屉里画合同回款进度条** — 列表弹层里塞图表，与克制白冲突。
3. **催办时显示发票明细列表** — 与台账重复且弹层变长。
4. **把「还差」做成催办默认金额** — 会覆盖按到期期次的正确口径。
5. **催办显示合同已收/还差（本轮唯一落地）** — 通过：复用账本口径、顺手去重一条查询。

### 2026-12-03 第 18 轮「提 5 砍 4」（H5 暗色可读性）

1. **重做整套 H5 暗色配色** — 设计改动面过大，本轮只补齐实际看不清的三处。
2. **给 H5 加手动主题切换开关** — 新控件 + 新存储，非必要。
3. **把 H5 卡片底色改为纯黑** — 与既有克制风格不符，且对比过强。
4. **H5 全量替换所有十六进制色值** — 品牌前景色（`#fff` 按钮文字）本就不该变，机械替换会反向出错。
5. **暗色可读性修复（本轮唯一落地）** — 通过：只改变量，浅色端零感知。

### 2026-12-03 第 19 轮「提 5 砍 4」（H5 标题与返回键）

1. **引入前端路由管理 H5 导航** — 重写整站导航，超出修复范围。
2. **保存滚动位置并恢复（H5-17）** — 有价值，但依赖每页渲染结构，单独一轮做更稳。
3. **下拉刷新** — 交互新增，需防误触与手势冲突，本轮不做。
4. **给每个 tab 单独维护标题状态** — 多余一层状态，目标页一个映射表足够。
5. **切页签设标题并收起返回键（本轮唯一落地）** — 通过：小改、直击「不知道自己在哪」。

### 2026-12-03 第 20 轮「提 5 砍 4」（视觉铁律收口）

1. **用图标组件替换 ✓/✕** — 又引入图标库噪音，文字最克制。
2. **全站删除所有 box-shadow（含焦点环）** — 焦点环是无障碍必需，保留。
3. **统一改用 EmptyState/FormDrawer（W-44）** — 涉及 99 处，单独大改更合适。
4. **调整 aiprovider 卡片圆角为 0** — 与既有设计不冲突，非必要改动。
5. **清符号与弥散阴影（本轮唯一落地）** — 通过：直击一票否决项，零功能影响。

### 2026-12-03 第 21 轮「提 5 砍 4」（这周要催的钱行尾催办）

1. **承诺行也加催办** — 还款承诺是渠道级、没有对应合同，硬加会拿错合同。
2. **在该面板加"一键催全部"** — 面板已有「生成催款清单」，重复。
3. **卡单行显示每期明细** — 侧栏面板容量有限，明细留给抽屉。
4. **改 stuckDeals 排序按金额** — 现按卡住天数排更符合催收节奏。
5. **卡单行尾催办（本轮唯一落地）** — 通过：后端带出合同号、前端复用抽屉、无合同不显示。

### 2026-12-03 第 22 轮「提 5 砍 4」（缓存页的深链参数）

1. **关掉路由页签缓存** — 会牺牲整站切页速度，代价太大。
2. **切换时 push 新路由覆盖 query** — 会污染浏览器历史，后退行为变怪。
3. **在 onActivated 里无条件重拉** — 每次切回都打全量请求，浪费。
4. **给所有页面统一加 query 监听基建** — 抽公共层是好事，但本轮先把最常点的两处修对。
5. **两处深链参数改为响应式（本轮唯一落地）** — 通过：只在值变化时请求。

### 2026-12-03 第 23 轮「提 5 砍 4」（卡住起算日）

1. **新增「到期日」独立列** — 表格列已经很多，副行信息量相同且不占宽。
2. **在「卡在哪」标签里拼日期** — 标签会变得很长，破坏扫读。
3. **给起算日加 tooltip 悬浮层** — 手机上悬停不可用，不如直接显示。
4. **按起算日重排列表** — 现有排序（逾期金额优先）更符合催收优先级。
5. **天数副行显示起算日（本轮唯一落地）** — 通过：不新增列、口径与后端一致。

### 2026-12-03 第 24 轮「提 5 砍 4」（催办抽屉的空值文案）

1. **把「—」统一换成「不适用」** — 全站空值规范就是「—」，只在这两行特判更准确。
2. **为 arrears 补造一个期次名** — 数据里没有就是没有，不能捏造。
3. **把期次行整行隐藏** — 隐藏后用户会以为漏了信息。
4. **在抽屉顶部加黄色提示条** — 与克制白冲突，且信息量不足。
5. **按情形写明对应类别（本轮唯一落地）** — 通过：纯文案、零副作用。

### 2026-12-03 第 25 轮「提 5 砍 4」（承诺到期还剩几天）

1. **承诺行加倒计时进度条** — 与克制白冲突，且信息一句文字就够。
2. **承诺到期改红色加粗整行** — 颜色已在金额上体现，再加会噪。
3. **把日期改成只显示相对时间** — 绝对日期对账时仍需看，两者都留。
4. **承诺行也加催办按钮** — 承诺是渠道级、没有对应合同，会拿错合同。
5. **写清还剩/已超天数（本轮唯一落地）** — 通过：数据现成（`daysLeft`）、纯文案。

### 2026-12-03 第 26 轮「提 5 砍 4」（按筛选复制清单）

1. **全部未收齐也做复制** — 口径太宽，发群里没人看得懂。
2. **到账未核销也做复制** — 那是内部核销待办，不是催款对象。
3. **每类筛选各写一个复制函数** — 三段几乎一样，抽一张口径表更省。
4. **复制时附上渠道联系人电话** — 群发场景不便，也涉及隐私面扩大。
5. **按当前筛选复制清单（本轮唯一落地）** — 通过：复用同一取数与权限、口径按筛选切换。

### 2026-12-03 第 27 轮「提 5 砍 4」（到账未核销的可核期次）

1. **在列表里直接给「一键核销建议」并自动核** — 静默写账本，红线。
2. **显示可核期次的名称列表** — 一行放不下，具体核哪期交给核销弹层。
3. **按未核销金额倒排并给前三加标签** — 现有排序已按余额降序，重复。
4. **给没排计划的到账加「直接建计划」按钮** — 建计划涉及金额/期次语义，应走项目「收」页确认。
5. **显示可核期次数（本轮唯一落地）** — 通过：一句话分清「忘了核」与「核不了」。

### 2026-12-03 第 28 轮「提 5 砍 4」（补票号的上下文）

1. **加购方主体全称列** — 列太多，渠道 + 合同号已足够辨认。
2. **按发票金额区间筛选** — 待补清单通常很短，不需要。
3. **一键把「原表未记录」批量改成空值** — 反而丢失「没记过」的事实。
4. **补票号弹层里带出合同 PDF** — 需附件渲染，超出本轮。
5. **补票号时显示渠道与合同号（本轮唯一落地）** — 通过：两列字段直接取、不新增交互。

### 2026-12-03 第 29 轮「提 5 砍 4」（催办进度百分比）

1. **抽屉里加回款进度条** — 已有进度文字，弹层里再画条显得重。
2. **百分比保留两位小数** — 催款场景整数就够，小数反而干扰。
3. **后端新增 percent 字段** — 前端一次除法即可，无需扩接口。
4. **把进度放在标题旁** — 标题会变长，破坏克制。
5. **已收百分比并入合同已收行（本轮唯一落地）** — 通过：零接口、零副作用。

### 2026-12-03 第 30 轮「提 5 砍 4」（手机待办卡金额）

1. **把金额放在按钮文字里** — 按钮会变长，与「催办/处理完成/顺延」挤一行。
2. **金额单独占一行** — 手机列表密度下降，一屏能看到的待办变少。
3. **无金额时显示「金额未定」** — 噪音，且多数待办类型本就没有金额。
4. **按金额高低给待办排序** — 手机端按到期日更直观。
5. **副标题尾随金额（本轮唯一落地）** — 通过：零新请求、仅在收款类出现。

### 2026-12-03 第 31 轮「提 5 砍 4」（工作台前三单）

1. **列出全部逾期单** — 首页会把右侧栏撑成台账，违背减法。
2. **前三单再画条形图** — 纯文字列表更省版面。
3. **新增后端 top3 专用接口** — 复用 list 分页足够，避免多一个口径。
4. **前三单按渠道分组** — 分组后条数不稳定，前三单的本意是「马上打」。
5. **工作台前三单 + 行尾催办（本轮唯一落地）** — 通过：复用同一接口与权限、0 条不渲染。

### 2026-12-03 第 32 轮「提 5 砍 4」（本周要催清单完整性）

1. **把 5 条改成 10 条** — 侧栏会被撑长，仍解决不了「还有更多」的困惑。
2. **加「展开全部」手风琴** — 侧栏空间有限，点进台账更合适。
3. **复制清单只发合计不发明细** — 对方看不出哪笔。
4. **新增后端「本周催收明细」接口** — 现有组合已够，避免多一套口径。
5. **补「还有 N 笔」并让复制用全量（本轮唯一落地）** — 通过：修掉合计与明细不一致的真实问题。

### 2026-12-03 第 33 轮「提 5 砍 4」（详情缺项降噪）

1. **缺项提示完全删掉** — 会让人忘了补底价，反而更糟。
2. **保留一条橙色横幅汇总三项** — 橙色仍在，视觉重量没减。
3. **改成右上角浮动的待补角标** — 位置游离，容易被忽略。
4. **缺项时自动弹出补录抽屉** — 打断打开详情的正常动作。
5. **一行灰字 + 逐项补齐（本轮唯一落地）** — 通过：符合「零橙色横幅」规范，信息不丢。

### 2026-12-03 第 34 轮「提 5 砍 4」（手机合同回收进度）

1. **手机详情加回款进度条** — 已有的 `flowPanel` 进度条只在首页，详情再画会重复。
2. **单独新增「回收率」一行** — 与合同行同义，合并省一行。
3. **百分比保留一位小数** — 手机小屏，整数够用。
4. **为百分比新增后端字段** — 前端一次除法即可。
5. **合同行后缀已收百分比（本轮唯一落地）** — 通过：零接口、与桌面口径一致。

### 2026-12-03 第 35 轮「提 5 砍 4」（上次催款距今）

1. **按上次催款排序** — 会打乱「逾期金额优先」的既有排序，催收节奏反而变乱。
2. **超过 60 天才提示** — 催收窗口通常更短，30 天标黄更实用。
3. **在催办话术里也写「上次催是 N 天前」** — 对客户说这句话带指责意味，不放进话术。
4. **新增催款时间单独索引** — 目前数据量下不必要的设计负担。
5. **台账「上次催」列（本轮唯一落地）** — 通过：复用已有日志与跟进表、哨兵值处理干净。

### 2026-12-03 第 36 轮「提 5 砍 4」（催办看上次催款）

1. **抽屉里列历史催款记录** — 弹层会变长，具体历史去项目详情看。
2. **保留渠道级口径、额外标注** — 两套口径并存更容易说错话。
3. **没催过也显示「从没催过」** — 抽屉里这一行缺失即可，台账已有该列。
4. **把催款间隔写进话术** — 对客户带指责意味，不放进话术。
5. **按这一单显示上次催款（本轮唯一落地）** — 通过：顺手修掉渠道级口径串单的真实错误。

### 2026-12-03 第 37 轮「提 5 砍 4」（逾期按渠道集中度）

1. **画逾期渠道饼图** — 违反零图表铁律。
2. **列全部渠道的逾期** — 渠道多时会把汇总区撑长，前 3 个足够定位。
3. **新增「逾期按渠道」独立接口** — 汇总顺带带回更省一次往返。
4. **按合同数而不是金额排序** — 催收看钱，金额优先更实用。
5. **汇总内附前 3 渠道并可点筛（本轮唯一落地）** — 通过：复用同一口径、无数据不渲染。

### 2026-12-03 第 38 轮「提 5 砍 4」（台账回收百分比）

1. **把进度条加粗** — 视觉更重，数字更直接。
2. **百分比换成「已收齐/未收齐」标签** — 丢失程度信息。
3. **新增回收率列** — 列已够多，并入现有列。
4. **百分比保留小数** — 台账扫读要整数。
5. **已开票/已收列显示回收百分比（本轮唯一落地）** — 通过：纯文案。

### 2026-12-03 第 39 轮「提 5 砍 4」（到账未核销合计与复制）

1. **在到账未核销页面内嵌催办入口** — 这是内部核销事务，与催客户无关。
2. **按渠道分组展示** — 到账笔数通常很少，分组反而啰嗦。
3. **新增后端合计接口** — 前端一次 reduce 即可。
4. **复制时附带银行流水号** — 该字段未在列表返回，本轮不扩接口。
5. **合计 + 复制清单（本轮唯一落地）** — 通过：零后端改动、纯前端汇总。

### 2026-12-03 第 40 轮「提 5 砍 4」（逾期 90 天以上）

1. **按 30/60/90 三档拆开** — 汇总区域会变成小报表，一档足够点醒。
2. **新增「逾期账龄」筛选页签** — 新增页签等于增菜单，违背减法。
3. **给 90 天以上行加红色背景** — 颜色过重，灰字已够。
4. **单独开一个「坏账预警」告警列表** — 与提醒规则重复。
5. **汇总标出 90 天以上金额（本轮唯一落地）** — 通过：同口径、零新增交互。

### 2026-12-03 第 41 轮「提 5 砍 4」（收面板逾期天数）

1. **整行标红** — 会让已收齐的期次也变红，误导。
2. **新增「逾期天数」列** — 列已多，副行信息量相同。
3. **后端新增 overdueDays 字段** — 该面板数据已够算，不必扩接口。
4. **同时把「已收」列独立出来** — 两列并列会挤压宽度，合并成主副行更省。
5. **逾期天数 + 已收副行（本轮唯一落地）** — 通过：纯展示、口径自洽。

### 2026-12-03 第 42 轮「提 5 砍 4」（待办标题金额口径）

1. **标题改用「万元」缩写** — 待办行需要精确到元才能对上账，缩写会丢信息。
2. **同时显示整期与未收两个数** — 标题会变得很长，只保留「还差多少」。
3. **不开票类待办也补金额** — 那是开票依据，与应收余额不同义，容易误读。
4. **在标题里标出期次名之外的合同号** — 标题会过长，合同号在催办抽屉里已有。
5. **修正标题金额为未收余额（本轮唯一落地）** — 通过：直击会当面被纠正的错数。

### 2026-12-03 第 43 轮「提 5 砍 4」（开票未收带金额）

1. **按合同已开票总额显示** — 一张合同可能开了多张票，逐票更准确。
2. **显示该期应收余额** — 那是收款口径，不是这张票的口径。
3. **「验收了未开票」也补金额** — 那是待开票金额，语义不同，本轮先不动以免混口径。
4. **开票未收与逾期合并成一条** — 两种断点不同，合并会说不清下一步。
5. **开票未收待办带发票净额（本轮唯一落地）** — 通过：与红冲口径同源、零新增交互。

### 2026-12-03 第 44 轮「提 5 砍 4」（验收未开票带金额）

1. **显示本期应收全额** — 已开过一部分的期次会虚高。
2. **显示该里程碑对应的全部金额** — 一个里程碑可能挂多期，逐期更准。
3. **顺带给「签了未开票」也补金额** — 那条已在催办抽屉里按合同口径给出，重复。
4. **给验收类待办加「一键开票」** — 涉及金额与期次选择，必须走开票表单确认。
5. **验收未开票待办带待开票金额（本轮唯一落地）** — 通过：口径同源、零交互变更。

### 2026-12-03 第 45 轮「提 5 砍 4」（金额格式化收口）

1. **后端拼「万元」字符串** — 货币格式属于展示层，后端拼字符串下次还要再改。
2. **在标题里保留原始元金额并另加一行** — 同一信息出现两次。
3. **改成 tooltip 显示精确金额** — 手机上悬停不可用。
4. **同时改手机端标题格式** — 手机端第 30 轮已单独渲染金额，本次不重复改。
5. **金额交给前端格式化（本轮唯一落地）** — 通过：一处口径、两端一致。

### 2026-12-03 第 46 轮「提 5 砍 4」（催办精确金额）

1. **只显示精确金额** — 一眼看不出量级，万元缩写更直观。
2. **只在 hover 显示精确值** — 手机上悬停不可用。
3. **在话术里也写精确金额** — 对客户的微信不需要报分，反而显得啰嗦。
4. **新增后端精确金额字段** — 同一数字，前端已有格式化工具。
5. **万元 + 精确括号（本轮唯一落地）** — 通过：统一走 useChannelFormat。

### 2026-12-03 第 47 轮「提 5 砍 4」（手机核账上下文）

1. **手机端单独再写一套上下文渲染** — 复用 `receiptContext` 即可，避免两端漂移。
2. **把上下文塞进字段 label** — 可读性差。
3. **确认前强制二次确认弹窗** — 打断流程，信息给到就够。
4. **给开票弹层也强行显示合同金额** — 开票关心的是票面金额，不相关。
5. **手机确认到账带上下文（本轮唯一落地）** — 通过：与桌面同一函数、无数据自动隐藏。

### 2026-12-03 第 48 轮「提 5 砍 4」（分组金额合计）

1. **每个分组都显示合计（含 0 万）** — 会产生大量「0 万」噪音。
2. **按金额重排分组** — 与「越急越前」的现有排序冲突。
3. **在分组头画金额条形图** — 违反零图表。
4. **新增后端分组汇总** — 前端已有数据，多一次接口不划算。
5. **分组头金额合计（本轮唯一落地）** — 通过：零接口、无金额不显示。

### 2026-12-03 第 49 轮「提 5 砍 4」（催办还差金额精确）

1. **三处金额全改精确** — 一行会过长，主数保留万元更好扫读。
2. **去掉百分比** — 百分比比小数更有感知。
3. **将精确值写进话术** — 对客户没必要报到分。
4. **新增后端「还差」精确字段** — 同一数字，前端格式化即可。
5. **还差金额给到分（本轮唯一落地）** — 通过：与第 46 轮口径一致。

### 2026-12-03 第 50 轮「提 5 砍 4」（手机催办摘要）

1. **把桌面抽屉整套事实搬上手机** — 小屏放不下，只给最关键两项。
2. **只在 toast 里提示金额** — 一闪而过，核对不了。
3. **摘要写进话术正文** — 话术是发给对方的，内部核对信息不该混进去。
4. **新增后端摘要字段** — 前端用已有字段拼装即可。
5. **弹层摘要（本轮唯一落地）** — 通过：与桌面同口径、无数据不显示。

### 2026-12-03 第 51 轮「提 5 砍 4」（超范围事项的下一步）

1. **给现场放行「继续做」按钮** — 等于绕过范围确认门禁，绝对不行。
2. **自动给 PM 发通知** — 涉及外发通道，超出本轮。
3. **点击弹窗说明详情** — 移动端多一次点击，文案直接显示更快。
4. **隐藏整条待办** — 现场看不到反而会忘。
5. **补一行下一步说明（本轮唯一落地）** — 通过：不影响任何权限判断。

### 2026-12-03 第 52 轮「提 5 砍 4」（补票号上下文）

1. **弹窗里内嵌发票图片** — 附件渲染超出本轮，且多数导入票没有扫描件。
2. **补票号时强制二次校验格式** — 发票号格式各省不同，硬校验会误拦。
3. **前端查重发票号** — 后端签发已做唯一性校验，前端查重会多一次请求。
4. **把购方税号也显示出来** — 该字段当前未随列表返回。
5. **补票号弹窗显示项目/渠道/合同/金额/日期（本轮唯一落地）** — 通过：纯展示、零接口。

### 2026-12-03 第 53 轮「提 5 砍 4」（待补票号清单）

1. **给待补列表加分页** — 这类记录量小，分页反而多一步。
2. **按金额排序** — 补票号看的是「缺哪张」，不是钱多钱少。
3. **复制时附上发票图片链接** — 附件未随列表返回。
4. **把到账未核销与待补票号合并成一页** — 两类断点不同，合并会失焦。
5. **待补票号合计与复制（本轮唯一落地）** — 通过：复用同一合计行样式，附带修掉模板隐患。

### 2026-12-03 第 54 轮「提 5 砍 4」（分享页提示）

1. **分享页增加回款/开票进度** — 会扩大对外暴露范围，属于需要老板拍板的口径决定，无人值守不做。
2. **到期后自动隐藏页面** — 后端已控制，前端重复判断只会两头不一致。
3. **给分享页加导出 PDF** — 属对外发送物，需另行确认。
4. **把访问次数做成图表** — 无意义的小数字。
5. **到期提示 + 查看次数（本轮唯一落地）** — 通过：仅用已下发字段、零权限变更。

### 2026-12-03 第 55 轮「提 5 砍 4」（列表空状态）

1. **给所有列表统一换 EmptyState 组件** — 涉及 99 处（W-44），应单独一轮做。
2. **空状态里放插图** — 违反克制白与极简。
3. **空状态加「去登记到账」按钮** — 该入口在项目详情里，跳过去反而绕。
4. **用原生 el-empty 默认文案** — 默认文案是空的，等于没改。
5. **两处专用列表写明为什么空（本轮唯一落地）** — 通过：纯文案。

### 2026-12-03 第 56 轮「提 5 砍 4」（催款清单小计）

1. **把每行再标一次分类** — 行内已有「承诺还款」「卡 N 天」，重复。
2. **按渠道分组再合计** — 群里发清单通常按金额看，渠道已在行内。
3. **新增后端分类合计字段** — 前端按 key 前缀即可区分。
4. **清单尾部附公司抬头** — 需新增公司信息配置。
5. **两个小计并入首行（本轮唯一落地）** — 通过：零接口、零口径变更。

### 2026-12-03 第 57 轮「提 5 砍 4」（详情催办后记一笔）

1. **跳转到回款台账去记** — 跨页跳转丢失上下文，还要重新找单。
2. **在催办抽屉里直接写日志** — 与已有催收弹层重复。
3. **自动静默写一条日志** — 违反「人工确认才落库」。
4. **给所有宿主统一开启入口** — 未接记录能力的宿主会成死按钮，仍按需开启。
5. **详情页接同一条记录链路（本轮唯一落地）** — 通过：与台账体验一致、落到同期。

### 2026-12-03 第 58 轮「提 5 砍 4」（整行点开催办）

1. **去掉行尾催办按钮** — 有人习惯点按钮，去掉反而困惑。
2. **整行点开永远进详情** — 这就是要改的问题本身。
3. **对非收款类也改跳转** — 那些类型没有可催的合同，改了会点不动。
4. **双击才催办** — 隐藏交互，没人会发现。
5. **整行催办 + 看项目链接（本轮唯一落地）** — 通过：默认路径更贴近意图，退路保留。

### 2026-12-03 第 59 轮「提 5 砍 4」（开票未收也要露面）

1. **再拆一块「开票未收」独立面板** — 首页侧栏会长出一条同类卡片，重复。
2. **标题固定写「未收」** — 不够具体，看不出卡在哪一步。
3. **两种都在时只显示金额合计** — 混口径，说不清。
4. **新增后端聚合字段** — 现有 `counts` 已够。
5. **按主要矛盾切换标题与主数（本轮唯一落地）** — 通过：零接口、无值不显示。

### 2026-12-03 第 60 轮「提 5 砍 4」（手机催办带上上次催款）

1. **手机端也显示历史催款列表** — 小屏塞不下，摘要一句够用。
2. **没有权限时显示「无记录」** — 会把权限缺失误读成「从没催过」，必须省略。
3. **在催办话术正文里提上次催** — 对客户带指责意味。
4. **新增手机专用接口** — 同一 `chase-draft` 已返回该字段。
5. **摘要追加上次催款间隔（本轮唯一落地）** — 通过：字段现成、无权限自动省略。

### 2026-12-03 第 61 轮「提 5 砍 4」（承诺行记催款）

1. **承诺行也给「催办」话术** — 承诺是渠道级、没有合同号，硬套会拿错合同。
2. **自动写一条催款记录** — 静默写账本。
3. **在同面板里内嵌催款表单** — 侧栏太窄，复用弹层更稳。
4. **给所有行都加「记催款」** — 卡单行已有「催办」，两个按钮并存会让人犹豫。
5. **承诺行「记催款」（本轮唯一落地）** — 通过：权限同源、人工确认。

### 2026-12-03 第 62 轮「提 5 砍 4」（收面板合计）

1. **在表格底部加合计行** — 表格脚会和操作列挤在一起，标题旁更省。
2. **统计已作废/取消期次** — 只算有效期次才与收款进度一致。
3. **新增后端汇总字段** — 数据已在列表里，前端加总即可。
4. **同时显示已开票** — 已开票列已有，再进标题会拥挤。
5. **标题旁三数合计（本轮唯一落地）** — 通过：同口径、零接口。

### 2026-12-03 第 63 轮「提 5 砍 4」（角色落地页）

1. **给这两个角色单独做专属首页** — 新增页面等于加菜单负担。
2. **落地页再按权限二次判断可访问性** — 需要读路由表，先按最简改法；后续如发现无权限再另行处理。
3. **把研发也改到工作台** — 研发的日常入口是代码仓库，保持现状。
4. **按角色改菜单默认展开** — 与本次问题无关。
5. **补齐两角色落地页（本轮唯一落地）** — 通过：一行名单修正，风险极低。

### 2026-12-03 第 64 轮「提 5 砍 4」（筛选空状态）

1. **筛选后为空仍用原文案** — 正是要解决的问题。
2. **自动切回「全部」** — 会让人以为筛选失败。
3. **空状态里再列其他类型数量** — 信息过载。
4. **加插图提示** — 违反克制白。
5. **区分整体为空与筛选为空（本轮唯一落地）** — 通过：纯文案 + 一个回退入口。

### 2026-12-03 第 65 轮「提 5 砍 4」（台账带合同号）

1. **新增「合同编号」独立列** — 表格列已多，副行信息量相同。
2. **同时显示对方合同编号** — 台账对账以本方合同为准，混入对方编号反而要分辨。
3. **合同号做成可点跳转合同页** — 链接会抢走项目名的点击，先只展示。
4. **只在导出里带合同号** — 屏幕上对账时也需要。
5. **副行显示合同号（本轮唯一落地）** — 通过：零交互、字段现成。

### 2026-12-03 第 66 轮「提 5 砍 4」（台账复制清单补合同号）

1. **清单只补合同号不改金额精度** — 对账仍会差几分，两处一起改才一致。
2. **在清单里附上期次名** — 台账按合同聚合，逐期核对交给催办抽屉。
3. **按渠道分组输出** — 群里通常直接看谁欠多少，分组反而长。
4. **清单加时间戳** — 群里发消息自带时间，多余。
5. **清单补合同号 + 精确金额（本轮唯一落地）** — 通过：与第 46/49 轮精度统一。

### 2026-12-03 第 67 轮「提 5 砍 4」（清单精度统一）

1. **把屏幕上的金额也全改精确** — 表格会变宽，扫读变慢。
2. **只在合计处精确** — 逐笔仍对不上，等于没修。
3. **抽出公共的清单拼装函数** — 三份清单结构不同，抽象收益有限。
4. **在三份清单里加抬头** — 需公司配置，与本轮无关。
5. **三份清单统一精确到分（本轮唯一落地）** — 通过：纯格式化替换。

### 2026-12-03 第 68 轮「提 5 砍 4」（汇总计数轻量化）

1. **给 summary 加请求级缓存** — 汇总随数据变化而变，缓存反而制造脏读风险。
2. **把两个计数挪到前端按需请求** — 筛选条要显示条数，仍要在首屏拿到。
3. **去掉这两个筛选项** — 它们是财务日常核对入口，不能删。
4. **把整份列表改成两张视图** — 数据库改动过大。
5. **独立轻量计数（本轮唯一落地）** — 通过：同条件、单测锁一致性。

### 2026-12-03 第 69 轮「提 5 砍 4」（H5 视角过滤）

1. **取消视角切换条** — 一人多职时正需要区分，删了更乱。
2. **按角色而不是待办类型过滤** — 兼职员工能力取并集，按角色会漏。
3. **服务端按视角返回** — 一次 bootstrap 已返回全量，前端过滤更省往返。
4. **给每个视角加自定义配置** — 违反「不新增配置」。
5. **按待办类型分视角过滤（本轮唯一落地）** — 通过：与桌面分组语义对齐。

### 2026-12-03 第 70 轮「提 5 砍 4」（视角过滤的回补提示）

1. **直接把其他职能待办也列出来** — 视角失去意义。
2. **在视角胶囊上加角标** — 手机顶栏空间紧张。
3. **过滤时弹 toast** — 每次切视角都弹，很烦。
4. **只在没有本职能待办时才提示** — 有本职能待办时同样可能漏看其他事。
5. **分组底部一行回补提示（本轮唯一落地）** — 通过：不占视线、只在有隐藏项时出现。

### 2026-12-03 第 71 轮「提 5 砍 4」（全部视图的类型标签）

1. **恢复标题里的类型前缀** — 又把商机名重复一遍，更啰嗦。
2. **用颜色区分类型** — 颜色已被风险与金额占用，再加一套会乱。
3. **行尾加类型按钮** — 按钮区已挤，标签更克制。
4. **只在有金额的行显示类型** — 类型与金额无关，应统一。
5. **非筛选视图下补类型标签（本轮唯一落地）** — 通过：不重复、不抢眼。

### 2026-12-03 第 72 轮「提 5 砍 4」（签了未开票的权限死胡同）

1. **把「开票」按钮直接放开给商务** — 开票会直接动账本，必须由财务/开票权限执行。
2. **没权限就隐藏整行操作** — 那一行就彻底没入口了。
3. **点下去再提示无权限** — 就是现在的 403 体验。
4. **新增独立「申请开票」接口** — 财务指令池已经是这条链路。
5. **按权限在「开票 / 通知开票 / 查看」之间切换（本轮唯一落地）** — 通过：复用既有指令池，附幂等键。

### 2026-12-03 第 73 轮「提 5 砍 4」（登记到账的权限死胡同）

1. **把到账登记权限开放给商务** — 到账是资金流水，必须财务口径。
2. **无权限就隐藏整行操作** — 又回到没有入口的问题。
3. **与「催办」合并成一个按钮** — 一个是内部流程、一个是对外沟通，语义不同。
4. **新增专用「申请查账」接口** — 指令池已覆盖。
5. **按权限在「登记到账 / 请查到账 / 查看」间切换（本轮唯一落地）** — 通过：与第 72 轮同一套做法。

### 2026-12-03 第 74 轮「提 5 砍 4」（台账逐行按钮权限）

1. **把「填发票号」权限开放给所有看台账的人** — 改票号会改动发票记录，不能放。
2. **隐藏整格留白** — 会让人以为页面没渲染。
3. **把提示做成 toast** — 静态提示更清楚。
4. **统一改造成权限指令组件** — 需要一个公共组件，超出本轮。
5. **补齐两处按钮权限（本轮唯一落地）** — 通过：同一套判断方式、零新接口。

### 2026-12-03 第 75 轮「提 5 砍 4」（手机提醒到账未核销）

1. **手机上直接做核销** — 核销要选期次与金额，小屏易错，先只做提醒。
2. **把未核销拆成待办列在核账页** — 与指令列表混排会分不清两类活。
3. **新增手机专用接口** — 台账接口已够。
4. **提示里列出每笔明细** — 小屏放不下，指回台账更清楚。
5. **核账页顶部一行提醒（本轮唯一落地）** — 通过：失败不阻断主流程。

### 2026-12-03 第 76 轮「提 5 砍 4」（待拍板的等待时长）

1. **按等待时长倒排** — 后端已按提交时间正序，倒排会让新单沉底。
2. **给超 3 天加红色** — 已有金额与状态，颜色再加会乱。
3. **新增后端 daysWaiting 字段** — 前端按 createTime 算即可。
4. **在提示里列审批历史** — 信息过载。
5. **标出等了几天（本轮唯一落地）** — 通过：零接口、一眼可辨。

### 2026-12-03 第 77 轮「提 5 砍 4」（手机推进反馈）

1. **用 alert 弹窗确认** — 打断操作，toast 已够。
2. **推进后跳回列表顶部** — 现场还要接着做下一条，滚动位置要保留。
3. **新增后端返回下一步建议** — 状态机已固定，前端文案即可。
4. **加音效或震动** — 浏览器支持不一致，且嘈杂。
5. **推进后 toast 一句人话（本轮唯一落地）** — 通过：零接口、零副作用。

### 2026-12-03 第 78 轮「提 5 砍 4」（逾期格可点）

1. **点进回款台账** — 手机没有台账页，核账才是手机侧的入口。
2. **同样让「已开票 / 已回款」也可点** — 那两格没有对应手机页面。
3. **改成整块面板可点** — 会把「取消关联」之类误触范围放大。
4. **加下划线提示可点** — 视觉噪音，光标变化已足够。
5. **逾期格按能力可点（本轮唯一落地）** — 通过：无权限不绑定，零接口。

### 2026-12-03 第 79 轮「提 5 砍 4」（顺延显示日期）

1. **加自定义日期选择** — 后端只接受三个预设，加了会不一致。
2. **改成显示星期几** — 用户对账看日期更直接。
3. **在列表卡片上显示顺延后的日期** — 顺延后卡片本来就按新到期日重排。
4. **新增后端返回日期** — 前端按同一规则算即可。
5. **选项与 toast 都带日期（本轮唯一落地）** — 通过：规则与后端逐条对齐。

### 2026-12-03 第 80 轮「提 5 砍 4」（Safari 日期解析）

1. **在公共组件里统一封装日期范围** — 需要重构 66 个页面，收益与风险都不划算，先做等价替换。
2. **改成字符串 '00:00:00'** — Element Plus 的 default-time 需要 Date 对象。
3. **用 dayjs 解析** — 引入额外依赖调用，本地构造已足够。
4. **只改 channel 目录** — infra 页有同样问题，一并修更彻底。
5. **批量等价的本地构造（本轮唯一落地）** — 通过：语义不变、跨浏览器一致。

### 2026-12-03 第 81 轮「提 5 砍 4」（未核销压了几天）

1. **按压的天数重排列表** — 现按未核销金额降序，两者都有意义，展示即可。
2. **超过 30 天标红** — 金额已经是红色，再加一层红会分不清主次。
3. **新增后端 daysSince 字段** — 前端由到账时间算即可。
4. **在合计里加平均值** — 小样本下平均值无意义。
5. **到账时间下方显示距今（本轮唯一落地）** — 通过：纯展示、零接口。

### 2026-12-03 第 82 轮「提 5 砍 4」（催款面板空态说明）

1. **给空态加“去创建承诺”按钮** — 承诺是谈出来的，不是点出来的。
2. **空态里列最近 3 笔已收款** — 与「要催的钱」语义相反。
3. **统一改 EmptyState 组件（W-44）** — 涉及 99 处，单独做。
4. **空态隐藏整个面板** — 面板本身就是提醒“这里该有东西”。
5. **补一句来源说明（本轮唯一落地）** — 通过：纯文案。

### 2026-12-03 第 83 轮「提 5 砍 4」（清单合计按分累加）

1. **全站所有金额合计都替换** — 涉及几十处，本轮先把「发出去给别人看」的三处改对。
2. **引入 decimal.js 之类的库** — 为一个求和引依赖不划算。
3. **后端再算一遍合计** — 清单是前端拼的，加接口只为合计不必要。
4. **改用 toFixed 显示而不改累加** — 只是把误差藏起来，相减时照样出错。
5. **三处清单合计按分累加（本轮唯一落地）** — 通过：工具函数可复用，逐笔与合计一致。

### 2026-12-03 第 84 轮「提 5 砍 4」（工作台合计精度）

1. **后端统一计算所有合计** — 前端多处已各自计算，改造成本高。
2. **只改分组合计** — 清单合计也会被转发出去，一并改。
3. **在 sumAmounts 里做四舍五入显示** — 那是格式化的事，求和要保持精确。
4. **加全局金额类型** — 前端没有强类型金额体系，本轮不做。
5. **两处合计统一按分累加（本轮唯一落地）** — 通过：复用第 83 轮工具。

### 2026-12-03 第 85 轮「提 5 砍 4」（合并页列设置隔离）

1. **给每个页签传独立的 storageKey** — 要改 10 个合并页的用法，改动大。
2. **用 history.push 而非 replace** — 每次切页签都进历史，后退行为变怪。
3. **把页签状态存在 localStorage 而不进 URL** — 与「?tab= 直达」冲突。
4. **每次切换都强制刷新页面** — 体验更差。
5. **切换时同步 query（本轮唯一落地）** — 通过：一处改动覆盖全部合并页。

### 2026-12-03 第 86 轮「提 5 砍 4」（H5 输入框自适应）

1. **无限长高** — 会把页面顶飞，5 行封顶。
2. **改成点击展开全屏编辑** — 多一步操作。
3. **Enter 改为换行、按钮发送** — 手机用户习惯 Enter 发送，保持现状。
4. **加字数计数器** — 输入框已经很小，再加一行更挤。
5. **输入自动增高 + 发送后复位（本轮唯一落地）** — 通过：纯交互增强。

### 2026-12-03 第 87 轮「提 5 砍 4」（跨年时间显示）

1. **全部显示完整年月日** — 手机列表会变长，同年用短格式更清爽。
2. **只在不同年份时加“去年”两字** — 跨两年以上就说不清。
3. **加相对时间（N 天前）** — 对账还是要绝对日期。
4. **同时改桌面端时间格式** — 桌面用 Element 的日期组件，本轮只修手机端。
5. **跨年带年份（本轮唯一落地）** — 通过：够用且不占宽。

### 2026-12-03 第 88 轮「提 5 砍 4」（H5 图标）

1. **新做一套品牌图标设计** — 设计工作超出本轮，先用现有 logo 生成正确尺寸。
2. **加 Service Worker 离线缓存** — 缓存策略需要严谨设计，先不做半成品。
3. **把 logo 转成 SVG 图标** — 现有素材是位图。
4. **同时改桌面 favicon** — 桌面已有可用图标，与本轮无关。
5. **生成正确尺寸 PNG + apple-touch-icon（本轮唯一落地）** — 通过：一次到底，零逻辑改动。

### 2026-12-03 第 89 轮「提 5 砍 4」（收件箱假保存）

1. **把按钮改成「仅保存待确认」并去掉入库** — 有权限的人还得再跑一趟电脑。
2. **无权限时隐藏按钮** — submit 已经把记录落成待确认，按钮有其意义。
3. **改用原生 confirm 二次确认** — 多一步，结果提示已足够。
4. **新增手机专用入库接口** — adopt 已经是这条链路。
5. **按权限真入库、否则如实提示（本轮唯一落地）** — 通过：复用既有接口，不再假保存。

### 2026-12-03 第 90 轮「提 5 砍 4」（多卡标题）

1. **多卡时弹层改成逐卡编辑** — 交互变重，本轮先用最小改动保证不丢信息。
2. **多卡时禁用标题输入** — 用户仍然需要写一句自己的话。
3. **把标题覆盖到每张卡** — 会让 AI 拆出的不同事项都变成一个名字。
4. **新增后端字段存用户标题** — 跟进卡已能承载。
5. **多卡插入一条跟进卡（本轮唯一落地）** — 通过：不丢信息、不改单卡行为。

### 2026-12-03 第 91 轮「提 5 砍 4」（他人投递的忽略按钮）

1. **把「忽略」放给所有人** — 会改动后端权限口径，等于放宽「只能忽略自己投的」这条防错规则。
2. **他人条目整条隐藏** — 协作时需要看到别人投了什么。
3. **点击后再提示无权限** — 这正是要消灭的体验。
4. **新增后端 canIgnore 字段** — 前端已有 userId 可判断，不必扩接口。
5. **按投递人显隐「忽略」（本轮唯一落地）** — 通过：与后端同口径、不放松权限。

### 2026-12-03 第 92 轮「提 5 砍 4」（H5 无障碍）

1. **把所有可点 div 改成 button** — 改动面大且会破坏既有样式，本轮先修弹层与提示。
2. **引入无障碍组件库** — 单文件 H5 不引额外依赖。
3. **加焦点陷阱** — 逻辑复杂，先保证 Esc 关闭与读屏可识别。
4. **只给催办弹层加** — 其它弹层同样需要，统一走一个函数。
5. **弹层 role + Esc + toast aria-live（本轮唯一落地）** — 通过：统一入口、自动解绑。

### 2026-12-03 第 93 轮「提 5 砍 4」（手机网络异常提示）

1. **加自动重试 3 次** — 弱网下反而放慢反馈，先让用户看懂发生了什么。
2. **加离线缓存页面** — 需要 Service Worker + 缓存策略，单独做。
3. **把 AbortError 也当网络错误** — 用户主动切页会看到假的「断网」，不能这么处理。
4. **统一弹 alert** — 打断操作，toast 已够。
5. **两处 fetch 都翻译（本轮唯一落地）** — 通过：区分离线与服务不可用。

### 2026-12-03 第 94 轮「提 5 砍 4」（退出清草稿）

1. **退出时刷新整页** — 能清干净但会丢掉登录页输入的内容与滚动状态。
2. **加二次确认「清空草稿？」** — 退出本来就要走，多一步没必要。
3. **只清聊天不清随手记** — 两类草稿都可能含敏感信息，一起清。
4. **把草稿存本地供下一个人恢复** — 正好是越权风险，反向操作。
5. **登出时清空两处草稿与身份缓存（本轮唯一落地）** — 通过：与既有清理逻辑合并。

### 2026-12-03 第 95 轮「提 5 砍 4」（待办按指纹定位）

1. **去掉 id 兜底改用指纹作为唯一键** — 旧卡片/历史数据没有指纹，仍需回落。
2. **让后端不再使用兜底 id** — 会改动多处风险的构造逻辑，风险大于收益。
3. **按标题匹配任务** — 标题可能重复且会随文案调整失效。
4. **点击后再让用户确认是哪一条** — 多一步交互，指纹已能唯一确定。
5. **优先指纹、回落 id+kind（本轮唯一落地）** — 通过：向后兼容、逻辑简单。

### 2026-12-03 第 96 轮「提 5 砍 4」（记一笔入口可见性）

1. **给所有角色都开通投递权** — 等于放宽权限，不安全。
2. **没权限时点击弹提示** — 仍是点开才发现，不如不出现。
3. **把这条挪进助手抽屉** — 它就是打开助手/收件的入口，挪进去循环了。
4. **改成可配置显示** — 违反「不新增配置」。
5. **按实际能力显隐（本轮唯一落地）** — 通过：零接口、零权限变更。

### 2026-12-03 第 97 轮「提 5 砍 4」（报价标签金额格式）

1. **显示精确金额** — 下拉项空间有限，万元更易读。
2. **去掉结算价只留版本号** — 选报价时结算价是关键依据。
3. **改成 tooltip 显示精确值** — 下拉项不支持悬停。
4. **在缓存层做格式化** — 缓存应存原始值，展示层再格式化。
5. **标签按万元显示（本轮唯一落地）** — 通过：与全站格式统一。

### 2026-12-03 第 98 轮「提 5 砍 4」（预测面板口径说明）

1. **改成「预计收款」并去掉加权说明** — 反而更容易被当成确定数。
2. **加免责声明段落** — 侧栏空间有限，一句话就够。
3. **改成只显示不折算的原始应收** — 那就和台账逾期重复了。
4. **把权重公式写出来** — 一线不看公式，只关心能不能当真。
5. **一句话说明它是趋势估算（本轮唯一落地）** — 通过：纯文案。

### 2026-12-03 第 99 轮「提 5 砍 4」（登录失败提示）

1. **自动重试 3 次再报错** — 弱网下等待更久，用户更迷茫。
2. **提示里带上服务器地址** — 一线看不懂也不该暴露。
3. **统一改成「请检查网络」** — 和服务故障混在一起。
4. **改动登录接口返回文案** — 后端已有更具体的错误码文案，本轮只补网络层。
5. **登录网络异常分档提示（本轮唯一落地）** — 通过：与 api() 同口径。

### 2026-12-03 第 100 轮「提 5 砍 4」（汇总口径自洽）

1. **把 90 天以上改成按合同整体估算** — 正是要修的那个错。
2. **只加断言不改代码** — 断言会红，说明必须改。
3. **把逾期总额也改成逐期** — 已经是逐期口径，无需动。
4. **在前端做一致性校验** — 口径问题要在 SQL 层修。
5. **逐期统计 + 自洽断言（本轮唯一落地）** — 通过：一处修正、一条断言锁死。

### 2026-12-04 第 101 轮「提 5 砍 4」（只看从没催过）

1. **前端只在当页过滤** — 翻页就不准，必须走查询。
2. **加一个「最久没催」排序** — 会打乱逾期金额优先的排序语义。
3. **把「从没催过」做成独立筛选页签** — 等于加一档筛选状态，已有 focus 够用。
4. **同时统计催款日志与跟进的时间取较大值再筛** — 与「从没催过」是两件事，先做这个更常见的问法。
5. **勾选式附加筛选（本轮唯一落地）** — 通过：可与任意 focus 叠加、零新增页面。

### 2026-12-04 第 102 轮「提 5 砍 4」（清单带催款痕迹）

1. **无权限时写「未知」** — 群里出现「未知」反而引人追问。
2. **写「从没催过」** — 无权限时是假信息，风险更大。
3. **在清单里带上催款次数** — 需再查一次聚合，收益不如间隔直接。
4. **只给老板版清单加** — 商务自己发清单也需要这条信息。
5. **有值才写「上次催 N 天前」（本轮唯一落地）** — 通过：不泄露、不造假。

### 2026-12-04 第 103 轮「提 5 砍 4」（三单带催款间隔）

1. **按「从没催过」重排三单** — 会打乱「金额优先」的既有排序，先展示信息更稳妥。
2. **无权限时标「从没催过」** — 假信息。
3. **在三单里加催办之外的「记催款」** — 三单是合同级，已有催办入口。
4. **把间隔做成颜色** — 颜色已被逾期金额占用。
5. **有值才显示间隔（本轮唯一落地）** — 通过：不泄露、不造假。

### 2026-12-04 第 104 轮「提 5 砍 4」（催办失败原因）

1. **任何错误都展示原文** — 会把 axios 的英文报错甩给用户。
2. **都关抽屉** — 网络抖动时关掉反而不方便重试，只对业务原因关闭。
3. **在抽屉里放一个「重试」按钮** — 业务原因重试也没用。
4. **改成 toast 后保留空抽屉** — 用户仍会盯着空白区域。
5. **业务原因才提示并关闭（本轮唯一落地）** — 通过：区分可重试与不可重试。

### 2026-12-04 第 105 轮「提 5 砍 4」（跨天自动刷新）

1. **每分钟轮询刷新** — 耗电、耗流量，且会打断阅读。
2. **跨天就整页 reload** — 会丢登录外的页面状态且闪屏。
3. **详情页也强制刷新** — 可能冲掉正在填的表单。
4. **加显式「刷新」按钮** — 用户不会想到点。
5. **回到前台且跨天才刷新主标签页（本轮唯一落地）** — 通过：不打扰、只在必要时。

### 2026-12-04 第 106 轮「提 5 砍 4」（复制跟随筛选）

1. **复制后追加一句「本清单未含已催过的」** — 治标，数据源头不一致仍会出错。
2. **勾选时禁用复制按钮** — 反而少了一个常用操作。
3. **另开一个「复制全部逾期」按钮** — 两个按钮容易点错。
4. **在前端对结果再过滤一次** — 依赖拿不到的催款字段，做不到。
5. **复制沿用当前筛选（本轮唯一落地）** — 通过：一处补参、口径统一。

### 2026-12-04 第 107 轮「提 5 砍 4」（筛选条数）

1. **在筛选条里单独加一项「从没催过（N）」** — 会与勾选框重复，两处都能点容易混淆。
2. **在汇总区加一个统计卡片** — 一个筛选条件不值得占一格。
3. **只在 hover 时显示** — 手机上不可用。
4. **勾选前也显示预估数** — 需要额外一次查询，收益不抵成本。
5. **勾选后标签内显示条数（本轮唯一落地）** — 通过：零新请求（本就重查）。

### 2026-12-04 第 108 轮「提 5 砍 4」（工作台直达从没催过）

1. **在工作台直接内嵌这张列表** — 侧栏放不下，且与台账重复。
2. **把「从没催过」做成独立页签** — 等于加菜单。
3. **只在工作台显示条数不带跳转** — 看到数字还得自己找入口。
4. **跳转时清空其他筛选** — 用户可能还选了渠道，应保留。
5. **一键带参跳转（本轮唯一落地）** — 通过：只在原路径上加 query。

### 2026-12-04 第 109 轮「提 5 砍 4」（重置复位勾选）

1. **把勾选做成筛选条的一项** — 会与布尔条件混用，改造成本大于收益。
2. **重置时刷新整页** — 体验更差。
3. **只在切换 focus 时复位** — 「重置」这个显式动作更应该复位。
4. **给勾选加一个「×」** — 多一个交互元素，没必要。
5. **重置与切页都复位（本轮唯一落地）** — 通过：两处各一行。

### 2026-12-04 第 110 轮「提 5 砍 4」（租户条件参数化）

1. **顺手重写整个 list 的参数管理** — 改动面大，先把新加的这处收紧。
2. **把那两处改成子查询里带租户的常量** — 等于回到拼接。
3. **只在计数查询里改** — 分页查询同样要改，否则两边条件不一致。
4. **给 whereArgs 单独做一次查询拼接工具** — 只有一个调用点，不值得抽象。
5. **两处绑定 + 共用参数列表（本轮唯一落地）** — 通过：改动最小且口径一致。

### 2026-12-04 第 111 轮「提 5 砍 4」（付款方自动带出）

1. **多家时默认选第一家** — 可能选错付款主体，影响主体台账。
2. **在组件内部改成自动选首家** — 会影响其它用到该组件的页面。
3. **新增后端「默认付款方」接口** — 现有商机参与方接口就够。
4. **把付款方改成非必填** — 到账必须有付款方，不能放松。
5. **唯一时自动带出（本轮唯一落地）** — 通过：不确定就不猜。

### 2026-12-04 第 112 轮「提 5 砍 4」（台账导出）

1. **新增后端 Excel 导出接口** — 要加注解、权限码与再一份口径，前端 CSV 已够用。
2. **导出全部行而不看筛选** — 与屏幕不一致，最容易出错。
3. **导出成 PDF** — 对账要算，Excel 更合适。
4. **把「到账未核销 / 待补票号」也一起加导出** — 本轮先把台账主表做对，另两类记录量小。
5. **CSV 跟随筛选 + BOM（本轮唯一落地）** — 通过：零后端改动、口径与屏幕一致。

### 2026-12-04 第 113 轮「提 5 砍 4」（两个列表导出 + CSV 工具化）

1. **三处各写一份导出代码** — 后续加字段容易只改一处。
2. **用后端 Excel 导出** — 要加注解与权限码，前端 CSV 已满足对账。
3. **把 CSV 工具做成全局 mixin** — 组件式工具函数更直观。
4. **导出时把「能核到哪」翻译成数字** — 对账要看原因，保留原话。
5. **抽公共工具 + 两处补按钮（本轮唯一落地）** — 通过：一处逻辑、三处复用。

### 2026-12-04 第 114 轮「提 5 砍 4」（导出上限提示）

1. **改成前端循环翻页取全量** — 单量上来会拖垮页面，先给可信的提示。
2. **去掉上限、一次取全部** — 内存与响应时间都不可控。
3. **超过上限直接拒绝导出** — 用户会卡住，提示 + 引导缩小范围更实用。
4. **把上限做成可配置** — 违反「不新增配置」。
5. **提高上限 + 明确提示 + 复制抬头说明（本轮唯一落地）** — 通过：宁可少导也绝不说假话。

### 2026-12-04 第 115 轮「提 5 砍 4」（组合筛选回归）

1. **直接改 SQL 结构来防串** — 当前写法本身没问题，缺的是测试而不是重构。
2. **只测渠道叠加** — 关键字走另一段拼接，同样要覆盖。
3. **把这三条筛选抽成 QueryBuilder** — 只有一处使用，抽象成本高于收益。
4. **让前端做筛选后校验** — 前端拿不到全量，校验不了。
5. **四组组合断言（本轮唯一落地）** — 通过：只加测试，不动业务。

### 2026-12-04 第 116 轮「提 5 砍 4」（收面板折叠已取消期次）

1. **物理删除已取消期次** — 历史要留痕，只能折叠。
2. **把取消的期次标灰并保留在同一列表** — 表格仍变长，扫读成本还在。
3. **在标题里同时显示两个数（有效/全部）** — 标题太长。
4. **默认展开、让用户自己收** — 默认静默才是「场景内按需浮现」。
5. **默认折叠 + 可展开 + 计数提示（本轮唯一落地）** — 通过：默认清爽、历史不丢。

### 2026-12-04 第 117 轮「提 5 砍 4」（天数口径说明）

1. **用 render-header 自定义表头** — 手写渲染函数容易与排序/筛选冲突，插槽更安全。
2. **改成每行显示「从 X 日起」** — 已有副行显示起算日。
3. **把这个说明写进汇总区** — 说明只对一列有意义，放列头最贴近。
4. **去掉这条说明改为口头约定** — 新人不看文档，必然再问一遍。
5. **列头悬停说明（本轮唯一落地）** — 通过：零占位、可随时查看。

### 2026-12-04 第 118 轮「提 5 砍 4」（权限码守卫）

1. **用 ESLint 自定义规则静态检查** — 要教它认识权限码来源，脚本比对更直接。
2. **只在 CI 里跑** — 本地不跑等于晚发现，挂进门禁脚本最有效。
3. **顺带检查后端 @PreAuthorize 的权限码** — 后端码可能来自公共框架，误报率高，先守住前端这一侧。
4. **加白名单跳过某些码** — 先不加，出现真实误报再说。
5. **比对脚本 + 挂进门禁（本轮唯一落地）** — 通过：轻量、可重复、失败即止。

### 2026-12-04 第 119 轮「提 5 砍 4」（台账空态分档）

1. **统一写「暂无数据」** — 分不清是催完了还是筛错了，等于没改。
2. **空态里列出被筛掉的条数** — 需要额外一次查询，提示「看全部」更直接。
3. **自动取消勾选** — 会让人以为筛选没生效。
4. **加插图** — 违反克制白。
5. **按是否勾选给两套文案 + 一个回退入口（本轮唯一落地）** — 通过：零新请求。

### 2026-12-04 第 120 轮「提 5 砍 4」（导出失败反馈）

1. **用全局错误拦截器统一兜底** — 已有拦截器但被 `async` 内未捕获吞掉，局部 catch 更直接。
2. **失败后自动重试** — 失败原因未知时重试只会更慢。
3. **把导出改成后端异步任务** — 体量不需要。
4. **失败时静默** — 正是要修的体验。
5. **补 catch + 错误提示（本轮唯一落地）** — 通过：一行结构补齐。

### 2026-12-04 第 121 轮「提 5 砍 4」（清单带对接人）

1. **把所有联系人都列出来** — 一条清单会变成半页，选主联系人即可。
2. **在表格里加一列对接人** — 列已很多，放清单里更有用。
3. **让前端逐行再查一次联系人** — 会变成 N+1 请求。
4. **没有联系人时写「暂无」** — 群里出现「暂无」反而引人问。
5. **子查询取主联系人 + 清单里带出（本轮唯一落地）** — 通过：一次查询、无联系人就不写。

### 2026-12-04 第 122 轮「提 5 砍 4」（联系人查询优化）

1. **给 channel_party_contact 加覆盖索引** — 现有索引已能命中，问题在重复执行次数。
2. **把联系人放进详情接口单独取** — 清单是批量场景，N+1 更糟。
3. **在应用层做一次批量查询再映射** — 要额外一次往返，JOIN 更直接。
4. **去掉联系人功能** — 第 121 轮刚加，价值明确。
5. **派生表 LEFT JOIN（本轮唯一落地）** — 通过：一次查询、语义等价。

### 2026-12-04 第 123 轮「提 5 砍 4」（导出带对接人）

1. **只在导出里放姓名不放电话** — 对账时常常要打电话，电话才是关键。
2. **把联系人合并成一列** — Excel 里列拆开才好筛选与批量拨号。
3. **给没有联系人的行写「暂无」** — 空单元格更利于 Excel 处理。
4. **只改复制清单不改导出** — 正是要消除的两份口径不一。
5. **导出增加对接人两列（本轮唯一落地）** — 通过：零接口改动。

### 2026-12-04 第 124 轮「提 5 砍 4」（导出文件名）

1. **文件名加时间戳到秒** — 只能区分先后，看不出筛了什么。
2. **让用户每次手动命名** — 多一步交互，多数人直接回车。
3. **文件名带渠道名** — 渠道有生僻字，跨系统传输易乱码。
4. **只加日期不加筛选** — 正是要修的问题。
5. **筛选条件进文件名（本轮唯一落地）** — 通过：零交互、可区分。

### 2026-12-04 第 125 轮「提 5 砍 4」（记录列表上限）

1. **给这两类做完整分页** — 它们的使用方式是「清空一批、再看下一批」，分页不如先处理。
2. **只在导出时限制** — 页面渲染同样会被拖慢。
3. **上限设成 100** — 太小会频繁看到提示。
4. **超限时报错而不是提示** — 应允许看到前 500 条并提示。
5. **500 上限 + 前端提示（本轮唯一落地）** — 通过：前后端口径一致、不静默。

### 2026-12-04 第 126 轮「提 5 砍 4」（可见性越权断言）

1. **只测勾选状态** — 三种状态都要测，才能证明拦它的是可见性。
2. **用协作者场景测** — 协作者本来就该看见，用无关用户更能说明问题。
3. **给可见性加日志** — 测试断言比日志更可靠。
4. **顺手把 focus 的 where 拼接重构** — 本轮只补测试，不动业务。
5. **三状态越权断言（本轮唯一落地）** — 通过：只加测试。

### 2026-12-05 第 127 轮「提 5 砍 4」（收面板合计按分）

1. **改成显示万元缩写** — 对账要看到分，缩写反而更对不上。
2. **只改合计不改未收** — 未收由合计算出来，会自相矛盾。
3. **把后端应收计划也改成按分聚合** — 后端已有 BigDecimal，问题只在前端累加。
4. **顺手重写整张表的金额格式** — 改动面大，与合计口径无关。
5. **`sumAmounts` 统一累加（本轮唯一落地）** — 通过：一处改、与台账清单同口径。

### 2026-12-05 第 128 轮「提 5 砍 4」（毛利未录成本）

1. **没录成本就写「—」** — 全站破折号表示「空值」，看不出是没核过还是算不出来。
2. **按合同价当成本为 0 算出满额毛利** — 等于把没录成本的项目全部说成暴利，误导最严重。
3. **在表格顶部加一条「N 个项目缺成本」横幅** — 又一条警告条，违反减法。
4. **把这一列直接拿掉** — 有成本的项目仍然要看毛利。
5. **格子里写「未录成本」+ 悬停说明（本轮唯一落地）** — 通过：一眼分清「零」和「没算」。

### 2026-12-05 第 129 轮「提 5 砍 4」（卡单扣通道费）

1. **把卡单也改成读欠款明细的 collectionGap** — 卡单是「钱还没收进来」，与「应收不少于合同价的差额」是两件事，硬套会把缺价格的单一起吞掉。
2. **只在收齐时隐藏、未收额不扣费** — 金额会对不上，副本一份口径不一致。
3. **给 channel_collection_fee 加接口专门查** — 一次子查询就够，不值得多一次往返。
4. **前端拿到费用再自行相减** — 前端拿不到逐笔费用，且口径应留在 SQL 层。
5. **按商机汇总回款扣费并在 SQL 外相减（本轮唯一落地）** — 通过：与台账同源、单点修正、一条断言锁死。

### 2026-12-05 第 130 轮「提 5 砍 4」（已到期没还的承诺）

1. **把「还欠」直接改成毛额** — 会和老板已认的净数、老板四个数全对不上，口径不能动。
2. **在承诺台账页加一个「逾期」筛选** — 要先想起去那里看，正是要修的问题。
3. **所有未兑现承诺都列出（含没到期）** — 没到期的不是风险，列出来只会制造焦虑。
4. **没写金额的承诺按欠款总额估** — 凭空造数，绝不干。
5. **到期且未兑现的承诺单独列一句（本轮唯一落地）** — 通过：零新接口、按渠道不串、不重复计入。

### 2026-12-05 第 131 轮「提 5 砍 4」（没权限看的待办要占位）

1. **直接给所有人开放承诺/时效** — 那是老板私账，违反双维权限铁律。
2. **只在空态时提示一句** — 有别的待办时同样被遮住，一样会漏。
3. **提示里带上渠道名与金额** — 没权限还露名字金额，等于变相开放。
4. **在工作台再加一块「被隐藏的待办」面板** — 又一块常驻区域，违反减法；直接在列表里占位更自然。
5. **占位行 + 条数 + 去要权限（本轮唯一落地）** — 通过：不泄露、不常驻、条数真实。

### 2026-12-05 第 132 轮「提 5 砍 4」（触线提示万元口径）

1. **改成把阈值也按元展示** — 老板在规则里就是按万填的，展示成元更看不懂。
2. **顺带改比较逻辑（把阈值当万元处理）** — 真改了就是把所有已配规则的值放大一万倍，风险极高。
3. **在结果里加一句「以上金额按万元显示」** — 一句提醒腮着自己，不如直接说对。
4. **只改前端格式化** — 提示是后端拼好的整句，前端无法拆。
5. **单点改文案（本轮唯一落地）** — 通过：不碰任何比较，一条断言锁住不回归。

### 2026-12-05 第 133 轮「提 5 砍 4」（时间跨年带年份）

1. **只补年份不补时刻** — 对账时「几分」同样重要（两家同一天进系统）。
2. **改成全局日期函数 `@/utils/formatTime`** — 那是整个框架在用，影响其它模块，不该在渠道这一轮动。
3. **在 `dateFormatter` 上也加时刻** — 日期列只该显示日期，混进去会让列变长。
4. **把今天改成「3 小时前」** — 时区/刷新时机易出错，具体时刻更适合对账。
5. **单点改 `formatDateTime`（本轮唯一落地）** — 通过：一处改、与手机一致、成立。

### 2026-12-05 第 134 轮「提 5 砍 4」（应付逾期）

1. **把逾期的单排在列表最前** — 要动后端排序与分页，本轮先把话说清。
2. **直接挤进「状态」列** — 一个格子里两种红字（逾期 + 资金差），一眼分不清。
3. **给逾期应付发提醒** — 现有提醒规则没有应付逾期这一种，新增规则就是「发明新配置」。
4. **没约付款日的单不算问题** — 采购付款容易拖，看不见就没有人管。
5. **单独一列「约期」（本轮唯一落地）** — 通过：不抢列、不新增页、点了能补。

### 2026-12-05 第 135 轮「提 5 砍 4」（复制交付范围）

1. **导出成 Word/PDF** — 开工会是发群里，文本粘贴最顺手。
2. **在项目看板每行加复制** — 每行要再查一次范围，且开工会一般只看一个项目。
3. **无上限全量复制** — 一次拉几千条会卡页面，200 条 + 明确提示更稳。
4. **把范围变更历史也拼进去** — 群里看的人只关心现在做什么，历史在变更单里。
5. **详情小节「复制清单」（本轮唯一落地）** — 通过：零新接口、权限沿用、场景内出现。

### 2026-12-05 第 136 轮「提 5 砍 4」（多少天没动）

1. **在待办列表里新开一块「久未跟进」** — 又一块常驻区域，且会与「商机停滞」提醒重复。
2. **按「没动天数」重新排序** — 会打乱「越急越前」的既定顺序，先让人看见更稳妥。
3. **把天数拼进后端标题** — 标题是业务语义，数字应由前端统一排版。
4. **把最近一次跟进内容也带出来** — 内容敏感，且待办里不需要。
5. **整行补一个灰字「N 天没动」（≥14 天才出，本轮唯一落地）** — 通过：不新增区块、不泄露、按需浮现。

### 2026-12-05 第 137 轮「提 5 砍 4」（欠款页直接拨联系人）

1. **给所有联系人都列出来** — 一行塞三四个电话，催款时反而不知道打谁。
2. **把电话拼进单元格文本** — iOS/安卓都识别不出来，等于没做。
3. **没电话就空着** — 正是要提前暴露的那个坑，空着没人会去补。
4. **在欠款页顶部加一条「N 家没留电话」横幅** — 又一条常驻警告，违反减法；行内点出来更贴合场景。
5. **行内一格：有电话可拨 / 没电话点一下补（本轮唯一落地）** — 通过：零新接口、权限不变、按行浮现。

### 2026-12-05 第 138 轮「提 5 砍 4」（范围页认 projectId）

1. **改成路由路径参数 `/project/:id/scope`** — 要改菜单、路由与旧链接，动静太大。
2. **在详情里内嵌范围列表（不去跳转）** — 与第 7 轮「指向范围页」的设计重复。
3. **只修工作台那一次跳转** — 治标，书签和新标签页照样不对。
4. **watch 参数持续同步** — 这一页每次都是新打开，启动时读一次就够。
5. **onMounted 读 ?projectId= 并预填筛选（本轮唯一落地）** — 通过：一处读取、老链接不受影响。

### 2026-12-05 第 139 轮「提 5 砍 4」（预测漏掉旧到期）

1. **把窗口改成「从最早到期日起」** — 几个月前的到账会挤满首格，预测就失去「未来」的意义。
2. **单独加一个「已逾期预测」区块** — 又一块常驻面板，且与欠款页逾期数字重复。
3. **只修承诺、不修应收** — 同类问题，只修一半下一轮又得回来。
4. **把已过期金额拼进月份名称** — 月份名是给人看的坐标，不该塞数。
5. **按到期归入首格 + 笔数说明（本轮唯一落地）** — 通过：不新建面板、合计不再偏低。

### 2026-12-05 第 140 轮「提 5 砍 4」（合作底线可见）

1. **把规则复制进商机报价抽屉** — 报价抽屉有好几处入口，复用逻辑会散。
2. **没配规则时给一句「未设底线」** — 多数渠道没配，天天提示等于噪音。
3. **看全部渠道时也列出所有渠道的底线** — 一屏几十条，混着看反而误读。
4. **在欠款数字旁直接判断是否触线** — 需要在后端算「已用多少」，本轮先让人看得见。
5. **渠道画像下补一行底线（本轮唯一落地）** — 通过：场景内出现、权限沿用、切换不串。

### 2026-12-05 第 141 轮「提 5 砍 4」（先催哪个）

1. **再加一列显示全部状态** — 列已经很多，违反减法。
2. **在前端自己算先后** — 前端拿不到「最早开票日」与「最早到期日」的可靠口径，会算错。
3. **把先后顺序拼进标签文案** — 标签会变得很长，扫读变慢。
4. **默认按「先催哪个」重排列表** — 会打乱逾期金额排序与用户习惯。
5. **标签下补一行「先催 X」（本轮唯一落地）** — 通过：不新列、口径在后端、一致时不重复。

### 2026-12-05 第 142 轮「提 5 砍 4」（模板累计天数）

1. **在后端把累计天数算好存进模板** — 模板是配置，存派生值会与步骤编辑不同步。
2. **把「断档」直接报错拦在保存前** — 有人就是故意部分自动排期，强制填违背现状。
3. **在编辑器里也显示累计（每行后面）** — 编辑器行已经很挤，先让「看模板」这件事说清楚。
4. **用开工日当基准而非签约日** — 后端就是按签约日算的，前端换基准会两套口径。
5. **列表按后端算法累加并标出断档（本轮唯一落地）** — 通过：零后端改动、与生成逻辑一致、说真话。

### 2026-12-05 第 143 轮「提 5 砍 4」（导出带卡在哪）

1. **导出原始枚举代码** — 财务看不懂 overdue，还得回头问人。
2. **把优先级也算成数字** — 数字没有业务含义，编排顺序变了也没法解释。
3. **顺便导出静默状态 / 私账字段** — 导出面一旦扩大，权限就得更细，本轮不动。
4. **只导出「先催」不导出「卡在哪」** — 两者缺一，对方还是会回来问。
5. **两列文案与屏幕同源（本轮唯一落地）** — 通过：复用同一标签函数，永不跑偏。

### 2026-12-05 第 144 轮「提 5 砍 4」（发票号重复）

1. **重复时直接拒绝确认** — 会挡掉作废重开这类正常场景，只能提示。
2. **另外做一个「票号台账」查重块** — 新块常驻，且与识别列表重复。
3. **跟前端全量拉发票逐行比** — 前端拿不到全租户发票，也没必要。
4. **按「金额 + 日期」判断重复** — 同金额同一天的两张票很常见，误报率高。
5. **服务端查「待确认 + 已开票」并标红（本轮唯一落地）** — 通过：不动人数、不误伤、同一查询里算好。

### 2026-12-05 第 145 轮「提 5 砍 4」（90 天以上可筛）

1. **再增加一个 focus 页签** — 会和「逾期」页签加勾选两处交叉，状态更乱。
2. **只在前端按起算日过滤当页** — 翻页就不准，计数也不对。
3. **按合同最早到期日判断** — 会把同合同新到期的一期也算成老账，金额虚高。
4. **另做一个「陈年坏账」页面** — 违反零新菜单。
5. **勾选框 + 汇总点击联动（本轮唯一落地）** — 通过：与现有勾选同一套交互、口径逐期准确。

### 2026-12-05 第 146 轮「提 5 砍 4」（清单抬头写明范围）

1. **在抬头里加上渠道名** — 要另查渠道名称，本轮先把「筛了什么」说清。
2. **每行后面追加筛选说明** — 一段话重复 N 遍，群里看着累。
3. **只在勾选时改标题文案** — 关键字筛选同样是「一批」，漏了照样误会。
4. **做一份可勾选的清单导出模板** — 新配置，过度。
5. **复制请求补参数 + 抬头补范围（本轮唯一落地）** — 通过：先修口径错，再补一句话。

### 2026-12-05 第 147 轮「提 5 砍 4」（收件处理留痕）

1. **给所有人看全部处理记录** — 收件原文带报价和客户，不需要给旁人看；先只给自己。
2. **加「撤销忽略」按钮** — 需要状态机回滚与原入库的幂等，风险大，本轮先「看得见」。
3. **永远展示一块处理记录** — 违反减法，按需展开更克制。
4. **单独做一个收件历史页** — 违反零新菜单。
5. **底部折叠「我最近处理过的」+ 新只读接口（本轮唯一落地）** — 通过：沿用可见口径、失败不影响主流程。

### 2026-12-05 第 148 轮「提 5 砍 4」（承诺兑现率口径）

1. **把「还了一半」直接算成兑现** — 会高估，和「低到离谱」一样误导。
2. **只加样本量、不改口径** — 分母少算一批已到期未兑，比率仍会偏高。
3. **在欠款页顶部加一个「信用红黑榜」** — 属报表/排行榜，违反减法且会催生坏激励。
4. **按渠道金额加权兑现率** — 现在按笔数，改口径会与「还款承诺」页不一致，先统一到页面口径。
5. **口径改为与承诺页一致 + 标样本量（本轮唯一落地）** — 通过：一个比率页内自洽、不再骗人。

### 2026-12-05 第 149 轮「提 5 砍 4」（分享链接过期）

1. **后端把过期改成撤销状态** — 会动状态机与历史语义，先用展示解决。
2. **过期行直接隐藏** — 看不到更会重发；要能看见「这条过期了」。
3. **弹窗拦住复制** — 复制是常用动作，拦住反而碍事。
4. **新增一列剩余有效天数** — 列已经够多，副行提示更克制。
5. **状态按实际有效期显示 + 副行提示（本轮唯一落地）** — 通过：不新增列、不掉状态、一眼看清。

### 2026-12-05 第 150 轮「提 5 砍 4」（模板断档派单拦截）

1. **只改前端提示、后端照旧生成** — 绕过页面（接口直调）照样生成空日期里程碑。
2. **自动把中断后的日期按 0 天连起来** — 凭空造计划日期，比空着更危险。
3. **保存模板时就强制天数必填** — 现有模板就是终验空着，强制会打挂所有存量。
4. **连最后一步也一起拦** — 默认模板终验就没天数，会误伤主流程。
5. **派单前检查中间步骤 + 编辑页同步提示（本轮唯一落地）** — 通过：只拦真断档、前后端一致。

### 2026-12-05 第 151 轮「提 5 砍 4」（未收口径说明）

1. **把「未收」改成合同 − 已收** — 会与欠款台账、卡单口径打架，金额反而算多。
2. **另加一个「已扣通道费」汇总格** — 顶部已经四格，再加挤成一片。
3. **在「通道费」那行重复写一遍** — 那一行是合同费 + 回款费合计，看不出回款扣了多少。
4. **前端拿合同与已收自己减** — 重算口径，违反单一来源。
5. **未收后补一句已扣回款通道费（本轮唯一落地）** — 通过：同源字段、没有就不显示。

### 2026-12-06 第 152 轮「提 5 砍 4」（取主键用 KeyHolder）

1. **把整批插入改成一次多值 INSERT** — 还要按顺序回填每条编号，改动面比现在大得多。
2. **加一层「查回最后插入行」** — 正是要修的那个坑（同人并发会拿错）。
3. **只修交付事项这一处** — 收件入库、现场反馈是同一个写法，留着早晚出事。
4. **把 LAST_INSERT_ID() 全删（含单条插入）** — 单条路径风险低，一边改核心路径，先收风险最高的几处。
5. **五处统一改走 ChannelJdbc + 一条断言（本轮唯一落地）** — 通过：复用已验证工具、一次收掉一批隐患。

### 2026-12-06 第 153 轮「提 5 砍 4」（LAST_INSERT_ID 全量收口）

1. **只改应付这一处** — 其余 7 处是同一个坑，留着就会在别处复现。
2. **换成 MyBatis-Plus 插入** — 这些表有原生 SQL、条件比较杂，替换面大过收益。
3. **给 JdbcTemplate 加全局拦截自动取主键** — 猜不出各表主键，风险很高。
4. **只在文档里提醒** — 没有强制手段，下一次又写回 LAST_INSERT_ID。
5. **逐个替换为 ChannelJdbc（本轮唯一落地）** — 通过：行为不变、写法统一、可 grep 守护。

### 2026-12-06 第 154 轮「提 5 砍 4」（收清期次不留假承诺）

1. **直接把这条记录删掉 / 静默丢弃** — 人点了保存却什么都没发生，最容易让人以为系统坏了。
2. **改成 `cancelled`** — 列表里仍出现一行「取消的承诺」，比不记还乱。
3. **在前端禁用承诺日** — 只拦一层，接口直调照样能写进去。
4. **把承诺自动挂到下一期未收的期次** — 替人猜是哪一期，猜错就挂错账。
5. **收清时拒绝带承诺的记录并说清原因（本轮唯一落地）** — 通过：规则在后端、文案给出口、留痕不受影响。

### 2026-12-06 第 155 轮「提 5 砍 4」（插完再查回来收口）

1. **只改还款这一处** — 同一写法还有四处，留着下次照抄。
2. **把幂等判断也去掉** — 会让双击/重试变成两笔，必须保留。
3. **给这些表都加 `LAST_INSERT_ID` 事务钩子** — 过度设计，KeyHolder 已够。
4. **改成先插入、失败再查** — 等于把幂等键当主键用，语义更乱。
5. **五处改走 ChannelJdbc、幂等判断不动（本轮唯一落地）** — 通过：不多一次往返、不留错误编号。

### 2026-12-06 第 156 轮「提 5 砍 4」（上次怎么联系的）

1. **把跟进正文摘要也贴出来** — 正文常带报价与客户原话，待办一行不该承担这个。
2. **只在手机上加** — 电脑端才是逐单催的主场。
3. **按渠道取最近一次** — 同渠道别的项目聊过会误算，必须按商机。
4. **新开一列「联系方式」** — 待办行已经够挤，副行一句话即可。
5. **批量取一条并补成一句话（本轮唯一落地）** — 通过：一次查询、只给方式、两端一致。

### 2026-12-06 第 157 轮「提 5 砍 4」（详情待办催办）

1. **前端按商机号再查一次合同** — 多一次请求，后端一次就带得出。
2. **所有待办都给催办** — 非收款类没有可催的钱，按钮会点出错。
3. **无权限也给按钮、让后端报错** — 正是要避免的死按钮。
4. **在详情里内嵌台账列表** — 手机小屏放不下，也不该在详情里重复台账。
5. **只给收款类待办带合同号并加按钮（本轮唯一落地）** — 通过：一次查询、权限对齐、复用同一话术。

### 2026-12-06 第 158 轮「提 5 砍 4」（备份新旧一眼看清）

1. **按时间倒序重排** — 后端已是这个顺序，前端再排没意义。
2. **只标最新那一行** — 老头几份还是要看「几天前」。
3. **超过 3 天就提示不新** — 每周导一次，3 天必报假警报。
4. **加一个「备份过期」常驻横幅** — 备份页不常来，行内提示更贴合。
5. **「最新」标签 + 相对天数（本轮唯一落地）** — 通过：不动后端、不误报。

### 2026-12-06 第 159 轮「提 5 砍 4」（里程碑期次起算说明）

1. **把到期日改成「验收后 + N 天」文字** — 看不到具体日期，反而不便排期。
2. **在表格里新加一列「触发方式」** — 列已经够多，副行一句话即可。
3. **只对逾期期次显示** — 没逾期的同样会拿去对账，也要说明。
4. **改后端提示文案** — 这是展示层语义，不该污染接口。
5. **到期日副行说明（本轮唯一落地）** — 通过：零新增列、口径不动。

### 2026-12-06 第 160 轮「提 5 砍 4」（层级负欠款提示）

1. **直接把负数显示成 0** — 把钱藏起来，对账更糊。
2. **在接口里直接报错** — 会让整页打不开，问题数据往往只有一家。
3. **给每一行都加图标** — 负数极少见，行内图标只会制造噪音。
4. **只提示不给出路** — 看了也不知道该去哪改。
5. **汇总黄条 + 指向欠款页（本轮唯一落地）** — 通过：零新接口、按需出现。

### 2026-12-06 第 161 轮「提 5 砍 4」（自己改完不再整页重拉）

1. **给详情页加 200ms 防抖** — 十几个请求只是晚一点发，总次数不变，慢网下照样互相覆盖。
2. **把所有监听方都改成按 view 精刷** — 商机列表、待办、渠道总览确实依赖整条商机，盲改会漏刷新。
3. **只拦「本页发出去的事件」** — 助手/收件采纳同样会打回本页，只拦自己发的等于没解决大头。
4. **新做一套按块的刷新总线** — 又一个要长期维护的机制，事件 detail 补两个字段就够。
5. **事件 detail 补 view + id，详情页按块跳过整页重拉（本轮唯一落地）** — 通过：旧监听方零改动、助手写入仍整页刷新。

- **落地**：`useAgentContext.ts` 新增 `CHANNEL_DATA_VIEW` / `matchesChannelData`；商机详情自己「挂仓库」「采纳费率提醒」后只通知「这一单的研发块 / 提醒块」，监听里命中同块直接返回，不再重拉整条商机（原来一次十几个接口）。助手通用写入（不带 view）仍按 `opportunityId` 整页刷新，口径不变。
- **门禁**：`pnpm ts:check` 0 报错；渠道三文件 eslint 0 error；`check-channel-services.sh` 绿（MysqlTest 154 + RulesTest 7）；未改 H5。

### 2026-12-06 第 162 轮「提 5 砍 4」（纯交付看不到渠道名）

1. **只抹跟进正文、联系人照旧** — 联系人那栏本来就是「电信 · 王经理」，留一半等于没抹。
2. **把跟进整块清空** — 实施要凭现场说法交差，清空比泄露更伤业务。
3. **按账号能力（有没有 presales）决定抹不抹** — 正是三期要防的「兼职人员凭全局能力串单」，必须按这一单的关系。
4. **在接口里直接报错拒绝打开** — 实施本来就是被派来干活的，看不到单据就没法干。
5. **渠道名换成「渠道方」、纯研发不给联系人（本轮唯一落地）** — 通过：只读协作仍能看现场说法，渠道身份不外泄。

- **落地**：`ChannelMobileQueryService.opportunity` 对非商务关系，把跟进正文与联系人 `partyName` 里的渠道方名称替换为「渠道方」（原文字数、句意不动）；渠道名原文只在服务端参与替换、`rawChannelName` 不下发；没有 `channel:customer-contact:view` 的账号（纯研发）联系人整块不返回。
- **单测**：`mobileDetailMasksChannelNameForDeliveryOnly` —— 负责人看原文；交付成员看「渠道方 王经理」；无客户联系方式能力则联系人列表为空。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 155 + RulesTest 7）；`pnpm ts:check` 0 报错。

### 2026-12-06 第 163 轮「提 5 砍 4」（删主体不再一查就崩）

1. **把这几张表补上 deleted 列** — 关联关系表本来就没有软删语义，为一处校验改表结构，影响面大。
2. **遇到报错就当成「没引用」放行** — 会把「确实被引用」的主体也删掉，正好制造脏数据。
3. **只改这一次删除入口** — 联系人删除、联系人换主体用的是同一段检查，留着下次照崩。
4. **把引用表清单写死哪张有 deleted** — 后人加表又会踩同一个坑。
5. **按表结构判断有没有 deleted，查一次缓存（本轮唯一落地）** — 通过：一次调用同时修好主体与联系人两条删除链。

- **落地**：`ChannelBasicDataGuard.assertNoReferences` 逐表判断是否带软删列，无软删列的表去掉 `deleted=b'0'` 条件；判断结果按表名缓存（表结构运行时不变）。
- **单测**：`partyDeleteChecksReferenceTablesWithoutSoftDelete` —— 有引用时给出「已被业务数据引用」的业务错误（而不是 SQL 异常），解除后能正常删除。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 156 + RulesTest 7）。

### 2026-12-06 第 164 轮「提 5 砍 4」（别人顺延不替我做主）

1. **改成按人存一条静默** — 要动唯一键与迁移，面太大，先用现有数据按人过滤。
2. **让普通商务也能删别人的静默** — 越权面更大。
3. **在前端按人过滤** — 接口返回的就是已过滤结果，前端根本拿不到被静默的那条，改前端没用。
4. **连带把「静默写权限」降级** — 静默会改状态，写权限必须保留。
5. **过滤时只认自己关的、总控仍按全租户（本轮唯一落地）** — 通过：一句话改动、口径明确、不新增字段。

- **落地**：`ChannelRiskSnoozeService.filter` 只拿「自己关的」静默指纹，总控（`channel:finance:secret`）仍按全租户；原来商务 A 把某单顺延 3 天，商务 B 的待办里那条提醒也跟着消失，现在不会了。
- **单测**：`snoozeOnlyHidesForThePersonWhoSnoozed` —— 协作成员顺延后自己看不到、同部门同事仍看得到、收尾删静默后提醒回来。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 157 + RulesTest 7）。

### 2026-12-06 第 165 轮「提 5 砍 4」（两个控制器补齐权限码）

1. **只在服务层校验、控制器保持一致不动** — 正是这条被列为隐患：漏写一次就没人拦得住。
2. **改成操作级权限码（collection:manage / debt:writeoff）** — 要新造权限码与迁移，AGENTS.md 明令禁止臆造。
3. **把材料包也要求 secret** — 材料包本来只给合同经办，加上 secret 会让财务自己都打不开。
4. **顺手给导出也加一套** — 导出面另有 26 个接口，单开一轮更稳。
5. **按服务层已有的真实权限码补 @PreAuthorize（本轮唯一落地）** — 通过：内外层校验一致、不新增权限码。

- **落地**：`ChannelReceivableCollectionController`（list / create / pack）与 `ChannelReceivableDeductionController`（list / pending / apply / 审批）补齐 `@PreAuthorize`，权限码与 Service 里 `requirePermission` 完全一致；服务层校验保留（供非 HTTP 调用）。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 157 + RulesTest 7）。

### 2026-12-06 第 166 轮「提 5 砍 4」（催款材料包不再把内存撑爆）

1. **只加文件数量上限** — 单个 80MB 的扫描件照样一次读进内存，堆一样爆。
2. **超出就直接报错拒绝出包** — 财务出一份材料包是为了去催款，报错等于干不了活。
3. **给 FileApi 加真正的流式接口** — 要透传存储客户端分块读，改动面覆盖 infra 模块，风险大。
4. **前端分页下载再合并** — 改下载链路，且手机端没法合并 zip。
5. **出包时限量 + 逐个读、读完即丢 + 写一份说明（本轮唯一落地）** — 通过：不报错、不撑爆、少带了什么一目了然。

- **落地**：`ChannelReceivableCollectionService.writePack` 最多带 200 个附件、合计 60MB；每个附件读进来写完立刻丢掉（同一时刻内存只有一个附件）；被跳过的附件数写进 zip 里的「说明.txt」，告诉人去哪单独下载。`FileApi` 新增只读元信息 `getFile`（大小字段），供出包前先判断大小。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 157 + RulesTest 7）。

### 2026-12-06 第 167 轮「提 5 砍 4」（其他类应付也算成本）

1. **把所有类别都按进项税率换算** — 其他类通常没进项票，税率是空的，换算等于没算。
2. **在应付登记时强制类别必填** — 存量数据大多为空，会打挂录入。
3. **前端在损益面板补一句「不含其他类」** — 等于承认毛利算高了，钱的事不能靠文案糊。
4. **只算已付的其他类** — 应计口径就该算开了票没付的，只算已付会让月底毛利忽高忽低。
5. **其他类原样计入外部成本（本轮唯一落地）** — 通过：口径简单、与外包采购并列、单测锁死。

- **落地**：`ChannelProjectPnlService.summary` 的外部成本估算把 `cost_category='other'` 的应付按原额计入（外包/采购仍按进项税率换算不含税）。
- **单测**：`projectPnlCountsOtherPayablesAsExternalCost` —— 外包 1000 + 其他 600 → 外部成本 1600。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 158 + RulesTest 7）。

### 2026-12-06 第 168 轮「提 5 砍 4」（待办页直接写还差多少钱）

1. **再加一列金额** — 待办是逐条清单，列一多手机端就横向滚动。
2. **前端拿合同额减已收自己算** — 违反单一来源，逾期金额历来按「这一期剩余」算。
3. **所有提醒都标金额** — 停滞跟进、方案无反馈本来没有金额，标个「还差 —」是噪音。
4. **只在工作台加** — 待办页才是逐条处理的地方，工作台行尾已经排满。
5. **只给收款类标「还差 X」（本轮唯一落地）** — 通过：服务端算好、按需出现、金额右对齐等宽。

- **落地**：`riskActions.riskOutstanding` 统一判断；待办页副行在「几天没动 / 上次电话」之后补一句「还差 13.5 万」，仅当服务端带出金额时出现；`ChannelRisk` 类型补 `amount`。待办页直接显示金额，不必点进台账去查这一期还剩多少。
- **门禁**：`pnpm ts:check` 0 报错；三文件 eslint 0 error；未改后端、未改 H5。
- **已完成（8/100）**：本会话累计 `64defa9`、`9f431f8`、`6fcb3a2`、`e94ea09`、`20fd0ea`、`f05add9`、`c06d42c`、`fb87686`，每笔均跑绿 `check-channel-services.sh` 与 `ts:check`。

### 2026-12-06 第 169 轮「提 5 砍 4」（未收里还有多少是对账口径）

1. **把「我的待回款」改成只算已排计划的** — 会与财务侧的未收口径打架，数字对不上更糟。
2. **把这段提示常驻在每张卡片下** — 多数卡片没有这层含义，常驻就是噪音。
3. **前端自己拿合同额减计划额算** — 口径在后端，前端重算迟早偏。
4. **改后端文案** — 这是版面语义，不该污染汇总接口。
5. **有未排计划金额时在数字下补一句（本轮唯一落地）** — 通过：按需出现、复用同一汇总字段、不新增列。

- **落地**：工作台「我的待回款」在 `unplannedAmount > 0` 时，数字下补一行灰字说明「其中 X 是对账口径，还没排进应收计划，要等收款节点到期才会变成逾期」，让商务催款前分清哪部分是真欠、哪部分是结构性差额。
- **门禁**：`pnpm ts:check` 0 报错；工作台 eslint 0 error；未改后端、未改 H5。

### 2026-12-06 第 170 轮「提 5 砍 4」（材料包里带上承诺和到账）

1. **把欠款汇总也塞进去** — 汇总要跑十几个子查询，且带 secret 口径，材料包是给财务去对账的，不该掺老板私账。
2. **把催收记录的内容改写成对账单文本** — 改口径、改措辞，风险比补两张清单大得多。
3. **把承诺文件也一起打包** — 承诺截图可能带聊天原文，本轮只带结构化的金额与日期。
4. **另外做一个「对账单导出」按钮** — 等于再造一个出口，违反减法。
5. **材料包里补「还款承诺」「到账」两段 JSON（本轮唯一落地）** — 通过：同一入口、同一权限、口径复用。

- **落地**：`ChannelReceivableCollectionService.writePack` 在原有合同/期次/验收/发票/催收记录之外，补上该单主渠道的还款承诺（需 `channel:debt:query`，没有就不带这段）与该单已确认到账。原生 SQL 显式带 `tenant_id` 与软删。
- **单测**：`collectionPackCarriesPromisesAndReceipts` —— 包里含 `还款承诺.json`（承诺金额 500）与 `到账.json`（到账编号 R）。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 159 + RulesTest 7）。

### 2026-12-06 第 171 轮「提 5 砍 4」（关掉的提醒还能看见剩几天）

1. **顺延后直接隐藏** — 顺延本来就是「过几天再看」，看不到日期反而要翻记录。
2. **加一列「剩余天数」** — 列已经够多，日期后面跟一句更省地方。
3. **「不再提醒」也显示剩余天数** — 永久关闭没有天数，硬显示会误导。
4. **在服务端算剩余天数** — 前端按日期算就够了，不必改接口。
5. **日期后补一句「N 天后恢复」，永久关闭标黄（本轮唯一落地）** — 通过：一句灰字、不新增列、口径简单。

- **落地**：待办页「已顺延 / 不再提醒」表格里，顺延行在日期后写「今天恢复 / N 天后恢复」，「不再提醒」整行标黄，避免一关就忘。
- **门禁**：`pnpm ts:check` 0 报错；待办页 eslint 0 error。

### 2026-12-06 第 172 轮「提 5 砍 4」（手机返回不再跳回顶部）

1. **改成前后端做首屏缓存** — 要动接口与状态，先让「位置」这一件事不丢。
2. **完全不清空、原地复用列表** — 详情里改过的数据就看不到了，反而不准。
3. **只在首页记位置** — 商机列表是逐条翻找的主场，最该记住的正是它。
4. **加「下拉刷新」一起做（H5-24）** — 另一个交互，单独一轮更稳。
5. **进详情前记住滚动位置、列表重拉后滚回去（本轮唯一落地）** — 通过：一处记忆、一次还原、不影响数据新鲜度。

- **落地**：`/m/` 的 `state.scrollMemo` 记录商机列表滚动位置；`bindOppLinks` 进详情前记录、`renderOpps` 渲染后还原。数据仍重新拉取，只是人不会被弹回顶部。
- **门禁**：`MOBILE_JS_OK`；未改后端与 Web 端。

### 2026-12-06 第 173 轮「提 5 砍 4」（交接包里承诺拖了几天）

1. **在后端补一列剩余天数** — 只是展示，改接口没必要。
2. **把承诺按项目重新归属** — 承诺是记在渠道上的，硬挂项目会算错。
3. **改承诺日期为「今天起算」** — 必须保留原始承诺日期，对方对账只认原始日期。
4. **在交接包顶部加一条逾期汇总** — 交接包顶部已有 8 格摘要，再加就挤了。
5. **承诺表补「到期情况」一列（本轮唯一落地）** — 通过：接手人一眼看出哪条已经拖了多久。

- **落地**：交接包「承诺」页签在日期后补一列「到期情况」：晚了写「已拖 N 天」（红字）、当天写「今天到期」、未到写「N 天后到期」。
- **门禁**：`pnpm ts:check` 0 报错；交接包页 eslint 0 error。

### 2026-12-06 第 174 轮「提 5 砍 4」（研发提醒直接落到研发块）

1. **给详情页加 focus 高亮某一条事项** — 交付清单本来就在「交付」组里能看，改路由参数面更大。
2. **强行给内部项目补「去仓库」入口** — 需要另查项目编号与新增落点，半成品比不做更糟，已登记待办 `8f50b6c1` 单独做。
3. **只在待办页改落点** — 工作台是研发/PM 每天第一眼看的地方，必须先修这里。
4. **让后端把项目编号塞进风险** — 研发停滞的 targetId 本身就是项目编号，语义已够。
5. **核对落点并补注释（本轮唯一落地）** — 通过：核对「开发停滞 / 审查问题」确实带 `tab: 'dev'` 直接落「记录 → 研发」，补注释锁住意图；缺口另记待办。
- **门禁**：`pnpm ts:check` 0 报错；工作台 eslint 0 error。

### 2026-12-06 第 175 轮「提 5 砍 4」（切到核账视角也能看到自己待回款）

1. **在「核账」视角里再复制一格「我的待回款」** — 同一个数字出现两次，切换视角时更晕。
2. **去掉视角切换** — 一人多职正是靠视角分职能，不能为这个问题砍掉入口。
3. **后端按视角返回不同汇总** — 汇总是同一份数据，改接口只会多一条要维护的口径。
4. **只在商务兼财务时特判** — 又是一处 if-else 互斥，违反「能力取并集」。
5. **「我的待回款」改为只看合同查看权、不看视角（本轮唯一落地）** — 通过：一格数字稳定常驻、不重复、不特判。

- **落地**：工作台「我的待回款」原来在 `inLens('sales') && !capFinanceOps` 下才显示；商务兼财务（同时有开票/到账经办）切到「核账」视角后这格就消失了。现在改为只看 `capContractView`，任何视角下都稳定显示。
- **门禁**：`pnpm ts:check` 0 报错；工作台 eslint 0 error。

### 2026-12-06 第 176 轮「提 5 砍 4」（承诺兑现率补样本量）

1. **在服务端加样本量字段** — 页面已有「去欠款页看明细」出口，另加字段要动 VO 与查询，本轮先用现有出口讲清口径。
2. **把个数拼进比率文案** — 一行两段数字挤在一起，扫读更慢。
3. **低于 5 条就标「仅供参考」** — 阈值是拍的，反倒制造新误导。
4. **改成按金额算** — 承诺金额常为空（「年底前处理」），按金额算分母会缺。
5. **点明「多少条已到期」并给去明细的出口（本轮唯一落地）** — 通过：不新增字段、不新造阈值、口径可查。

- **落地**：渠道画像的「承诺兑现率」旁补一行灰字「（N 条已到期）」，并保留原有的「去欠款页看明细」链接，避免只看一个裸比率。
- **门禁**：`pnpm ts:check` 0 报错（本轮为文案层改动）。

### 2026-12-06 第 176 轮「提 5 砍 4」（承诺兑现率补样本量）· 已放弃

1. **在服务端加样本量字段** — 页面已有「去欠款页看明细」出口，另加字段要动 VO 与查询。
2. **把个数拼进比率文案** — 一行两段数字挤在一起，扫读更慢。
3. **低于 5 条就标「仅供参考」** — 阈值是拍的，反倒制造新误导。
4. **改成按金额算** — 承诺金额常为空，按金额算分母会缺。
5. **画面上补「N 条已到期」** — 试写后发现前端拿不到「已到期条数」这个数：接口只回比率，临时算就得再拉一次承诺列表。

- **放弃原因**：数据不在前端手上，硬写会显示一个错数或空白；不做半成品。做法记入待办（给画像 VO 补 `promiseSampleCount`），下轮单独做全栈。

### 2026-12-06 第 177 轮「提 5 砍 4」（内部项目的研发提醒不再亮死按钮）

1. **新增一条按项目编号打开的详情路由** — 详情页的分组都挂在商机关系上，内部项目没有关系可判，改动面大。
2. **前端点击时再查一次项目** — 每次点击多一次请求，且仍要靠菜单权限兜底，问题还在。
3. **隐藏所有内部项目的研发提醒** — 研发停滞是真风险，藏起来就没人处理。
4. **只改「看研发」、不动「看问题」** — 同一类提醒同一处落点，改一半等于没改。
5. **`/mine` 带出 `opportunity_id`，没商机的就不给按钮（本轮唯一落地）** — 通过：死按钮消失、有商机的照常可点。

- **落地**：`ChannelDeliveryItemService.mine()` 的 LEFT JOIN 补 `p.opportunity_id`；工作台 `riskAction` 对研发类提醒改为「有商机才给按钮」，内部项目（无商机）不再出现点了没反应的「看研发 / 看问题」（待办 `8f50b6c1` 随之关闭）。
- **单测**：`myDeliveryItemsCarryOpportunityId` —— 有商机的事项带出编号，内部项目为空。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 160 + RulesTest 7）；`pnpm ts:check` 0 报错。

### 2026-12-06 第 178 轮「提 5 砍 4」（渠道画像的兑现率带上样本量）

1. **前端自己查一次承诺列表数条数** — 画像接口已算过分母，前端再查一遍等于两套口径。
2. **低于 5 笔就隐藏百分比** — 阈值是拍的，反而让人以为没这一栏。
3. **只在欠款页画像里加** — 渠道总览的画像抽屉是主管翻渠道的主场，漏了等于没修。
4. **改比率算法（加权重）** — 会和「还款承诺」页口径打架，本轮只补样本量。
5. **画像 VO 复用既有 `promiseSampleCount`，总览一路带出（本轮唯一落地）** — 通过：口径单一、两端一致、不新增算法。

- **落地**：`ChannelPartyOverviewService` 把画像的 `promiseSampleCount` 带进 `PartyOverviewRespVO`；渠道画像抽屉在兑现率后显示「（N 笔）」并带悬停说明，和欠款页画像同一口径。关闭待办 `e239c6f7`。
- **单测**：`partyOverviewCarriesPromiseSampleCount` —— 一条已兑现 + 一条未兑现 → 样本 2、兑现率 50%。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 161 + RulesTest 7）；`pnpm ts:check` 0 报错。

### 2026-12-06 第 179 轮「提 5 砍 4」（期次收清了，这笔应付还在等）

1. **自动把这笔应付标成「可付款」** — 可付款还要求资金池够，硬改会和资金瀑布打架。
2. **在列表里新加一列「付款条件」** — 列已经很多，状态格里一句话就够。
3. **每次进页面全量刷一遍条件** — 列表本来就在算同一批数据，顺手判断即可。
4. **用前端拿期次金额减核销自己算** — 口径在后端 `ChannelAmountSql.PLAN_SETTLED`，前端重算会偏。
5. **后端给 `linkWarning`、前端状态格改一句话标签（本轮唯一落地）** — 通过：口径单一、只在有问题时出现、不拦人。

- **落地**：`ChannelPayableService.list` 对「待付且关联了应收期次」的应付判断该期是否已收清，收清就给 `linkWarning`（写明第几期）；应付页状态格在「等待关联期次核销」之后补一句「条件已成立，待付款」（悬停看原因）。付款仍按原规则校验资金，只提醒不拦。
- **单测**：`payableFlagsClearedLinkedPlan` —— 期次核销满额 → 有提示；期次没到账 → 无提示。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 162 + RulesTest 7）；`pnpm ts:check` 0 报错；应付页 eslint 0 error。

### 2026-12-06 第 180 轮「提 5 砍 4」（残留的渠道级待办不再拖垮扫描）· 暂缓（第 192 轮已补测收口，见下）

1. **加数据库约束强制 dedup_key 非空** — 现表已是 NOT NULL。
2. **只加日志跳过** — 空键那条会永远挂在待办里。
3. **整段 catch** — 真正的坑是这一句在循环外，一个空指针就停掉整轮。
4. **写单测模拟空键数据** — 现表 NOT NULL，测试库塞不进这种行，单测无法如实覆盖。
5. **空键按「风险已解除」关闭（已改代码）** — 属防御性改动。

- **暂缓原因**：没有可复现的空键数据源（现表 NOT NULL，导入路径也写空串），单测写不出来就不算验证过。代码里的判空防御保留（不改语义、不新增约束），但本轮**不单独提交**，记入待办等真实数据或迁移脚本改动时一并覆盖。

### 2026-12-06 第 181 轮「提 5 砍 4」（内部项目的交付清单不再 403）· 已放弃

1. **只把 INNER JOIN 改成 LEFT JOIN** — 内部项目没有商机，改了照样要再判一次归属。
2. **按「被指派了交付事项」放行** — 与 `visibility` 里的分支重复，且会放宽到别人负责的内部项目。
3. **内层同步放宽 `lockProjectForDelivery`** — 一改就带动 20 多个用例，说明宽度权限的收口在别处，不该在这里开。
4. **只改前端不亮按钮** — 按钮本来在「交付」组里，是点进去 403，前端改不了。

- **放弃原因**：把 `requireProjectVisible` 改成 LEFT JOIN + `internalProjectVisibility` 后，`lockProjectForDelivery`（按商机加锁）对内部项目仍直接报「无权访问」，连带 22 个用例报错。要干净收敛得同时动加锁链路，超出「最小侵入」范围，本轮 `git checkout --` 回滚并记入待办。

### 2026-12-06 第 182 轮「提 5 砍 4」（平账扣减看得到是几天前提的）

1. **在后端算「已等 N 天」** — 只是展示，前端按申请时间算即可，接口不必多一个派生字段。
2. **在待审批列表里加排序依据** — 后端本来就按申请时间排，缺的是「看得见」。
3. **把申请时间塞进原因那一列** — 原因常很长，混在一起两边都看不清。
4. **只给总控显示时间** — 财务也想知道自己提的单排到哪了。
5. **列表补一列「申请时间」，接口带出 createTime（本轮唯一落地）** — 通过：一次查询多取一列、两端同口径。

- **落地**：`ChannelReceivableDeductionService.list` 补 `create_time createTime`；「平账扣减」页签在原因后补一列「申请时间」，审批人先看这笔晾了多久。
- **单测**：`deductionListCarriesCreateTime` —— 扣减列表带出申请时间。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 163 + RulesTest 7）；`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 183 轮「提 5 砍 4」（助手确认卡写清是哪一单、哪一步）

1. **卡片上再加一栏「客户」「渠道」** — 卡片字段已经不少，先解决「认错单」这一件事。
2. **只在改价格那一张卡上加阶段** — 登记凭证、通道费、留存都用同一个 `opportunityFields`，改一半等于没改。
3. **由模型在话术里复述单子名称** — 模型可能说错，卡片上白纸黑字的才是可核对的。
4. **给阶段加颜色标签** — 卡片是纯文本只读字段，加颜色要靠前端另做样式，收益不抵成本。
5. **`opportunityFields` 统一改成「名称（阶段）」（本轮唯一落地）** — 通过：一处改动覆盖全部写操作卡，口径与页面下拉一致。

- **落地**：`ChannelAgentOperations.opportunityFields` 的只读「商机」字段由「只有名称」改成「名称（阶段）」，复用已有 `stageLabel`（与页面阶段下拉同一套叫法）。助手要「给二期改成本价」时，人一眼能核对是不是这单、是不是这个阶段。
- **单测**：`agentCardShowsOpportunityNameAndStage` —— 修改价格卡的商机字段为「城市大脑二期（招标/谈判）」。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 164 + RulesTest 7）；`pnpm ts:check` 0 报错。

### 2026-12-06 第 184 轮「提 5 砍 4」（到期没还的承诺有几笔）

1. **在前端拿承诺明细分页去数** — 欠款页只取汇总，为一条数字再拉一页清单不划算。
2. **只算写了金额的条数** — 会和提醒口径打架（「年底前处理」也到期没还，也是要催的一笔）。
3. **把笔数拼进悬停提示** — 得悬停才看得见，扫一眼读不到。
4. **在汇总里再加一格** — 顶部汇总已经有一行灰字，不必新开格。
5. **汇总补 `overduePromiseCount`，就在那句话后面写「（N 笔）」（本轮唯一落地）** — 通过：一次查询同时算出金额与笔数，口径一致。

- **落地**：`ChannelDebtService.overduePromise` 一次遍历同时给出金额与笔数，`DebtSummaryRespVO` 新增 `overduePromiseCount`（全部渠道 / 按渠道两条路径都填）；欠款页「其中已到期没还的承诺 X」后面补「（N 笔）」。
- **单测**：`debtSummaryCarriesOverduePromiseCount` —— 两笔有金额 + 一笔无金额 = 3 笔，金额只算 800。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 165 + RulesTest 7）；`pnpm ts:check` 0 报错；欠款页 eslint 0 error。

### 2026-12-06 第 185 轮「提 5 砍 4」（诉讼时效过期就写已过几天）

1. **在前端按到期参考日自己算** — 前端拿得到 dueDate，但「临近」的红字与后端 urgent 得一致，重算会分叉。
2. **把过期行从列表里去掉** — 过了时效反而最要人看，去掉等于藏风险。
3. **把剩余月数改成负数** — 「−2 个月」读起来最容易懵。
4. **在汇总里加一格「已过时效 N 家」** — 这张表本来就只有临期与过期两类，行内写清就够。
5. **补 `remainingDays`，过期行写「已过 N 天」，临期行补天数（本轮唯一落地）** — 通过：口径在后端、红字与 urgent 一致、不改既有字段语义。

- **落地**：`ChannelDebtLimitationService` 同时给出剩余天数（可为负）；诉讼时效表「剩余」列：已过参考日写红字「已过 N 天」，未过写「N 个月（剩 M 天）」（不足 60 天才补天数，避免噪音）。
- **单测**：`debtLimitationReportsNegativeRemainingDaysWhenExpired` —— 签约日挪前 4 年 → 剩余天数为负且标记临近。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 166 + RulesTest 7）；`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 186 轮「提 5 砍 4」（花钱的提醒别再标成好消息）

1. **给应付开一个新颜色（紫/橙）** — 油头、偏离克制白，且要新造样式变量。
2. **在标签后面加「（要付钱）」** — 标签已经很长，一行里出现两遍反而挤。
3. **只在工作台的 RISK_META 改** — 待办页用同一套 `RISK_META`，改一半会出现两处颜色不一致。
4. **把应付类挪到「今天要做的」末尾** — 会打乱按到期日排的顺序，人找不到。
5. **标签色由「成功绿」改为「主色蓝」（本轮唯一落地）** — 通过：与「进账」区分、零新增样式、两处同源。

- **落地**：`payable_due`（应付可付款）在待办页与工作台两处 `RISK_META` 中的标签色由「成功」改为「主色」，不再用「好消息」的绿表示一笔要付出去的钱。
- **门禁**：`pnpm ts:check` 0 报错；两个文件 eslint 0 error；未改后端。

### 2026-12-06 第 187 轮「提 5 砍 4」（回款天数不再被别的合同串味）

1. **在页面上加一句「口径按商机」** — 承认数字可能算错，比修好更糟。
2. **改成按合同签约日 + 该单所有到账算** — 这正是现在的问题，签得早的那份会被拉长、甚至出现负数。
3. **把负数直接显示成 0** — 藏起来，让人看不出这里本来就串了。
4. **只按「到账所属合同」字段算** — 到账表没有合同字段，只能经核销找到期次。
5. **回款天数只取核销到本合同期次的到账（本轮唯一落地）** — 通过：与应收计划、核销记录同一口径，一单多合同不再串。

- **落地**：`ChannelPaymentTermService.avgDaysSelect` 由「同商机的所有到账」改为「经核销、属本合同期次的到账」，与应收计划同一口径。
- **单测**：尝试给整类注入该 Service，167 个用例全部因测试上下文起不来报错（`ChannelBusinessMysqlTest` 的装配不含它），故回退注入与测试、只提交口径修复；回归靠 `check-channel-services.sh` 既有 166 + 7 全绿。专属单测缺口已登记待办。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 166 + RulesTest 7）；纯后端改动，前端未改。

### 2026-12-06 第 188 轮「提 5 砍 4」（别把半年前的电话写成刚打过）

1. **顺带把上次联系的日期也带出来** — 有价值，但要改 VO 与两处页面，单独一轮做更稳。
2. **只改文案、不改数据** — 文案正是问题所在：`上次电话` 读起来像刚刚打过。
3. **在页面上拼一句「最近一次跟进」** — 页面拿不到跟进时间，只能后端给。
4. **把方式换成「上次跟进：电话」** — 与另一句「N 天没动」并列时语义重复。
5. **后端把摘要改成「上次是电话联系」（本轮唯一落地）** — 通过：一处改动、两端同步、不再暗示时间。

- **落地**：`ChannelReminderService.stampLastTouch` 的「上次怎么联系」摘要由 `上次电话` 改为 `上次是电话联系`，与旁边的「N 天没动」分开表达（一个说方式、一个说时间），避免误读成刚刚联系过。工作台、待办页、商机详情、手机端同源生效。
- **单测**：既有两条断言同步更新为 `上次是电话联系` / `上次是微信联系`。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 166 + RulesTest 7）；`pnpm ts:check` 0 报错。

### 2026-12-06 第 189 轮「提 5 砍 4」（通道费那句挪到「已收」旁边）

1. **两处都写** — 同一个数字在同一行出现两遍，反而更乱。
2. **在「已签合同总额」后面写** — 那句话最常被抄去对账，混进扣费会让人以为合同额变少。
3. **去掉这句，只靠悬停解释** — 平时看不到，就还是会去算「已收 + 未收 ≠ 合同额」。
4. **改成把通道费算进已收** — 违反已定口径（回款通道费不算收入），不能为了让加和好看而改账。
5. **挪到「已收」后面，并写明公式（本轮唯一落地）** — 通过：一行解释、口径不动、原来「未收」下面那句删掉避免重复。

- **落地**：欠款页汇总行把「已扣回款通道费」从「未收」挪到「已收」后面，文案改为「回款时通道费扣了 X」，悬停写明「合同总额 − 已收 − 通道费 = 未收」。原来「未收」下那句删掉，不再一处数字写两遍。
- **门禁**：`pnpm ts:check` 0 报错；欠款页 eslint 0 error；纯前端改动，后端未动。

### 2026-12-06 第 190 轮「提 5 砍 4」（亏钱的单选出来说）

1. **在项目列表加一列「预计毛利」** — 列已经很多，且列表上多数单没有成本数据，会满屏「—」。
2. **给整块损益面板加红底** — 违反克制白，整块泛红反而看不出重点。
3. **只把数字标红不加说明** — 红色在某些人眼里只是「强调」，加一句「这单预计亏钱」才没有歧义。
4. **在毛利率上做阈值告警（低于 10% 就提醒）** — 阈值要拍，小团队单子差别大，先只报「真的是负」。
5. **「账面毛利」负值时标红并写「这单预计亏钱」（本轮唯一落地）** — 通过：只在真亏时出现，不新增口径。

- **落地**：项目损益面板「账面毛利」为负时数字标红加粗，并补一句「这单预计亏钱」；非负时完全不变。
- **门禁**：`pnpm ts:check` 0 报错；该面板 eslint 0 error；纯前端改动，后端未动。

### 2026-12-06 第 191 轮「提 5 砍 4」（交付池里哪条已经拖了）

1. **再加一列「期望完成日」** — 行内已经有类型、标题、派单、状态、人天，紧凑排版已经够长。
2. **按状态排序把逾期的顶上来** — 会打乱「同状态同顺序」的阅读习惯，且后端已按状态排。
3. **逾期才显示日期** — 用户更想知道「拖了几天」，日期可悬停或看编辑框。
4. **在后端算逾期天数** — 只是展示，按日期算即可，不必多一个派生字段。
5. **未关闭且过了期望日就在行尾写「拖了 N 天」（本轮唯一落地）** — 通过：按需出现、不新增列、不改排序。

- **落地**：交付修改池每条事项在「人天」后，若未关闭且过了期望完成日，写红字「拖了 N 天」；无日期、未逾期、已关闭都不出现。
- **门禁**：`pnpm ts:check` 0 报错；该面板 eslint 0 error；纯前端改动，后端未动。

### 2026-12-06 第 192 轮「提 5 砍 4」（空幂等键的残留待办补上回归）

1. **只留防御代码不写测试** — 正是第 180 轮暂缓的原因：写了才叫验证过。
2. **新加一份迁移脚本造数据** — 为测试改生产脚本，重了。
3. **把整轮扫描包在 try/catch 里吞掉** — 会掩盖真正的错误，且已解除提醒就永远不关。
4. **把空键行当成有风险继续留着** — 这条待办会永远挂在清单里，没人能处理。
5. **测试里临时放开 NOT NULL 造行 + 恢复（本轮唯一落地）** — 通过：能如实复现，且不污染其它用例。

- **落地**：`ChannelReminderService` 关闭渠道级待办时对 `dedup_key` 判空，空键（历史/导入残留）按「风险已解除」关闭；新增 `channelTaskWithNullDedupKeyDoesNotBreakScan`，临时放开 `dedup_key` 非空约束造一行再恢复。已验证：去掉主代码修复后该用例报空指针，加回后全绿。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 167 + RulesTest 7）。

### 2026-12-06 第 193 轮「提 5 砍 4」（第 187 轮那笔口径修复补上专属单测）

1. **继续只靠回归兜底** — 第 187 轮的修复没被任何用例盯住，下次有人改回「同商机所有到账」也不会报警。
2. **单独建一个新测试类** — 要再复制一遍数据库装配，维护两份来源不一的 Config。
3. **造数只用一个合同** — 一单多合同才是有问题的场景，单合同测不出串味。
4. **断言桶的合同数** — 第二份合同没有期次就不落桶，数量断言与本缺陷无关。
5. **把服务加进 Config @Import + 注入，造两合同各一笔到账（本轮唯一落地）** — 通过：断言平均 7.5 天，旧口径会是 36.25，用例能真正抓住回退。

- **落地**：`ChannelBusinessMysqlTest` 的 Config @Import 补 `ChannelPaymentTermService`，新增 `paymentTermCollectionDaysOnlyCountOwnContractReceipts`：合同 1（签约 T−60，到账 T−50）与合同 2（签约 T，到账 T+5）各核销到自己的期次，断言「一次性付清」桶平均 7.5 天（旧口径 36.25）。关闭待办 `a1bb7911`。
- **验证过程**：先确认了旧口径下新用例会拿到 36.25、新口径 7.5；最后一遍在新加用例存在的情况下全量回归绿（MysqlTest 168 + RulesTest 7）。
- **门禁**：`check-channel-services.sh` 绿。

### 2026-12-06 第 194 轮「提 5 砍 4」（催收记录看得到是几点登记的）

1. **再加一列「登记时间」** — 时间轴本来就带时间戳，塞进同一个时间戳更省地方。
2. **把催收日期换成登记时间** — 催了哪一天才是对账用的日期，不能换。
3. **只在当天多条时才显示** — 判断逻辑多了，读的人也看不出为什么有的有有的没有。
4. **前端自己按 id 推先后** — id 是自增但含义不是时间，推出来也可能错。
5. **接口带出 createTime，时间戳里补「登记于 时:分」（本轮唯一落地）** — 通过：一次查询多取一列、时间轴不新增行。

- **落地**：`ChannelReceivableCollectionService.list` 补 `create_time createTime`；「正式催收」时间轴的时间戳写成「催收日期 + 登记于 时:分」，同一天补录几条也能分清先后。
- **单测**：`collectionLogListCarriesCreateTime` —— 催收记录带出登记时间。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 169 + RulesTest 7）；`pnpm ts:check` 0 报错；该抽屉 eslint 0 error。

### 2026-12-06 第 195 轮「提 5 砍 4」（已签合同过了到期日冒出来）

1. **新加一列「是否逾期」** — 列已经很多，贴在到期日后面一句话就够。
2. **把过期的合同排到列表最前** — 会打乱按状态/创建时间的既有顺序，也改后端。
3. **按年合同单独一套判断** — 按年合同的状态同样是 signed，分开写反而容易漏。
4. **草稿/待签也提醒** — 还没生效，报了只会制造噪音。
5. **已签且过了约定到期日 → 到期日旁红字「已到期 N 天」（本轮唯一落地）** — 通过：只在真过期时出现、不改排序、不改后端。

- **落地**：合同列表「约定到期日期」列，已签合同过期后补红字「已到期 N 天」（悬停写明到期日），草稿/待签/已终止不提醒。
- **说明**：这是纯前端判据（后端已有 `annual_fee` 提醒覆盖「即将到期」，这里补的是「已经过了」这一类）；未新增后端字段。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 196 轮「提 5 砍 4」（手机上也点明到期没还的承诺）

1. **手机端另查一次承诺列表** — 欠款汇总已经带这两个数，再拉一次多余。
2. **在「还欠」那一行后面拼一段** — 那一行本来就带公式，再加会更长。
3. **做成可展开的一块** — 手机上多一次点击，催款时不想点。
4. **改成醒目的横幅** — 违反克制，且这一格本来就在账本里。
5. **账本里补一行「其中到期没还的承诺 · N 笔」（本轮唯一落地）** — 通过：同源字段、按需出现、与电脑端口径一致。

- **落地**：`/m/` 首页「渠道还欠」账本在「还欠 / 两项差额」之后补一行「其中到期没还的承诺 X 万 · N 笔 · 本来就含在还欠里」，数据取欠款汇总已有的 `overduePromiseAmount / overduePromiseCount`（第 021 笔在电脑端加的同一口径）。
- **门禁**：`MOBILE_JS_OK`；后端与 Web 端未改动。

### 2026-12-06 第 197 轮「提 5 砍 4」（年度目标写清还差多少）

1. **再加一列「差额」** — 列已经很宽（对象 / 签约 / 回款 / 追欠 / 操作），进度条下面一句话更省地方。
2. **在百分比后面拼「差 X」** — 百分比在三处都有，拼进去每处都变长。
3. **只写「还差 X」，达标也写「差 −X」** — 负数会被误读成超出，改成「已达成」。
4. **未设目标也写「还差 0」** — 没目标就没有「差」，直接写「未设目标」。
5. **每个格子下补一行「已达成 / 还差 X」（本轮唯一落地）** — 通过：按分求差、不新增列、三块同源。

- **落地**：年度目标进度页「签约 / 回款 / 追欠」三块，在进度条下补一行：有目标时写「还差 X」，已够写「已达成」，没设目标写「未设目标」。差额按分计算，避免 0.01 尾差把「刚好达标」写成还差一点。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error；纯前端改动。
- **核验**：`grep gapText web-admin/src/views/channel/annualtarget/index.vue` 三处模板与函数均在工作树中，行为已落地。

### 2026-12-06 第 198 轮「提 5 砍 4」（自检先给一句总体结论）

1. **在顶部四张计数卡里加一格「待补项」** — 四格是「系统里已有什么」，混进结论会让两件事分不清。
2. **按需补录的项排到表最前** — 会打乱既有的自检顺序，且用户还得自己数还剩几项。
3. **只把标签改成红色** — 红标签满屏时就失焦了，一句总结更直接。
4. **加一个「全部补完」进度条** — 项数少，进度条属于装饰。
5. **表格上方补一句「N 项：X 达标、Y 还需补录」（本轮唯一落地）** — 通过：一句人话、无色块、不改后台自检规则。

- **落地**：数据自检页在表格上方补一句总体结论：全部达标时「自检 N 项全部达标」；有缺项时「N 项：X 项达标、Y 项还需补录」，并用警示色提示。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error；纯前端改动。

### 2026-12-06 第 199 轮「提 5 砍 4」（健康度先说最该盯哪家）

1. **把表格按分数升序默认排** — 会打乱既有顺序，且看不出「哪几家算差」。
2. **加一张「最差 TOP 3」小卡** — 又多一块常驻卡片，违反减法。
3. **在最高分那行加红** — 高分不是问题，标错对象。
4. **只看预警标签** — 预警是阈值判断，分数最低那家不一定触线，但往往最该看。
5. **页面抬头补一句「最需要盯：X（N 分）· 共 M 家预警」（本轮唯一落地）** — 通过：一句话、按需出现、不排序不动表。

- **落地**：渠道健康度页抬头补一句「最需要盯：某渠道（N 分）· 共 M 家预警」；没有数据时不显示。同分取稳定顺序，避免每次刷新跳来跳去。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error；纯前端改动。

### 2026-12-06 第 200 轮「提 5 砍 4」（签约节奏标出哪几个月签得最多）

1. **把最高的月份排在表最前** — 会打乱 1～12 月的顺序，节奏图就断了。
2. **在「签约节奏」条形图末尾加百分比** — 条形本身已是比例，再加数字是重复。
3. **只在最高的那一个月加标签** — 并列最高的月份会被漏掉，反而误读。
4. **另做一张「客户签约习惯」卡** — 一页只有一张表，另开卡违反减法。
5. **签约数格补「签得最多」小标签（并列全标）** — 通过：按需出现、不动排序、不加列。

- **落地**：预算节奏页「签约数」格，签约额最高的月份（含并列）补一个「签得最多」灰标签，便于判断客户习惯在哪几个月签单。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error；纯前端改动。

### 2026-12-06 第 201 轮「提 5 砍 4」（简报为空时说清是没到点还是真没有）

1. **照旧显示「暂无简报」** — 早上 7 点打开会以为系统坏了，8 点后才知道是没到时间。
2. **在前端手动触发一次生成** — 那是写操作，且后台本来就有 8:00 的定时任务。
3. **只区分工作日/周末** — 工作日 7 点看还是会被误导。
4. **改成倒计时「距离生成还有 X 小时」** — 时间是本地钟，未必等于服务端任务的钟，容易承诺错。
5. **按「周末 / 未到 8 点 / 已过 8 点」三种情况给不同文案（本轮唯一落地）** — 通过：三句话覆盖真实场景，不改后端。

- **落地**：今日简报为空时不再统一写「暂无简报」：周末提示「周末不自动生成；工作日 8:00 会有」；工作日 8 点前提示「8:00 自动生成，还没到时间」；8 点后提示「今天还没有简报（可能到点任务未执行），可稍后刷新」。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error；纯前端改动。

### 2026-12-06 第 202 轮「提 5 砍 4」（迁移对账写清还剩几家有差额）

1. **在对比表上方加一句总结** — 头部标签已有位置，塞进标签最省版面。
2. **把有差额的渠道排到列表最前** — 会打乱按渠道的既有顺序；迁移时人是一行行看的。
3. **按差额金额排序** — 差额有正有负、三项各有差，排序规则说不清。
4. **只改颜色** — 黄色已经是「还有差额」，缺的是「还差几家」。
5. **头部标签改成「还有 N 个渠道有差额」（本轮唯一落地）** — 通过：一处文案、零新增区域、复用行里的 balanced。

- **落地**：一次性迁移的头部状态标签，从「还有差额」改成「还有 N 个渠道有差额」，N 取对比表里 `balanced === false` 的行数，迁移到哪一步一眼可见。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error；纯前端改动。

### 2026-12-06 第 203 轮「提 5 砍 4」（自检项直接给「去补」入口）

1. **每行都加按钮** — 已达标的行点了也没意义，只在需补录的行出现。
2. **按项直接弹补录表单** — 缺价补录在商机详情里，从列表跳进去再点更稳，也不用新做表单。
3. **写一句「去商机列表筛」的提示** — 还得自己找菜单、自己筛，等于没省事。
4. **给没对应页面的项也造个按钮** — 死按钮比没有更糟。
5. **只给有对应列表的四项加「去补」（本轮唯一落地）** — 通过：需补录才出现、点得到的地方才给。

- **落地**：数据自检表新增「操作」列：缺成本价 / 缺约定价 / 赢单未签本方合同 / 有单无跟进 四项需补录时出现「去补」，直达商机列表；其余项留空，不做死按钮。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error；纯前端改动。

### 2026-12-06 第 204 轮「提 5 砍 4」（手机上四类待办不再显示英文代码）

1. **让后端把中文标题塞进 kind** — kind 是逻辑键，到处在做匹配，改语义风险大。
2. **只补「计划跟进」一类** — 四类是同一处缺口，补一类等于没补。
3. **直接显示后端 title** — 标题是「同一条风险 + 对象」，缺了「这是什么类型的待办」这一层。
4. **把未知 kind 隐藏起来** — 藏起来就更没人处理了。
5. **`/m/` 的 KIND 表补齐四类（本轮唯一落地）** — 通过：只加映射、与电脑端叫法一致、未知 kind 仍回退显示原值。

- **落地**：`/m/` 首页与商机详情待办的类型标签补上 `planned_follow_up / unplanned_receivable / receivable_due_soon / contract_promise_due` 四类中文名（电脑端早就有，手机端原来显示英文键）。
- **门禁**：`MOBILE_JS_OK`；后端与 Web 端未改动。

### 2026-12-06 第 205 轮「提 5 砍 4」（系统日志不再露英文动作码）

1. **让后端只写中文动作** — 动作码是逻辑键，前端与台账都在按它匹配，改后端等于动账。
2. **遇到未知动作直接隐藏** — 会丢掉整条日志，审计就断了。
3. **只补最常见的几个** — 审计日志要的是全覆盖，补一半下次照样露。
4. **用后端 summary 当标签** — summary 是整句描述（如「登记应付」），和左侧「动作」列不是一个层次。
5. **把后端实际用到的动作码补齐（本轮唯一落地）** — 通过：38 个新动作 + 13 个对象类型，未知码仍回退原值。

- **落地**：`useChannelEvent.ts` 的 `ACTION_META` 补齐后端 `businessGuard.record` 实际使用的 38 个动作码（如 `scope_sync / delivery_item_gate / calibrate_man_days / import_revert …`），`TARGET_LABEL` 补 13 个对象类型（价格凭证、分享链接、留存利润、通道费、催收记录、平账扣减、财务指令、收件、最终客户付款、代码仓库、导入线索、应付、成本）。系统日志与商机时间线共用这一份。
- **过程中修掉一处语法错误**：插入时少了一个逗号，`ts:check` 立刻报 TS1005，已修正后复跑通过。
- **门禁**：`pnpm ts:check` 0 报错；该文件 eslint 0 error；纯前端改动。

### 2026-12-06 第 206 轮「提 5 砍 4」（时间线别再整行吞掉「原因 / 数量 / 版本」）

1. **显示所有原始字段名** — 会把 token / expiresTime 这类内部字段露出来，正是不该做的。
2. **把 reason 直接拼进摘要** — 摘要已是后端生成的整句，再拼会重复。
3. **只补 reason 一项** — version / count 同样被吞，下次照旧。
4. **给布尔值加专门的颜色** — 时间线只要读得懂，颜色不是重点。
5. **STATE_LABEL 补 reason / version / count，布尔值翻「是 / 否」（本轮唯一落地）** — 通过：白名单思路不变、内部字段仍不显示、快照多出可读的一行。

- **落地**：商机时间线的状态变化里，新增「原因」（阶段变更、状态变更的原因）、「版本」、「数量」三行；布尔值统一显示为「是 / 否」，不再出现 `true`。仍然只显示登记过中文名的字段，token 等内部字段不露。
- **门禁**：`pnpm ts:check` 0 报错；该文件 eslint 0 error；纯前端改动。

### 2026-12-06 第 207 轮「提 5 砍 4」（还款记录写清是几点登记的）

1. **再加一列「登记时间」** — 侧栏本来是一条条卡片，加列会撑破布局。
2. **把还款日换成登记时间** — 还款日是对账用的业务日期，不能换。
3. **后端补一个派生字段** — `create_time` 接口早就返回了，前端直接显示即可。
4. **只在同一天多笔时显示** — 判断逻辑多一层，读的人也看不出为什么有的有有的没有。
5. **卡片备注下补一行「登记于 时:分」（本轮唯一落地）** — 通过：零后端改动、按需出现、同一天补录几笔能分先后。

- **落地**：欠款页「电信还款」列表每张卡片在备注下补「登记于 时:分」（有登记时间才显示），补录或同一天多笔时能分清先后；接口原本就返回 `createTime`，未改后端。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error；纯前端改动。

### 2026-12-06 第 208 轮「提 5 砍 4」（忽略收件不再因连点报错）

1. **只加 loading、不禁用其它行** — 别的行的按钮仍可点，两行同时忽略时各自请求，列表刷新时容易撞车。
2. **后端加幂等** — 忽略本身是状态流转，前端防连点更直接，也覆盖「请求还没回来」的那一小段。
3. **加确认弹窗** — 忽略本来就是轻动作，多一次确认反而慢。
4. **只给这一颗按钮加 loading** — 与「确认入库」的 `savingId` 同一模式，保持一致。
5. **`ignoringId` 加锁：正在忽略时整列按钮禁用（本轮唯一落地）** — 通过：一次只处理一条、失败也会解锁。

- **落地**：收件箱「忽略」按钮增加 `ignoringId` 状态：请求期间显示 loading、其它行的忽略按钮暂时禁用；`finally` 里解锁。原来连点两次会各发一次请求，第二条回来时那条已不在列表里，弹出让人费解的报错。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error；纯前端改动。

### 2026-12-06 第 209 轮「提 5 砍 4」（登记还款补上幂等键，连点不会记两笔）

1. **后端没 key 就不让提交** — 会打挂所有存量调用方，包括手机端；前端先补上才稳妥。
2. **只在按钮上加 loading** — 超时重试或切页回来再点仍会重复，而且后端本来就要求幂等键。
3. **每次点「登记」都生成新 key** — 等于没有幂等，重复提交照样两笔。
4. **用 `crypto.randomUUID()`** — HTTP 测试站直接报错，规矩是用 `@/utils` 的 `generateUUID`。
5. **打开抽屉时生成一次 key、提交复用（本轮唯一落地）** — 通过：同一笔重复提交只落一笔，下一次登记换新 key。

- **落地**：欠款页「登记电信还款」每次打开抽屉生成 `requestKey` 并随请求提交（用 `@/utils` 的 `generateUUID`）；后端按 key 去重，手快点两下或超时重试都只记一笔。打开抽屉同时重置为新 key，不会把上一笔的 key 带过来。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 210 轮「提 5 砍 4」（核销坏账补上幂等键）

1. **后端去 `wo-` 前缀兜底** — 与还款处理方式不一致，前端先补更统一。
2. **只在按钮加 loading** — 超时重试仍会重复，而且后端本来就有按 key 去重。
3. **每次提交重新生成 key** — 等于没做幂等。
4. **只改还款、不改核销** — 坏账核销金额更大，重复一笔影响更重。
5. **打开对话框时生成 `wo-…` 并随请求提交（本轮唯一落地）** — 通过：同一笔只落一次，下一次登记换新 key。

- **落地**：坏账核销对话框每次打开生成 `requestKey = 'wo-' + generateUUID()` 并随请求提交；后端按 `(tenant_id, request_key)` 去重，连点或重试只落一笔。
- **门禁**：`pnpm ts:check` 0 报错；该对话框 eslint 0 error。

### 2026-12-06 第 211 轮「提 5 砍 4」（登记项目成本补上幂等键）

1. **后端补 `cost-` 前缀兜底** — 已经这么做了；缺的是前端把键传上来，与本轮其它两处保持同一做法。
2. **只在按钮加 loading** — 超时重试照样重复，成本多记一份比欠款多记更难发现。
3. **每次提交重新生成键** — 等于没做幂等。
4. **只改回报与核销、不改成本** — 成本会进损益，重复一份会直接算错毛利。
5. **打开对话框生成 `cost-…` 并随请求提交（本轮唯一落地）** — 通过：一处补齐、与另两处一致、不动后端。

- **过程记录**：第一次用 `python` 批量替换时把「接口声明的 `requestKey?` 字段」误替换成了「表单里的必填字段」，`grep` 核对时发现（声明行变成 `requestKey: string` 且无提交值），已改为接口保持可选、表单必填，再跑门禁通过。

- **落地**：项目实际成本登记对话框每次打开生成 `requestKey = 'cost-' + generateUUID()` 并随请求提交；后端按 `(tenant_id, request_key)` 去重，连点或重试只落一笔。`ProjectCost` 类型补 `requestKey`。
- **门禁**：`pnpm ts:check` 0 报错；该对话框与 API 文件 eslint 0 error。

### 2026-12-06 第 212 轮「提 5 砍 4」（最终客户回款补上幂等键）

1. **后端改前缀兜底** — 已按 `ecp-` 处理，缺的是前端把键传上来。
2. **只在按钮加 loading** — 超时重试照样重复，客户回款多记一笔会直接抬高「客户已付」。
3. **每次提交重新生成键** — 等于没做幂等。
4. **只改成本、不改客户回款** — 两者都在损益口径里，漏一个就还会重复。
5. **打开对话框生成 `ecp-…` 并随请求提交（本轮唯一落地）** — 通过：与还款 / 核销 / 成本四处一致、不动后端。

- **落地**：最终客户回款对话框每次打开生成 `requestKey = 'ecp-' + generateUUID()` 并随请求提交；后端按 `(tenant_id, request_key)` 去重。`EndCustomerPayment` 类型补 `requestKey`（可选），表单内必填。
- **门禁**：`pnpm ts:check` 0 报错；该对话框与 API 文件 eslint 0 error。

### 2026-12-06 第 213 轮「提 5 砍 4」（价格凭证存证补上幂等键）

1. **后端改成没有键就报错** — 会打挂所有存量调用方（含智能体卡片），风险大。
2. **只在按钮加 loading** — 超时重试仍会重复；凭证重复会多一条「对账可查的原文」，比多一条流水更容易误导。
3. **每次提交新生成键** — 等于没做幂等。
4. **只改费用流水、不管凭证** — 凭证是「价格怎么谈定的」的证据链，重复更要不得。
5. **开始存证时生成 `evidence-…` 并随请求提交（本轮唯一落地）** — 通过：五处幂等做法一致、不动后端规则。

- **落地**：价格凭证「开始存证」时生成 `requestKey = 'evidence-' + generateUUID()`，提交随请求带上；后端按 `(tenant_id, request_key)` 去重，连点或重试只存一份。至此还款、核销、成本、客户回款、价格凭证五处幂等一致。
- **门禁**：`pnpm ts:check` 0 报错；该对话框 eslint 0 error。

### 2026-12-06 第 214 轮「提 5 砍 4」（核销到账也按次生成幂等键）

1. **保留提交时才生成** — 正是问题所在：连点两次就是两个不同的键，后端去重形同虚设。
2. **用 `Date.now() + 随机数`** — 断言可行但可读性差；项目已有 `@/utils` 的 `generateUUID`，统一用它。
3. **只在确认按钮加 loading** — 超时重试仍会重复，核销重复会直接多冲一笔应收。
4. **改成后端按「到账 + 期次 + 金额」去重** — 会挡掉同一期分次冲抵的正常场景，不能这么改。
5. **打开对话框时生成 `allocate-…`、提交时复用（本轮唯一落地）** — 通过：与另五处一致、不动后端规则。

- **落地**：到账核销对话框每次打开生成 `allocate-${generateUUID()}` 并保存在组件状态里，提交时复用；原来每次提交才生成新键，连点或超时重试会真的核销两次。至此还款、核销、成本、客户回款、价格凭证、到账核销六处幂等一致。
- **过程记录**：第一次替换时把 `defineEmits` 锚点写错，替换脚本断言失败、未落改动；随后按真实代码结构重做并跑门禁通过。
- **门禁**：`pnpm ts:check` 0 报错；该对话框 eslint 0 error。

### 2026-12-06 第 215 轮「提 5 砍 4」（外发消息草稿改为按次生成幂等键）

1. **保留提交时才生成** — 正是问题：连点两次就是两个键，后端幂等形同虚设，群里会出现两条一样的消息。
2. **`Date.now()` 拼随机数** — 可读性差；项目已有 `@/utils` 的 `generateUUID`，统一用它。
3. **只在按钮加 loading** — 超时重试仍会重复发送。
4. **改成后端按内容去重** — 同一段话连续发两次是正常需求，不能按内容去重。
5. **打开表单时生成 `draft-…`、提交时复用（本轮唯一落地）** — 通过：与其余六处一致、不动后端。

- **落地**：外发消息草稿表单打开时生成 `draft-${generateUUID()}`，创建时复用该键（编辑不影响）；原来每次提交现生成键，连点或重试会建出两份草稿。
- **门禁**：`pnpm ts:check` 0 报错；该表单 eslint 0 error。

### 2026-12-06 第 216 轮「提 5 砍 4」（催收记录与平账扣减改为按次生成幂等键）

1. **保留提交时现生成** — 正是问题：连点两次就是两个键，一条催收记两遍、一笔扣减冲两次。
2. **只改催收、不改扣减** — 扣减会直接冲抵应收，重复更严重。
3. **每次「保存成功」后不换键** — 下一次填写会被当成同一条，直接吞掉。
4. **把键放进响应式表单** — 它不该出现在表单里；用模块内变量即可。
5. **成功落库后换一把新键（本轮唯一落地）** — 通过：同一笔重试不重复，下一笔正常记录。

- **落地**：期次收款抽屉的「登记催收」「提交平账扣减」改为提交时复用本次填写的 `collection-… / deduction-…` 键，成功后换新键；原来每次提交现生成，连点或超时重试会重复记录。
- **门禁**：`pnpm ts:check` 0 报错；该抽屉 eslint 0 error。

### 2026-12-06 第 217 轮「提 5 砍 4」（分享链接补上幂等键）

1. **后端取消幂等** — 会把「重复提交」和「真想再发一条」混在一起，而且已有按人隔离的去重。
2. **只在按钮加 loading** — 超时重试仍会建第二条链接，两条都有效，撤回时容易漏一条。
3. **每次提交现生成键** — 等于没做幂等。
4. **只改详情抽屉、不改商机详情里的创建** — 两处入口同一件事，漏一处就还会重复。
5. **打开创建时生成 `share-…`、提交复用、成功后换键（本轮唯一落地）** — 通过：两处入口一致、后端按「同人 + 同键」去重不受影响。

- **落地**：分享链接创建在两处入口（商机详情抽屉、分享链接页）都改为「打开时生成 `share-${generateUUID()}`、提交复用、成功后换新键」；后端原本只对「同一个人重复提交」去重，连点或超时重试不再生成两条有效链接。
- **门禁**：`pnpm ts:check` 0 报错；两个页面 eslint 0 error；后端未改。

### 2026-12-06 第 218 轮「提 5 砍 4」（还款登记成功后清掉旧幂等键）

1. **保留旧键** — 下次打开对话框虽然会覆盖，但关闭再打开时若被聘外部代码路径绕过就会复用旧键，风险不该留。
2. **改成后端按金额+日期去重** — 同一天同金额两笔还款是正常的，不能这么去重。
3. **只在成功后替换为空** — 本轮选这条：一处最小改动、与「打开时生成」双保险。
4. **把键改成响应式之外的变量** — 会让表单类型与提交处脱节，改动面更大。
5. **成功后把 `repayForm.requestKey` 清空（本轮唯一落地）** — 通过：下次打开必然生成新键、不依赖调用顺序。

- **落地**：欠款页登记还款成功后清空 `repayForm.requestKey`，与「打开抽屉时生成」形成双保险；避免任何路径复用上一笔的键把新还款吞掉。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 219 轮「提 5 砍 4」（坏账合计按分累加）

1. **保留浮点直接加** — 正是问题：十笔带小数的核销加完可能差 0.01，对账的人一挑就露。
2. **改成后端返回合计** — 这页已经有明细列表，前端累加即可，不必多一次查询。
3. **四舍五入到「万」显示** — 会把小额核销吃掉，遇到对账还是要精确到分。
4. **在明细每行也按分格式化** — 单行金额本来就是精确值，问题只在累加。
5. **合计改用 `sumAmounts`（本轮唯一落地）** — 通过：与全站其它合计同一工具、口径一致。

- **落地**：欠款页「坏账核销」合计由 `reduce(+Number)` 改为 `sumAmounts`（按分整数累加再换算），避免 0.01 级尾差。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 220 轮「提 5 砍 4」（进展条与签约扣费也按分累加）

1. **只改一处** — 两处是同一个毛病（浮点直接加），改一半下次照样被对账挑出。
2. **改后端返回合计** — 这两处都是前端已有明细的派生值，多一次查询不划算。
3. **加 `round()` 包一层** — 只是把误差藏到小数点后，比较「刚好达标」时仍会差一点。
4. **把 `signTarget` 等改成 BigDecimal 字符串** — 前端类型全要改，收益不抵风险。
5. **两处统一改 `sumAmounts`（本轮唯一落地）** — 通过：与全站合计同一工具、口径一致。

- **落地**：复盘页「年度目标进展条」的签约 / 回款合计、商机详情的签约扣费与通道费合计，全部改为 `sumAmounts`（按分累加），避免 0.01 尾差把「刚好达标」算成差一点。
- **门禁**：`pnpm ts:check` 0 报错；两文件 eslint 0 error。

### 2026-12-06 第 221 轮「提 5 砍 4」（催款清单小计与手机渠道合计按分累加）

1. **只改工作台催款清单** — 手机端同一个口径的合计也有尾差，一并收掉。
2. **改成后端返回小计** — 清单是前端按当前筛选临时拼的，后端给不了这两个小计。
3. **保留浮点相加** — 发到微信群里的数字差 1 分，对方一加就对不上。
4. **四舍五入到「元」** — 仍是近似，和清单里逐笔金额对不上。
5. **两处统一 `sumAmounts`（本轮唯一落地）** — 通过：与全站合计同一工具、口径一致。

- **落地**：工作台「复制催款清单」的「承诺到期 / 已签未收」小计、手机端 `channelTotal` 渠道合计，改为 `sumAmounts`（按分累加）。
- **门禁**：`pnpm ts:check` 0 报错；两文件 eslint 0 error；`grep sumAmounts` 确认两处生效。

### 2026-12-06 第 222 轮「提 5 砍 4」（到账与发票表单改为按次幂等）

1. **保留 `Date.now() + Math.random()`** — 每次提交都不同，等于没有幂等；而且绕过了项目约定。
2. **每次提交现生成** — 连点两次就是两个键，后端去重形同虚设。
3. **只在按钮加 loading** — 超时重试仍会重复建到账 / 发票草稿。
4. **改成后端拒绝重复** — 无法区分「重复提交」和「真的两笔同额到账」。
5. **打开表单生成、提交复用、再次打开换键（本轮唯一落地）** — 通过：与其余表单一致、用 `generateUUID`。

- **落地**：到账表单与发票表单改为打开时生成 `receipt-… / invoice-…`（`@/utils` 的 `generateUUID`）、提交复用、再开换新键；原来每次提交现生成随机键，连点或超时重试会多建一条到账 / 一张发票草稿。
- **门禁**：`pnpm ts:check` 0 报错；两表单 eslint 0 error。

### 2026-12-06 第 223 轮「提 5 砍 4」（应付没到期也写清还剩几天）

1. **再加一列「剩余天数」** — 列表已有「约期」列，空着的格子补一句话更省地方。
2. **只在 7 天内显示** — 阈值是拍的，10 天后到期的照样要安排资金。
3. **已付也写「已付 N 天」** — 已付的约期没有意义，写「已付」就够。
4. **前端按后端返回的 overdueDays 推算** — 后端只回了逾期天数，没到期时拿不到；这里按日期算最直接。
5. **约期列：未到期写「N 天后到期 / 今天到期」，已付写「已付」（本轮唯一落地）** — 通过：零新增列、按需出现。

- **落地**：应付清单「约期」列原来只处理「逾期」与「未约付款日」，其余是一片空白；现在待付未到期写「N 天后到期 / 今天到期」，已付写灰色「已付」。安排付款时不用自己拿日期数。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 224 轮「提 5 砍 4」（合同快到期也提前说）

1. **60 天太长** — 合同续签要排预算、排法务，留足两个月合理；再远就变成噪音。
2. **只在 30 天内提示** — 年末集中到期的合同会来不及安排。
3. **所有状态都提示** — 草稿 / 待签还没生效，提醒没有意义。
4. **新加一列「剩余天数」** — 列已经很多，到期日后面一个标签更省地方。
5. **已签合同 60 天内标「N 天后到期 / 今天到期」（本轮唯一落地）** — 通过：与「已到期 N 天」互斥、按需出现、不动排序。

- **落地**：合同列表「约定到期日期」列在「已到期 N 天」之外，补「N 天后到期 / 今天到期」黄标签（已签合同、60 天内）；已过期走原来的红标签，两者互斥。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 225 轮「提 5 砍 4」（作废对账单后自动切到最新一份）

1. **直接清空正文** — 作废后正文是一片空白，人还得回列表里再点一下。
2. **自动跳到第一行** — 第一行可能就是要作废的这份本身，跳过去等于没动。
3. **作废后关闭抽屉** — 常常是作废完要立刻重出一份，关掉反而多一步。
4. **只挑同渠道的** — 列表本来就是按渠道筛出来的，口径一致即可。
5. **自动打开最新一份非作废的对账单（本轮唯一落地）** — 通过：没有可跳的就清空正文，不留一个打不开的旧快照。

- **落地**：对账单作废成功后，若当前打开的正是被作废那份，自动切到列表里最新一份「非作废」的对账单；没有则清空正文。原来作废后仍停在已作废的这份上，拿它去对账会误导。
- **门禁**：`pnpm ts:check` 0 报错；该抽屉 eslint 0 error。

### 2026-12-06 第 226 轮「提 5 砍 4」（里程碑过了计划日期就标出来）

1. **新加一列「是否超期」** — 列已经很多，日期下面一句话更省地方。
2. **所有状态都算超期** — 已通过的里程碑已收口，再标红只是在制造噪音。
3. **把日期换成「已过 N 天」** — 原始计划日期要留着，便于回溯。
4. **在后端补派生字段** — 只是展示，按日期算即可。
5. **未通过且超期时日期下写红字「已过 N 天」（本轮唯一落地）** — 通过：按需出现、不新增列、不改排序。

- **落地**：验收清单「计划验收日期」格，未通过（未开始 / 进行中）且已过计划日期时，日期下补红字「已过 N 天」。
- **过程记录**：第一版在模板里硬传 `dateFormatter2(null, null, …)` 触发类型错误，改成直接用 `plannedDate` 后 `dateFormatter2` 变成未使用导致 TS6133，再收敛导入后两处全绿。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 227 轮「提 5 砍 4」（还款承诺旁不再露 open / partial 英文码）

1. **只改「待兑现」一种** — 部分兑现、取消同样会露英文码，补全一次到位。
2. **直接隐藏状态** — 取消 / 未兑现这些状态对判断很重要，不能藏。
3. **复用承诺页的 `displayLabel`** — 那是页面内的局部函数，抽到公共 API 里更该复用现成的 `debtPromiseStatusLabel`。
4. **在后端拼中文** — 状态码是逻辑键，前端翻更合适，也避免影响接口约定。
5. **补一层中文兜底（本轮唯一落地）** — 通过：有剩余天数照旧，算不出天数时给「待兑现 / 部分兑现 / 已逾期」中文。

- **落地**：欠款台账「还款承诺」侧栏在算不出剩余天数时（例如只有 `displayStatus`），不再直接显示 `open / partial` 等英文码，改用 `debtPromiseStatusLabel` 翻中文，「overdue」显示「已逾期」。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 228 轮「提 5 砍 4」（变更单向导标出挂了几天）

1. **再加一列「挂了几天」** — 列已很多，状态格里一行小字更省地方。
2. **所有状态都算天数** — 已确认 / 已关闭的变更没有「挂着」这回事。
3. **按创建时间算** — 提出时间才是客户真实提出的日子，创建时间可能晚于提出。
4. **超过 7 天才标** — 变更本来就慢，7 天内标红会天天报假警报；先如实写天数，不设阈值。
5. **草稿 / 评估中 / 待确认三类状态格补「已挂 N 天」（本轮唯一落地）** — 通过：按需出现、不改排序。

- **落地**：变更单列表「状态」格，未走完流程（`draft / assessing / pending_confirmation`）时补一行「已挂 N 天」（按提出时间算），让拖着的变更自己冒出来。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 229 轮「提 5 砍 4」（待确认的需求挂太久就标出来）

1. **所有需求都算天数** — 已确认 / 已转出的需求没有再「待」的事，标了只会吵。
2. **新增一列「等待天数」** — 列已很多，状态格里一行小字更省地方。
3. **超过 1 天就标** — 客户今天提、明天确认是常态，1 天阈值天天红。
4. **把待确认的自动顺延到列表最前** — 会打乱既有按创建时间排的顺序。
5. **待确认满 3 天在状态格补「待确认 N 天」（本轮唯一落地）** — 通过：按需出现、阈值克制、不改排序。

- **落地**：需求 / 待确认问题列表「状态」格，状态为 `pending` 且自创建起已满 3 天时，补一行「待确认 N 天」。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 230 轮「提 5 砍 4」（报价发出去没回音就点一句）

1. **所有状态都算** — 已确认 / 已作废的报价没有「等反馈」这回事。
2. **超过 3 天就标** — 客户内部走流程一周很常见，3 天阈值天天红。
3. **按最后修改时间算** — 改了金额也会刷新，会掩盖「一直没回音」；按发送时间算更准。
4. **另加一列「无反馈天数」** — 列已很多，状态格里一行小字更省地方。
5. **已发送满 7 天在状态格补「发出 N 天无反馈」（本轮唯一落地）** — 通过：按需出现、阈值克制、口径单一把。

- **落地**：报价版本列表「状态」格，状态为 `sent` 且自 `sentTime` 起满 7 天时，补一行「发出 N 天无反馈」。
- **过程记录**：第一次锚点用了不存在的 `const { userName`，替换脚本断言失败、未落改动；按真实结构（`const message = useMessage()` 之后）重做后两处全绿。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 231 轮「提 5 砍 4」（方案发出去没回音也点一句）

1. **只改报价、不改方案** — 两者都在售前推进上，漏一个就还会出现「发了没人管」。
2. **超过 3 天就标** — 客户内部评审一周很常见，3 天阈值天天红。
3. **按反馈截止时间算** — 截止时间是约定值，不等于真实等了多久；按发送时间算更直接。
4. **所有状态都算** — 已确认 / 已作废的方案没有「等反馈」这回事。
5. **已发送满 7 天在状态格补「发出 N 天无反馈」（本轮唯一落地）** — 通过：与报价列表同一口径、按需出现。

- **落地**：方案版本列表「状态」格，状态为 `sent` 且自 `sentTime` 起满 7 天时，补一行「发出 N 天无反馈」，与第 067 轮报价列表同一规则、同一文案。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 232 轮「提 5 砍 4」（合同调整单草稿挂太久就点一句）

1. **所有状态都算天数** — 已确认 / 作废的调整单没有「挂着」这回事。
2. **超过 1 天就标** — 客户回个字也要时间，1 天阈值天天红。
3. **另加一列「草稿天数」** — 列已很多，状态格里一行小字更省地方。
4. **在后端补派生字段** — 只是展示，按创建时间算即可。
5. **草稿满 7 天在状态格补「草稿已挂 N 天」（本轮唯一落地）** — 通过：按需出现、阈值与售前列表一致、不改排序。

- **落地**：合同调整单列表「状态」格，状态为 `draft` 且创建满 7 天时补一行「草稿已挂 N 天」，让一直没确认、合同金额悬着的调整单自己冒出来。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 233 轮「提 5 砍 4」（发票识别结果待确认挂太久就点一句）

1. **所有状态都算天数** — 已确认 / 已拒绝的识别结果没有「待确认」这回事。
2. **超过 1 天就标** — 财务有时要隔天核对，1 天阈值天天红。
3. **另加一列「等待天数」** — 列已很多，状态格里一行小字更省地方。
4. **在后端补派生字段** — 只是展示，按创建时间算即可。
5. **待确认满 3 天在状态格补「等了 N 天」（本轮唯一落地）** — 通过：按需出现、阈值克制、不改排序。

- **落地**：发票识别列表「状态」格，状态为 `pending` 且创建满 3 天时补一行「等了 N 天」；没确认的发票号一直不进账，回款就对不上，这类单据该自己冒出来。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 234 轮「提 5 砍 4」（待验证的事项写清在等谁）

1. **给待验证加一个彩色标签** — 行内状态已经写着「待验证」，再加一个标签是重复。
2. **所有待验证都显示** — 自己能拍板（验证人/PM）的时候，操作里已经有「关闭」，不用再解释。
3. **改成「验证超时」提醒** — 验证没有约定时限，先解决「为什么按钮不见了」。
4. **把状态改成「等待中」** — 会覆盖真实状态名，与流转四步对不上。
5. **自己不能拍板时补一句「等验证人确认」（本轮唯一落地）** — 通过：只在该出现时出现、不改状态、不动流转。

- **落地**：项目交付事项在「待验证」且当前人不能推进时，操作区补一句「等验证人确认」，避免以为系统卡住。
- **说明**：顺带核对过 `STATUS_DICT` 是否该补 `payable`，仓库里没有 `channel_payable_status` 字典，硬加会显示成原值，故未加。
- **门禁**：`pnpm ts:check` 0 报错；两文件 eslint 0 error。

### 2026-12-06 第 235 轮「提 5 砍 4」（年度快照写清合同额比上一年涨跌）

1. **另做一张跨年柱状图** — 违反「不做花哨图表」的减法铁律，而且表里已是逐年一行。
2. **所有指标都加同比** — 四列都加会挤满一行，合同额是最常被问的那一个。
3. **按金额差而不是百分比** — 「多了 120 万」不如「+37.5%」直观；比例更能比较。
4. **与最早一年比** — 会对不上「逐年涨跌」，按上一行（上一年）才自洽。
5. **只给合同额补「x% 较上年 / 与上年持平」（本轮唯一落地）** — 通过：新增一列在表格末尾、按分求差、无上一年不显示。

- **落地**：年度结账快照新增「合同额（较上年）」列，按上一行（上一快照年度）计算百分点或「与上年持平」；没有上一年或上一年为 0 时不显示。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 236 轮「提 5 砍 4」（年度复盘兑现率带上样本量）

1. **只在欠款页画像里加** — 年度复盘是老板看年度的主画面，漏了等于没修。
2. **前端自己再查一次承诺总数** — 接口已经返回 `promiseTotal`，复用即可。
3. **按「已兑现」笔数显示** — 分母才是样本量，只给分子照样会误导。
4. **低于 5 笔隐藏比率** — 阈值是拍的，直接给样本量让读者自己判断更诚实。
5. **兑现率下补「按 N 笔算」（本轮唯一落地）** — 通过：复用现有字段、只在有样本时显示。

- **落地**：年度合作复盘报告的「承诺兑现率」下补一行「按 N 笔算」，N 取接口已有的 `promiseTotal`（不含取消），与欠款页画像同一口径；没有承诺时不显示。
- **过程记录**：第一版误用了画像才有的 `promiseSampleCount`（后端 VO 里没有这个字段），随即改为 `promiseTotal` 并复跑门禁。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 237 轮「提 5 砍 4」（年终总结历年同比）· 暂缓

- 想法：年终总结里「签约 X 份」「新增渠道 Y 个」这类数字没有同比，老板看完要自己翻上一年。
- 试做中发现：要先确认 `yearsummary` 接口能不能按年取历史；本轮只看到单年返回，**不确认前不写同比**（凭空把当前年和历史年对齐会算错）。
- 结论：记入待办，等确认「按年查询历年总结」的口径后再做全栈；**不改代码**。

### 2026-12-06 第 238 轮「提 5 砍 4」（年终总结一键复制全文）

1. **把总结导出成 Word** — 要新做导出链路，而周报群基本直接贴文字。
2. **在页面顶部加复制按钮** — 总结正文在页面底部，按钮放到正文卡右上角才顺手。
3. **全部内容自动复制到剪贴板** — 不经点击就写剪贴板是浏览器不允许、也让人不安心的。
4. **顺带把同比一起做** — 要先确认历年口径，本轮不做半成品（已记入待办）。
5. **总结正文卡补「复制全文」（本轮唯一落地）** — 通过：复用 `navigator.clipboard`，失败有兜底提示。

- **落地**：年终总结「总结正文」卡右上角补「复制全文」，复制成功提示「已复制」，浏览器不允许时提示手动选择。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 239 轮「提 5 砍 4」（业绩表下面给一行合计）

1. **用 el-table 的 show-summary** — 会把「提成比例」这类非金额列也合计，显示成奇怪的小数。
2. **在顶部加一个合计卡** — 又一块常驻卡片；放表格底部一行更顺手。
3. **后端返回合计** — 这页的明细已经一次取回，前端按分累加即可。
4. **合计只算回款额** — 算提成的人同时要看合同额与提成总额。
5. **表格下方一行「合计：回款 / 合同 / 提成」（本轮唯一落地）** — 通过：只合计金额列、按分累加、无数据不显示。

- **落地**：个人业绩与提成表下方补一行合计（回款额 / 合同额 / 提成），按 `sumAmounts` 分累加；没有数据时不显示。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 240 轮「提 5 砍 4」（员工日成本改价会影响哪些人）

1. **在对话框里提示** — 改价时看不到历史项目，放在列表下方更贴合「改之前先看一眼」。
2. **加一列「最近修改」** — 需要后端补字段，收益不抵成本。
3. **提示未配置人数** — 空状态已经说清「没配就按立项快照算」。
4. **改成改价时弹二次确认** — 会打断正常维护，且不能解释影响范围。
5. **表格下方补一句「只影响之后立项的快照」（本轮唯一落地）** — 通过：一句人话、无新字段。

- **落地**：员工日成本页在表格下方补一句「已配置 N 人。日成本改动：已结项的项目按结项时冻结的单价，在建项目按这里的当前单价，之后新建的也按当前单价。」
- **过程记录**：第一版文案写成了「只影响之后立项的快照」，核对 `ChannelMemberShareService.freeze` 后确认「结项时冻结、未冻结按当前单价」，口径不对，已按真实逻辑改写。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 241 轮「提 5 砍 4」（渠道与客户列表写清多久没联系）

1. **再加一列「沉默天数」** — 列已很多，「最近联系」旁边的日期下添一句更省地方。
2. **所有渠道都标天数** — 上周刚联系过的天天写「7 天没联系」，只会变成噪音。
3. **30 天阈值** — 渠道节奏本来就是月为单位，30 天容易误报；取 60 天。
4. **在后端补派生字段** — 列表已经带了 `lastContactDate`，按日期算即可。
5. **超过 60 天才写「N 天没联系」（本轮唯一落地）** — 通过：按需出现、不新增列、不改排序。

- **落地**：渠道与客户列表「最近联系」格，最近一次联系距今 ≥ 60 天时，日期下补一行「N 天没联系」，打电话前先知道这单多久没动了。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 242 轮「提 5 砍 4」（成员产出一眼看合计对不对）

1. **在每个人那行加占比进度条** — 视觉噪音大，而且看的是「合计对不对」，不是逐行美化。
2. **只显示人天合计** — 占比合计才是一眼判断「有没有漏人」的关键。
3. **占比合计不等于 100 就报错** — 四舍五入本来就会差 1，误报多。
4. **后端返回合计** — 明细前端已有，按行累加即可。
5. **面板底部补一行「合计 X 人天 · 占比合计 Y%」，不为 100 时标红（本轮唯一落地）** — 通过：一处小字、按需出现、不改明细。

- **落地**：项目成员贡献面板底部补一行合计：人天合计（两位小数）与占比合计；占比合计四舍五入后不等于 100 时标红，提示可能有成员没算进去。
- **门禁**：`pnpm ts:check` 0 报错；该面板 eslint 0 error。

### 2026-12-06 第 243 轮「提 5 砍 4」（仓库半年没提交就点一句）

1. **新加一列「静默天数」** — 「最近活动」列已有，日期下添一句更省地方。
2. **所有仓库都标** — 正常项目总有淡季，30 天阈值会把例行维护报成异常。
3. **改成自动归档仓库** — 会动仓库状态，得人确认，本轮只提醒。
4. **只提醒「已挂项目」的仓库** — 未挂的仓库本来就没在交付，静默很正常。
5. **已挂仓库半年没活动才写「已停 某月某日」（本轮唯一落地）** — 通过：按需出现、阈值克制、不改状态。

- **落地**：代码仓库列表「最近活动」格，**已挂项目**（`row.projectId` 非空）且超过 180 天没有活动时，日期下补一行「已停 MM-DD」。
- **过程记录**：初版只按天数判断、漏了「已挂项目」这个条件，与账本口径不符；补上判断后重跑门禁。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 244 轮「提 5 砍 4」（搜索失败别装作没搜到）

1. **失败时也给「没搜到，换个词试试」** — 会让人以为系统里真没有这条，反而去别处翻。
2. **弹一个错误提示框** — 搜索是高频动作，每次都弹窗更烦。
3. **自动重试三次** — 会让输入框卡住，反馈更慢。
4. **把错误原文贴到界面** — 技术细节对业务没用。
5. **失败单独提示「搜索没成功，请再试一次」（本轮唯一落地）** — 通过：与「没搜到」分开、不弹窗、下次搜索自动清掉。

- **落地**：顶栏全局搜索请求失败时，不再显示「没搜到，换个词试试」，改为提示「搜索没成功，可能是网络不稳，请再试一次」；每次新搜索或重新打开会自动清掉失败标记。
- **门禁**：`pnpm ts:check` 0 报错；该组件 eslint 0 error。

### 2026-12-06 第 245 轮「提 5 砍 4」（系统日志写明一共多少条）

1. **把当前筛选条件写进每行** — 一段话重复 N 遍，且列表本来就带分页。
2. **只在顶部写总数** — 看到底部翻页时才想起「一共多少」，写在分页上方更顺手。
3. **改成后端返回「总改动次数」** — 分页接口已经带 `total`，不必另开字段。
4. **带筛选时隐藏总数** — 带筛选时更需要知道筛出来多少条。
5. **分页上方补「共 N 条改动记录（当前筛选）」（本轮唯一落地）** — 通过：复用 `total`、按需带筛选说明。

- **落地**：系统日志在分页上方补一句「共 N 条改动记录」，带筛选时追加「（改了什么 · 最近 7 天）」之类的范围说明，与空状态里的筛选提示同一口径。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 246 轮「提 5 砍 4」（留存利润花超了就标出来）

1. **把负数显示成 0** — 会把「花超了」这件事藏起来，对账更糊。
2. **在支出时就拦住** — 留存的支出来源复杂（历史 Excel、补记），硬拦会挡正常记账。
3. **改成横幅提示** — 留存在侧栏里，一行小字更贴合。
4. **新增「已超支」统计卡** — 一页只有一个余额，加卡违反减法。
5. **余额为负时在数字下写「支出已超过留存，需核对」（本轮唯一落地）** — 通过：按需出现、不改余额口径。

- **落地**：留存利润侧栏余额为负时，数字下补红字「支出已超过留存，需核对」，提醒这笔钱本来不抵扣欠款、花超了要人处理。
- **门禁**：`pnpm ts:check` 0 报错；该组件 eslint 0 error。

### 2026-12-06 第 247 轮「提 5 砍 4」（期次没填到期日在合计里点出来）

1. **每行都红标** — 期次多的合同满屏红，反而找不到重点；合计处一句就够。
2. **强制到期日必填** — 按里程碑触发的期次本来就要等验收后才有日子，强制会打挂正常排期。
3. **另做一张「待补日期」列表** — 又多一块常驻区域，违反减法。
4. **在后端补派生字段** — 前端已有期次明细，数一下即可。
5. **合计行补「N 期还没填到期日」（本轮唯一落地）** — 通过：0 期时不显示、与逐行的「补到期日」按钮呼应。

- **落地**：项目详情「收」面板的应收合计行，有有效期内没填到期日的期次时补一句「N 期还没填到期日」，提示这些期次不会进逾期与催收口径。
- **门禁**：`pnpm ts:check` 0 报错；该面板 eslint 0 error。

### 2026-12-06 第 248 轮「提 5 砍 4」（付款条款哪一档回款最慢）

1. **按回款天数给整张表重新排序** — 会打乱「未排应收 → 一次 → 两期 → 三期」的业务顺序。
2. **给最慢那档加红底** — 违反克制白，标签就够。
3. **差异小于 7 天也标** — 差两三天属于正常波动，标了反而误导。
4. **在后端计算最慢档** — 桶数据前端已有，按行比较即可。
5. **最慢且明显更慢的那一档标「最慢的一档」（本轮唯一落地）** — 通过：按需出现、阈值克制、不改排序。

- **落地**：付款条款对比页「平均回款天数」格，若某档回款天数最多且至少比最快一档多 7 天，在数字下补「最慢的一档」；数据不足两档或有空值时都不标。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 249 轮「提 5 砍 4」（约好的跟进日过了就标出来）

1. **再加一列「逾期天数」** — 列已经很多，建议跟进时间下面一行红字更省地方。
2. **未到期也显示还剩几天** — 跟进列表是回顾用的，只报逾期才不会满屏数字。
3. **按创建时间算** — 要看的是「约好哪天跟」过了没有，不是录入多久了。
4. **在后端补派生字段** — 只是展示，按日期算即可。
5. **建议下次跟进时间已过就在下面写「已过 N 天」（本轮唯一落地）** — 通过：按需出现、不改排序、口径单一。

- **落地**：跟进记录列表「建议下次跟进时间」列，已过该日期时在日期下补红字「已过 N 天」。
- **过程记录**：编辑时模板里混进了一个退格控制字符，eslint 报 `control-character-in-input-stream`；用字节级替换清掉后两处全绿。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 250 轮「提 5 砍 4」（渠道详情没有联系人先点一句）

1. **自动弹新增联系人表单** — 会打断看账，且用户可能只是路过看一眼。
2. **把「新增联系人」按钮改成红色** — 把正常动作标成错误，反而误导。
3. **在欠款台账的每一行提示** — 渠道多的页面会满屏提示；详情里点一句刚好。
4. **隐藏空的联系人表** — 空表本身也是信息（确实没录人），藏了就看不出来了。
5. **联系人标题旁补「还没有联系人，催款前先加一个」（本轮唯一落地）** — 通过：按需出现、不加按钮、不改表结构。

- **落地**：渠道/客户详情抽屉的「联系人」标题旁，在一条联系人都没有时补一句黄字提示，提醒催款前要先补联系人。
- **门禁**：`pnpm ts:check` 0 报错；该抽屉 eslint 0 error。

### 2026-12-06 第 251 轮「提 5 砍 4」（业绩合计写清算了几个人）

1. **另加一格「参与人数」** — 合计行本来就短，写进抬头就够。
2. **在后端返回人数** — 明细前端已有，取数组长度即可。
3. **只在超过 10 人时显示** — 阈值没意义，一个人也要知道他算没算进去。
4. **把名单也列出来** — 表格就在上方，重复。
5. **合计抬头改成「合计 · N 人」（本轮唯一落地）** — 通过：一处文案、零新增区域。

- **落地**：个人业绩与提成的合计行抬头由「合计」改为「合计 · N 人」，N 为当前业绩明细行数，方便核对提成有没有漏人。
- **过程记录**：初版把「N 人」另起一格放在行尾，与其它金额小计混排读着别扭；改为并入抬头后复跑门禁。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 252 轮「提 5 砍 4」（工作日历按类型给条数）

1. **另做一张类型分布饼图** — 违反「不做花哨图表」，而且只有四类，一条字更清楚。
2. **在顶部图例上直接写条数** — 图例是说明颜色的，混进数字会让两件事纠缠。
3. **表格按类型分组** — 会打乱按日期排的阅读顺序，日历本来就是看时间线。
4. **只显示总数** — 看不出这段时间是签约多还是收款多。
5. **表格上方补一行「类型 · 条数」（本轮唯一落地）** — 通过：四类固定顺序、与图例同色、无数据不显示。

- **落地**：工作日历在表格上方补一行按类型的条数（预计签约 / 应收到期 / 承诺到期 / 合同签署），与图例同色，便于判断这段时间的节奏。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 253 轮「提 5 砍 4」（诉讼时效先说几条已过期、涉及多少钱）

1. **在表头图例里写统计** — 表头一行说明是解释口径的，混进数字会乱。
2. **只给条数不给钱** — 过期的钱有多少才决定要不要立刻发函。
3. **另做一个「时效风险」汇总卡** — 一页只有一张表，加卡违反减法。
4. **后端返回统计** — 明细前端已有，按行数一下即可。
5. **表格上方补一行「共 N 条 / 已过参考日 X 条 / 临近 Y 条 / 涉及欠款 Z」（本轮唯一落地）** — 通过：按需出现、按分累加、有数据才显示。

- **落地**：诉讼时效表上方补一行汇总：共几条、几条已过参考日（红字）、几条临近、涉及欠款合计（按分累加）。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 254 轮「提 5 砍 4」（提醒规则全关了要说一声）

1. **每条关掉的规则都标黄** — 会有意关掉几条，满屏黄反而吵。
2. **关最后一条时弹确认** — 会打扰正常维护，且不解释后果。
3. **在顶部加常驻横幅** — 只有「全关」这种极端情况才需要，半常驻就够了。
4. **改成不允许全关** — 节假日确实可能想全关，硬拦不合理。
5. **全关时列表顶部点一句（本轮唯一落地）** — 通过：只在全部关闭时出现、关闭任意一条也不误报。

- **落地**：提醒规则页在「所有规则都已关闭」时，列表顶部提示「所有提醒规则都已关闭，待办不会再自动生成」，避免有人以为待办功能坏了。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 255 轮「提 5 砍 4」（合作底线规则说清全局与专属怎么叠加）

1. **在每条规则后面标「全局 / 专属」** — 渠道列已经写着「全部渠道」，再标一句重复。
2. **只在有专属规则时提示** — 有全局规则也要让人确认它在生效。
3. **改成按渠道分开两个页签** — 导航会膨胀，而且一屏能看到全局与专属更直观。
4. **写「专属覆盖全局」** — 与后端 `list(channel)` 把两类都取出逐条检查的逻辑不符，会误导。
5. **表格下方说明「全局对所有渠道生效、专属只在该渠道追加检查」+ 各几条（本轮唯一落地）** — 通过：核对过服务实现、只在两类都有时出现。

- **落地**：合作底线规则表下方，在同时存在全局与渠道专属规则时说明各几条及生效方式。
- **过程记录**：初版文案写的是「专属为准」，核对 `ChannelPartyRuleService.evaluate` 后发现全局与专属是**都检查**的关系，随即改成正确说法。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 256 轮「提 5 砍 4」（盖章件只差几毛就别说成严重不一致）

1. **把几分钱的差额直接当一致** — 会把真差异也放过，口径不能改。
2. **在差额列标红** — 会让人以为差异很大，与事实相反。
3. **弹提示让人复核** — 每次归档都弹，反而更烦。
4. **改成按「分」截断后比较** — 会改变后端核对口径，风险大。
5. **不一致但差额 < 1 元时补一句「差额很小，多半是取整」（本轮唯一落地）** — 通过：不改口径、只在极小差额时出现。

- **落地**：合同归档「核对结果」格，标识为不一致但差额绝对值小于 1 元时，补一行「差额很小，多半是取整」，减少无谓的来回核对。口径仍是「不一致」，不放过真差异。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 257 轮「提 5 砍 4」（回款台账给当前筛选的合计）

1. **合计整租户 / 全部合同** — 会让「当前筛选」和合计对不上，最容易被误读。
2. **做成顶部常驻卡片** — 台账已经是一张表，表格上方一行字更贴合。
3. **后端新增汇总接口** — 当前页明细前端已有，按分累加即可。
4. **只给合同额合计** — 已收与逾期才是财务最先问的两个数。
5. **表格上方补「共 N 份合同 / 合同额 / 已收 / 逾期」（本轮唯一落地）** — 通过：随筛选变化、按分累加、无数据不显示。

- **落地**：回款台账在表格上方补当前筛选的合计：合同份数、合同额、已收、逾期（有逾期时标红），均按 `sumAmounts` 分累加。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 258 轮「提 5 砍 4」（未核销到账点出拖最久的那笔）

1. **每行都标挂了几天** — 到账页每行已有日期与「N 天前」，重复。
2. **给未核销行加红底** — 违反克制白，且「拖多久」才是重点。
3. **按到账日期重排** — 会打乱现有顺序，也看不出整体情况。
4. **在后端补字段** — 前端已有到账时间，按日期算即可。
5. **未核销汇总处补「最长一笔已挂 N 天」（本轮唯一落地）** — 通过：按需出现、复用 `daysAgo`、不改排序。

- **落地**：回款台账「到账待核销」汇总处，在未核销合计后补一句「最长一笔已挂 N 天」，提醒这笔钱拖得最久、最容易在对账里被漏掉。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 259 轮「提 5 砍 4」（交接包的催款记录不再露英文码）

1. **让后端返回中文** — way / result 是逻辑键，导出与列表都按英文匹配，改后端影响面大。
2. **只翻「方式」一列** — 「结果」同样会露 promised / no_answer，补一半下次照旧。
3. **在交接包里隐藏这两列** — 交接时最关心的就是「跟谁聊过、对方什么态度」，不能藏。
4. **抽一份公共字典** — 仓库里已经有多份同义映射，抽公共表是更大的重构，本轮先与本页其它写法保持一致。
5. **表格里就地翻中文（未知值回退原值）（本轮唯一落地）** — 通过：不动接口、不漏项、不丢数据。

- **落地**：交接包「近期催款」页签里「方式」「结果」两列由英文码改为中文（电话 / 微信 / 拜访…；答应还 / 已还 / 不认 / 未接 / 推诿…），未登记的值仍显示原值。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 260 轮「提 5 砍 4」（客户付款笔数旁边写清平均每笔）

1. **再加一列「平均付款额」** — 列已不少，笔数格里一行小字更省地方。
2. **改成只显示平均值、不显示笔数** — 笔数本身是判断付款节奏的信息，不能丢。
3. **按签约额算平均** — 这列问的是「客户每次打多少钱」，不是每家签多少。
4. **后端补派生字段** — 付款额与笔数前端已有，相除即可。
5. **笔数格补「均 X」（本轮唯一落地）** — 通过：按分换算避免尾差、0 笔时不显示、不改列结构。

- **落地**：预算节奏页「最终客户付款笔数」格，笔数大于 0 时补一行「均 X.XX」，即该月付款额 ÷ 笔数，便于判断是不是小单凑数。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 261 轮「提 5 砍 4」（看已静默的要说清是哪一件事）

1. **在前端按 kind 拼一句** — 只能拼出「还款承诺到期」，说不出是哪家渠道、哪一期。
2. **把整条风险快照存进静默表** — 要加列与迁移，且快照会过期。
3. **只显示指纹** — 那是服务端内部键，人读不懂。
4. **找不到就隐藏该条** — 情况变了更要让人看见，不能悄悄消失。
5. **接口带出标题（按指纹反查当前风险）+ 找不到标「情况已变」（本轮唯一落地）** — 通过：不动表结构、不新增写入、未知情况不丢记录。

- **落地**：`/channel/task/snooze/list` 改为返回带 `title / opportunityId / channelPartyId / stale` 的条目（`ChannelRiskSnoozeService.listWithTitle`，按服务端指纹反查当前可见风险）；待办页「看已静默的」在类型下补出轨标题，查不到时写「情况已变（原标题找不回来了）」。
- **单测**：`snoozeListCarriesRiskTitle` —— 静默一条停滞风险后，列表带出「城市大脑二期」标题、`stale=false`、商机编号正确。
- **门禁**：`check-channel-services.sh` 绿（MysqlTest 170 + RulesTest 7）；`pnpm ts:check` 0 报错；待办页 eslint 0 error。

### 2026-12-06 第 262 轮「提 5 砍 4」（顺延过的待办去哪了，写在勾选框下面）

1. **每次顺延后弹提示** — 一次顺延弹一次，次数多了就没人看了。
2. **在顶部加常驻说明** — 默认看不到已静默列表，常驻说明对大多数人多余。
3. **把已静默的混回主列表** — 主列表本来就是「今天要做的」，混进去会打乱轻重缓急。
4. **只在手机端加** — 电脑端才是顺延最常发生的地方。
5. **打开「看已静默的」后补一句说明（本轮唯一落地）** — 通过：只在需要时出现、不改数据、不改接口。

- **落地**：待办页勾选「看已静默的」且有条目时，表格上方补一句「顺延或「不再提醒」的待办不会从列表消失，会在这里留着；到日子后自动回到上面的待办里。」，避免人以为待办被删掉了。
- **门禁**：`pnpm ts:check` 0 报错；待办页 eslint 0 error。

### 2026-12-06 第 263 轮「提 5 砍 4」（待补票号的发票标出拖了多久）

1. **按开票日期排序把老的排前面** — 会改变现有顺序，而列表本就是分业务聚的。
2. **给超过一年的票单独标红** — 阈值拍得太晚，跨年补号最麻烦，30 天更实用。
3. **在待补清单汇总里写最老一张** — 一行里塞太多，逐行标更直观。
4. **后端补派生字段** — 开票日期前端已有，按日期算即可。
5. **开票日期下补「已过 N 天」（满 30 天才显示）（本轮唯一落地）** — 通过：按需出现、不改排序、口径简单。

- **落地**：回款台账「缺发票号」页签，开票日期距今天满 30 天时在日期下补红字「已过 N 天」，提醒越老的票越该先补号。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-06 第 264 轮「提 5 砍 4」（分享链接没人再看就点一句）

1. **再加一列「多久没人看」** — 列已不少，最近查看格里一行小字更省地方。
2. **按过期时间算** — 问的是「对方有没有在看」，与链接何时失效无关。
3. **未打开过也标** — 那由「查看次数」列里的「一次都没打开」负责，重复。
4. **超过 3 天就标** — 看方案本来就要几天，7 天才算「搁着了」。
5. **最近查看满 7 天补「已 N 天没人再看」（本轮唯一落地）** — 通过：按需出现、与「一次都没打开」互不重叠。

- **落地**：分享链接列表「最近查看」格，最近一次打开距今满 7 天时补一行「已 N 天没人再看」，提醒对方看完就搁置、别再干等回音。
- **门禁**：`pnpm ts:check` 0 报错；该页 eslint 0 error。

### 2026-12-07 第 265 轮「提 5 砍 4」（恢复静默失败要说清为什么）

1. **前端自己猜原因** — 后端分不清「没权限 / 记录没了」，前端硬猜只会误导。
2. **把 creator 条件留在 DELETE 里** — 命中 0 行统一报「关联记录不存在」，人以为系统坏了，这是现状痛点。
3. **总控之外的静默一律禁止恢复** — 商务主管顺延自己的提醒也不能撤，反而更麻烦。
4. **恢复时按指纹反查的标题判断可见性** — 标题可重名，不能作为权限依据。
5. **后端先查后删、按原因给错误码；前端失败即提示（本轮唯一落地）** — 通过：本人/总控可恢复，别人的或已不可见的给出能看懂的原因，记录绝不被误删。

- **落地**：
  - `ChannelRiskSnoozeService.resume` 改为「先查这一条 → 不是本人静默的报 `NOT_SNOOZED_BY_ME`（只有你自己或总控能恢复）→ 这单我已看不到的报 `SNOOZE_NOT_VISIBLE`」，不再把 creator 条件塞在 DELETE 里报含混的「关联记录不存在」；物理删除语义不变。
  - 新增错误码 `NOT_SNOOZED_BY_ME(1020099018)`、`SNOOZE_NOT_VISIBLE(1020099019)`。
  - 待办页「恢复」不再吞错，失败不刷新、由请求层弹后端给的原因。
- **单测**：`resumeSnoozeTellsWhyItCannotRestore` —— 别人恢复报「不是你静默的」且记录仍在；本人恢复后记录真的删除。
- **门禁**：`check-channel-services.sh` 全绿；`pnpm ts:check` 0 报错；待办页 eslint 0 error。

### 2026-12-07 第 266 轮「提 5 砍 4」（待办只有派给我的才能关）

1. **前端隐藏「顺延」按钮** — 按钮本来就在「我的待办」里，但接口仍可被直接调用，等于没堵。
2. **只把 creator 条件加回 DELETE** — 静默是按指纹全租户生效的，问题不在谁创建的，在「谁的待办」。
3. **按昵称/标题反查是不是我的** — 标题可重名，不能作权限依据。
4. **收款类待办一律只给财务** — 商务替同事顺延一条停滞提醒是日常动作，一刀切会把正常协作堵死。
5. **静默前先按写权限 + 收件人两道判（本轮唯一落地）** — 通过：只读协作看得见关不掉、别人的提醒替别人关不掉、渠道级同样要写权限；报错不泄露「这单有哪些风险」。

- 落地：
  - `ChannelRiskSnoozeService.snooze`：商机级风险改为 `requireOpportunityWritableOrAssignee`（只读可见不再够），再用新方法 `requireMyListedRisk` 比对「这条提醒的收件人是不是我（或我持有老板权限）」；渠道级风险新增 `isPartyDeliverableByMe`，要求该渠道下至少有写权限或交付指派的商机。
  - `ChannelReminderService`：新增 `risksForOpportunity(id, narrowToMe)`，把「可见性」与「是不是派给我的」两步拆开，失败原因才分得清。
- 单测：新增 `snoozeOnlyClosesWhatICanSee`、`snoozeOnlyClosesRisksAddressedToMe`；原 `snoozeOnlyHidesForThePersonWhoSnoozed` 的协作成员由只读改为写权限（口径变更）。
- 门禁：`check-channel-services.sh` 绿（MysqlTest 173 + RulesTest 7）；`pnpm ts:check` 0 报错。

> 注：E-83 本轮实际落地为「等前一条」依赖提示 + 链路通过进度（表内标 + 表头计数），不是连线图——表格里连线会挡文字，提示更稳。

## 七期 Apple 1A+1B · A-13 ~ A-16（2026-12-09）

- **A-13 项目子弹窗与速览分栏（aa656a2）**：新建 `styles/apple-form.scss`（`af-cell` 字段格 + `af-cell__head` 字段名轴 + `af-foot-note` 盒尾提示）；立项向导、阶段变更、共享商机、参与方、Excel 导入、里程碑、验收、变更（明细表拆 `ChangeItemsEditor`）、跟进 9 个弹窗真模板落地 `.ap-form-group` + `ap-form-grid-2/3` + `ChIcon/ChBadge`；548 行的速览抽屉拆成壳层 + `peek/` 四个子件（四段微轨 / 四格金额 / 跟进时间轴 / 待办行），「已收 0」由绿改中性灰，避免「一分没收」看着像已结清。
- **A-14 财务与合同 11 个弹窗（956ae0c）**：合同表单顶部改「本方/上游合同」识别横幅，删 3 条 `el-divider`，签署三个日期三列免滚；开票、登记已开票、红冲、发票上传、合同归档、到账、核销、冲销、应收计划全部换成分组圆角表单。附带修两处底座：`.el-drawer__body` 补底舱（夜间不再透出背后列表）、新增 `legacyLeafRoutes.ts` 让四个老平铺菜单（回款/开票/应付/合同归档）不再落 404。
- **A-15 渠道账本与欠款核算（ea6984e + 7ac6708 回炉）**：渠道主体、联系人、价格与结算、通道费、坏账核销、价格凭证（含确认函与添加凭证）全部分组圆角化。总审判 POLISH_AGAIN 的四条全部回炉：**经典老版弹窗字段名恢复**（新版字段名都在 `.af-cell__head`，classic 下不能藏）、等高切线选择器改挂真实生效类（原 `.af-grid` 是死代码）、补齐同族 4 个弹窗（登记电信还款 / 对账确认 / 实际成本 / 最终客户回款）、X 光证据重跑沉淀。
- **A-16 边缘子页与移动端抽屉（7a59e37）**：数据自检四条直角灰卡 → 无外盒 0.5px 半截竖切线指标带；风险榜工具条 30px 等高；导入与备份两条大色块 `el-alert` → 胶囊提示条；复盘五卡并成一条指标带（涨跌胶囊）；应付登记删 `el-divider` 与 `label-width` 直角表单；全站 11 处存量 `el-divider` 一次收成「小标题 + 右侧 0.5px 细线」；`/m/` 半屏抽屉抓手条统一 36×4。
- 门禁：每轮均跑 `check-ux-boldness.sh`、`pnpm ts:check`、`MOBILE_JS_OK`、`deploy-live.sh`（PC/H5/API 全 200）与 `probe-live-ui.mjs`（全站 + `/m/` + 经典老版三态，0 致命）。

### 七期收官 · 唯一总审 @chief-critic（zai-glm-5-3）签发记录

- **A-13 PASS**（aa656a2）：项目 9 个子弹窗 + 速览拆分，`分组盒>0`、字段名轴真实落地。
- **A-14 PASS**（956ae0c）：财务与合同 11 个弹窗；`.el-drawer__body` 底舱与 `legacyLeafRoutes` 两处底座修复经核为真实生效代码。
- **A-15 PASS**（ea6984e + 7ac6708 回炉）：首轮 POLISH_AGAIN 四条（老版字段名、死选择器、同族漏网弹窗、X 光证据）全部回炉通过；复验用「模板 el-form-item 13 − 条件隐藏 3 = 探针 fields 10」算术交叉印证。
- **A-16 PASS**（7a59e37）：自检 / 风险 / 备份 / 复盘 / 应付 / 全站 `el-divider` 收口 / `/m/` 抓手条。
- **七期队列 A-01 ~ A-16 收官**。总审短板清单（留八期）：存量约 22 处 `el-divider` 仍靠全局收口、`importbackup` 类页面 `el-card` 仍靠全局换肤、`/m/` 抓手条双源死代码（已在收官前清掉，改为单一 `36×4 / radius 2` 定义）、`/m/` 弹层态探针覆盖偏薄。
- 下一期（八期）建议方向：① 存量带分隔线抽屉逐个换 `ap-form-group` 真模板；② `el-empty` / `el-descriptions` / 分页器 apple 化；③ `/m/` 令牌单一源 + 弹层态 X 光子集探针；④ 把「分组盒>0、气泡=0、fields 算术吻合」写成 `probe-live-ui.mjs` 硬断言。

## 修复（2026-12-09）· 侧栏「渠道」点开是 404

- **根因**：七期壳层重写时把侧栏「渠道」写死成 `/channel/accounts`，菜单重组后该路径已无对应路由（真实页面是 `/channel/ledger` 渠道账）。同批写死的 `/channel/debt`、`/channel/receivable-ledger`、`/channel/project-risk`、`/channel/reviewboard`、`/channel/contract`、`/channel/opportunity`、`/channel/deal/import` 也一并失效。页面本身探针全绿，只有「点入口」这一步没人测，于是 404 一直没被抓到。
- **修复**：
  1. 侧栏「渠道」改指 `/channel/ledger`，并把「财务 / 复盘」的命中条件补上台账明细分组下的路径；
  2. 命令台「渠道欠款」、项目详情「去回款台账」、空状态向导「复盘」、数据自检「去补」、导入与备份「导入 Excel」等 7 处写死旧路径改到真实路由；
  3. `legacyLeafRoutes.ts` 补 11 条旧路径 → 真实页面的兼容跳转，旧收藏夹不再落 404；
  4. **门禁补强**：`probe-live-ui.mjs` 新增「壳层入口实测」——分别按新版与经典老版把左侧一级入口逐个点一遍，任何一项落到 404 兜底页直接判致命，结果写进 `.rvtmp/ui-xray-summary.txt`。当前实测：老版 9 项、新版 6 项，零 404。
- 门禁：`ts:check` exit 0、`check-ux-boldness.sh` exit 0、`deploy-live.sh` PC/H5/API 全 200、`probe-live-ui.mjs` 全绿。

## 八期 B-01 / B-02：底层引擎硬伤根治 + PC 壳层与助手浮层（2026-12-09）

- **B-01 三处硬伤实测根治**：
  1. 固定列叠字真正成因不是背景透明，而是「粘性单元格 z-index 落后于相邻普通单元格 + 行内 el-button 自带 position:relative」——日期文字因此浮在操作按钮上。已给固定列 `z-index:3`、列内 `.cell` 与子元素同样抬到 3；开票台账更进一步改为卡片行台账（`AppleInvoiceTable.vue`），从结构上消灭粘性列。
  2. `.el-radio-group` 凹槽规则收窄为 `:has(.el-radio-button)`，普通 `<el-radio>` 组恢复透明横向排布。
  3. 删掉 5 处写断的 `.board .el-tabs` 逗号悬空规则；弹窗关闭键 24px 圆键内居中；底栏强制「取消在左、主操作在右」（部分旧弹窗本来把主按钮写在前）；
- **新建全站基座组件**：`ChSegmented`（唯一凹槽分段器，sm/md + 等宽计数）、`ChInsetGroup`（无框内嵌分组，支持 2/3 列竖切线）、`ChInsetRow`（in-set 模式去白框、聚焦底线亮钴蓝）、`ChEmpty`（1.65px 线性图标空态）；`ChIcon` 扩到 78 枚线性图标，`ChBadge` 同步支持 10 种前置图标。
- **B-02 壳层**：左栏三枚实时计数（工作台 90 / 项目 67 / 财务 0 不显示，新增 `/channel/mobile/nav-counts` 轻量接口，无权限回 0）；Apple 模式头像改首字母钴蓝圆徽章（老版保留原头像）；顶栏压到 44px 且图标键可点区仍 ≥36px；「记一笔 / 业务助手」改成 440px 悬浮浮层，主画布宽度实测保持 1202px 不再被挤扁。
- **试点模板改造**：`ContractStatusDialog` 改为 `<ChInsetGroup>` + `<ChInsetRow>` 真模板重写，底栏顺序修正。
- **门禁补强（重要）**：`probe-live-ui.mjs` 的 X 光采集脚本曾因 `pollutedPlainRadios` 丢失 `const` 而静默抛错，报告一直是空壳却显示「PASS」。现已：采集失败 → 显式判失败；新增「悬停行固定列实底」「新版残留固定列操作单元格」两条硬门禁；「记一笔」点击选择器改稳定，助手浮层截图不再拍空。
- 门禁：`ts:check` exit 0、`check-channel-services.sh` 193 tests exit 0、`check-ux-boldness.sh` exit 0、`deploy-live.sh` PC/H5/API 200、`probe-live-ui.mjs` 全绿（16 页 X 光取证齐全）、`check-edition-switch.mjs` 老版零污染全绿。
