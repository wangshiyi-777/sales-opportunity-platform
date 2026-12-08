# 核心页面交互与智能体验跃迁施工队列表（Epic Queue for Flash Model）

> **给执行模型的硬指令**：
> 你是 `deepseek-v4-1-flash` 模型——不要把算力浪费在空想琐碎小补丁上！每一轮请直接从下表按顺序认领 **第 1 个状态为 `待落地` 的重磅课题（Epic）**，先调 `exa_web_search_exa` 搜一下该交互细节的现代最佳实践，然后严格按表中指明的目标文件、交互规格与权限边界一次性做透（每轮完成 1 个 Epic，完成后把状态改为 `✅ 已落地 (commit号)`）。
> 当本表 20 个 Epic 全部落地后，先用 `exa_web_search_exa` 调研 Linear / Attio / Stripe / Ramp 最新交互，按同样颗粒度在本表末尾续写 `E-21 ~ E-35` 再继续推进！

---

## 待攻克重磅课题队列（按序逐一吃透，每轮 1 个）

| 编号 | 状态 | 主战场文件 | 重磅交互/智能改造规格（必须完整做透，禁止缩水成一句文字！） | 权限与边界铁律 |
| :--- | :--- | :--- | :--- | :--- |
| **E-01** | 待落地 | `web-admin/src/views/channel/components/GlobalSearch.vue`、`ToolHeader.vue` | **顶栏 `Cmd+K / Ctrl+K` 升级为「超级命令动作台（Command Palette）」**：无搜索词时展示按角色能力过滤的快捷命令列表（如：新建商机、打开记一笔抽屉、跳到「已定待补合同」、跳到「逾期未收」、复制本周催款清单、切换亮暗主题）；输入关键字时上半区出快捷动作匹配、下半区出商机/客户/合同实时搜索结果；全程支持 `↑/↓` 选行、`Enter` 执行、`Esc` 关闭，并在顶栏搜索框旁标出 `⌘K` 键盘徽标。 | 动作项必须严格按 `useChannelPerm` 过滤（如无 `channel:opportunity:create` 不出新建商机；无 `channel:debt:query` 不出欠款类命令）。 |
| **E-02** | 待落地 | `web-admin/src/views/channel/project/board.vue` + 后端快捷更新接口 | **项目主看板「行内原位直改（Inline Edit）下一步动作 & 计划跟进日」**：对 `row.canWriteCommercial === true` 的行，鼠标悬停「下一步 / 计划跟进」单元格浮现细铅笔提示，点击直接在单元格内切换为紧凑输入框 + 快捷日期胶囊（明天 / 3天后 / 下周一 / 自选日期），`Enter` 或失焦即调轻量接口保存并更新本行（同时自动记一条跟进留痕），彻底消灭为了改一句话点开大抽屉的繁琐操作！ | 后端接口必须校验 `requireOpportunity(id, true)`；`canWriteCommercial !== true`（如跨单 `DELIVERY_ONLY` 兼职）只读不出现编辑态。 |
| **E-03** | 待落地 | `web-admin/src/views/channel/project/board.vue` + 新建 `ProjectQuickPeekDrawer.vue` | **项目主看板「右侧紧凑速览分栏（Split-Peek）+ 键盘 `J/K` 秒切单」**：在列表行增加一键速览（或单击行空白处打开右侧 460px 无遮罩速览抽屉，点击项目名仍可进整页详情），速览内一屏展示：阶段进度条、关键金额、最近 3 条跟进、未完成待办与快捷「记一句跟进」输入框；当速览打开时按键盘 `J / ↓` 或 `K / ↑` 立即切换列表下一单/上一单，保留列表筛选与滚动条不丢失！ | 速览内金额与渠道名严格走后端脱敏结果（`DELIVERY_ONLY` 不显渠道名与价格，纯交付隐藏记商务跟进框）。 |
| **E-04** | 待落地 | `web-admin/src/views/channel/project/board.vue` | **项目看板「合同—开票—实收 三段比例微刻度条（Micro-Bar）」**：重构列表金额列展示，在等宽右对齐金额下方内嵌一条 5px 高、极简克制的三段比例条（底槽为本方合同额、中层浅蓝为已开票占比、顶层主色 `#2F6BDE` 为已实收占比；若存在逾期未收则在右侧标醒目警示色段），悬停浮现精确到元的差额明细 Tooltip，让老板扫一眼全表立刻定位「开票没回款」和「签了没开票」的单子！ | 仅 `canContract` 且本行未脱敏（`row.contractAmount != null`）时渲染刻度条；`NULL` 金额显示 `—` 绝不当 `0` 画空条。 |
| **E-05** | 待落地 | `web-admin/src/views/channel/dashboard/index.vue` | **工作台待办「行尾悬停原地办结坞（顺延 / 1句话完成 / 复制催办）」**：重构工作台「近期要处理的事」列表行交互——鼠标移入或聚焦某行时，行尾平滑浮现三联快捷动作：①「顺延」下拉（1天 / 3天 / 下周一，调静默/顺延接口后本行平滑移除并可撤销）；②「完成」行内弹出单行回执框回车即销项；③对逾期回款/开票未收类待办直接点「催办话术」弹出/复制微信催款文！ | 顺延与完成必须校验当前用户对该事项的操作权；无合同权限角色不出现催款话术按钮。 |
| **E-06** | 待落地 | `web-admin/src/views/channel/dashboard/index.vue` | **工作台待办「多选批量闪电操作坞（Floating Batch Bar）」**：待办列表支持复选框多选与按当前风险分类一键全选；当选中 `≥ 1` 项时，屏幕底部居中浮现白底细边框操作条（方案 A 风格，无重阴影）：显示「已选 N 项 · 合计涉及金额 X 万」，支持「批量顺延 3 天」「批量顺延至下周一」「一键合并复制微信催办清单（按渠道自动归组排版）」！ | 合并复制金额时仅纳入当前角色有权查看的金额字段，零 Emoji。 |
| **E-07** | 待落地 | `web-admin/src/views/channel/project/detail.vue`、`OpportunityDetailDrawer.vue` | **项目详情页「全页任意位置拖入文件智能拆卡浮层（Global Dropzone）」**：在项目详情页监听文件拖入（`dragenter / dragover / drop`），拖入文件时页面覆盖克制的虚线引导浮层「松手自动读取文件并拆解为本项目待确认记录（支持合同 Word/PDF、Excel、聊天记录、图片）」；松手后自动上传 → 调 `/channel/inbox/extract` 与 `InboxApi.submit` 预关联当前 `opportunityId`，并直接在右侧打开待确认卡片供用户一键核对入库！ | 仅拥有 `channel:inbox:create` 权限的角色激活拖拽浮层；写账本必须经卡片人工点「确认入库」。 |
| **E-08** | 待落地 | `web-admin/src/views/channel/contract/ContractForm.vue` + 后端联动 | **录本方合同时「一键按付款比例自动排多期应收计划」**：新增/编辑本方合同（`kind='own'`）时，若尚未建应收计划，表单内提供「同步生成回款分期」快捷模板胶囊（`3-4-3 首款/初验/终验`、`5-5 首尾款`、`3-6-1 含质保金`、`100% 一次性`），点选后自动在表单下方列出可微调的各期金额（自动用 `BigDecimal` 减法兜底尾差保证总和 100% 严丝合缝）与触发类型，保存合同时一并落库！ | 仅新建或无存量应收计划时展示模板；校验各期之和等于合同有效额；全部走后端事务落库。 |
| **E-09** | 待落地 | `web-admin/src/views/channel/project/detail/ProjectReceivablePanel.vue` | **项目详情「收款面板」升级为「期次全链路状态流 + 单期一键催办/报到账」**：为每一期应收计划增加直观状态胶囊（未触发 / 待开票 / 已开票待收 / 逾期 X 天 / 已收齐）与已收进度微条；未收齐期次行尾直接集成「催办话术（复用 `ReceivableLedgerChaseDrawer`）」「通知财务开票」「请财务查账」一键入口，商务不用离开详情页就能走完整个催收闭环！ | 按钮严格绑定本单商务权限与 `channel:invoice:create` / 指令发起权；跨单 `DELIVERY_ONLY` 整面板不可见。 |
| **E-10** | 待落地 | 后端新增渠道体质聚合接口 + `OpportunityForm.vue` + `project/detail.vue` | **渠道「历史合作体质」客观暗记条**：新建/编辑商机选定主渠道后（以及在项目详情顶栏渠道名旁），自动拉取并展示一行极简客观事实标签：`历史合作 N 单 · 赢单后平均 X 天补签合同 · 开票后平均 Y 天回款`（若当前用户具备 `channel:debt:query`，额外追加 `· 当前累计还欠 Z 万`），帮商务和老板在谈单报价那一秒心里有底！ | 必须严格按 `businessGuard.visibility` 或授权聚合；`channel:debt:query` 缺失时后端物理不返回累计还欠字段！ |
| **E-11** | 待落地 | `web-admin/src/views/channel/project/detail/ProjectDeliveryItemPanel.vue` | **交付事项池「四态分组视图切换 + 行内极速指派与一键流转」**：提供「列表视图 / 按状态分组（待办·处理中·待验证·超范围待拍板）」一键切换；PM/总控可直接在行内点击责任人或截止日原位修改保存；被指派的实施/研发在自己的行尾直接点主动作按钮一键流转状态并弹出轻量验证说明，超范围锁死项醒目标红提示原因！ | 严格区分派单权（`channel:delivery-item:create`）与本人流转权（`channel:delivery-item:update-status` + 本人校验）。 |
| **E-12** | 待落地 | `web-admin/src/views/channel/finance/index.vue`、`FinanceInstructionPool.vue` | **财务中心「待办角标导航 + 查账指令自动高亮最佳匹配应收期次」**：财务容器页左侧子导航实时显示「待处理开票/查账指令数」「待补票号数」角标；财务点处理「请查到账」指令时，自动按合同与报称金额排序并高亮最匹配的未收清期次（标出「金额完全吻合」或差额提示），一键确认到账并完成核销！ | 严格校验 `channel:receipt:confirm` / `channel:invoice:create` 及幂等键 `generateUUID()`。 |
| **E-13** | 待落地 | `web-admin/src/views/channel/accounts/index.vue`、`debt/index.vue` | **渠道欠款页「账龄三段热力比例条 + 一键生成微信对账核对单」**：按渠道展示欠款构成（30天内 / 31-90天 / 90天以上）紧凑分段条；任意渠道行点「复制对账单」，自动按项目生成干净对齐的纯文本对账清单（项目名、约定价/本方合同、已收、差额、上次承诺），老板一键粘贴发给渠道负责人对账！ | 严格限定 `channel:debt:query` 与 `channel:finance:secret` 权限。 |
| **E-14** | 待落地 | `web-admin/src/views/channel/project/ProjectSetupWizardDrawer.vue` + 后端接口 | **立项派单向导「一键从已确认方案/报价清单导入交付范围基线与标准里程碑」**：打开立项向导时自动检测该商机下最新已确认（或最新）方案明细，支持勾选模块一键导入为 `channel_project_scope` 交付范围基线（后续自动联动范围门禁！），并提供「标准初验+终验里程碑」一键预填！ | 校验 `channel:project:assign` / `channel:project:create` 权限，防重复导入。 |
| **E-15** | 待落地 | `web-admin/public/m/index.html` | **移动端 `/m/` 首页「大拇指极速待办卡 + 分类快筛胶囊 + 一键复制催款话术」**：在手机端首页待办区顶部加紧凑横向滚动筛选胶囊（全部 / 逾期催款 / 待补合同 / 交付临期）；每张待办卡底部直接给干脆利落的单手操作栏（原地展开 1 行输入框完成销项、一键顺延、逾期款一键复制微信催办文案）！ | 严格适配 `/m/` 亮暗色变量、输入框字号 `≥16px`（防 iOS 自动放大）、防连点幂等，跑过 `MOBILE_JS_OK`。 |
| **E-16** | 待落地 | `web-admin/public/m/index.html` | **移动端 `/m/` 项目详情「一屏作战沙盘重构」**：重排手机端商机详情视觉层次——顶部四格阶段胶囊条 + 关键金额双列栅格（按单脱敏）+ 最终客户一键拨号卡（仅 `capCustomerContact`）+ 里程碑进度与拍照直传验收单 + 时间轴跟进流，消除杂乱堆砌！ | 严格遵守 `DELIVERY_ONLY` 跨单脱敏，零 Emoji，跑过 `MOBILE_JS_OK`。 |
| **E-17** | 待落地 | `web-admin/src/views/channel/reviewboard/index.vue` | **复盘页「全卡片与渠道行点击下钻抽屉（Drill-down Inspector）」**：点击顶栏「签约 / 回款 / 新增·丢单」任意数字卡片或下方按渠道表任意一行，右侧滑出下钻明细抽屉列出组成该数字的每一笔具体合同/到账/商机（可继续点击直达项目详情），解决「看到汇总数对不上却没法当场查明细」的痛点！ | 商务主管（无 `channel:debt:query`）下钻抽屉内严格隐藏电信还款与私账欠款列。 |
| **E-18** | 待落地 | `web-admin/src/views/channel/project/detail.vue` | **项目一页详情「顶栏上下文快切导航 + 缺漏底价/起算日原位点击即补」**：升级详情页顶栏——显示当前处于列表第 `i/N` 单，支持 `Alt+← / Alt+→` 快捷键切上下单（悬停按钮预览上下单名称）；顶栏金额卡若缺约定价/成本价或欠款起算日，直接在卡片数字位置显示可点击的蓝色「去补齐」微按钮原地唤起补录框，并清理旧冗余横幅！ | 补底价入口仅 `canSecret` 可见；跨单协助单隐藏全部商务金额卡。 |
| **E-19** | 待落地 | `web-admin/src/views/channel/components/agent/ChannelAgentInboxPanel.vue` + 后端采纳修正 | **顶栏「待确认收件」面板全面升级（顶部拖拽速记框 + 卡片原位改字改金额 + 批量全部入库）**：补齐收件面板顶部速记输入与传附件区（让无 AI 对话权的实施/研发也能在 PC 直接记一笔）；拆出的候选卡片支持直接点击原位修改标题、类型和金额；已关联项目的收件支持底部「一键全部确认入库」；同步确保实施/研发采纳跟进或交付卡内层零 403！ | 严格核对 `channel:inbox:create / adopt / ignore` 及内外层鉴权一致。 |
| **E-20** | 待落地 | `web-admin/src/views/channel/project/board.vue` | **项目主看板「高频作战预设胶囊栏 + 键盘快捷键导览」**：在看板搜索栏旁提供一键作战预设（`只看我负责`、`逾期待催收`、`超 14 天未跟进`、`大额重点单`），带实时匹配条数并持久化到 `localStorage`；支持按 `/` 键聚焦搜索、`N` 键新建商机、`?` 键弹出紧凑键盘快捷键速查浮层！ | 逾期未收等财务类预设胶囊对纯交付（`!canContract && !canPresales`）自动隐藏。 |

---

## 第二阶段：五期大师级质感精修与断舍离队列（P-01 ~ P-08，必读 `docs/product/五期大师级质感精修与断舍离施工图纸.md` 逐行照图施工！）

> **严格要求**：执行以下 `P-XX` 课题时，**必须先打开 `docs/product/五期大师级质感精修与断舍离施工图纸.md` 阅读对应章节的【必删旧冗余】与【重构结构/精确 CSS】**！绝不允许只加新元素而不删旧重复按钮/旧斑马纹！每完成 1 个立刻跑通门禁并执行 `bash deploy/deploy-live.sh` 上线！

| 编号 | 状态 | 主战场文件 | 大师级断舍离与质感精修规格（详见《五期大师级质感精修与断舍离施工图纸.md》） | 权限与验收红线 |
| :--- | :--- | :--- | :--- | :--- |
| **P-01** | 待落地 | `web-admin/src/styles/channel-tokens.css` + 6 张核心业务表 | **全站核心表格「去老式 ERP 斑马纹 · Linear 级呼吸感皮肤」统一升级**：按图纸 §P-01 移除 `board.vue`、`receivableledger`、`reviewboard`、`ProjectReceivablePanel`、`ProjectDeliveryItemPanel`、`debt/ledger` 上的 `:stripe="true"` / `stripe`；在 `channel-tokens.css` 落地 `.ch-table` 干净高呼吸感样式（弱化 12px 表头、11px 行距、速览选中行左侧 3px 主色竖线替代丑下划线）。 | 亮色与 `html.dark` 暗色模式均须走 `var(--ch-*)` 变量，严禁写死白底。 |
| **P-02** | 待落地 | `web-admin/src/views/channel/dashboard/index.vue`、`TodoRowActionDock.vue` | **工作台待办行大断舍离：清掉双套重复按钮与圣诞树碎标签**：按图纸 §P-02 **彻底删除** `.todo__row` 行尾原有的 3 个常驻旧按钮（`去处理 / 看项目 / 催办`）与「风险 XX 分」胶囊；将每行重构为极简三段「左超期天数 + 中双层（主标题 / `·` 分隔浅灰副信息） + 右默认显示等宽金额、鼠标悬停原地切换为唯一动作坞（含去处理/顺延/完成/催办）」。 | 零重复按钮、鼠标移入移出零排版抖动，动作权限校验与原逻辑 100% 一致。 |
| **P-03** | 待落地 | `web-admin/src/views/channel/dashboard/index.vue` | **工作台首屏瘦身归并：右栏双催款面板二合一 + 顶栏 KPI 指标带像素级对齐**：按图纸 §P-03 将右栏高度重叠的「这周要催的钱」与「我这边逾期/开票未收」合并为唯一一块《待催回款》面板（总控带 `本周必催 | 逾期合同` 胶囊快切，商务直接看本人逾期 Top 5）；统一 `.ask` KPI 卡 `26px` 等宽大字与单行精简副文案。 | 严守 `channel:debt:query` 私账隔离：非总控绝不请求或露出渠道承诺私账。 |
| **P-04** | 待落地 | `web-admin/src/views/channel/project/board.vue`、`ContractMicroBar.vue` | **项目看板「主从分栏自适应收列（解决 8 列表格挤压变形）+ 窄屏抽屉兜底 + 在谈页签预计刻度」**：按图纸 §P-04，当右侧 `ProjectQuickPeekDrawer` 打开（`isSplitOpen`）时，左表自动隐藏 5 个次要列、收敛为极简清爽的 **3 列目录（项目 + 阶段 + 合同/已收刻度）**，右侧 440px `sticky` 一屏独立滚动；`<1100px` 窄屏改用 `el-drawer` 滑出而非 `display: none`；`ContractMicroBar` 对未签合同但有预算/约定价的行展示极淡预计槽。 | 跨单 `DELIVERY_ONLY` 在收列态与预计槽下依然严格隐藏预算/约定价。 |
| **P-05** | 待落地 | `web-admin/src/views/channel/project/board.vue` | **项目看板顶栏与筛选区「Linear 一体化极简工具栏重塑」**：按图纸 §P-05 删掉 `再筛：` 累赘文字与底部 `.board-note` 两行灰字说明；将阶段分类页签升级为底边高亮指示线（Underline Tabs）并与右上角「新建项目」合为紧凑顶栏（省出 44px 首屏高度）；第二行所有筛选胶囊、下拉、搜索框与右侧 `?` 快捷键图标统一锁死 `30px` 高、`6px` 圆角。 | 各角色可见分类页签与过滤胶囊权限保持不变。 |
| **P-06** | 待落地 | `web-admin/src/views/channel/project/detail.vue`、`OpportunityDetailDrawer.vue` | **项目一页详情「抬头总览卡一体化 + 拖拽拆卡显性化入口」**：按图纸 §P-06 删掉中间生硬的 `<el-divider />`，将内嵌详情的「记跟进 / 登记到账 / 更多」上移合并至 `detail.vue` 顶栏右侧，并新增虚线轻胶囊 `+ 拖入或点选合同/水单拆卡`（点击可选文件上传拆卡，拖拽唤醒全页浮层）；顶部金额卡改为竖线分隔的统一等宽指标条。 | 拆卡按钮仅 `channel:inbox:create` 可见；补底价按钮仅 `canSecret` 可见。 |
| **P-07** | 待落地 | `web-admin/src/views/channel/receivableledger/index.vue`、`accounts/index.vue` | **财务对账与渠道账本「微刻度条与可点击指标带视觉大一统」**：按图纸 §P-07 将回款台账行内臃肿的 `<el-progress>` 统一替换为 5px `<ContractMicroBar>`；顶部汇总升级为可点击原地过滤的统一等宽指标带（激活态底边 2px 主色线）。 | 严格遵守财务与渠道名录权限边界。 |
| **P-08** | 待落地 | `web-admin/public/m/index.html` | **移动端 `/m/`「卡片两段式呼吸感精修与暗色模式零白块收口」**：按图纸 §P-08 清理 `/m/` 中残留的写死浅色背景；将首页待办卡统一为「上标题+右等宽金额 / 下超期标签+34px等高三键操作栏」两段式清爽结构，消除拥挤小字堆叠。 | 实跑通过 `MOBILE_JS_OK`，输入框字号 `≥16px`。 |

---

## 第三阶段：六期首页紧急大清场与全站去肿手术（R-01 ~ R-02，必读 `docs/product/六期首页大清场与全站去肿手术图纸.md` 严格执行！）

| 编号 | 状态 | 主战场文件 | 紧急断舍离与版式修复规格（详见《六期首页大清场与全站去肿手术图纸.md》） | 权限与停机红线 |
| :--- | :--- | :--- | :--- | :--- |
| **R-01** | 待落地 | `web-admin/src/views/channel/dashboard/index.vue` | **首页紧急大清场与残缺注释车祸救治**：1）删除第 291 行残缺 HTML 注释裸露出的竖排乱码及第 1917 行损坏 CSS；2）彻底移除顶上堆叠的 6 层重复横幅（`DashTopCalls`、`DashWeekThreeQuestions`、`DashDataCheckCards`、`DashPromiseTrend`、`DashMorningBrief`、`DashTodayLine`、`.record-bar`）及右栏空洞的 `未来3个月要收的钱`，回归黄金三段；3）删掉待办头 `排序` 串，分组改为「钱与合同优先、商机停滞沉底默认限 5 条」；4）修复右栏 `.money-row__right` 为水平基线对齐。 | 上线前必过残缺注释扫描门禁。 |
| **R-02** | 待落地 | `web-admin/src/views/channel/project/board.vue`、`finance/index.vue` | **项目看板与财务中心顶栏去肿收口**：1）将 `board.vue` 3 行顶栏压回 2 行；2）移除 `finance/index.vue` 头顶占半屏的 `<FinanceQueueBoard>` 大卡片块；3）执行 `bash deploy/deploy-live.sh --all` 部署上线，完成后全队列收官停机（**严禁自行续写任何新模块**）！ | 队列无 `待落地` 后立即输出 `Remaining: nothing` 停机！ |
