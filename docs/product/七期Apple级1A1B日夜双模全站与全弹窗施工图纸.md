# 七期 · Apple 级 `1A + 1B`（日/夜双模）全站壳层、全页面、全弹窗与移动端 `/m/` 正式施工总图纸

> **定稿基准视觉参考图（已存入 `docs/product/design-refs/`，供 `@visual-eye` 真机看图逐像素比对验收）**：
> - 日间工作台与移动端双屏：`docs/product/design-refs/ref-1a-day.png`
> - 夜间工作台与移动端双屏：`docs/product/design-refs/ref-1a-night.png`
> - 日间看板微环标签、分组圆角弹出窗与移动端详情/半屏抽屉：`docs/product/design-refs/ref-1b-day.png`
> - 夜间看板微环标签、分组圆角弹出窗与移动端详情/半屏抽屉：`docs/product/design-refs/ref-1b-night.png`

---

## 一、三大不可违背的工程总纲

1. **全站 + 全弹出框无死角覆盖**：
   - 严禁只改首页或看板！整套系统的 **全局壳层（左栏/顶栏）、6 大核心主页面、全部二级子页签、全部 60+ 个弹窗/抽屉表单（`Dialog.vue` / `Drawer.vue` / `FormDrawer.vue` / 原生 `el-dialog` & `el-drawer`）、以及移动端 `/m/` 全部页面与底部半屏弹层** 必须 100% 升级为 `1A + 1B` 日/夜双模标准。
2. **双保险「保留老版入口」（一票否决硬约束）**：
   - **PC 端双保留**：
     1) **一键切换经典老版视图**：通过 `useUiEdition.ts` 在 `<html data-ui-edition="apple" | "classic">` 上挂载模式（`localStorage` 键 `CHANNEL_UI_EDITION`，默认 `'apple'`）。所有新版全局样式包裹在 `html[data-ui-edition="apple"]` 下；在顶栏 `ToolHeader.vue` 右侧显性放置 **`经典老版` / `新版视图`** 切换胶囊（及日/夜太阳月亮图标按钮），用户点击「经典老版」即可零刷新切回原经典深蓝侧栏、原菜单树与原版表格框线样式！
     2) **保留老版全量台账与后台菜单入口**：在 `apple` 新版极简 6 项带图标侧栏底部，固定保留 **`传统台账与系统菜单`** 折叠抽屉/展开项，点开即可访问原 `台账明细`（20+ 张子表）、`系统管理`、`研发空间` 全部菜单，**严禁删除任何既有路由或隐藏老入口导致找不到旧表**！
   - **移动端 `/m/` 老版完整保留**：
     1) 动手改 `web-admin/public/m/index.html` 前，先将现网稳定版完整备份为 **`web-admin/public/m/classic.html`**（并在 `classic.html` 顶栏加一枚轻巧的 `切换新版 ›` 链接跳回 `/m/`）；
     2) 在新版 `/m/index.html` 顶栏右上角固定提供 **`日/夜` 月亮切换键 + `老版` 胶囊入口**（点击直达 `/m/classic.html`）。
3. **业务与权限底线零退化**：
   - 严守 `AGENTS.md`：7 角色权限并集、跨单 `DELIVERY_ONLY` 严格脱敏、只用库里真实权限码、幂等键用 `generateUUID()`、零 Emoji、零花哨渐变背景、不碰 `backend/sales-module-bpm`。

---

## 二、`1A + 1B` 日/夜双模全局设计系统规范（CSS Tokens & 几何法则）

### 2.1 日间（`:root`）与夜间（`html.dark`）精确色彩与光学抬升令牌

夜间模式严禁使用死黑 `#000000` 撞刺眼 `#FFFFFF` 纯白字，必须采用 **Apple 三阶亮度光学抬升（底暗 → 舞台微亮 → 分组卡片再提亮 4% + `0.5px` 玻璃微光切线）**：

```css
html[data-ui-edition="apple"] {
  /* 黄金中西混排字体栈：数字/英文走 SF Pro / Inter 几何等宽，中文走苹方 450/500 中黑（告别粗蠢 700 黑体） */
  --ap-font-sans: "SF Pro Text", "Inter", -apple-system, BlinkMacSystemFont, "PingFang SC", "Hiragino Sans GB", sans-serif;
  --ap-font-num: "SF Pro Display", "Inter", -apple-system, "PingFang SC", sans-serif;

  /* 同心圆角阶梯 (Concentric Corner Radii) */
  --ap-r-stage: 15px;     /* 右侧内嵌主舞台画布 */
  --ap-r-dialog: 18px;    /* 居中模态弹窗 */
  --ap-r-group: 13px;     /* 列表分组盒 / 弹窗内嵌分组表单白盒 */
  --ap-r-ctrl: 9px;       /* 按钮 / 分段器外槽 / 搜索框 */
  --ap-r-knob: 7px;       /* 分段器内部滑块 */
  --ap-r-pill: 999px;     /* 细描边胶囊微标 */

  /* 日间 Cupertino 银雾石板色阶 */
  --ap-bg-shell: #F4F5F7;              /* 左侧栏与抽屉底舱 */
  --ap-bg-stage: #FFFFFF;              /* 主舞台画布 */
  --ap-bg-subtle: #F8F9FB;             /* 副栏/分组表头浅底 */
  --ap-bg-card: #FFFFFF;               /* 分组圆角白盒 */
  --ap-bg-hover: #F6F8FD;              /* 行悬停微亮 */
  --ap-bg-well: #ECEEF2;               /* 分段器凹槽 */
  --ap-bg-knob: #FFFFFF;               /* 分段器激活滑块 */

  --ap-ink-1: #171A21;                 /* 温润深石板主字 */
  --ap-ink-2: #4A5362;                 /* 清晰耐读二级灰蓝字（严禁发虚看不清） */
  --ap-ink-3: #7B8494;                 /* 三级辅助说明 */
  --ap-ink-4: #A0A8B6;                 /* 占位符 */

  /* 0.5px 精密切线 */
  --ap-line: rgba(23, 26, 33, 0.085);
  --ap-line-soft: rgba(23, 26, 33, 0.055);
  --ap-line-strong: rgba(23, 26, 33, 0.14);

  /* 低饱和高级语义色与微标丝绒底 */
  --ap-cobalt-btn: #1E5EFF;
  --ap-cobalt: #1E5EFF;
  --ap-cobalt-bg: #F0F5FF;
  --ap-cobalt-bd: rgba(30, 94, 255, 0.20);

  --ap-ruby: #C9333E;
  --ap-ruby-bg: #FDF3F4;
  --ap-ruby-bd: rgba(201, 51, 62, 0.20);

  --ap-amber: #B45D09;
  --ap-amber-bg: #FEF8F1;
  --ap-amber-bd: rgba(180, 93, 9, 0.20);

  --ap-emerald: #0E8A5F;
  --ap-emerald-bg: #F0FAF6;
  --ap-emerald-bd: rgba(14, 138, 95, 0.20);
}

html.dark[data-ui-edition="apple"] {
  /* 夜间 macOS Sequoia 三阶光学抬升 */
  --ap-bg-shell: #11141A;              /* 底舱最沉稳 */
  --ap-bg-stage: #171B22;              /* 舞台提亮一级 */
  --ap-bg-subtle: #151920;             /* 副栏/表头 */
  --ap-bg-card: #1D222B;               /* 分组盒再提亮一级（托出圆角层次） */
  --ap-bg-hover: #232936;              /* 悬停态 */
  --ap-bg-well: #0D0F14;               /* 内凹深槽 */
  --ap-bg-knob: #272D3A;               /* 激活滑块 */

  --ap-ink-1: #EEF1F6;                 /* 护眼银白主字 */
  --ap-ink-2: #9AA4B6;                 /* 冷钛灰二级字 */
  --ap-ink-3: #687387;                 /* 三级辅助字 */
  --ap-ink-4: #4D5668;

  --ap-line: rgba(255, 255, 255, 0.082);
  --ap-line-soft: rgba(255, 255, 255, 0.052);
  --ap-line-strong: rgba(255, 255, 255, 0.14);

  --ap-cobalt-btn: #2B66F6;
  --ap-cobalt: #6DA1FF;
  --ap-cobalt-bg: rgba(59, 123, 255, 0.14);
  --ap-cobalt-bd: rgba(109, 161, 255, 0.25);

  --ap-ruby: #F46A73;
  --ap-ruby-bg: rgba(244, 106, 115, 0.13);
  --ap-ruby-bd: rgba(244, 106, 115, 0.25);

  --ap-amber: #EEAA4B;
  --ap-amber-bg: rgba(238, 170, 75, 0.13);
  --ap-amber-bd: rgba(238, 170, 75, 0.25);

  --ap-emerald: #36C98E;
  --ap-emerald-bg: rgba(54, 201, 142, 0.13);
  --ap-emerald-bd: rgba(54, 201, 142, 0.25);
}
```

### 2.2 全站统一 `1.65px` 线性矢量图标规范（`ChIcon.vue`）

彻底解决「缺少图标或图标粗细不一」问题，内置统一 `stroke-width="1.65"` 圆端线性 SVG：
- **导航 6 主图标**：`grid`（工作台）、`folder`（项目）、`users`（渠道）、`wallet`（财务）、`bar-chart`（复盘）、`sliders`（设置）+ `archive`（老版全量台账折叠入口）；
- **操作与弹窗字段前置图标**：`search`、`inbox`、`plus`、`clock`（超期标签）、`calendar`（顺延/签约日）、`copy`（催款复制）、`check`（完成/保存）、`phone`（客户电话）、`building`（合作渠道）、`user`（联系人/负责人）、`file-text`（合同/单据）、`coin`（金额/到账）、`alert-circle`（缺漏/风险）、`sparkles`（智能拆单）、`sun` / `moon`（日夜切换）、`layers`（新老版本切换）；
- **微进度圆环 SVG（阶段标签专用）**：`ring-25`（在谈）、`ring-50`（已定待补合同）、`ring-75`（交付中/初验）、`ring-100`（已收齐/已结清）。

### 2.3 全站高级微标规范（`ChBadge.vue` + 全局 `.el-tag` 覆写）

彻底消灭直角粉底/黄底粗方块标签！统一为：
- `height: 22px; padding: 0 8.5px; border-radius: 999px; border: 0.5px solid ...; font-size: 11px; font-weight: 500; gap: 5px;`
- **超期/耗时签**：`ruby` 丝绒底 + `11.5px` `clock` 微时钟图标 + 等宽天数（如 `超 81 天`）；
- **项目阶段签**：语义色丝绒底 + `12px` 微进度圆环 SVG + 阶段名（如 `交付 · 初验完`、`已定待补合同`）；
- **状态提醒签**：`5.5px` 实心呼吸圆点 `.tag-dot` + 文字（如 `待补签`、`高敞口`、`已完成`）；
- 同时在 `apple-edition.scss` 中将全站存量 `.el-tag` 自动覆写为 `border-radius: 999px; border-width: 0.5px; font-weight: 500;` 的同色系丝绒胶囊，确保任何历史子表零丑方块残留！

### 2.4 全站弹出框与抽屉表单规范（Apple `Inset Grouped Form Sheet`）

彻底告别「白底上一长串单列直角输入框 + 头顶吓人大黄框」！全站所有新建/编辑/核销/配置表单弹窗与抽屉统一遵循：
1. **抽屉/弹窗底舱与分组盒层次**：抽屉容器背景设为 `var(--ap-bg-shell)`（日 `#F4F5F7` / 夜 `#13171E`），将关联表单项按业务含义归入 2～3 个 `.ap-form-group` 圆角白盒（日 `#FFFFFF` / 夜 `#1D222B`，`border-radius: 13px; border: 0.5px solid var(--ap-line)`）；
2. **盒内 `0.5px` 切线分格**：同一圆角盒内的上下字段用左侧内缩 `0.5px` 切线分隔，金额/日期/联系人等短字段在盒内采用 **双列或三格 `0.5px` 竖切线并排（`.ap-form-grid-2` / `.ap-form-grid-3`）**，带 `14px` 前置线性灰图标，一屏看完免滚屏；
3. **头部与粘性底栏**：右上角 `24×24px` 圆形柔和关闭键，底部固定微切线操作栏（左辅助提示/文件拖入说明，右「取消 + 带勾选图标主色按钮」）。

---

## 三、12 步全覆盖施工蓝图（`A-01` ~ `A-12`，确保每个页面与每个弹窗无一遗漏）

### `A-01`：全局 `1A+1B` 日/夜双模 Token、`useUiEdition` 新老版切换引擎、`ChIcon` 线性图标库与 `ChBadge` 胶囊微标基座
- **目标文件**：
  - 新建 `web-admin/src/hooks/web/useUiEdition.ts`（管理 `apple | classic` 模式切换，同步写 `<html data-ui-edition="...">`，默认 `'apple'`）
  - 新建 `web-admin/src/views/channel/components/ChIcon.vue`、`ChBadge.vue`
  - 新建 `web-admin/src/styles/apple-edition.scss` 并在 `web-admin/src/styles/index.scss` 引入，同步升级 `channel-tokens.css`
- **必做内容**：
  - 完整落地 §2.1 日/夜双模 CSS 变量、中西混排字体栈、全局 `.el-button`（`9px` 圆角、`500` 字重）、`.el-tag`（`999px` 丝绒细描边胶囊）、`.el-table`（`0.5px` 极细水平切线、无斑马纹、表头 `11.5px` 石板灰）、`.el-tabs` / 分段器凹槽滑块全局覆写（全部作用域限定在 `html[data-ui-edition="apple"]`，切 `classic` 立即无损回退老版！）。

### `A-02`：PC 全局壳层重塑（银雾/曜石无框带图标侧栏 + `15px` 同心圆角悬浮主舞台 + 顶栏日夜/老版开关 + 传统台账折叠入口）
- **目标文件**：`web-admin/src/layout/Layout.vue`、`layout/components/useRenderLayout.tsx`、`layout/components/ToolHeader.vue`、`layout/components/Menu/index.ts`、`views/channel/components/MergedTabsPage.vue`、`SideNavPage.vue`
- **必做内容**：
  1) `apple` 模式下，外框背景为 `--ap-bg-shell`，右侧主内容区包裹为 `margin: 8px 8px 8px 0; border-radius: 15px; border: 0.5px solid var(--ap-line); background: var(--ap-bg-stage)` 的一体圆角悬浮舞台；
  2) 左侧栏渲染 6 大核心带 `ChIcon` 线性图标与圆角浅钴蓝激活图标井的导航项（`工作台 / 项目 / 渠道 / 财务 / 复盘 / 设置`），**消除顶层多余的第二个重复「首页」**；
  3) **侧栏底部保留「传统台账与系统后台」可展开抽屉/菜单面板**（完整通达 `台账明细`、`系统管理`、`研发空间` 全部子路由，零菜单丢失）+ 当前用户身份微卡；
  4) `ToolHeader.vue` 右侧配齐：带放大镜图标与 `⌘K` 键帽的柔和凹槽搜索框、带托盘图标与钴蓝胶囊数字的「收件箱/助手」按钮、**太阳/月亮日夜一键切换按钮**、以及 **「经典老版 / 新版视图」一键切换胶囊**！

### `A-03`：全站通用弹窗与抽屉底层升级（`Dialog.vue` / `Drawer.vue` / `FormDrawer.vue` Apple 分组圆角表单引擎）
- **目标文件**：`web-admin/src/components/Dialog/src/Dialog.vue`、`components/Drawer/src/Drawer.vue`、`views/channel/components/FormDrawer.vue`、`styles/apple-edition.scss`
- **必做内容**：
  - 统一改造全站三大弹窗/抽屉包装器及原生 `.el-dialog` / `.el-drawer` / `.el-message-box`：
    - 居中弹窗 `18px` 大圆角 + `0.5px` 微光边 + `24px` 圆形关闭钮 + 柔和粘性底栏；
    - 右侧抽屉采用 `--ap-bg-shell` 银雾/深曜石底舱，提供开箱即用的 `.ap-form-section-title`、`.ap-form-card`（`13px` 圆角白盒/夜间 `#1D222B` 盒 + `0.5px` 内缩切线）、`.ap-form-grid-2` / `.ap-form-grid-3`（盒内 `0.5px` 竖切线多列分格）公共样式类，让全系统所有弹窗在日/夜双模下彻底摆脱粗糙直角单列框！

### `A-04`：经营工作台 `1A` 日/夜精修 + 顶栏「`⌘K` 命令台弹窗」「记一笔/AI 收件抽屉」「经营摘要弹窗」全升级
- **目标文件**：`views/channel/dashboard/index.vue`、`TodoRowActionDock.vue`、`FocusCard.vue`、`ReportBody.vue`、`FinanceInstructionPool.vue`、`GlobalSearch.vue`、`CommandPalette.vue`、`ChannelAgentPanel.vue`、`ChannelAgentInboxPanel.vue`、`AgentPendingForm.vue`、`AgentResultCard.vue`、`ClueAdoptDialog.vue`、`todo/TodoSettingsDrawer.vue`
- **必做内容**：
  - 严格对照 `ref-1a-day.png` 与 `ref-1a-night.png`：
    1) 顶部页头采用苹果凹槽分段器（`全部 / 跑单 / 交付 / 核账`）；
    2) KPI 横梁改为 **无外盒 `0.5px` 半截悬空竖切线 + 左上语义线性图标井 + 右上呼吸圆点胶囊签 + 底部 `3.5px` 圆角微轨**；
    3) 左栏「今天要做的」采用 `13px` 圆角分组盒 + 左侧文字轴内缩 `0.5px` 切线 + `ChBadge` 微时钟超期胶囊（`超 81 天`）+ 带线性图标的悬停胶囊动作键（复制催款/顺延/完成）+ 底部静音折叠条；
    4) 右栏「本周必催回款」采用圆角分组盒与钴蓝细胶囊 `催办` + 全宽带图标 `合并复制微信催款清单` 按钮；
    5) 同步将 **「生成经营摘要弹窗」「`⌘K` 命令动作台弹窗」「右侧记一笔/待确认收件抽屉及线索采纳弹窗」** 升级为 `1A/1B` 圆角分组卡片与日/夜双模！

### `A-05`：项目主看板 `1B` 微进度环标签升级 +「新建/编辑项目分组圆角抽屉」「速览抽屉」「立项向导与 Excel 导入弹窗」全重塑
- **目标文件**：`views/channel/project/board.vue`、`ProjectQuickPeekDrawer.vue`、`ProjectForm.vue`、`ProjectSetupWizardDrawer.vue`、`opportunity/OpportunityForm.vue`、`OpportunityStageForm.vue`、`OpportunityPartyLinkDialog.vue`、`OpportunityShareDialog.vue`、`ExcelImportDialog.vue`、`ImportBatchDrawer.vue`、`ImportDraftDrawer.vue`、`components/ChannelStatusDialog.vue`
- **必做内容**：
  - 严格对照 `ref-1b-day.png` 与 `ref-1b-night.png`：
    1) `board.vue` 顶栏切换改为苹果凹槽分段器，筛选胶囊全部配前置微图标（只看我负责/逾期待催/缺约定价），表格阶段列全部换装 **微进度圆环 SVG 丝绒胶囊**，右侧列宽自适应零截断；
    2) **`OpportunityForm.vue`（新建/编辑项目抽屉）彻底重塑**：**删除**头顶占 180px 的大橙色警告框，改为抽屉标题旁一枚精致的 `ChBadge` 微进度圆环 `就绪度 X/4`；表单重构为 3 个 `13px` 圆角分组白盒（① 项目归属与合作主渠道 + 渠道历史体质一行蓝底微提示；② 客户预算 / 渠道约定价 / 预计本方合同 **三格 `0.5px` 竖切线并排** + 预计签约日与负责人双列，一屏完整展示不再腰斩；③ 最终客户现场对接人与电话双列），每行带前置线性图标；
    3) 同步将 `ProjectQuickPeekDrawer`、`ProjectSetupWizardDrawer`、`OpportunityStageForm`、`ExcelImportDialog`、`ImportBatchDrawer`、`ImportDraftDrawer`、`OpportunityShareDialog`、`OpportunityPartyLinkDialog` 全部升级为 Apple 分组圆角表单盒！

### `A-06`：项目一页详情去重精修 + 下辖 15 个业务子面板与全部里程碑/验收/变更/跟进/报价/方案/催收弹窗抽屉全覆盖
- **目标文件**：`views/channel/project/detail.vue`、`opportunity/OpportunityDetailDrawer.vue`、`project/detail/*.vue`（全部 15 个面板 + `PlanCollectionDrawer.vue`）、`components/MilestoneFormDrawer.vue`、`MilestoneProgressDrawer.vue`、`acceptance/AcceptanceForm.vue`、`AcceptanceConfirmDialog.vue`、`change/ChangeForm.vue`、`followup/FollowUpForm.vue`、`quoteversion/QuoteForm.vue`、`solutionversion/SolutionForm.vue`、`requirement/RequirementForm.vue`
- **必做内容**：
  1) **消除详情页三重重复噪音**：砍掉 `detail.vue` / `OpportunityDetailDrawer.vue` 中重复出现的第 2、第 3 处「缺约定价 / `82,000.00缺 → 补`」粘连灰条，仅在顶部 `0.5px` 半截竖切线金额带对应格子保留 1 枚干净的 `+ 补齐` 胶囊（所有金额强制走 `formatWan`）；
  2) 详情页四步阶段条、子页签分段栏、以及下辖全部 15 个子面板统一换装 `13px` 圆角分组盒、`0.5px` 内缩切线与微环/时钟胶囊签；
  3) 将 **里程碑新建/进度抽屉、验收提交/确认弹窗、变更申请抽屉、催收与扣减抽屉（`PlanCollectionDrawer`）、跟进抽屉、报价与方案版本抽屉、需求问题弹窗** 全部重构为带前置图标的分组圆角表单盒（日/夜双模）！

### `A-07`：渠道名录与往来账本重塑 + 欠款对账下辖 12 个核算弹窗/抽屉全覆盖升级
- **目标文件**：`views/channel/accounts/index.vue`、`ledger/index.vue`、`debt/index.vue`、`party/index.vue`、`PartyForm.vue`、`partycontact/index.vue`、`PartyContactForm.vue`、`PartyContactProfileDrawer.vue`、`partyoverview/PartyDetailDrawer.vue`、`debt/PriceDialog.vue`、`ProjectCostDialog.vue`、`FeeDialog.vue`、`WriteoffDialog.vue`、`EvidenceDialog.vue`、`EndCustomerPaymentDialog.vue`、`CollectionLogDialog.vue`、`CollectionPackDrawer.vue`、`MissingPriceDrawer.vue`、`StatementDrawer.vue`、`StatementView.vue`
- **必做内容**：
  1) 彻底清除 `ledger/index.vue` 中突兀的粉红底/灰底内嵌卡片，重构为 `13px` 圆角盒内 **三格 `0.5px` 竖切线净额头（还欠净额 / 本年已还 / 三色圆角账龄分布轨）**，联系人与合作底线收进右侧干净分组盒；
  2) 将渠道与欠款模块下的 **全部 12 个弹窗与抽屉**（补约定价/成本价弹窗、费用弹窗、核销还款弹窗、凭证弹窗、最终客户付款弹窗、催收记录弹窗、催收资料包抽屉、缺底价集中补录抽屉、对账单抽屉、主体与联系人表单抽屉）全部升级为 Apple 分组圆角表单盒与日/夜双模！

### `A-08`：财务中心全子表精修 + 合同/开票/红冲/水单识别/到账核销/应收计划全套弹窗与抽屉升级
- **目标文件**：`views/channel/finance/index.vue`、`receivableledger/index.vue`、`invoice/index.vue`、`payable/index.vue`、`money/index.vue`、`contract/index.vue`、`ContractForm.vue`、`ContractStatusDialog.vue`、`ContractLinkPartyDialog.vue`、`ContractLinkRelationDialog.vue`、`contractadjustment/ContractAdjustmentForm.vue`、`components/ContractArchiveDrawer.vue`、`invoice/InvoiceForm.vue`、`InvoiceIssueDialog.vue`、`InvoiceRedOffsetDrawer.vue`、`components/InvoiceUploadDrawer.vue`、`receipt/ReceiptForm.vue`、`receiptallocation/ReceiptAllocationAllocateDialog.vue`、`ReceiptAllocationReverseDialog.vue`、`receivableplan/ReceivablePlanForm.vue`
- **必做内容**：
  1) 修复财务中心顶部指标中的原生 `<i>` 斜体字与冗长三层筛选栏：升级为 `0.5px` 半截竖切线指标带 + 凹槽分段快筛胶囊 + 项目名列优雅单行省略号与 `3.5px` 圆角三段资金微轨；
  2) 将财务与合同全链路的 **14 个表单抽屉与确认弹窗**（含本方/上游合同分组表单 + `3-4-3` 分期生成盒、开票申请与开具弹窗、红冲抽屉、发票/水单上传识别抽屉、登记到账抽屉、核销匹配与冲正弹窗、应收计划表单）100% 升级为带前置图标的 Apple 分组圆角盒（日/夜双模）！

### `A-09`：复盘中心、风险矩阵、设置中心、分享链接、研发空间及全部传统台账子页与配置弹窗全覆盖收口
- **目标文件**：`views/channel/reviewboard/index.vue`、`projectrisk/index.vue`、`task/TaskRiskDialog.vue`、`settings/index.vue`、`importbackup/index.vue`、`datacheck/index.vue`、`reminderrule/index.vue`、`notificationdraft/NotificationDraftForm.vue`、`sharelink/index.vue`、`ShareLinkDialog.vue`、`SharePublic.vue`、`tax/index.vue`、`aiprovider/index.vue`、`devrepository/index.vue`、`DevRepositoryDrawer.vue`、`DevAttachConfirm.vue`、`DevChangeReview.vue`、及 `merged/**`
- **必做内容**：
  - 将复盘页指标横梁与明细下钻抽屉、项目风险页与风险评分弹窗（`TaskRiskDialog`）、设置中心各子页签与提醒/税率/AI 模型弹窗、对外分享弹窗（`ShareLinkDialog`）与外部只读分享页（`SharePublic.vue`）、研发空间抽屉（`DevRepositoryDrawer` / `DevChangeReview`）及所有 `台账明细` 兼容页全部对齐 `1A + 1B` 日/夜双模圆角、切线与胶囊微标，确保全站零视觉盲区！

### `A-10`：移动端 `/m/` 第一步：备份保留 `/m/classic.html` 老版入口 + 落地 `1A` 日/夜双模外壳、矢量图标胶囊底栏与「今日/核账」页
- **目标文件**：新建 `web-admin/public/m/classic.html`（完整备份现网版并加顶栏 `新版 ›` 入口）、重构 `web-admin/public/m/index.html`
- **必做内容**：
  - 严格对照 `ref-1a-day.png` 与 `ref-1a-night.png` 手机端画面：
    1) **彻底移除 `/m/` 顶部深绿大色块（`#0D5C46`）**，全套换装日间银雾 `#F4F5F7` + `15px` 纯白分组圆角卡 / 夜间 `#11141A` + `#1D222B` 曜石圆角卡；
    2) 顶栏右侧提供 **太阳/月亮日夜一键切换图标 + `经典老版` 胶囊入口（跳 `/m/classic.html`）** + 苹果凹槽分段器（`全部 / 跑单 / 核账`）；
    3) 汇总卡采用白瓷/深石板底 + `46.91 万元` 勃艮第红大数字 + `3.5px` 钴蓝双段微轨 + `0.5px` 三格竖切线（已签合同/已开票/逾期未收）；
    4) 待办列表采用 iOS `15px` 分组内嵌圆角盒 + 左侧内缩 `0.5px` 切线 + 微时钟超期胶囊 + 带线性图标的操作键；
    5) **底部导航栏升级为 `980px` 悬浮圆角胶囊舱，配齐 4 枚 `1.65px` 线性矢量图标（今日 / 项目 / 随手记 / 核账）**！

### `A-11`：移动端 `/m/` 第二步：随手记智能拆卡、项目列表与一屏详情、以及全部底部半屏圆角抽屉（Bottom Sheets）日/夜升级
- **目标文件**：`web-admin/public/m/index.html`
- **必做内容**：
  - 严格对照 `ref-1a/1b` 日/夜手机右屏：
    1) 「随手记」消除双层重复大标题，输入卡、识别关联项目钴蓝微标、拆出待入账圆角分组卡片与底部全宽带勾图标主按钮一气呵成；
    2) 手机端项目详情页重构为 iOS 分组内嵌圆角盒（双格 `0.5px` 竖切线合同/未收卡 + 最终客户一键拨号卡 + 带微标里程碑卡）；
    3) **将手机端所有弹窗/操作面板（催款话术复制与报账、记跟进、顺延、超范围审批拍板、登记还款）全部升级为带顶部 `36×4px` 抓手条与 `22px` 同心顶圆角的 iOS 原生半屏抽屉（日/夜双模自适应）**，输入框 `≥16px`，跑通 `MOBILE_JS_OK`！

### `A-12`：全站 + 全弹窗「日间 / 夜间 / 经典老版切换」三态真机截屏总巡检与像素级收官打磨
- **目标文件**：全站微调与收口
- **必做内容**：
  - 运行 `node backend/script/probe-live-ui.mjs` 完整采集全站各页面、打开态弹窗/抽屉、移动端 `/m/` 的 **日间截图 + 夜间截图**，并实测验证 PC `经典老版` 切换与 `/m/classic.html` 均 HTTP 200 正常可用；
  - 调用 `@visual-eye` 将线上真机日/夜截图与 `docs/product/design-refs/ref-1a-day.png`、`ref-1a-night.png`、`ref-1b-day.png`、`ref-1b-night.png` 四张定稿原图逐一对照挑刺，修复任何残余死白块、未对齐切线、粗标签或截断列，重发上线收官！
