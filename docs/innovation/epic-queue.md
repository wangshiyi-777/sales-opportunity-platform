# 核心页面交互与智能体验跃迁施工队列表（Epic Queue for Flash Model）

> **给执行模型的硬指令**：
> 你是 `deepseek-v4-1-flash` 模型——每一轮请直接从下表按顺序认领 **第 1 个状态为 `待落地` 的课题**，严格按目标文件、减法清单、像素规格与权限边界 100% 落地，完成后把状态改为 `✅ 已落地 (commit号)` 并跑通 `deploy-live.sh` + `probe-live-ui.mjs`。
> **【铁律】执行模型严禁自行在本表续写编造任何新课题！** 当本表已无 `待落地` 项时，仅允许停机交卷或按 `/marathon` / `/review` 规矩呼叫 1 次 `@chief-critic`（`zai-glm-5-3`）按「加一必减一」下发不超过 3 项的新图纸！

---

## 待攻克重磅课题队列（按序逐一吃透，每轮 1 个）

| 编号 | 状态 | 主战场文件 | 重磅交互/智能改造规格（必须完整做透，禁止缩水成一句文字！） | 权限与边界铁律 |
| :--- | :--- | :--- | :--- | :--- |
| **E-01** | ✅ 已落地 (1f48858) | `web-admin/src/views/channel/components/GlobalSearch.vue`、`ToolHeader.vue` | **顶栏 `Cmd+K / Ctrl+K` 升级为「超级命令动作台（Command Palette）」**：无搜索词时展示按角色能力过滤的快捷命令列表（如：新建商机、打开记一笔抽屉、跳到「已定待补合同」、跳到「逾期未收」、复制本周催款清单、切换亮暗主题）；输入关键字时上半区出快捷动作匹配、下半区出商机/客户/合同实时搜索结果；全程支持 `↑/↓` 选行、`Enter` 执行、`Esc` 关闭，并在顶栏搜索框旁标出 `⌘K` 键盘徽标。 | 动作项必须严格按 `useChannelPerm` 过滤（如无 `channel:opportunity:create` 不出新建商机；无 `channel:debt:query` 不出欠款类命令）。 |
| **E-02** | ✅ 已落地 (2145616) | `web-admin/src/views/channel/project/board.vue` + 后端快捷更新接口 | **项目主看板「行内原位直改（Inline Edit）下一步动作 & 计划跟进日」**：对 `row.canWriteCommercial === true` 的行，鼠标悬停「下一步 / 计划跟进」单元格浮现细铅笔提示，点击直接在单元格内切换为紧凑输入框 + 快捷日期胶囊（明天 / 3天后 / 下周一 / 自选日期），`Enter` 或失焦即调轻量接口保存并更新本行（同时自动记一条跟进留痕），彻底消灭为了改一句话点开大抽屉的繁琐操作！ | 后端接口必须校验 `requireOpportunity(id, true)`；`canWriteCommercial !== true`（如跨单 `DELIVERY_ONLY` 兼职）只读不出现编辑态。 |
| **E-03** | ✅ 已落地 (1f48858) | `web-admin/src/views/channel/project/board.vue` + 新建 `ProjectQuickPeekDrawer.vue` | **项目主看板「右侧紧凑速览分栏（Split-Peek）+ 键盘 `J/K` 秒切单」**：在列表行增加一键速览（或单击行空白处打开右侧 460px 无遮罩速览抽屉，点击项目名仍可进整页详情），速览内一屏展示：阶段进度条、关键金额、最近 3 条跟进、未完成待办与快捷「记一句跟进」输入框；当速览打开时按键盘 `J / ↓` 或 `K / ↑` 立即切换列表下一单/上一单，保留列表筛选与滚动条不丢失！ | 速览内金额与渠道名严格走后端脱敏结果（`DELIVERY_ONLY` 不显渠道名与价格，纯交付隐藏记商务跟进框）。 |
| **E-04** | ✅ 已落地 (9457460) | `web-admin/src/views/channel/project/board.vue` | **项目看板「合同—开票—实收 三段比例微刻度条（Micro-Bar）」**：重构列表金额列展示，在等宽右对齐金额下方内嵌一条 5px 高、极简克制的三段比例条（底槽为本方合同额、中层浅蓝为已开票占比、顶层主色 `#2F6BDE` 为已实收占比；若存在逾期未收则在右侧标醒目警示色段），悬停浮现精确到元的差额明细 Tooltip，让老板扫一眼全表立刻定位「开票没回款」和「签了没开票」的单子！ | 仅 `canContract` 且本行未脱敏（`row.contractAmount != null`）时渲染刻度条；`NULL` 金额显示 `—` 绝不当 `0` 画空条。 |
| **E-05** | ✅ 已落地 (2dc69db) | `web-admin/src/views/channel/dashboard/index.vue` | **工作台待办「行尾悬停原地办结坞（顺延 / 1句话完成 / 复制催办）」**：重构工作台「近期要处理的事」列表行交互——鼠标移入或聚焦某行时，行尾平滑浮现三联快捷动作：①「顺延」下拉（1天 / 3天 / 下周一，调静默/顺延接口后本行平滑移除并可撤销）；②「完成」行内弹出单行回执框回车即销项；③对逾期回款/开票未收类待办直接点「催办话术」弹出/复制微信催款文！ | 顺延与完成必须校验当前用户对该事项的操作权；无合同权限角色不出现催款话术按钮。 |
| **E-06** | ✅ 已落地 (ad1875a) | `web-admin/src/views/channel/dashboard/index.vue` | **工作台待办「多选批量闪电操作坞（Floating Batch Bar）」**：待办列表支持复选框多选与按当前风险分类一键全选；当选中 `≥ 1` 项时，屏幕底部居中浮现白底细边框操作条（方案 A 风格，无重阴影）：显示「已选 N 项 · 合计涉及金额 X 万」，支持「批量顺延 3 天」「批量顺延至下周一」「一键合并复制微信催办清单（按渠道自动归组排版）」！ | 合并复制金额时仅纳入当前角色有权查看的金额字段，零 Emoji。 |
| **E-07** | ✅ 已落地 (0b270b7) | `web-admin/src/views/channel/project/detail.vue`、`OpportunityDetailDrawer.vue` | **项目详情页「全页任意位置拖入文件智能拆卡浮层（Global Dropzone）」**：在项目详情页监听文件拖入（`dragenter / dragover / drop`），拖入文件时页面覆盖克制的虚线引导浮层「松手自动读取文件并拆解为本项目待确认记录（支持合同 Word/PDF、Excel、聊天记录、图片）」；松手后自动上传 → 调 `/channel/inbox/extract` 与 `InboxApi.submit` 预关联当前 `opportunityId`，并直接在右侧打开待确认卡片供用户一键核对入库！ | 仅拥有 `channel:inbox:create` 权限的角色激活拖拽浮层；写账本必须经卡片人工点「确认入库」。 |
| **E-08** | ✅ 已落地 (58f99c9) | `web-admin/src/views/channel/contract/ContractForm.vue` + 后端联动 | **录本方合同时「一键按付款比例自动排多期应收计划」**：新增/编辑本方合同（`kind='own'`）时，若尚未建应收计划，表单内提供「同步生成回款分期」快捷模板胶囊（`3-4-3 首款/初验/终验`、`5-5 首尾款`、`3-6-1 含质保金`、`100% 一次性`），点选后自动在表单下方列出可微调的各期金额（自动用 `BigDecimal` 减法兜底尾差保证总和 100% 严丝合缝）与触发类型，保存合同时一并落库！ | 仅新建或无存量应收计划时展示模板；校验各期之和等于合同有效额；全部走后端事务落库。 |
| **E-09** | ✅ 已落地 (fc5f55c) | `web-admin/src/views/channel/project/detail/ProjectReceivablePanel.vue` | **项目详情「收款面板」升级为「期次全链路状态流 + 单期一键催办/报到账」**：为每一期应收计划增加直观状态胶囊（未触发 / 待开票 / 已开票待收 / 逾期 X 天 / 已收齐）与已收进度微条；未收齐期次行尾直接集成「催办话术（复用 `ReceivableLedgerChaseDrawer`）」「通知财务开票」「请财务查账」一键入口，商务不用离开详情页就能走完整个催收闭环！ | 按钮严格绑定本单商务权限与 `channel:invoice:create` / 指令发起权；跨单 `DELIVERY_ONLY` 整面板不可见。 |
| **E-10** | ✅ 已落地 (f62c04b) | 后端新增渠道体质聚合接口 + `OpportunityForm.vue` + `project/detail.vue` | **渠道「历史合作体质」客观暗记条**：新建/编辑商机选定主渠道后（以及在项目详情顶栏渠道名旁），自动拉取并展示一行极简客观事实标签：`历史合作 N 单 · 赢单后平均 X 天补签合同 · 开票后平均 Y 天回款`（若当前用户具备 `channel:debt:query`，额外追加 `· 当前累计还欠 Z 万`），帮商务和老板在谈单报价那一秒心里有底！ | 必须严格按 `businessGuard.visibility` 或授权聚合；`channel:debt:query` 缺失时后端物理不返回累计还欠字段！ |
| **E-11** | ✅ 已落地 (ac073ab) | `web-admin/src/views/channel/project/detail/ProjectDeliveryItemPanel.vue` | **交付事项池「四态分组视图切换 + 行内极速指派与一键流转」**：提供「列表视图 / 按状态分组（待办·处理中·待验证·超范围待拍板）」一键切换；PM/总控可直接在行内点击责任人或截止日原位修改保存；被指派的实施/研发在自己的行尾直接点主动作按钮一键流转状态并弹出轻量验证说明，超范围锁死项醒目标红提示原因！ | 严格区分派单权（`channel:delivery-item:create`）与本人流转权（`channel:delivery-item:update-status` + 本人校验）。 |
| **E-12** | ✅ 已落地 (eb886d7) | `web-admin/src/views/channel/finance/index.vue`、`FinanceInstructionPool.vue` | **财务中心「待办角标导航 + 查账指令自动高亮最佳匹配应收期次」**：财务容器页左侧子导航实时显示「待处理开票/查账指令数」「待补票号数」角标；财务点处理「请查到账」指令时，自动按合同与报称金额排序并高亮最匹配的未收清期次（标出「金额完全吻合」或差额提示），一键确认到账并完成核销！ | 严格校验 `channel:receipt:confirm` / `channel:invoice:create` 及幂等键 `generateUUID()`。 |
| **E-13** | ✅ 已落地 (ec62b22) | `web-admin/src/views/channel/accounts/index.vue`、`debt/index.vue` | **渠道欠款页「账龄三段热力比例条 + 一键生成微信对账核对单」**：按渠道展示欠款构成（30天内 / 31-90天 / 90天以上）紧凑分段条；任意渠道行点「复制对账单」，自动按项目生成干净对齐的纯文本对账清单（项目名、约定价/本方合同、已收、差额、上次承诺），老板一键粘贴发给渠道负责人对账！ | 严格限定 `channel:debt:query` 与 `channel:finance:secret` 权限。 |
| **E-14** | ✅ 已落地 (33a2c80) | `web-admin/src/views/channel/project/ProjectSetupWizardDrawer.vue` + 后端接口 | **立项派单向导「一键从已确认方案/报价清单导入交付范围基线与标准里程碑」**：打开立项向导时自动检测该商机下最新已确认（或最新）方案明细，支持勾选模块一键导入为 `channel_project_scope` 交付范围基线（后续自动联动范围门禁！），并提供「标准初验+终验里程碑」一键预填！ | 校验 `channel:project:assign` / `channel:project:create` 权限，防重复导入。 |
| **E-15** | ✅ 已落地 (a7c84be) | `web-admin/public/m/index.html` | **移动端 `/m/` 首页「大拇指极速待办卡 + 分类快筛胶囊 + 一键复制催款话术」**：在手机端首页待办区顶部加紧凑横向滚动筛选胶囊（全部 / 逾期催款 / 待补合同 / 交付临期）；每张待办卡底部直接给干脆利落的单手操作栏（原地展开 1 行输入框完成销项、一键顺延、逾期款一键复制微信催办文案）！ | 严格适配 `/m/` 亮暗色变量、输入框字号 `≥16px`（防 iOS 自动放大）、防连点幂等，跑过 `MOBILE_JS_OK`。 |
| **E-16** | ✅ 已落地 (9225c95) | `web-admin/public/m/index.html` | **移动端 `/m/` 项目详情「一屏作战沙盘重构」**：重排手机端商机详情视觉层次——顶部四格阶段胶囊条 + 关键金额双列栅格（按单脱敏）+ 最终客户一键拨号卡（仅 `capCustomerContact`）+ 里程碑进度与拍照直传验收单 + 时间轴跟进流，消除杂乱堆砌！ | 严格遵守 `DELIVERY_ONLY` 跨单脱敏，零 Emoji，跑过 `MOBILE_JS_OK`。 |
| **E-17** | ✅ 已落地 (48d134f) | `web-admin/src/views/channel/reviewboard/index.vue` | **复盘页「全卡片与渠道行点击下钻抽屉（Drill-down Inspector）」**：点击顶栏「签约 / 回款 / 新增·丢单」任意数字卡片或下方按渠道表任意一行，右侧滑出下钻明细抽屉列出组成该数字的每一笔具体合同/到账/商机（可继续点击直达项目详情），解决「看到汇总数对不上却没法当场查明细」的痛点！ | 商务主管（无 `channel:debt:query`）下钻抽屉内严格隐藏电信还款与私账欠款列。 |
| **E-18** | ✅ 已落地 (782b842) | `web-admin/src/views/channel/project/detail.vue` | **项目一页详情「顶栏上下文快切导航 + 缺漏底价/起算日原位点击即补」**：升级详情页顶栏——显示当前处于列表第 `i/N` 单，支持 `Alt+← / Alt+→` 快捷键切上下单（悬停按钮预览上下单名称）；顶栏金额卡若缺约定价/成本价或欠款起算日，直接在卡片数字位置显示可点击的蓝色「去补齐」微按钮原地唤起补录框，并清理旧冗余横幅！ | 补底价入口仅 `canSecret` 可见；跨单协助单隐藏全部商务金额卡。 |
| **E-19** | ✅ 已落地 (df3e1ec) | `web-admin/src/views/channel/components/agent/ChannelAgentInboxPanel.vue` + 后端采纳修正 | **顶栏「待确认收件」面板全面升级（顶部拖拽速记框 + 卡片原位改字改金额 + 批量全部入库）**：补齐收件面板顶部速记输入与传附件区（让无 AI 对话权的实施/研发也能在 PC 直接记一笔）；拆出的候选卡片支持直接点击原位修改标题、类型和金额；已关联项目的收件支持底部「一键全部确认入库」；同步确保实施/研发采纳跟进或交付卡内层零 403！ | 严格核对 `channel:inbox:create / adopt / ignore` 及内外层鉴权一致。 |
| **E-20** | ✅ 已落地 (f727bc9) | `web-admin/src/views/channel/project/board.vue` | **项目主看板「高频作战预设胶囊栏 + 键盘快捷键导览」**：在看板搜索栏旁提供一键作战预设（`只看我负责`、`逾期待催收`、`超 14 天未跟进`、`大额重点单`），带实时匹配条数并持久化到 `localStorage`；支持按 `/` 键聚焦搜索、`N` 键新建商机、`?` 键弹出紧凑键盘快捷键速查浮层！ | 逾期未收等财务类预设胶囊对纯交付（`!canContract && !canPresales`）自动隐藏。 |

---

## 第二阶段：五期大师级质感精修与断舍离队列（P-01 ~ P-08，必读 `docs/product/五期大师级质感精修与断舍离施工图纸.md` 逐行照图施工！）

> **严格要求**：执行以下 `P-XX` 课题时，**必须先打开 `docs/product/五期大师级质感精修与断舍离施工图纸.md` 阅读对应章节的【必删旧冗余】与【重构结构/精确 CSS】**！绝不允许只加新元素而不删旧重复按钮/旧斑马纹！每完成 1 个立刻跑通门禁并执行 `bash deploy/deploy-live.sh` 上线！

| 编号 | 状态 | 主战场文件 | 大师级断舍离与质感精修规格（详见《五期大师级质感精修与断舍离施工图纸.md》） | 权限与验收红线 |
| :--- | :--- | :--- | :--- | :--- |
| **P-01** | ✅ 已落地 (ac9f934) | `web-admin/src/styles/channel-tokens.css` + 6 张核心业务表 | **全站核心表格「去老式 ERP 斑马纹 · Linear 级呼吸感皮肤」统一升级**：按图纸 §P-01 移除 `board.vue`、`receivableledger`、`reviewboard`、`ProjectReceivablePanel`、`ProjectDeliveryItemPanel`、`debt/ledger` 上的 `:stripe="true"` / `stripe`；在 `channel-tokens.css` 落地 `.ch-table` 干净高呼吸感样式（弱化 12px 表头、11px 行距、速览选中行左侧 3px 主色竖线替代丑下划线）。 | 亮色与 `html.dark` 暗色模式均须走 `var(--ch-*)` 变量，严禁写死白底。 |
| **P-02** | ✅ 已落地 (8607d87) | `web-admin/src/views/channel/dashboard/index.vue`、`TodoRowActionDock.vue` | **工作台待办行大断舍离：清掉双套重复按钮与圣诞树碎标签**：按图纸 §P-02 **彻底删除** `.todo__row` 行尾原有的 3 个常驻旧按钮（`去处理 / 看项目 / 催办`）与「风险 XX 分」胶囊；将每行重构为极简三段「左超期天数 + 中双层（主标题 / `·` 分隔浅灰副信息） + 右默认显示等宽金额、鼠标悬停原地切换为唯一动作坞（含去处理/顺延/完成/催办）」。 | 零重复按钮、鼠标移入移出零排版抖动，动作权限校验与原逻辑 100% 一致。 |
| **P-03** | ✅ 已落地 (f8d8c03) | `web-admin/src/views/channel/dashboard/index.vue` | **工作台首屏瘦身归并：右栏双催款面板二合一 + 顶栏 KPI 指标带像素级对齐**：按图纸 §P-03 将右栏高度重叠的「这周要催的钱」与「我这边逾期/开票未收」合并为唯一一块《待催回款》面板（总控带 `本周必催 | 逾期合同` 胶囊快切，商务直接看本人逾期 Top 5）；统一 `.ask` KPI 卡 `26px` 等宽大字与单行精简副文案。 | 严守 `channel:debt:query` 私账隔离：非总控绝不请求或露出渠道承诺私账。 |
| **P-04** | ✅ 已落地 (6e98467) | `web-admin/src/views/channel/project/board.vue`、`ContractMicroBar.vue` | **项目看板「主从分栏自适应收列（解决 8 列表格挤压变形）+ 窄屏抽屉兜底 + 在谈页签预计刻度」**：按图纸 §P-04，当右侧 `ProjectQuickPeekDrawer` 打开（`isSplitOpen`）时，左表自动隐藏 5 个次要列、收敛为极简清爽的 **3 列目录（项目 + 阶段 + 合同/已收刻度）**，右侧 440px `sticky` 一屏独立滚动；`<1100px` 窄屏改用 `el-drawer` 滑出而非 `display: none`；`ContractMicroBar` 对未签合同但有预算/约定价的行展示极淡预计槽。 | 跨单 `DELIVERY_ONLY` 在收列态与预计槽下依然严格隐藏预算/约定价。 |
| **P-05** | ✅ 已落地 (aa73236) | `web-admin/src/views/channel/project/board.vue` | **项目看板顶栏与筛选区「Linear 一体化极简工具栏重塑」**：按图纸 §P-05 删掉 `再筛：` 累赘文字与底部 `.board-note` 两行灰字说明；将阶段分类页签升级为底边高亮指示线（Underline Tabs）并与右上角「新建项目」合为紧凑顶栏（省出 44px 首屏高度）；第二行所有筛选胶囊、下拉、搜索框与右侧 `?` 快捷键图标统一锁死 `30px` 高、`6px` 圆角。 | 各角色可见分类页签与过滤胶囊权限保持不变。 |
| **P-06** | ✅ 已落地 (1a987ae) | `web-admin/src/views/channel/project/detail.vue`、`OpportunityDetailDrawer.vue` | **项目一页详情「抬头总览卡一体化 + 拖拽拆卡显性化入口」**：按图纸 §P-06 删掉中间生硬的 `<el-divider />`，将内嵌详情的「记跟进 / 登记到账 / 更多」上移合并至 `detail.vue` 顶栏右侧，并新增虚线轻胶囊 `+ 拖入或点选合同/水单拆卡`（点击可选文件上传拆卡，拖拽唤醒全页浮层）；顶部金额卡改为竖线分隔的统一等宽指标条。 | 拆卡按钮仅 `channel:inbox:create` 可见；补底价按钮仅 `canSecret` 可见。 |
| **P-07** | ✅ 已落地 (d752d05) | `web-admin/src/views/channel/receivableledger/index.vue`、`accounts/index.vue` | **财务对账与渠道账本「微刻度条与可点击指标带视觉大一统」**：按图纸 §P-07 将回款台账行内臃肿的 `<el-progress>` 统一替换为 5px `<ContractMicroBar>`；顶部汇总升级为可点击原地过滤的统一等宽指标带（激活态底边 2px 主色线）。 | 严格遵守财务与渠道名录权限边界。 |
| **P-08** | ✅ 已落地 (944bb86) | `web-admin/public/m/index.html` | **移动端 `/m/`「卡片两段式呼吸感精修与暗色模式零白块收口」**：按图纸 §P-08 清理 `/m/` 中残留的写死浅色背景；将首页待办卡统一为「上标题+右等宽金额 / 下超期标签+34px等高三键操作栏」两段式清爽结构，消除拥挤小字堆叠。 | 实跑通过 `MOBILE_JS_OK`，输入框字号 `≥16px`。 |

---

## 第三阶段：业务闭环与高密度作战队列（E-21 ~ E-35）

> **本轮续写依据**：调研 Linear（时间线 / 内联撰写 / 键盘流）、Attio（记录页关系面）、Stripe 与 Ramp（待审收件箱 / 异常复核 / 批量审批）后的公开交互模式，逐条落成本系统的具体改造。每条同样是「单轮实质 UI 或业务改动 ≥ 60 行、直击高频页、权限边界写死」。执行顺序严格按编号；全部 E-21~E-35 落地后继续续写。

| 编号 | 状态 | 主战场文件 | 重磅交互/智能改造规格（必须完整做透） | 权限与边界铁律 |
| :--- | :--- | :--- | :--- | :--- |
| **E-21** | ✅ 已落地 (9716a05) | `web-admin/src/views/channel/project/detail.vue`、新 `ProjectMoneyAnomalyStrip.vue` | **项目详情金额带「异常体检」**：在 `money-strip` 下方按后端一次算好的体检结果渲染一排极简异常胶囊（未排应收 / 开票未收 / 逾期 / 成本价高于约定价 / 约定价高于合同），点任一胶囊直接切到对应页签或筛出对应行；无异常时整条不渲染。 | 后端按本单关系脱敏后再判定，`DELIVERY_ONLY` 一律看不到金额类异常；只用已有金额字段，不新造口径。 |
| **E-22** | ✅ 已落地 (30d5cef) | `web-admin/src/views/channel/project/board.vue` | **看板键盘流**：`G` 再按 `T/C/D/S` 跳到对应阶段页签、`Shift+J/K` 跨页切单、`Enter` 打开已打开速览那一单的整页详情、`Esc` 先关速览再清预设；`?` 速查浮层同步更新键位表。 | 快捷键仅在焦点不处于输入框 / 弹层时生效；跨页切单仍走看板原有列表口径。 |
| **E-23** | ✅ 已落地 (275a3ce) | `web-admin/src/views/channel/dashboard/index.vue`、新 `dashboard/DashMorningBrief.vue` | **工作台晨会三分钟变化条**：顶部一行可展开的「距上次看发生了什么」（新签约 / 新到账 / 新逾期 / 新丢单，均为近 7 天增量），展开显示逐条明细并可点进项目；无变化自动隐藏。 | 只统计当前账号可见范围；渠道私账类变化仅 `channel:debt:query` 可见。 |
| **E-24** | ✅ 已落地 (8758d83) | `web-admin/src/views/channel/dashboard/index.vue`、`dashboard/TodoRowActionDock.vue` | **待办行内「催办话术一键预览复制」**：收款类待办在动作坞里直接拉 `chase-draft` 并在行下展开一行预览 + 「复制」，不弹抽屉；关闭后行高复原。 | 需 `channel:receivable-plan:query` 且有合同号；话术只读不外发。 |
| **E-25** | ✅ 已落地 (5956a46) | `web-admin/src/views/channel/finance/index.vue`、新 `finance/FinanceQueueBoard.vue` | **财务首屏「今日待办看板」**：进入财务容器页先看到两块队列（待开票 / 待查账）各自的件数、金额合计与最久的等待天数，点卡片直接跳到对应子页并带筛选。 | 仅 `channel:finance:instruction:handle` 渲染；数据走已有 pending 接口。 |
| **E-26** | ✅ 已落地 (e0c3b05) | `web-admin/src/views/channel/debt/index.vue` | **欠款页「渠道列表 + 项目明细」主从联动**：左列渠道卡片列表（含欠款额与账龄小条），右侧显示选中渠道的项目明细与最近一次催款；支持上下键在渠道间切换。 | 页面级 `channel:debt:query` + `channel:finance:secret` 不变；未指定渠道归「未指定渠道」。 |
| **E-27** | ✅ 已落地 (565036c) | `web-admin/src/views/channel/contract/index.vue` | **合同列表「状态流筛选 + 待补合同快捷修复」**：顶部一体筛选带（草稿 / 待签 / 已签 / 已终止）可点过滤，行内对「草稿 / 待签」给直接「补签日期并转已签」的轻量操作。 | 需 `channel:contract:update`；仅本方合同可快捷转签，上游合同走原表单。 |
| **E-28** | ✅ 已落地 (95b0901) | `web-admin/src/views/channel/opportunity/OpportunityDetailDrawer.vue` | **商机详情「记录页时间线统一」**：记录页签把跟进 / 事件 / 出账出票合并成一条按时间倒序的流，每项带用户头像色块与动作标签，可筛选「只看我参与的」。 | 事件类型按 `hiddenEventTypes` 过滤；跨单只读成员不出现商务金额类事件。 |
| **E-29** | ✅ 已落地 (b927215) | `web-admin/src/views/channel/receivableledger/index.vue` | **回款台账「一屏批量催办」**：勾选多份合同后在底部浮出操作条，一键生成合并催款话术（按渠道分组）并复制，可同时把这批合同标为「本周已催」。 | 需 `channel:receivable-plan:query`；金额仅取本角色可见字段。 |
| **E-30** | ✅ 已落地 (a4832ae) | `web-admin/src/views/channel/project/detail/ProjectContractPanel.vue` | **合同面板「上下游对照」**：同一商机下上游与本公司合同并排展示金额 / 签署日 / 状态，差额与「本方还没签」用一行小字点明，点击任一侧直接打开合同详情。 | 仅 `channel:finance:contract` 可见金额；上游合同金额对无售前能力者隐藏。 |
| **E-31** | ✅ 已落地 (896e1ae) | `web-admin/src/views/channel/project/detail/ProjectDeliveryItemPanel.vue` | **交付事项「超期分组置顶 + 一键顺延一周」**：分组视图顶部固定「已超期」组并给批量顺延；顺延只改截止日并留痕。 | 仅派单权 `channel:delivery-item:create` 可批量顺延。 |
| **E-32** | ✅ 已落地 (88eb8d2) | `web-admin/public/m/index.html` | **移动端「底部安全区 + 触达反馈」精修**：所有底部操作条避让 `safe-area-inset-bottom`，按钮点击给出 100ms 轻触反馈；待办快筛胶囊记住上次选择。 | 输入框 ≥16px；跑 `MOBILE_JS_OK`。 |
| **E-33** | ✅ 已落地 (ceb9ca6) | `web-admin/src/components/RouterSearch/index.vue`、`views/channel/components/command/CommandPalette.vue` | **命令台「最近动作 + 当前页面上下文动作」**：命令台在渠道页面上时把当前页能做的动作（如项目详情里的记跟进 / 登记到账）排到最前，并显示「来源：当前页」。 | 上下文动作必须复用页面自身权限判断，不另行硬编码。 |
| **E-34** | ✅ 已落地 (106590c) | `web-admin/src/views/channel/projectrisk/index.vue` | **项目风险页「风险矩阵 + 排序切换」**：风险按「金额 × 停滞天数」两维给出四象限小矩阵，点象限筛出对应项目，列表可切换按金额 / 天数排序。 | 仅 `channel:debt:query` 可见金额维度；纯交付只看天数。 |
| **E-35** | ✅ 已落地 (7ba52b3) | `web-admin/src/views/channel/dashboard/index.vue`、`dashboard/useBatchChase.ts` | **工作台待办「按渠道合并复制」增强**：批量条复制清单时支持选择「只看逾期」或「含开票未收」，并在复制前给出可编辑预览抽屉。 | 复用既有权限；预览抽屉只读，不外发。 |

---

## 第四阶段：数据一致性与闭环作业队列（E-36 ~ E-50）

> **续写依据**：调研 Sage / Hayat 的银行对账「差异与异常」面板、Stripe 的付款失败重试、Ramp 的审批与例外复核、Linear 的行内校验后，换成这套系统里真正缺的「数据对了没有」：对账差异、重复录入、附件缺失、期次与合同不吻合。每条都是「一眼看到哪块数据不对 + 一键去修」，不是加提示语。

| 编号 | 状态 | 主战场文件 | 重磅交互/智能改造规格（必须完整做透） | 权限与边界铁律 |
| :--- | :--- | :--- | :--- | :--- |
| **E-36** | ✅ 已落地 (d6b46af) | `web-admin/src/views/channel/dashboard/index.vue`、新 `dashboard/DashDataCheckCards.vue` | **数据体检页「差异卡片 + 一键去修」**：每类问题一张卡（缺底价 / 未补合同 / 应收计划与合同额不符 / 到账未核销），显示件数与金额、最近一次检查时间，点卡直接跳对应页并带上筛条件。 | 仅 `channel:debt:query` 或有对应能力者看到金额类卡片；检查本身只读。 |
| **E-37** | 已改由 E-38 承接 | — | **导入「重复行预检」**：导入前先按项目名 + 金额 + 签约日判重，把疑似重复的行标黄并允许逐行「跳过 / 仍然导入」，导入后再给「本次新增 / 跳过 / 失败」三行小结。 | 导入仍走原权限 `channel:opportunity:import`；不自动覆盖已有数据。 |
| **E-38** | ✅ 已落地 (375eab8) | `web-admin/src/views/channel/project/detail/ProjectReceivablePanel.vue` | **应收窗口「关账前检查」**：面板头一键「关账前检查」：各期合计 ≠ 合同额、有期次缺到期日、已开票未收超 90 天，逐条列出并给修复入口。 | 只读检查；修复入口沿用既有权限。 |
| **E-39** | ✅ 已落地 (ddab284) | `web-admin/src/views/channel/dashboard/index.vue` | **工作台「本周该做的事」三问条**：顶部一条精简三问——本周必签几单 / 必收几笔 / 必交付几件，各带跳转，点开即筛。 | 按能力并集给数；渠道私账不在此条出现。 |
| **E-40** | ✅ 已落地 (82ff8fa) | `web-admin/src/views/channel/opportunity/OpportunityForm.vue` | **新建商机「必填体检」**：保存前按「渠道 / 最终客户 / 预算 / 预计签约日」四项给一张体检清单，缺哪项在下拉旁直接提示并允许一键跳去补，不弹出吓人的长提示。 | 校验规则与后端保持一致，仅前端提前告诉。 |
| **E-41** | ✅ 已落地 (927ec0b) | `web-admin/src/views/channel/project/detail.vue` | **登记到账「金额与发票对齐」**：填金额时实时比对所选期次的还差、发票净额，偏差超过 1 元即标黄并给一句「可能是手续费 / 可能是分期」的提示。 | 金额校验仍以后端为准。 |
| **E-42** | ✅ 已落地 (590840c) | `web-admin/src/views/channel/project/detail/ProjectMilestonePanel.vue` | **里程碑「逾期与下一节点」条**：面板顶部一行「已完成 X/Y · 下一个：名称（计划日，已过 N 天）」，逾期节点行左侧红条。 | 只读；完成操作沿用既有权限。 |
| **E-43** | ✅ 已落地 (ec0d68e) | `web-admin/src/views/channel/debt/index.vue` | **还款承诺「兑现率与最近承诺」摘要条**：顶部一行「承诺 N 笔 · 已兑现 X% · 最近一次承诺 Y 天前」，点条筛出未兑现的。 | 页面级缺款权限不变。 |
| **E-44** | ✅ 已落地 (f3b0f6b) | `web-admin/src/views/channel/dashboard/index.vue`、新 `dashboard/DashTodayLine.vue` | **合同表单「保存前自检」**：保存前检查金额、签署日、附件、签约主体四项，逐项给勾/叉，未通过项直接定位到对应字段。 | 不改变后端校验。 |
| **E-45** | ✅ 已落地 (7ffa107) | `web-admin/src/views/channel/reviewboard/index.vue` | **复盘「目标 vs 实际」对比条**：年度目标进度条旁加「按当前节奏预计达成 %」，低于 80% 转警示色。 | 目标数据沿用年度目标接口权限。 |
| **E-46** | ✅ 已落地 (2b30d23) | `web-admin/src/views/channel/invoice/index.vue` | **开票台账「待补票号」快捷条**：顶部一行「N 张票已开未填票号」，点开只列这些行，行内直接补票号回车保存。 | 需 `channel:invoice:update`。 |
| **E-47** | ✅ 已落地 (085e4f4) | `web-admin/src/views/channel/project/detail/ProjectTimelinePanel.vue` | **时间线「按人筛选」下拉**：在「只看我的」旁加人员下拉（头像色块），选人只看这个人的动作；再点一次取消。 | 人员列表只来自本单事件里出现过的操作人。 |
| **E-48** | ✅ 已落地 (e93a4c6) | `web-admin/src/views/channel/finance/index.vue`、`finance/FinanceQueueBoard.vue` | **财务看板「最久等待告警」**：任一队列最久 ≥ 3 天时卡片转警示色并显示「该催一下了」，点击跳到该队列。 | 仅处理权限可见。 |
| **E-49** | ✅ 已落地 (37244ce) | `web-admin/src/views/channel/project/board.vue` | **看板「保存视图」**：把当前页签 + 预设 + 筛选组合存成命名视图（本机），顶栏下拉一键切回。 | 本机保存，不上传；仍按当前账号能力过滤。 |
| **E-50** | ✅ 已落地 | `web-admin/public/m/index.html` | **移动端「商机搜索」**：手机首页顶部加搜索框，按项目名 / 渠道搜商机（调已有搜索接口），结果点开进详情。 | 结果按后端可见范围返回；输入框 ≥16px。 |

---

## 第五阶段：流程效率与自动化作战队列（E-51 ~ E-65）

> **续写依据**：调研 Aurea/其他 CRM 的 Kanban（列计数、拖拽改阶段、WIP 超限提示、分页加载）、Stripe/Ramp 的收款跟进编排与审批队列、Linear 的批量选择与快捷键后，对应到本系统里仍缺的「流程操作」：阶段推进、催收编排、批量审批、逾期资产处置。

| 编号 | 状态 | 主战场文件 | 重磅交互/智能改造规格（必须完整做透） | 权限与边界铁律 |
| :--- | :--- | :--- | :--- | :--- |
| **E-51** | ✅ 已落地 (6eb5aa4) | `web-admin/src/views/channel/project/detail/ProjectWinCardPanel.vue` | **拿单作战卡「把握度滑杆 + 卡点代填」**：把握度改为 5 档滑杆（20/40/60/80/100）并显示对应阶段提示；卡点输入框旁给「常见卡点」快捷短语（需走流程 / 等预算 / 竞争对手…），点一下插入并记入时间线。 | 沿用 `channel:opportunity:update` 与本单写权限；跨单只见只读。 |
| **E-52** | ✅ 已落地 (f25165c) | `web-admin/src/views/channel/dashboard/index.vue` | **工作台待办「批量完成 + 统一回执」**：多选后底部操作条加「批量完成」，弹一行统一回执（如「已电话催收一轮」），逐条写回执，成功几条报几条。 | 复用 `channel:task:update` 与本人待办校验。 |
| **E-53** | ✅ 已落地 | `web-admin/src/views/channel/project/board.vue` | **看板「行内阶段推进」**：对可写的行给「推进到下一阶段」小按钮（在谈 → 已定 → 已签），点击后行原地更新状态条并留痕，不重拉整表。 | 需 `channel:opportunity:change-stage` + `canWriteCommercial`。 |
| **E-54** | ✅ 已落地 (36c7bc4) | `web-admin/src/views/channel/accounts/index.vue` | **渠道名录「健康度与最近合作」两行摘要**：每个渠道卡显示合作单数、最近一次成交、90 天以上欠款条，点击进渠道账；数据来自既有画像接口。 | 金额与欠款仅 `channel:debt:query`。 |
| **E-55** | ✅ 已落地 (94f456d) | `web-admin/src/views/channel/receivableledger/index.vue` | **回款台账「按到期日分组折叠」**：列表可切「按到期周分组」，每周一组头写笔数与金额，默认只展开本周与已逾期，其余折叠。 | 只读分组，沿用台账筛选。 |
| **E-56** | ✅ 已落地 | `web-admin/src/views/channel/project/detail/ProjectAcceptancePanel.vue` | **验收面板「待确认清单 + 附件就绪度」**：每条验收列出附件数量与是否缺客户签字，缺的标黄并给「去补」入口。 | 只读；上传沿用既有权限。 |
| **E-57** | ✅ 已落地 (1c07dcf) | `web-admin/src/views/channel/project/detail/ProjectChangePanel.vue` | **变更面板「金额影响汇总条」**：顶部一行「进行中变更 N 个 · 预计增加金额 X」，点开展开每单的金额与状态。 | 金额仅 `channel:finance:contract`。 |
| **E-58** | ✅ 已落地 | `web-admin/src/views/channel/finance/FinanceQueueBoard.vue` | **财务看板「队列切换看详情」**：卡内前三件可点开一个右侧详情（项目、报称金额、备注、提交人），可直接「去处理」跳到对应台账。 | 仅处理权限。 |
| **E-59** | ✅ 已落地 (8cd95d1) | `web-admin/src/views/channel/projectrisk/index.vue` | **风险页「一键复制风险清单」**：把当前筛出的风险拼成一段文字（项目、金额、停留天数、原因）复制，用于周会。 | 金额仅欠款权限；话术只读。 |
| **E-60** | ✅ 已落地 | `web-admin/src/views/channel/debt/index.vue` | **欠款页「催款节奏提示」**：按渠道最后一次催款间隔给一句「该再催一次了 / 上周刚催过」的小标签。 | 页面级欠款权限不变。 |
| **E-61** | ✅ 已落地 | `web-admin/src/views/channel/project/detail/ProjectFollowUpPanel.vue` | **跟进面板「下一步待办生成」**：写跟进时可勾「把下一步生成一条待办」，自动带项目与日期。 | 需 `channel:follow-up:create` 与既有待办权限。 |
| **E-62** | ✅ 已落地 | `web-admin/src/views/channel/dashboard/index.vue` | **工作台「待办排序切换」**：最近要处理的事可按「按到期 / 按金额 / 按风险分」排序（本机记忆）。 | 金额排序仅能看金额的角色。 |
| **E-63** | ✅ 已落地 | `web-admin/src/views/channel/project/board.vue` | **看板「列宽密度切换」**：紧凑 / 舒适两档（本机记忆），紧凑态隐藏次要副信息，一屏多看几行。 | 仅影响展示。 |
| **E-64** | ✅ 已落地 | `web-admin/public/m/index.html` | **移动端「一键拨回上次联系人」**：商机详情顶部展示最近一次跟进方式与联系人，点一下直接拨号。 | 仅 `capCustomerContact` 显示号码。 |
| **E-65** | ✅ 已落地 | `web-admin/src/views/channel/reviewboard/index.vue` | **复盘「上周 vs 本周」对比行**：本周卡片旁显示上周同口径数字与增减百分比。 | 口径与周报同源。 |

---

## 第六阶段：收付闭环与交付协同（E-66 ~ E-80）

> **续写依据**：调研 Zuora 的 AR 优先级评分（客户价值 × 行为风险 × 账龄）、Sellio 的交付流水线（可交付物、验收即生成草稿发票）、Ramp/Stripe 的收付协同后，落成这套系统里仍缺的「钱怎么收回来、交付什么算完成」两类交互。每条同样要求单轮 ≥ 60 行实质改动、直击工作台 / 项目 / 财务 / 移动端高频页。

| 编号 | 状态 | 主战场文件 | 重磅交互/智能改造规格（必须完整做透） | 权限与边界铁律 |
| :--- | :--- | :--- | :--- | :--- |
| **E-66** | ✅ 已落地 | `web-admin/src/views/channel/receivableledger/index.vue` | **回款台账「催收优先级分」**：行内新增一列优先级（逾期天数 × 金额档 × 最近是否催过），顶部切「按优先级」排序；鼠标悬停给出三条打分理由。 | 金额只对 `channel:receivable-plan:query` 可见；无金额时只按天数打分。 |
| **E-67** | ✅ 已落地 | `web-admin/src/views/channel/project/detail/ProjectMilestonePanel.vue` | **里程碑「验收即准备开票」提示**：验收通过且对应合同有未收期次的，行尾给「可开票」微标与跳转，未排应收的提示「先补应收计划」。 | 需 `channel:invoice:create` 才显示开票入口。 |
| **E-68** | ✅ 已落地 | `web-admin/src/views/channel/dashboard/index.vue` | **工作台「今天先打哪三个电话」**：按优先级取前三单，给一张紧凑卡（项目 / 金额 / 天数 / 打给谁），点一下打开发起跟进。 | 号码仅 `capCustomerContact`；金额仅能看金额的角色。 |
| **E-69** | ✅ 已落地 | `web-admin/src/views/channel/finance/FinanceQueueBoard.vue` | **财务看板「按渠道归组」切换**：两张队列卡可切「按渠道」，把同渠道的指令聚在一起一次处理，组头给条数与合计。 | 仅处理权限；渠道名按可见范围。 |
| **E-70** | ✅ 已落地 | `web-admin/src/views/channel/project/board.vue` | **看板「行内调负责人」**：可写行在项目名右侧给「负责人」小标签，点开后选人即存（轻量接口），并留一条时间线。 | 需 `channel:opportunity:update` + 本单写权限。 |
| **E-71** | ✅ 已落地 | `web-admin/src/views/channel/receivableledger/index.vue` | **回款台账「同一单的应收拼图」**：行展开显示该合同各期的状态点（未触发 / 待开票 / 已开票待收 / 已收），点某期直接跳到「收」面板。 | 只读；沿用台账权限。 |
| **E-72** | ✅ 已落地 | `web-admin/src/views/channel/project/detail/ProjectPnlPanel.vue` | **项目损益「三条线」**：合同 / 成本 / 已收三条横向刻度，同一比例尺，悬停给差额；亏损单整条转红。 | 金额仅 `channel:finance:cost-accounting` 或 `secret`。 |
| **E-73** | ✅ 已落地 | `web-admin/src/views/channel/dashboard/index.vue` | **工作台「空状态向导」**：待办与变化条都为空时，给三条「今天可以从这里开始」的可点入口（记跟进 / 新建项目 / 看失败原因）。 | 入口各自按能力显隐。 |
| **E-74** | ✅ 已落地 | `web-admin/src/views/channel/debt/index.vue` | **欠款页「锁定金额快照」**：一键把当前渠道的还欠合计复制成一句「截至今日还欠 X」，并带上时间，用于对外沟通口径。 | 仅欠款权限；只读。 |
| **E-75** | ✅ 已落地 | `web-admin/src/views/channel/project/detail/ProjectDeliveryItemPanel.vue` | **交付事项「按人看板」**：分组可再切「按责任人」，每人一组并给未完成条数与人天合计，一眼看谁压着活。 | 人天仅 PM/总控可见。 |
| **E-76** | ✅ 已落地 | `web-admin/public/m/index.html` | **移动端「上周 vs 本周」小条**：首页数字卡下加一行本周与上周对比（签约 / 到账），只给有欠款权限的人。 | 沿用 `channel:debt:query`。 |
| **E-77** | ✅ 已落地 | `web-admin/src/views/channel/opportunity/OpportunityDetailDrawer.vue` | **商机详情「收款进度环」**（在「收」页签头）：合同 / 已开票 / 已收三段弧形进度，中心写还欠金额。 | 仅合同查看权。 |
| **E-78** | ✅ 已落地 | `web-admin/src/views/channel/reviewboard/index.vue` | **复盘「渠道贡献前五」条**：按回款排前五渠道，横向条带本月与上月对比。 | 渠道名与金额按权限。 |
| **E-79** | ✅ 已落地 | `web-admin/src/views/channel/projectrisk/index.vue` | **风险页「一键生成周会播报」**：把筛选后的风险拼成「本周风险三句话」，复制即用。 | 金额仅欠款权限。 |
| **E-80** | ✅ 已落地 | `web-admin/src/views/channel/project/board.vue` | **看板「跨页选中保持」**：切页 / 切页签后顶部提示「上页还选了 N 条」，可一键带回或清空。 | 仅展示。 |

---

## 第七阶段：催收节奏与交付节奏（E-81 ~ E-95）

> **续写依据**：调研 Ramp AR 的「按承诺决定催不催、每封都要人过一眼」、Yaro 的发票审批链、Akollo 的 WIP 上限与风险登记（概率 × 影响）后，结合本系统已有台账 / 台账拼图 / 交付事项 / 承诺登记，续写这一批。每条仍要求单轮 ≥ 60 行实质改动、直击 5 大高频页。

| 编号 | 状态 | 主战场文件 | 重磅交互/智能改造规格（必须完整做透） | 权限与边界铁律 |
| :--- | :--- | :--- | :--- | :--- |
| **E-81** | ✅ 已落地 | `web-admin/src/views/channel/receivableledger/index.vue` | **台账「承诺到期提醒」条**：选中行的渠道有还款承诺且本周到期的，行顶提示「渠道承诺 X 月 X 日还 Y」并可一键记承诺兑现，避免承诺过了没人跟。 | 承诺金额仅欠款权限。 |
| **E-82** | ✅ 已落地 | `web-admin/src/views/channel/dashboard/index.vue` | **工作台「承诺兑现率」小卡**：最近 8 周承诺兑现率折线 + 本周新承诺条数，点一下去欠款页看明细。 | 仅 `channel:debt:query`。 |
| **E-83** | ✅ 已落地 | `web-admin/src/views/channel/project/detail/ProjectMilestonePanel.vue` | **里程碑依赖箭头**：相邻里程碑之间画依赖线，前一条没通过的给后一条打「等前一条」标记。 | 仅展示。 |
| **E-84** | ✅ 已落地 | `web-admin/src/views/channel/projectrisk/index.vue` | **风险登记「概率 × 影响」两维打分**：评分改为概率 × 影响（各 1~5），表格给两个下拉可改，分数实时重排。 | 需 `channel:opportunity:update` 才可改。 |
| **E-85** | ✅ 已落地 | `web-admin/src/views/channel/finance/FinanceQueueBoard.vue` | **财务看板「本周处理量」**：本周开了几张票、核了几笔账、平均等了几小时，对比上周。 | 仅 `channel:finance:instruction:handle`。 |
| **R-01** | ✅ 已落地 | `web-admin/src/views/channel/dashboard/index.vue` | **【最高优先 · 必读 `docs/product/六期首页大清场与全站去肿手术图纸.md` §R-01】首页紧急大清场与残缺注释车祸救治**：1）立即删除第 291 行残缺 HTML 注释裸露出的竖排乱码 `（顺延 / 一句话完成 / 催办）... -->` 及第 1917 行粘连损坏的 `.ask` CSS；2）从工作台顶部**彻底移除** 6 层自编重复噪音横幅（`DashTopCalls`、`DashWeekThreeQuestions`、`DashDataCheckCards`、`DashPromiseTrend`、`DashMorningBrief`、`DashTodayLine`、`.record-bar` 以及右栏空洞的 `未来3个月要收的钱`），工作台只保留「页头 + 4格KPI带 + 左右双栏（今天要做的 + 待催回款/年度目标）」黄金三段；3）删掉待办头部拥挤的 `排序` 按钮串，分组改为「钱与合同优先、商机停滞沉底默认限前 5 条」；4）修复右栏 `.money-row__right` 为水平 `inline-flex` 基线对齐（取消 `b { display: block }` 掉行错位）。完工立即 `bash deploy/deploy-live.sh` 上线！ | 严禁保留任何被点名移除的首屏噪音横幅；上线前必过残缺注释扫描门禁。 |
| **R-02** | ✅ 已落地 | `web-admin/src/views/channel/project/board.vue`、`finance/index.vue` | **【必读 `docs/product/六期首页大清场与全站去肿手术图纸.md` §R-02】项目看板与财务中心顶栏去肿收口**：1）将 `board.vue` 被撑成 3 行的顶栏重新压回 2 行（去掉独立占一行的 `.presets` 外层行与快捷键长尾巴说明，合并进唯一一行 `.board-filters` 工具栏）；2）移除 `finance/index.vue` 容器页头顶占半屏的 `<FinanceQueueBoard>` 大卡片块（保留 `SideNavPage` 左侧待办角标即可），让用户一点进财务页首屏直达干净台账表；3）实跑全站 `.vue` 残缺注释门禁并执行 `bash deploy/deploy-live.sh --all` 部署上线，完成后全队列收官停机（**严禁再自行续写任何 `E-XX` 新模块**）！ | 队列全部 `✅ 已落地` 后立即输出 `Remaining: nothing` 停机等待总设计师下一期图纸！ |

---

## 第八阶段：全站视觉驱动持续优化（V-01 ~ V-05，由 @chief-critic 出图）

> 依据两批真机截图与 X 光报告出图，施工顺序 **V-01 → V-02 → V-03 → V-04 → V-05 → /m/**（本条按认领顺序执行）。每张完工后跑 `probe-live-ui.mjs` 定向截屏并提交 `@chief-critic`（`zai-glm-5-3`）+ 逐图自查记录复评。

| 编号 | 状态 | 主战场文件 | 设计图规格（必须完整落实） | 边界 |
| :--- | :--- | :--- | :--- | :--- |
| **V-01** | ✅ 已落地 | `web-admin/src/views/channel/project/board.vue` | **看板列截断与竖排残字**：`.board-filters` / `.board-tabs` 去 wrap 改单行横向滚动、子元素 `flex:none`，渠道下拉收 160、搜索收 180；列宽地板（项目 200 / 阶段 170 / 合同已收 156 / 还欠 96 / 卡在哪 132 + tooltip / 最近跟进 96 / 下一步固定 190 / 操作 110 fixed）；`.stage-text/.stage-milestone/.stuck` 一律 `nowrap + ellipsis`；窄屏（<1280）收起「还欠」「最近跟进」两列。 | 列权限 v-if 链不动；不改请求参数。 |
| **V-02** | ✅ 已落地 | `web-admin/src/views/channel/receivableledger/index.vue` | **台账 13 列瘦到 10 列**：删「未开票」「开票未收」「催收优先」三独立列（数据并进展开行格尾小字 / 「卡在哪」tooltip）；列宽合计 ≤ 1008px；**表格金额一律 `formatAmount` + 等宽右对齐，「万」只留 KPI 汇总带**；补页头「回款台账 + 副文案」，复制/导出挪进页头右端；「已开/已收」格只两层（回收率挪 title）。 | `canSeeAmount` 仍管微条；汇总带 formatWan 保留。 |
| **V-03** | 已升级并入 A-02 | `web-admin/src/layout/` | 已由老板最新钦定的《七期 Apple 1A+1B 日夜双模总图纸》§A-02 承接（**重要：严禁把传统台账与老版入口彻底藏死，必须按 A-02 保留「经典老版一键切换 + 传统台账折叠入口」**）。 | 见下方 A-02。 |
| **V-04** | 已升级并入 A-04 | `web-admin/src/views/channel/dashboard/index.vue` | 已由下方 §A-04（工作台 `1A` 日/夜双模 + 顶栏命令台与记一笔抽屉全升级）完整承接。 | 见下方 A-04。 |
| **V-05** | 已升级并入 A-05 | `web-admin/src/views/channel/opportunity/OpportunityForm.vue` | 已由下方 §A-05（看板 `1B` 微进度环标签 + 新建/编辑项目分组圆角抽屉全重塑）完整承接。 | 见下方 A-05。 |

---

## 第九阶段：老板钦定 · 七期 Apple 级 `1A + 1B`（日/夜双模 · 全页面全弹窗覆盖 · 保留老版入口）正式施工总队列（`A-01` ~ `A-12`）

> **最高执行指令（必读总图纸与 4 张定稿原图！）**：
> 1. 每认领下面任意一项 `A-XX`，**动手前必须先精读 `docs/product/七期Apple级1A1B日夜双模全站与全弹窗施工图纸.md` 对应章节**，并在完工部署上线后运行 `node backend/script/probe-live-ui.mjs --extra "<本轮路由>|<验收名>|<弹窗触发选择器>"` 与 `--extra "<本轮路由>|<验收名>-night|<弹窗触发选择器>|dark"`，由多模态执行者逐张对照 `docs/product/design-refs/ref-1{a,b}-{day,night}.png` 撰写客观找茬《真机视觉自查记录》，连同源码改动与 `.rvtmp/ui-xray-summary.txt` 提交唯一总审官 `@chief-critic`（`zai-glm-5-3`）做日/夜/老版三态验收！
> 2. **确保所有页面与全部 60+ 弹窗/抽屉无一遗漏**，且 **100% 保留双端老版入口**（PC 顶栏 `经典老版 ⇄ 新版视图` 切换开关 + 侧栏底部 `传统台账与系统菜单` 入口 + 移动端 `/m/classic.html` 老版备份与顶栏互切入口）。

| 编号 | 状态 | 主战场文件（页面 + 弹窗全覆盖） | 正式施工图纸规格（详见《七期Apple级1A1B日夜双模全站与全弹窗施工图纸.md》） | 验收与保留老版红线 |
| :--- | :--- | :--- | :--- | :--- |
| **A-01** | ✅ 已落地 | 新建 `hooks/web/useUiEdition.ts`、`views/channel/components/ChIcon.vue`、`ChBadge.vue`、`styles/apple-edition.scss`、`channel-tokens.css` | **全局 `1A+1B` 日/夜双模视觉引擎、同心圆角 Token、`1.65px` SF 线性图标库与细描边胶囊微标基座**：1）实现 `useUiEdition.ts`（持久化 `CHANNEL_UI_EDITION`，默认 `'apple'`，支持零刷新切回 `'classic'` 老版，挂载 `<html data-ui-edition="apple"\|"classic">`）；2）在 `apple-edition.scss` 完整落地日间银雾石板色阶（`#F4F5F7 / #FFFFFF / #171A21 / #4A5362`）与夜间曜石三阶光学抬升（`#11141A → #171B22 → #1D222B` + `0.5px` 微光切线）、苹方 `450/500` 中黑配 `SF Pro / Inter` 几何等宽数字；3）封装内置 28 枚 `1.65px` 统一线宽 SVG 的 `<ChIcon>` 与支持微时钟 `clock` / 微进度环 `ring` / 呼吸圆点 `dot` 的 `999px` 细描边丝绒胶囊 `<ChBadge>`，并将 `apple` 模式下的全局 `.el-tag`、`.el-button`、`.el-table`、`.el-tabs` 统一覆写到位。 | 切 `data-ui-edition="classic"` 时所有覆写零污染还原老版；日/夜双模零死白硬编码。 |
| **A-02** | ✅ 已落地 | `layout/Layout.vue`、`useRenderLayout.tsx`、`ToolHeader.vue`、`Menu/`、`MergedTabsPage.vue`、`SideNavPage.vue` | **PC 全局壳层重塑（Cupertino 银雾/曜石无框带图标侧栏 + `15px` 同心圆角悬浮主舞台 + 双重老版保留入口）**：1）`apple` 模式下外框走 `--ap-bg-shell`，右侧主画布包裹为 `15px` 同心圆角 + `0.5px` 细切线的悬浮主舞台；2）左侧导航呈现 6 大核心带 `<ChIcon>` 与圆角浅钴蓝激活图标井的导航项（`工作台 / 项目 / 渠道 / 财务 / 复盘 / 设置`，消除顶层重复的第二个「首页」）；3）**双保险保留老版入口**：① 侧栏底部保留 `传统台账与系统后台` 可展开面板/抽屉（完整通达 `台账明细` 20+ 子表、`系统管理`、`研发空间` 全部菜单，严禁把旧菜单藏死！）；② `ToolHeader.vue` 右侧配齐柔和凹槽 `⌘K` 搜索框、带图标收件箱按钮、**太阳/月亮日夜切换键**、以及显性的 **「经典老版 ⇄ 新版视图」切换胶囊**！ | 实测点「经典老版」可秒回经典深蓝侧栏与原菜单树；点「传统台账」可打开任意老台账页。 |
| **A-03** | ✅ 已落地 | `components/Dialog/src/Dialog.vue`、`components/Drawer/src/Drawer.vue`、`views/channel/components/FormDrawer.vue`、`apple-edition.scss` | **全站通用弹窗与抽屉基座升级（Apple `Inset Grouped Form Sheet` 内嵌分组圆角表单引擎）**：统一改造 `com-dialog`、`com-drawer`、`form-drawer` 及全站原生 `<el-dialog>` / `<el-drawer>` / `<el-message-box>`：1）居中弹窗 `18px` 大圆角 + `0.5px` 微光边 + `24px` 圆形关闭键 + 粘性底栏；2）抽屉底舱统一为日 `#F4F5F7` / 夜 `#13171E`，内置通用 `.ap-form-group`（`13px` 圆角白盒 / 夜 `#1D222B` 盒 + `0.5px` 内缩切线）与 `.ap-form-grid-2` / `.ap-form-grid-3`（盒内 `0.5px` 竖切线多列分格），让全站 60+ 弹窗日/夜质感一步统一。 | 所有存量 `Dialog` / `Drawer` / `FormDrawer` 打开零错位、夜间零漏白。 |
| **A-04** | ✅ 已落地 | `views/channel/dashboard/index.vue`、`TodoRowActionDock.vue`、`ReportBody.vue`、`GlobalSearch.vue`、`CommandPalette.vue`、`ChannelAgentPanel.vue`、`ChannelAgentInboxPanel.vue`、`ClueAdoptDialog.vue`、`TodoSettingsDrawer.vue` | **经营工作台 `1A` 日/夜精修 + 顶栏「`⌘K` 命令台弹窗」「记一笔/收件箱抽屉」「经营摘要弹窗」全升级**：严格对照 `ref-1a-day.png` 与 `ref-1a-night.png`：1）页头换装苹果凹槽分段器（`全部 / 跑单 / 交付 / 核账`）；2）KPI 横梁升级为无外盒 `0.5px` 半截悬空竖切线 + 语义线性图标井 + 呼吸圆点微标 + `3.5px` 圆角进度微轨；3）「今天要做的」与「本周必催回款」升级为 `13px` 圆角分组盒 + 文字轴左侧内缩 `0.5px` 切线 + 微时钟胶囊（`超 X 天`）+ 带线性图标的悬停动作键；4）同步将 `⌘K` 命令面板弹窗、右侧记一笔/收件抽屉、线索采纳弹窗、待办设置抽屉与经营摘要弹窗全部升级为 `1A/1B` 圆角分组卡片！ | 定向截屏工作台及打开态记一笔抽屉、`⌘K` 弹窗的日/夜双态，与 `ref-1a` 对照验收。 |
| **A-05** | ✅ 已落地 | `views/channel/project/board.vue`、`ProjectQuickPeekDrawer.vue`、`ProjectForm.vue`、`ProjectSetupWizardDrawer.vue`、`opportunity/OpportunityForm.vue`、`OpportunityStageForm.vue`、`OpportunityPartyLinkDialog.vue`、`OpportunityShareDialog.vue`、`ExcelImportDialog.vue`、`ImportBatchDrawer.vue`、`ImportDraftDrawer.vue`、`ChannelStatusDialog.vue` | **项目主看板 `1B` 微进度环标签升级 +「新建/编辑项目分组圆角抽屉」「速览抽屉」「立项向导与导入全套弹窗」重塑**：严格对照 `ref-1b-day.png` 与 `ref-1b-night.png`：1）看板筛选胶囊补齐前置微图标，阶段列全面换装「微进度圆环 SVG + 细描边丝绒胶囊」；2）**彻底重构 `OpportunityForm.vue`**：删掉顶部 180px 大橙色警告框，改为标题旁 `就绪度 X/4` 微圆环胶囊；表单收进 3 个 `13px` 圆角分组白盒（归属与渠道带前置图标 + 渠道体质微提示 / 预算·约定价·预计合同 **三格 `0.5px` 竖切线并排一屏免滚** / 最终客户联系人双列）；3）同步升级速览抽屉、立项向导、阶段推进弹窗、分享协作弹窗与 Excel 导入全部弹窗/抽屉！ | 定向截屏看板与打开态「新建项目抽屉」日/夜双态，对照 `ref-1b` 零大黄框、零腰斩、零截断。 |
| **A-06** | ✅ 已落地 | `views/channel/project/detail.vue`、`OpportunityDetailDrawer.vue`、`project/detail/*.vue`（15 个子面板 + `PlanCollectionDrawer`）、`MilestoneFormDrawer`、`MilestoneProgressDrawer`、`AcceptanceForm`、`AcceptanceConfirmDialog`、`ChangeForm`、`FollowUpForm`、`QuoteForm`、`SolutionForm`、`RequirementForm` | **项目一页详情去重精修 + 下辖 15 个业务子面板与全部里程碑/验收/变更/催收/跟进/报价/方案弹窗抽屉全覆盖**：1）清掉详情页同一屏重复出现的第 2、3 处「缺约定价 / `82,000.00缺 → 补`」粘连灰条，仅在顶部 `0.5px` 竖切线金额横梁内保留单枚 `+ 补齐` 胶囊（全走 `formatWan`）；2）15 个子面板统一换装 `13px` 圆角分组盒、`0.5px` 内缩切线与微环/微时钟胶囊；3）将详情页关联的 **全部 11 个表单抽屉与确认弹窗** 升级为带前置线性图标的 Apple 分组圆角表单盒（日/夜双模）！ | 跨单 `DELIVERY_ONLY` 严格脱敏不变；定向截屏详情页及子弹窗日/夜双态验收。 |
| **A-07** | ✅ 已落地 | `views/channel/accounts/index.vue`、`ledger/index.vue`、`debt/index.vue`、`party/PartyForm.vue`、`partycontact/PartyContactForm.vue`、`PartyContactProfileDrawer.vue`、`PartyDetailDrawer.vue`、`debt/*Dialog.vue` & `*Drawer.vue`（全部 12 个核算弹窗/抽屉） | **渠道名录与往来账本重塑 + 欠款对账下辖 12 个核算弹窗/抽屉全覆盖精修**：1）清除 `ledger/index.vue` 突兀的粉红底/灰底内嵌卡，升级为 `13px` 圆角盒内三格 `0.5px` 竖切线净额头（还欠净额 / 本年已还 / 三色圆角账龄分布轨）；2）将补底价、项目成本、费用、核销还款、凭证、最终客户代付、催收记录、催收包抽屉、缺底价集中补录抽屉、对账单抽屉、渠道主体与联系人表单抽屉全部升级为分组圆角表单盒（日/夜双模）！ | 严守 `channel:debt:query` / `channel:finance:secret` 私账隔离；定向截屏账本与还款弹窗日/夜双态。 |
| **A-08** | ✅ 已落地 | `views/channel/finance/index.vue`、`receivableledger/index.vue`、`invoice/*`、`payable/index.vue`、`money/index.vue`、`contract/*`、`ContractAdjustmentForm.vue`、`ContractArchiveDrawer.vue`、`InvoiceUploadDrawer.vue`、`receipt/ReceiptForm.vue`、`receiptallocation/*Dialog.vue`、`receivableplan/ReceivablePlanForm.vue` | **财务中心全子表精修 + 合同/开票/红冲/水单识别/到账核销/应收计划 14 个弹窗与抽屉升级**：1）清除财务顶栏原生 `<i>` 斜体字与三层拥挤筛选条，升级为 `0.5px` 竖切线指标横梁 + 凹槽分段快筛 + `3.5px` 圆角资金微轨；2）将本方/上游合同表单（含 `3-4-3` 分期生成盒）、合同状态/关联弹窗、合同归档抽屉、开票表单/开具弹窗/红冲抽屉/识别抽屉、到账抽屉、核销分配与冲正弹窗、应收计划表单 100% 升级为带前置图标的分组圆角表单盒（日/夜双模）！ | 幂等键全用 `generateUUID()`；定向截屏财务中心与合同/到账弹窗日/夜双态。 |
| **A-09** | ✅ 已落地 | `views/channel/reviewboard/index.vue`、`projectrisk/index.vue`、`task/TaskRiskDialog.vue`、`settings/index.vue`、`importbackup/index.vue`、`datacheck/index.vue`、`reminderrule/index.vue`、`NotificationDraftForm.vue`、`sharelink/*`、`tax/index.vue`、`aiprovider/index.vue`、`devrepository/*`、`merged/**` | **复盘中心、风险矩阵、设置中心、对外分享、研发空间及全部传统台账子页与弹窗收口**：将复盘页与明细下钻抽屉、项目风险页与评分弹窗、设置中心全部页签与提醒/税率/AI 弹窗、分享链接弹窗与 `SharePublic.vue`、研发空间抽屉（`DevRepositoryDrawer` / `DevChangeReview`）及所有 `台账明细` 兼容页全部对齐 `1A + 1B` 日/夜双模圆角、切线与胶囊微标，消除全站任何边缘死角！ | 商务主管下钻抽屉不露私账欠款；全子页夜间零死白块。 |
| **A-10** | ✅ 已落地 | 新建 `web-admin/public/m/classic.html`（老版完整备份）+ 重构 `web-admin/public/m/index.html` | **移动端 `/m/` 第一步：备份保留 `/m/classic.html` 老版入口 + 落地 `1A` 日/夜双模皮肤、矢量图标悬浮胶囊底栏与「今日/核账」页**：严格对照 `ref-1a-day.png` 与 `ref-1a-night.png` 手机画面：1）先把现网稳定 `/m/index.html` 完整备份至 `/m/classic.html`（顶栏加 `新版 ›` 互切链接）；2）新版 `/m/index.html` **彻底清除深绿大色块（`#0D5C46`）**，落地日间 `#F4F5F7 + #FFFFFF` / 夜间 `#11141A + #1D222B` 双模变量，顶栏提供 **太阳/月亮日夜切换键 + `老版` 胶囊入口**；3）汇总卡改为 `0.5px` 三格竖切线 + 双段钴蓝微轨，待办卡改为 `15px` 分组圆角盒 + 微时钟超期胶囊 + 带图标操作键，**底部升级为配齐 4 枚 `1.65px` 线性矢量图标的 `980px` 悬浮圆角胶囊导航栏**！ | 跑过 `MOBILE_JS_OK`；实测 `/m/` 与 `/m/classic.html` 均 HTTP 200 且日/夜截图与 `ref-1a` 一致。 |
| **A-11** | ✅ 已落地 | `web-admin/public/m/index.html` | **移动端 `/m/` 第二步：随手记智能拆卡、项目一屏详情及全部底部半屏圆角抽屉（Bottom Sheets）日/夜精修**：严格对照 `ref-1a/1b` 日/夜手机右屏：1）消除「随手记」双层重复标题，升级输入卡、关联项目钴蓝微标与待入账圆角分组卡片；2）重构手机端项目列表与一屏详情（双格 `0.5px` 竖切线合同/未收卡 + 最终客户拨号卡 + 带微标里程碑卡）；3）将手机端 **所有弹出层（催款话术复制与报账、记跟进、顺延、超范围拍板、登记还款）统一升级为带顶部 `36×4px` 抓手条与 `22px` 同心顶圆角的 iOS 原生半屏抽屉（日/夜双模）**！ | 输入框字号 `≥16px` 防 iOS 放大；严守跨单 `DELIVERY_ONLY` 脱敏；跑过 `MOBILE_JS_OK`。 |
| **A-12** | ✅ 已落地 | 全站 + 全弹窗 + `/m/` 终验打磨 | **全站 + 全弹窗「日间 / 夜间 / 经典老版切换」三态真机截屏总巡检与像素级收官**：运行 `probe-live-ui.mjs` 完整采集全站核心页、子页、打开态弹窗/抽屉及移动端 `/m/` 的日间与夜间截图，并验证 PC `经典老版` 切换与 `/m/classic.html` 完好；由 `@chief-critic`（`zai-glm-5-3`）结合 X 光取证与逐图自查记录核验并自动部署上线收官！ | 日间、夜间、老版入口三态 100% 达标。 |
| **A-13** | ✅ 已落地 | `ProjectSetupWizardDrawer.vue`、`ProjectQuickPeekDrawer.vue`、`OpportunityStageForm.vue`、`OpportunityShareDialog.vue`、`OpportunityPartyLinkDialog.vue`、`ExcelImportDialog.vue`、`MilestoneFormDrawer.vue`、`AcceptanceForm.vue`、`ChangeForm.vue`、`FollowUpForm.vue` | **项目子弹窗与抽屉深度 `1B` 模板改造**：逐个在模板内真实落地 `.ap-form-group`、`ap-form-grid-2` / `ap-form-grid-3`、`<ChIcon>` 与 `<ChBadge>`，严禁仅靠全局 CSS 换皮；补齐日/夜定向截屏交 `@chief-critic`（`zai-glm-5-3`）验收。 | 模板结构真改造，X 光 `分组盒 > 0`，0 蓝框气泡，日/夜无死白。 |
| **A-14** | ✅ 已落地 | `ContractForm.vue`、`ContractAdjustmentForm.vue`、`ContractArchiveDrawer.vue`、`InvoiceForm.vue`、`InvoiceIssueDialog.vue`、`InvoiceRedOffsetDrawer.vue`、`InvoiceUploadDrawer.vue`、`ReceiptForm.vue`、`ReceiptAllocationDialog.vue`、`ReceivablePlanForm.vue` | **财务与合同全套子弹窗深度 `1B` 模板改造**：统一分组圆角表单盒（`.ap-form-group` + `.ap-form-grid-2/3`）、`<ChIcon>` 前置线性图标、`<ChBadge>` 微标与等宽右对齐金额，消除夜间漏白与单列冗长表单；日/夜定向截屏交 `@chief-critic`（`zai-glm-5-3`）验收。 | 幂等键全用 `generateUUID()`，X 光 `分组盒 > 0`，日/夜无死白。 |
| **A-15** | ✅ 已落地 | `PartyForm.vue`、`PartyContactForm.vue`、`PartyDetailDrawer.vue`、`PartyContactProfileDrawer.vue`、`debt/*Dialog.vue` & `*Drawer.vue` | **渠道账本与欠款核算 12 弹窗抽屉深度 `1B` 模板改造**：逐个改造渠道主体/联系人及欠款成本核算弹窗模板为 Apple 分组圆角表单盒（`.ap-form-group` + 切线分格 + `<ChIcon>`），严守私账与跨单脱敏边界；日/夜定向截屏交 `@chief-critic`（`zai-glm-5-3`）验收。 | `channel:debt:query` / `channel:finance:secret` 权限零泄露，X 光 `分组盒 > 0`。 |
| **A-16** | ✅ 已落地（七期收官 · 总审 PASS） | `projectrisk/index.vue`、`reviewboard/index.vue`、`settings/index.vue`、`datacheck/index.vue`、`importbackup/index.vue`、`devrepository/*` + `public/m/index.html` 底部抽屉 | **全站边缘子页与移动端 `/m/` 底部抽屉精雕 + 三态（Apple 日 / Apple 夜 / Classic 老版日夜）终验**：清理所有残余子页截断/英文阶段原值/夜间样式与 `/m/` 半屏抽屉细节，跑全站三态探针（0 英文原值、0 截断表头、0 绿按钮残留、0 老版侧栏污染），全部经 `@chief-critic`（`zai-glm-5-3`）`PASS` 收官！ | 三态截屏与 X 光门禁 100% 绿，老版入口完好零污染。 |

---

## 第十阶段：八期全站像素级重塑与移动端推倒重建队列（`B-01` ~ `B-14`，必读 `docs/product/八期全站像素级重塑与移动端推倒重建施工图纸.md`）

> **最高执行指令（全量重塑 · 严禁仅靠全局 CSS 敷衍 · 移动端必须按 ref-1a/1b 推倒重建）**：
> 1. 动手前必精读 `docs/product/八期全站像素级重塑与移动端推倒重建施工图纸.md` 对应 §B-XX 章节与四张 `docs/product/design-refs/ref-1{a,b}-{day,night}.png` 定稿图；
> 2. **PC 所有页面 + 全 95 弹窗/抽屉 + 移动端 `/m/` 全 Tab 均须实质重塑**，同时 100% 守护经典老版（PC `CLASSIC_MENU_THEME` + 切 `classic` 零干扰 + 移动端 `/m/classic.html`）；
> 3. 每完成一轮立刻跑本地门禁 + `deploy-live.sh` + `probe-live-ui.mjs`（`B-10~B-13` 必加 `--strict-mobile`，`B-14` 必加 `--strict-all`），撰写客观挑刺《真机视觉自查记录》，交 `@chief-critic`（`zai-glm-5-3`）总审 `PASS` 后独立 Commit。

| 编号 | 状态 | 主战场文件 | 八期像素级重塑与重建规格（详见《八期全站像素级重塑与移动端推倒重建施工图纸.md》） | 硬门禁与红线 |
| :--- | :--- | :--- | :--- | :--- |
| **B-01** | 待落地 | `styles/apple-edition.scss`、`ChIcon.vue`、新建 `ChSegmented.vue`、`ChInsetGroup.vue`、`ChInsetRow.vue`、`ChEmpty.vue` | **底层引擎三大硬伤根治 + 全站无框内嵌表单底座**：1）固定列（`.el-table-fixed-column--left/right`）日/夜与悬停态强制铺实体背景+极细边界线，根治开票台账等表右侧叠字；2）`.el-radio-group:has(.el-radio-button)` 收窄凹槽规则，解放普通单选 `<el-radio>`；3）清理残缺 `.board .el-tabs` 选择器、弹窗关闭键居中、全站 `[取消][主操作]` 底栏对齐与 `.ap-inset-mode` 无框内嵌表单 CSS；4）新建 4 个公共基座组件并扩充 `<ChIcon>` 至 45+ 枚 `1.65px` SVG。 | `probe-live-ui.mjs` 固定列实底 + 单选框干净门禁 PASS；classic 零污染。 |
| **B-02** | 待落地 | `AppleShellSidebar.vue`、`AppleToolHeader.vue`、`UserInfo.vue`、`ChannelAgentPanel.vue`、`AgentPendingForm.vue` | **PC 壳层与助手悬浮层精雕**：1）左栏 6 项主导航右侧加轻量等宽实时计数徽标；2）Apple 模式干掉卡通青绿兔子头像改石板/钴蓝首字母圆徽章，顶栏压薄至 44px 去重复前缀；3）**「记一笔 / 业务助手」抽屉改为 `position: fixed` 悬浮 Overlay 浮层**（日 `#F8F9FB` / 夜 `#151920`），彻底杜绝打开即挤压主画布致文字裁断；4）内部卡片升级 `<ChInsetGroup>`。 | 实测打开助手后工作台 KPI 标题无截断；classic 原头像与侧栏不变。 |
| **B-03** | 待落地 | `dashboard/index.vue`、`TodoRowActionDock.vue`、`DashboardChasePreviewDrawer.vue`、`FinanceInstructionPool.vue`、`FocusCard.vue`、`CommandPalette.vue`、`ClueAdoptDialog.vue`、`TodoSettingsDrawer.vue` | **工作台 `1A` 像素级精修 + 关联 6 个弹窗/抽屉重塑**：1）页内 3 处筛选全换 `<ChSegmented>` 消灭激活态打架；2）左栏待办按风险类别收进独立 `13px` 圆角微分组盒（组头圆点 + `全选本组` + 文字轴内缩 `0.5px` 切线 + 悬停带图标胶囊三联动作坞）；3）右栏「催办」换丝绒淡蓝胶囊、底部通栏描边复制按钮；4）下辖 6 个弹窗/抽屉实改 `<ChInsetGroup>` 模板。 | 日/夜 `--extra` 定向双采图对照 `ref-1a` 无瑕疵；不露私账。 |
| **B-04** | 待落地 | `project/board.vue`、`ProjectQuickPeekDrawer.vue`、`project/detail.vue`、`project/detail/*.vue`（15 子面板 + `PlanCollectionDrawer`） | **项目看板 `1B` + 速览 + 一页详情顶栏与 15 子面板精雕**：1）看板筛选收成单行带前置线性图标胶囊、项目列压紧 2 行、速览换装 `<ChInsetGroup>` 与细进度条；2）`detail.vue` 顶栏改为上下两层，项目名独占宽栏禁折孤字、右侧单排操作；3）15 子面板全清 `:stripe`、统一 `<ChInsetGroup>` / `<ChBadge>` / `<ChEmpty>`。 | 跨单 `DELIVERY_ONLY` 脱敏不变；看板与详情日/夜 PASS。 |
| **B-05** | 待落地 | `finance/index.vue`、`FinanceInstructionPeek.vue`、`receivableledger/index.vue`、`invoice/index.vue`、`payable/index.vue`、`contractarchive/index.vue`、`ledger/index.vue`、`accounts/index.vue` | **财务中心 4 大子页全重做 + 渠道账本精修**：1）`invoice` / `payable` / `contractarchive` 彻底去除 `:stripe` 与老搜索卡，重塑为指标横梁 + `<ChSegmented>` 工具栏 + 实底无叠字表格 + `<ChBadge>`；2）`receivableledger` 全切 `<ChSegmented>`；3）`ledger/index.vue` 修掉选中行脏底、明细行补微刻度、右栏联系人/底线改操作分组卡。 | `07b-finance-invoice` 零叠字；`canSecret` 私账边界严守。 |
| **B-06** | 待落地 | `reviewboard/index.vue`、`ReviewDrillDrawer.vue`、`projectrisk/index.vue`、`settings/index.vue`、`aiprovider/index.vue`、`datacheck/index.vue`、`importbackup/index.vue`、`milestonetemplate/index.vue`、`membercost/index.vue`、`devrunlog/index.vue` | **复盘 / 风险 / 设置中心 6 子页统合重塑**：1）复盘顶栏 5 KPI 补图标微轨、右栏「你的复盘」收进 `<ChInsetGroup>` 切线书写盒 + `ReviewDrillDrawer` 表格重做；2）风险页切 `<ChSegmented>` + `<ChBadge>` + 夜间矩阵降饱和；3）`aiprovider` 去除高饱和彩球与大块红底告警条，改单色徽章与 `2px` 语义边条，配置抽屉与其余 5 设置子页日夜收口。 | 设置 6 子页 + 复盘 + 风险日/夜全过审；商务主管不露私账。 |
| **B-07** | 待落地 | 已有 `.ap-form-group` 的全部 33 个弹窗/抽屉/表单（完整清单见图纸 §B-07） | **33 个核心弹窗抽屉升级真无框内嵌 `ref-1b` 质感 + 底栏统一**：全部改用 `<ChInsetGroup>` + `<ChInsetRow>` + `.ap-inset-mode`（去内层输入框白边框，左 `1.65px` 图标、右对齐输入、行间内缩 `0.5px` 切线）；修「开票金额」占位裁断与单选框灰块；全站 33 个抽屉弹窗底栏强制统一 `[取消] [主操作]` 顺序。 | 抽取重点 6 弹窗日/夜 `--extra` 实测，X 光 `分组盒 > 0`。 |
| **B-08** | 待落地 | 未改造的 62 个弹窗/抽屉/表单全清零（含 `ledger/index.vue`「登记还款」等，完整清单见图纸 §B-08） | **全站剩余 62 个弹窗抽屉模板级清零重塑**：逐一实改 `ledger`「登记还款」弹窗、`CollectionLogDialog`、`CollectionPackDrawer`、`MissingPriceDrawer`、`PartyDetailDrawer`、`PartyContactProfileDrawer`、`ProjectForm`、`AcceptanceConfirmDialog`、`MilestoneProgressDrawer`、`QuoteForm`、`SolutionForm`、`RequirementForm`、`ContractStatusDialog`、`ShareLinkDialog`、`TaskRiskDialog`、`DevRepositoryDrawer` 等全部模板 `<ChInsetGroup>`，严禁 CSS 假换皮。 | `ledger`「登记还款」等重点抽查日/夜 `--extra` 通过，`分组盒 > 0`。 |
| **B-09** | 待落地 | 全站剩余 `:stripe` 页面与 `<el-tag>` 边缘页（全部传统台账 70+ 页，清单见图纸 §B-09） | **全站传统台账与边缘子页一致化收口**：清零全部剩余 `.vue` 上的 `:stripe="true"` / `stripe`，将老旧方角 `<el-tag>` 统一升级为 `<ChBadge>` 或轻胶囊，收紧 `30px` 工具栏、`0.5px` 表格呼吸感与夜间三阶适配，保障「传统台账与系统菜单」每一子页质感统一。 | 全仓 `views/channel` 零 `:stripe` 残留，classic 模式不受损。 |
| **B-10** | 待落地 | `ChannelMobileBootstrapService.java`、`web-admin/public/m/index.html`（底座/导航） | **移动端 `/m/` 重建第一步：信息架构、底栏入口纠偏与 0.5px 双模底座**：1）修 `loadBootstrap()` 漏读 `extraTabs` Bug，在 `ChannelMobileBootstrapService` 将老板/多角色底栏按 `ref-1a` 落定为 **`今日 / 项目 / 随手记 / 核账`** 4 枚线性图标悬浮胶囊底栏；2）`#lensBar` 严格限 `state.tab === 'home'` 显示，切页立刻隐去不穿帮；3）全局统一 `0.5px` 线宽、严禁 `0元` 标红、`>=16px` 输入防缩放、安全区兜底；不动 `/m/classic.html`。 | `MOBILE_JS_OK` + `check-channel-services.sh` + `--strict-mobile`。 |
| **B-11** | 待落地 | `web-admin/public/m/index.html`（「今日」首屏重构） | **移动端 `/m/` 重建第二步：「今日」首屏推倒重排（`13,079px` → `<= 2200px` 零嵌套卡）**：1）拆掉 5 张嵌套欠款白卡、0 元合同卡、上周对比与 71 条长瀑布；2）顶部放 1 张 `ref-1a` 聚合资金总卡（140px 高，点击拉起渠道欠款明细半屏抽屉）；3）`优先跟办` 默认前 5 条 + `展开其余 N 条`，洗掉 `（Excel 导入）`/`XLS-INV-...` 机读前缀，落出 `ref-1a` 两段卡 + `0.5px` 微时钟胶囊 + 等宽双键线性图标栏。 | `--strict-mobile`：首页高度 `<= 2200px`、嵌套卡 `0`、机读前缀 `0`。 |
| **B-12** | 待落地 | `web-admin/public/m/index.html`（「项目」Tab + `renderOpportunity` 详情） | **移动端 `/m/` 重建第三步：「项目列表」与「项目一屏详情」按 `ref-1b` 重构**：1）独立 `项目` 列表页含阶段快筛与微进度环项目卡；2）重写 `renderOpportunity`：顶栏 `< 项目列表` + `1 / 93 >` 快切、双微标抬头、**唯一 `0.5px` 双格合同/未收卡 + 底价 `去补齐 ›`（删底部重复 `金额明细` 表）**、独立拨号卡、带微标里程碑盒、固定安全区底栏 `[记跟进 \| 催收/报账]`。 | 手机详情日/夜截屏对比 `ref-1b` 通过；`DELIVERY_ONLY` 脱敏严守。 |
| **B-13** | 待落地 | `web-admin/public/m/index.html`（「随手记/助手」「核账」与 iOS 半屏抽屉） | **移动端 `/m/` 重建第四步：「随手记」「核账」与全套 iOS Detent Bottom Sheet 重构**：1）`随手记` 对齐 `ref-1a` 右屏（无 `//` 拖拽角、内嵌关联项目微标与重新拆解、待确认分组卡、通栏主按钮 `一键确认写入主账本`），删 6 颗亮蓝小药丸；2）`核账` 聚合待开票/未收/欠款/待拍板；3）清掉所有 `alert()` 与突兀黑 toast，全站弹层统一 `22px` 顶角 + `36×4px` 抓手条 + 顶栏 `完成` + 内嵌白盒。 | `MOBILE_JS_OK` + `--strict-mobile`；/m/ 全 4 Tab + 详情 + 弹层双态过审。 |
| **B-14** | 待落地 | 全站 PC + 全弹窗 + `/m/` + 经典老版 | **八期全站三态像素级终极总巡检（Apple 日 / Apple 夜 / 经典老版日夜）**：实跑 `probe-live-ui.mjs --strict-all`、`check-edition-switch.mjs`、`check-channel-services.sh` 及定向重点页/弹窗全采图；全站零固定列叠字、零单选误伤、零气泡、95 弹窗 `分组盒 > 0`、`/m/` 全达标、老版零污染，经 `@chief-critic`（`zai-glm-5-3`）总审 `PASS` 收官。 | `--strict-all` 全绿 + `zai-glm-5-3` 总审 `PASS`。 |
