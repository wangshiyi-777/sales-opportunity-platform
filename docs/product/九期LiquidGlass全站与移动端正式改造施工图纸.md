# 九期 LiquidGlass 全站与移动端正式改造施工图纸

> 本图纸为《渠道商机账本》从已定稿的 PC / 移动端原型向正式生产工程（`web-admin/` 与 `web-admin/public/m/index.html`）落地的唯一施工依据。供接手施工的 AI 或前端工程师按阶段逐项实施、验证与发布。

---

## 一、项目约束、定稿决策与原型索引

### 1.1 边界与核心铁律

1. **纯 UI 与前端渲染改造**：严禁重构业务流程、擅自新增业务模块或改变后端接口契约与权限口径。
2. **导航不膨胀**：左栏主入口固定极简结构（工作台 / 项目 / 渠道 / 财务 / 复盘 / 设置），严禁新增一级菜单；保留所有旧书签路由与 `?tab=` 查询参数兼容。
3. **四零禁令**：全站（含 `/m/`）**零 Emoji**、**零花哨高饱和渐变与脏重糊影**、**零嵌套白卡**（白底卡片内禁止再套带边框白卡，内部分组用标题 + 细分割线）、**零会计/管理黑话**。
4. **金额与空值口径**：PC 端金额格式化唯一入口为 `web-admin/src/views/channel/components/useChannelFormat.ts`（`formatWan` / `formatAmount` / `formatDateTime`），金额列右对齐 + `font-variant-numeric: tabular-nums`；严禁把 `NULL` 价格当 `0` 统计。
5. **大文件拆分与安全底线**：超过 600 行的 `.vue` / `.java` 文件（如 `dashboard/index.vue`、`OpportunityDetailDrawer.vue`、`debt/index.vue`），新增复杂视觉区块必须拆分为单一职责小组件；幂等键统一使用 `@/utils` 的 `generateUUID()`（禁止裸调 `crypto.randomUUID()`）；禁止触碰 `backend/sales-module-bpm`。

### 1.2 用户已确认的两项总控决策

1. **默认态与版本退路策略**：
   - 上线后默认启用新版 **浅色模式 + 静奢雾光（`mist`）+ 静奢雾玻（`velvet`）**；
   - 顶栏右上角长期保留 **「经典老版」** 一键切换回原界面的能力，切换后经典老版样式与日间色板必须保持 **零污染**；
   - 「外观调节浮层」与「设置 -> 外观与光学材质」支持随时切换深色模式、**极光幕布（`aurora`）+ 冰透厚玻璃（`crystal`）**、**高密瓷白（`dense`）** 以及全部 14 项实时参数，并分别持久保存浅/深色组参数。
2. **分阶段推进顺序**：
   - 按 **`Phase 0（PC 视觉基座与壳层）→ Phase 1（移动端 H5 正式升级）→ Phase 2（PC 经营工作台）→ Phase 3（公共容器与 5 大业务模块）→ Phase 4（全站弹窗/抽屉与助手收口）→ Phase 5（性能兼容与全站终验）`** 依次推进；
   - 每个阶段完成后均需通过本地静态/类型门禁并执行 `bash deploy/deploy-live.sh --fe` 发布上线，再运行 `node backend/script/probe-live-ui.mjs` 在 `110.40.203.68:13712` 真机巡检通过后进入下一阶段。

### 1.3 已定稿参考原型索引（施工照图基准）

| 原型文件 | 定位与主要可复用资产 |
|---|---|
| `渠道商机账本-LiquidGlass原型.html` | PC 端定稿原型：完整包含 WebGL 2.0 双光场（`AUR_FS`：`mist` ↔ `aurora`）、两趟 FBO 模糊（`BLUR_FS`）、液态透镜/午夜曜石焦点卡（`GLASS_FS`）、浅/深双套令牌、3 档预设参数、工作台 Bento 布局、斜纹胶囊图、3 段资金构成条、自定义 `.cselect`/`.cdate`、6 大业务模块及 14 项外观调节面板 |
| `渠道商机账本-移动端LiquidGlass原型.html` | 移动端 H5 定稿原型：完全对齐 `web-admin/public/m/index.html` 与 `ChannelMobileBootstrapService.java` 的 4 角色动态底栏、7 页面体系、零金额脱敏机制、`#tab-pill` 液态胶囊、玻璃底部弹层 `sheet()` 与磨砂登录屏 |

---

## 二、Design Tokens、材质预设与 WebGL 2.0 引擎规范

### 2.1 浅色 / 深色双套核心令牌（对比度架构隔离）

原则：**透明度仅作用于背景与玻璃折射层，严禁在包含文字的父容器上设 `opacity`；DOM 文字始终取统一主题变量，确保主字对比度 `>= 10:1`、次字 `>= 5.5:1`**。

| 语义变量 | 浅色模式 (`light`) | 深色模式 (`dark`) | 用途 |
|---|---|---|---|
| `--bg1` / `--bg2` | `#f6f7fb` / `#ebeff7` | `#090e17` / `#0f1726` | 降级背景渐变 |
| `--tx` / `--tx2` / `--tx3` | `#111827` / `#4b5563` / `#6b7280` | `#eef2f7` / `#b4c0d0` / `#8796ab` | 主文 / 次文 / 辅助说明 |
| `--tx-ph` / `--tx-dis` | `#8b95a5` / `#aeb6c2` | `#6e7d92` / `#515e72` | 占位符 / 禁用文字 |
| `--ink-ctl` / `--ink-ctl-h` | `#121826` / `#252f42` | `#eef3fa` / `#ffffff` | 单色主按钮、滑块、开关、胶囊勾选框、活跃柱主色 |
| `--ink-ctl-tx` | `#f8fafc` | `#0d1522` | `--ink-ctl` 实心控件的反色文字/开关滑块芯 |
| `--ink-ctl-s` / `--ink-ctl-s2` | `rgba(15, 23, 42, 0.055)` / `rgba(15, 23, 42, 0.095)` | `rgba(235, 244, 255, 0.11)` / `rgba(235, 244, 255, 0.18)` | 浅压印按钮、图标槽、聚焦光环 |
| `--line` / `--line2` | `rgba(15, 23, 42, 0.055)` / `rgba(15, 23, 42, 0.11)` | `rgba(210, 225, 245, 0.085)` / `rgba(210, 225, 245, 0.16)` | 细分割线 / 控件边框 |
| `--bad` / `--bad-s` | `#c4304a` / `rgba(196, 48, 74, 0.09)` | `#ff9aae` / `rgba(255, 154, 174, 0.15)` | 逾期 / 欠款 / 超范围警告（仅用于语义信号） |
| `--warn` / `--warn-s` | `#9f5506` / `rgba(205, 120, 10, 0.11)` | `#ffc27a` / `rgba(255, 190, 100, 0.15)` | 待补合同 / 待反馈 / 关注 |
| `--ok` / `--ok-s` | `#117a56` / `rgba(17, 122, 86, 0.10)` | `#7be0b0` / `rgba(123, 224, 176, 0.14)` | 已收 / 已核销 / 本周正常 |
| `--pill` / `--pill-hi` | `rgba(255, 255, 255, 0.96)` / `rgba(255, 255, 255, 0.98)` | `rgba(235, 244, 255, 0.14)` / `rgba(235, 246, 255, 0.22)` | 选中滑动胶囊底色与顶缘高光 |
| `--pill-rim` | `rgba(15, 23, 42, 0.065)` | `rgba(210, 225, 245, 0.14)` | 选中胶囊内描边 |
| `--pillsh` | `0 2px 6px -1px rgba(15, 23, 42, 0.08), 0 8px 18px -6px rgba(15, 23, 42, 0.12)` | `0 2px 8px -2px rgba(0, 0, 0, 0.45), 0 10px 20px -8px rgba(0, 0, 0, 0.55)` | 选中胶囊投影 |
| `--pop-bg` / `--pop-rim` | `rgba(250, 251, 254, 0.88)` / `rgba(15, 23, 42, 0.09)` | `rgba(14, 21, 34, 0.88)` / `rgba(210, 225, 245, 0.20)` | 弹窗 / 抽屉 / 下拉 / 外观浮层（确保在浅白表格上有明确边缘） |
| `--cap-paid` | `#171e2c` | `#6b7f9e` | 资金分布条已回款段 & 渠道欠款单色阶梯条 |

**午夜曜石焦点卡（`.cd-obsidian`）隔离变量**（日/夜均保持深邃曜石质感与高对比亮字）：
- `--obs-tx: #f4f8ff`、`--obs-tx2: #b4c8e2`、`--obs-tx3: #7f99bc`、`--obs-ac: #58b8ff`、`--obs-bad: #ff8aa0`、`--obs-ok: #6ee0ac`
- WebGL `bodyTint`：`light` 为 `vec3(0.068, 0.082, 0.115)`，`dark` 为 `vec3(0.030, 0.042, 0.068)`；`tintAlpha = mix(0.84, 0.95, clamp(uGlass, 0.0, 1.0))`。

### 2.2 字体与排版层级

- **字体栈**：`'SF Pro Text', 'SF Pro Display', Inter, -apple-system, BlinkMacSystemFont, 'PingFang SC', 'Microsoft YaHei', 'Noto Sans SC', sans-serif`；等宽数字启用 `font-variant-numeric: tabular-nums; font-feature-settings: "tnum" 1;`。
- **字阶规范**：页面主标题 `26–30px` (`font-weight: 600`)；核心大额数字 `40–48px` (`font-weight: 500–550`)；普通指标数字 `26–32px` (`font-weight: 500`)；模块标题 `15–16px` (`font-weight: 600`)；正文/菜单/表格 `13–14px`（基础字号 `--fs` 支持 `13–16px` 调节，默认 `15px`）；辅助说明 `12px`；金额整数与小数双色阶呈现（`.amt-int` 主色 600 + `.amt-dec` 三级灰 500 + `.amt-u` 单位）。

### 2.3 三档卡片材质预设与默认 14 项外观参数

**全局默认设置**：
- `mode: 'light'`（可选 `light` / `dark` / `auto`）
- `backdrop: 'mist'`（`mist` 静奢雾光 / `aurora` 极光幕布）
- `motion: true`、`animSpeed: 0.9`（`0.5–1.5x`）、`radius: 16`（`6–20px`）、`density: 'comfortable'`（`compact` / `standard` / `comfortable`）、`fontSize: 15`（`13–16px`）

| 预设键值 | 名称与定位 | 浅色组 (`light`) 参数 | 深色组 (`dark`) 参数 |
|---|---|---|---|
| `velvet`（默认） | 静奢雾玻 · 无边丝绒雾 | `glass: 72, refraction: 34, edge: 6, blur: 32, thickness: 5, depth: 74, bgBlue: 78, bgBrightness: 98` | `glass: 64, refraction: 36, edge: 8, blur: 32, thickness: 5, depth: 78, bgBlue: 76, bgBrightness: 96` |
| `crystal` | 冰透厚玻璃 · 极光厚折射 | `glass: 25, refraction: 100, edge: 0, blur: 36, thickness: 8, depth: 93, bgBlue: 100, bgBrightness: 94` | `glass: 32, refraction: 100, edge: 0, blur: 36, thickness: 8, depth: 90, bgBlue: 96, bgBrightness: 96` |
| `dense` | 高密瓷白 · 高对比稳重 | `glass: 88, refraction: 52, edge: 16, blur: 20, thickness: 6, depth: 66, bgBlue: 64, bgBrightness: 99` | `glass: 82, refraction: 52, edge: 16, blur: 20, thickness: 6, depth: 70, bgBlue: 64, bgBrightness: 97` |

### 2.4 WebGL 2.0 分层材质引擎与自动降级机制

1. **单实例共享渲染管线**：全局只创建 1 个 `#gl-canvas`，严禁为每张卡片创建独立 WebGL Context。
2. **三趟着色器管线**（完整源码见原型 `AUR_FS` / `BLUR_FS` / `GLASS_FS`）：
   - `AUR_FS`：通过 `uBackdrop`（`1.0 = colMist` 静奢微粒雾光，含 `gl_FragCoord` 微蚀刻颗粒；`0.0 = colAurora` 三层蓝青极光幕布）在 GPU 平滑插值切换；
   - `BLUR_FS`：降采样 FBO（`0.55x` 环境光场 -> `0.5x` 水平/垂直两趟高斯模糊）；
   - `GLASS_FS`：采样全屏光场与模糊 FBO，完成边缘法线折射、色散偏移、鼠标局部光泽、内部斜阴影、`glassGrain` 微磨砂质感；并通过 `uClipRect` 按滚动容器（`#main-scroll` 或移动端 `#m-view`）视口实时裁剪，避免滚动卡片穿透顶栏/底栏。
3. **分层材质权重表（`TIERS`：`[refractMult, edgeMult, glassMult, blurMult]`）**：
   - `sidebar`: `[0.95, 1.05, 0.36, 1.00]`（通透侧栏，透出环境光层次）
   - `nav-pill`: `[1.45, 1.38, 0.94, 0.45]`（强液态玻璃浮层，`GLASS_FS` 对 `uVariant = 1.0` 保底 `rimInt = max(isNavPill * 0.26, ...)`）
   - `obsidian`: `[1.18, 1.25, 0.96, 0.72]`（`uVariant = 2.0` 午夜曜石焦点卡）
   - `kpi`: `[1.06, 1.12, 0.98, 0.95]`（核心指标卡）
   - `card`: `[0.90, 0.96, 0.98, 0.92]`（普通内容卡片）
   - `table`: `[0.32, 0.76, 1.08, 0.86]`（数据表格低折射高可读）
   - `control`: `[0.72, 0.96, 0.86, 0.68]`（按钮/浮层等）
4. **低性能与兼容性降级**：
   - `testFBO(gl)` 失败、不支持 WebGL2 或用户切换到「经典老版」时：卸载 WebGL 循环，添加 `html.lg-fallback` 走 CSS `backdrop-filter` + 线性渐变光场；
   - `document.hidden === true` 或系统命中 `prefers-reduced-motion: reduce` 时停止时钟递增与持续重绘。

### 2.5 SVG 图标与交互微动效规范

- **SVG 图标**：统一 `24×24` viewBox、显示尺寸 `18–20px`、`stroke-width="1.6"`、`stroke-linecap="round"`、`stroke-linejoin="round"`、`fill="none"`、完全使用 `currentColor` 自动适配深浅色。图表专用 `<svg>` 使用 `.viz-svg` 清除全局描边覆盖。
- **交互微动效**：侧栏选中浮层 & 分段控件使用 `transform` + `width/height` 弹簧曲线（`cubic-bezier(0.3, 1.1, 0.4, 1)`）；按钮按压微缩 `scale(0.97)`；禁止卡片悬停大幅上跳或循环闪烁动画；支持 `prefers-reduced-motion`。

---

## 三、PC 端 5 层模块化工程架构（`web-admin/src/design/`）

### 3.1 新增目录与模块职责

```text
web-admin/src/design/
├── tokens/
│   ├── liquid-tokens.scss        # 仅挂载于 html[data-ui-edition="liquid"] 的浅/深双套变量
│   └── element-bridge.scss       # Element Plus 组件桥接（表格、分页、表单、日期、下拉、弹窗、抽屉）
├── engine/
│   ├── useLiquidAppearance.ts    # 状态管理与 localStorage('qd_lg_ui_v6') 持久化、对比度 audit()
│   ├── webglGlassEngine.ts       # WebGL 2.0 引擎类（AUR_FS / BLUR_FS / GLASS_FS + FBO + Canvas 2D fallback）
│   └── LiquidCanvasLayer.vue     # 挂载于根壳层，统一收集 [data-glass] 节点与滚动裁剪区
├── motion/
│   └── useSpringPill.ts          # 统一滑块胶囊 Hook（侧栏导航、工作台镜头/趋势、SideNavPage、MergedTabsPage）
├── icons/
│   └── ChannelSvgIcon.vue        # 渠道业务线统一线性 SVG 图标集合
└── components/
    ├── LiquidShell.vue           # 新版液态玻璃主壳层（左菜单栏展开/折叠 + 账户信息 + 外观入口 + 轻量化顶栏）
    ├── AppearancePopover.vue     # 顶栏快捷外观与光学材质浮层（对齐 .seg-ap 与陶瓷滑块）
    ├── AppearanceLabView.vue     # 嵌入「设置」页的完整外观实验室（含引擎状态实时同步）
    └── SplitAmount.vue           # 整数/小数双色阶金额展示组件（调用 useChannelFormat.splitWanParts）
```

### 3.2 双版零污染隔离机制

1. **属性开关**：在 `useLiquidAppearance.ts` 中维护 `edition: 'liquid' | 'classic'`，同步写入 `<html data-ui-edition="liquid" data-theme="light|dark" data-density="comfortable">` 并联动切换 `html.dark` 供 Element Plus 与现有 `var.css`/`theme.scss` 复用。
2. **CSS 作用域隔离**：`liquid-tokens.scss` 与 `element-bridge.scss` **全部规则必须以 `html[data-ui-edition="liquid"]` 为根选择器**，禁止污染全局未加前缀的选择器（如裸写 `.el-aside`、`body` 强制改底色）。
3. **经典老版自检标准**：切至 `classic` 时，`LiquidCanvasLayer.vue` 立即销毁并隐藏，原生 `useRenderLayout.tsx` 照常运行，左栏保持经典 `#001529` 深色，日间模式严禁误触发 `html.dark`。

### 3.3 Element Plus 深度适配清单（防真机探针踩坑）

1. **数据表格（`el-table`）与固定列**：`table` 采用低折射高可读玻璃底色；`.el-table__fixed`、`.el-table-fixed-column--left`、`.el-table-fixed-column--right` 必须设实底不透明背景，禁止透出底层文字导致重影叠字；数值与金额列右对齐 + `tabular-nums`。
2. **文字与链接按钮**：`.el-button.is-link` 与 `.el-button.is-text` 必须确保 `background: transparent`、`border-color: transparent`（满足探针 `linkBubbles === 0` 要求）。
3. **单选组与分段选择器**：普通表单 `.el-radio-group` 保持清爽原生风格；仅显式标记 `.liquid-seg` 的视图切换栏启用滑块胶囊与浅槽底色（满足 `pollutedPlainRadios === 0`）。
4. **单层输入框焦点环**：消除默认浏览器外框 + Element `box-shadow` 叠加产生的双框效果，统一为单色炭黑描边 `var(--ink-ctl)` + 柔光环 `0 0 0 3px var(--ink-ctl-s)`。
5. **挂载在 `body` 下的 `teleported` 弹层**：`el-select-dropdown`、`el-picker-panel`、`el-dropdown-menu`、`el-popover` 与 `.el-dialog` / `.el-drawer` 统一样式跟随 `html[data-ui-edition="liquid"]`（因为已在 `<html>` 节点挂属性），应用 `--pop-bg`、`--pop-rim`、`backdrop-filter: blur(var(--blur-pop))` 及自定义日历高亮「今天」。
6. **兼容助手侧滑推窄**：保留 `html.agent-open` 对 `.v-layout` 右边距 `460px`（`--agent-panel-width`）的平滑推窄逻辑。

---

## 四、移动端 H5（`web-admin/public/m/index.html`）改造规范

1. **保持真实后端接口 100% 不变**：
   - `/admin-api/system/auth/login`、`refresh-token`、`logout`
   - `/admin-api/channel/mobile/bootstrap`、`home`、`opportunities`、`opportunity`、`my-work`、`customer-contacts`、`instruction-targets`、`onsite-feedback`、`acceptance/submit`、`task/complete`、`task/postpone`
   - `/admin-api/channel/debt/summary`、`debt/by-channel`
   - `/admin-api/channel/agent/pipeline/run`（SSE 流）、`pending`、`confirm`、`cancel`、`reconnect`
   - `/admin-api/channel/inbox/upload`、`submit`、`list`、`adopt`、`ignore`
   - `/admin-api/channel/finance-instruction/pending`、`confirm-receipt`、`issue-invoice`、`not-arrived`
   - `/admin-api/channel/receivable-deduction/pending`、`approve`、`reject`
   - `/admin-api/channel/follow-up/create`
2. **视觉与材质改造规范**：
   - 用静奢微粒雾光 + WebGL 2.0 双光场 Engine（低端机自动降级 `backdrop-filter`）全面替代原有 `#0f5c4a` 墨绿与 `#eef1ee` 冷灰绿底纸面（确保 `mobileGreenControls === 0`）。
   - 底栏 `#tabbar` 动态按 `bootstrap` 下发 `tabs` 渲染，嵌入滑动液态胶囊 `#tab-pill`（通过 WebGL `nav-pill` + CSS 顶边高光实现）。
   - 顶栏 `.topbar` 中 `#lensBar`（`全部 / 跑单 / 交付 / 核账`）**仅在当前 Tab 为首页（`state.tab === 'home'`）时可见**；切到 `商机 / 任务 / 核账 / 审批 / 随手记 / 助手` 时必须强制隐藏（确保 `mobileCrossTabLens === false`）。
   - 「我负责的已签合同」改用午夜曜石焦点卡（`.flow.cd-obsidian`，直接子选择器 `.m-flow-step > span::before` 防止数字区串入色点），保留已开票/已回款/逾期未收进度条；「渠道还欠」「待办」「今天该跟进」全部使用 **组标题 + 单层卡片 + 1px 细分割线**（零嵌套白卡 `mobileNestedCards === 0`）。
   - `sheet()` 底部玻璃弹层：输入框字号维持 `16px` 防止 iOS Safari 自动放大；弹窗选择改用触控友好的胶囊单选组与快捷日期选项；登录屏升级为磨砂玻璃卡片。
   - **实施/研发全链路脱敏**：除 `flowPanel`（仅非 null 才渲染）与 `debtGroup`（仅 `capSecret`）外，商机详情中的金额区及含敏感金额的跟进说明对无金额权限角色做前端二次兜底遮蔽。

---

## 五、Phase 0 ～ Phase 5 分阶段实施任务书

### Phase 0：PC 视觉基座、双光场引擎与全新壳层

- **目标**：搭建 `web-admin/src/design/` 基础设施与新壳层，实现新旧双版一键切换与 14 项光学参数实时预览。
- **新建文件**：
  - `web-admin/src/design/tokens/liquid-tokens.scss`
  - `web-admin/src/design/tokens/element-bridge.scss`
  - `web-admin/src/design/engine/useLiquidAppearance.ts`
  - `web-admin/src/design/engine/webglGlassEngine.ts`
  - `web-admin/src/design/engine/LiquidCanvasLayer.vue`
  - `web-admin/src/design/motion/useSpringPill.ts`
  - `web-admin/src/design/icons/ChannelSvgIcon.vue`
  - `web-admin/src/design/components/LiquidShell.vue`
  - `web-admin/src/design/components/AppearancePopover.vue`
  - `web-admin/src/design/components/AppearanceLabView.vue`
  - `web-admin/src/design/components/SplitAmount.vue`
- **修改文件**：
  - `web-admin/src/main.ts`（引入 `liquid-tokens.scss` 与 `element-bridge.scss`）
  - `web-admin/src/layout/Layout.vue`（`liquid` 版启用 `LiquidCanvasLayer` + `LiquidShell`，`classic` 版保持原 `useRenderLayout()` + `ToolHeader`）
  - `web-admin/src/layout/components/ToolHeader.vue`（支持新版/老版外观入口；保留 `GlobalSearch`、`记一笔 / 助手` + `inboxBadge`、消息与用户信息）
  - `web-admin/src/views/channel/components/useChannelFormat.ts`（增量导出 `splitWanParts()`，原函数签名零破坏）
- **禁止事项**：不可删改 `LayoutRadioPicker` 或经典菜单权限路由配置；经典模式下 `#app` 与 `.v-layout` 不可注入液态玻璃背景色。
- **阶段验收**：`cd web-admin && pnpm run ts:check` 0 错 -> `bash deploy/deploy-live.sh --fe` -> `node backend/script/probe-live-ui.mjs --only-extra "/channel/dashboard|p0-liquid"` 与经典老版对照截图通过。

### Phase 1：移动端 H5（`web-admin/public/m/index.html`）正式升级

- **目标**：将定稿移动端原型设计完整迁入生产 `web-admin/public/m/index.html`，保留所有后端真实接口与离线单文件结构。
- **修改文件**：
  - `web-admin/public/m/index.html`（CSS 变量体系替换为 `liquid` 浅/深主题，接入轻量 WebGL 2.0 / CSS 降级双光场、午夜曜石合同进度卡、单层玻璃列表、`#tab-pill` 胶囊底栏、玻璃 `sheet()` 弹层、24×24 线性 SVG 图标与磨砂登录屏；严格控制 `#lensBar` 只在 `state.tab === 'home'` 挂载显示）
- **禁止事项**：不可修改 `/admin-api` 路径、SSE `readStream` 续传逻辑、`taskBusy` / `instructionBusy` 防连点机制或 `identity.caps` 能力裁切规则；禁止残留 `#0f5c4a` / `#163a2f` 等旧墨绿色值。
- **阶段验收**：
  - `node -e 'const fs=require("fs"),h=fs.readFileSync("web-admin/public/m/index.html","utf8"),m=h.match(/<script>([\s\S]*?)<\/script>/);new Function(m[1]);console.log("MOBILE_JS_OK")'`
  - `bash deploy/deploy-live.sh --fe`
  - `node backend/script/probe-live-ui.mjs --strict-mobile` 通过，确认 `mobileGreenControls=0`、`mobileNestedCards=0`、`mobileCrossTabLens=false`、`scrollH <= 2200px`。

### Phase 2：PC 经营工作台 Bento 重塑

- **目标**：基于 `渠道商机账本-LiquidGlass原型.html` 工作台定稿结构，拆解并重塑 `web-admin/src/views/channel/dashboard/index.vue`（当前 1,515 行，必须拆出子组件）。
- **新建文件**：
  - `web-admin/src/views/channel/dashboard/components/DashboardKpiBento.vue`（4 卡 Bento KPI + 迷你趋势线 + 按 `useChannelPerm` 与 `useChannelLenses` 能力并集动态适配非总控视角）
  - `web-admin/src/views/channel/dashboard/components/DashboardObsidianCard.vue`（午夜曜石焦点主账卡：SVG 刻度环表 + 开票/待补/逾期三项进度条 + 超 30 天预警条 + 复制催款单/记一笔回款操作；仅对有合同/私账权限视角按真实口径显示）
  - `web-admin/src/views/channel/dashboard/components/DashboardTrendCard.vue`（近 6 个月斜纹胶囊趋势图：实收/开票/欠款切换 + 整刻度虚线网格 + 台账资金 3 段胶囊占比条）
  - `web-admin/src/views/channel/dashboard/components/DashboardChaseFeed.vue`（右侧「待催回款 / 逾期合同」快捷流，与金额按钮严格同行对齐）
- **修改文件**：
  - `web-admin/src/views/channel/dashboard/index.vue`（精简为数据聚合 + Bento 编排，保留 `FinanceInstructionPool` 折叠条、今日待办分组及「记一笔」直达 `ChannelAgentPanel`；控制 `.dash` 顶层直属块 `<= 5` 块）
- **阶段验收**：`pnpm run ts:check` -> `bash deploy/deploy-live.sh --fe` -> `probe-live-ui.mjs` 确认工作台日/夜版无 `dashChildren > 5`、无 `tallTodos`、无 `misalignedMoney`，多角色切换无越权 403。

### Phase 3：公共容器与 5 大业务模块统一升级

- **目标**：先升级高频复用容器覆盖大部分页面，再逐一精修 5 个业务中心（项目 / 渠道 / 财务 / 复盘 / 设置）。
- **修改文件**：
  - `web-admin/src/components/ContentWrap/src/ContentWrap.vue`（新版下自动挂载 `data-glass="card"` 与统一圆角/内边距，消除双层卡框）
  - `web-admin/src/views/channel/components/SideNavPage.vue`（接入 `useSpringPill` 实现左侧二级菜单弹簧滑动选中浮层）
  - `web-admin/src/views/channel/components/MergedTabsPage.vue`（接入柔和玻璃分段导航栏与权限过滤）
  - `web-admin/src/views/channel/project/board.vue` 与 `web-admin/src/views/channel/project/detail.vue`（项目看板分段芯片、筛选条、卡片/表格双视图与详情页签视觉升级，确保表头零截断、阶段全部中文显示）
  - `web-admin/src/views/channel/accounts/index.vue`、`web-admin/src/views/channel/debt/index.vue`、`web-admin/src/views/channel/partyoverview/index.vue`（渠道名录与总控欠款账单色/语义分层、拆分大组件冗余卡片嵌套）
  - `web-admin/src/views/channel/finance/index.vue` 及子页 `receivableledger/index.vue`、`invoice/index.vue`、`payable/index.vue`、`contractarchive/index.vue`（表格固定列不透明实底、金额列等宽右对齐、`?tab=` 兼容）
  - `web-admin/src/views/channel/review/index.vue`（复盘 ECharts/SVG 图表统一注入当前浅/深主题色与网格线，配合 3 段账龄构成条）
  - `web-admin/src/views/channel/settings/index.vue`（新增「外观与光学材质」导航项，挂载 `AppearanceLabView.vue`，不改变原有系统设置权限位）
- **阶段验收**：`pnpm run ts:check` -> `bash deploy/deploy-live.sh --fe` -> `probe-live-ui.mjs` 巡检项目/渠道/财务/复盘/设置全页，确认无表头截断（`clippedHeaders=0`）、无固定列透明叠字（`transparentFixedCols=0`）、无英文阶段值泄漏（`rawEnglishStages=0`）。

### Phase 4：全站弹窗、抽屉、表格表单与 AI 助手收口

- **目标**：统一全站 95 个弹窗/抽屉的独立悬浮玻璃材质、表单交互态与右侧 AI 助手视觉一致性。
- **修改文件**：
  - `web-admin/src/components/Dialog/src/Dialog.vue` 与 `web-admin/src/views/channel/components/FormDrawer.vue`（统一 `--pop-bg`、`--pop-rim`、顶部陶瓷高光与入场过渡；底部操作按钮统一样式）
  - `web-admin/src/views/channel/opportunity/OpportunityDetailDrawer.vue`（商机一页详情抽屉大文件精修，去嵌套白卡、强化时间线与金额区行级权限显隐）
  - `web-admin/src/views/channel/components/agent/ChannelAgentPanel.vue`（右侧对话、结构化工具卡、待确认可编辑卡与随手记上传区对齐全新静奢雾玻与单色控件规范）
  - 全站选择器与表单辅助组件（日期选择器 `今天` 指示点、自定义金额换算提示、空态/加载骨架/错误态适配浅/深色）
- **阶段验收**：使用 `probe-live-ui.mjs --extra` 逐个触发新建商机弹窗、项目详情抽屉、财务开票/核销弹窗、渠道对账抽屉与 AI 助手面板截图并审阅。

### Phase 5：性能兼容、无障碍对比度与全站终审闭环

- **目标**：在 `1920 / 1440 / 1280 / 768 / 390` 多端分辨率及 WebGL2 / 降级环境下做最终对比度与性能封板。
- **验收项目**：
  1. WebGL2 页面不可见自动降频与 `prefers-reduced-motion` 实测；
  2. PC 经典老版（日/夜）与新版（`velvet` / `crystal` / `dense`、`mist` / `aurora`、日/夜）全套截屏与 X 光体检零 failures；
  3. 角色巡检（`channel_boss` / `channel_sales_mgr` / `channel_sales` / `channel_pm` / `channel_impl` / `channel_dev` / `channel_finance` + 跨单交付兼职）：零死按钮、零内层 403、零敏感金额泄露。

---

## 六、双维权限与防回归红线（施工 AI 必读）

1. **权限码只用库里真实存在的值**：
   - 私账：`channel:finance:secret`、`channel:debt:query`、`channel:debt:create`（库内不存在 `channel:ledger:query`）；
   - 售前与客户电话：`channel:finance:presales`、`channel:customer-contact:view`；
   - 合同与财务：`channel:finance:contract`、`channel:invoice:create`、`channel:receipt:confirm`、`channel:finance:cost-accounting`、`channel:finance:instruction:handle`；
   - 交付派单 vs 执行：`channel:delivery-item:create` 与 `channel:delivery-item:update-status` 严格区分；
   - 助手与收件：`channel:assistant:query`、`channel:inbox:query`、`channel:inbox:create`、`channel:inbox:adopt`、`channel:inbox:ignore`。
2. **禁止互斥判断**：全站与移动端严禁 `if (isFinance) ... else if (isPm)`，必须按 `useChannelPerm` 能力并集驱动；跨单操作按钮看后端返回的行级许可位（如 `canEditCommercial` / `canWriteCommercial` / `canManageProject`），严禁仅凭全局 `v-hasPermi` 亮着按钮导致点击 403。
3. **发布命令边界**：纯前端与 `/m/` 改动阶段统一跑 `bash deploy/deploy-live.sh --fe`；若当前工作区已有后端改动，未完成自测前严禁误发后端覆盖线上。

---

## 七、每阶段必跑门禁与验收命令（Definition of Done）

按顺序执行，严禁跳步或口头声称通过：

```bash
# 1. Web 前端 TypeScript 严格类型校验
cd web-admin && pnpm run ts:check

# 2. Stylelint / ESLint（改动样式与组件时校验）
cd web-admin && pnpm run lint:eslint:check && pnpm run lint:style:check

# 3. 移动端 /m/ 脚本语法校验（改动 web-admin/public/m/index.html 时必跑）
node -e 'const fs=require("fs"),h=fs.readFileSync("web-admin/public/m/index.html","utf8"),m=h.match(/<script>([\s\S]*?)<\/script>/);new Function(m[1]);console.log("MOBILE_JS_OK")'

# 4. 后端集成回归（仅当涉及后端或全站终验时运行，需本地 local-mysql8 运行）
bash backend/script/check-channel-services.sh

# 5. 前端静态包（含 /m/）原子发布上线与 HTTP 200 校验
bash deploy/deploy-live.sh --fe

# 6. 真机无头 Chrome 全站与弹窗视觉 X 光巡检
node backend/script/probe-live-ui.mjs --strict-all
# 仅测移动端时：
node backend/script/probe-live-ui.mjs --strict-mobile
# 定向抽检特定页面或弹窗/抽屉时：
node backend/script/probe-live-ui.mjs --only-extra --extra "/channel/finance|finance-modal|.el-button--primary"
node backend/script/probe-live-ui.mjs --only-extra --extra "/channel/dashboard|dash-night||dark"
```

---

## 八、各阶段验收自检表（施工 AI 交付前逐项核对）

| 核对项 | 达标标准 |
|---|---|
| 视觉减法 | 零 Emoji；零花哨渐变卡与糊影；零嵌套描边白卡；普通文字链接无底色/边框气泡 |
| 光学与主题 | 浅/深主题主字 >= 10:1、次字 >= 5.5:1；玻璃透明度不透传到文字；静奢雾光/极光幕布/3 档预设可实时切换持久化 |
| 经典老版保护 | 切至 `classic` 后 WebGL 画布卸载、左栏为经典深色 `#001529`、日间态不被误切暗黑 |
| 表格与弹窗 | 表头零截断；固定列背景不透明防叠字；95 个弹窗与抽屉无溢出裁切；输入框单层焦点环 |
| 移动端 `/m/` | 无旧墨绿控件残留；`#lensBar` 仅在首页；4 角色底栏按 `bootstrap` 渲染；实施/研发零金额与渠道名泄露 |
| 业务与权限 | 旧路由 `?tab=` 与书签无 404；兼职协作者跨单无死按钮 403；空价格显示 `-` 或 `—` 不按 `0` 计算 |
