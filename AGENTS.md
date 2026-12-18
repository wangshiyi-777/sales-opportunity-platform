# AGENTS.md — 渠道商机管理平台 AI 协作与自我进化宪法

> 本文件由 OpenChamber / OpenCode 在每次会话启动与 Session Goal 评估时自动加载。任何自动修复、重构或「寻找新亮点」任务均须严格遵守本文件。

---

## 1. 项目定位与技术栈

- **业务本质**：面向渠道合作型软件项目（电信等渠道 → 我方交付）的内部经营主账本，核心管好四件事：**谈（商机/拿单）→ 签（上下游合同）→ 交付（里程碑/范围门禁）→ 收（开票/回款/渠道欠款/项目损益）**。
- **后端**：`backend/`（Spring Boot 4.1 + JDK 25 + MyBatis-Plus + JdbcTemplate + MySQL 8.4 + Redis 7），核心模块在 `backend/sales-module-channel` 与 `backend/sales-module-agent`。
- **Web 端**：`web-admin/`（Vue 3 + TypeScript + Vite + Element Plus，包管理用 `pnpm`）。
- **移动端 H5**：`web-admin/public/m/index.html`（单文件原生 JS 工作台，随静态产物发布在 `/m/`）。

---

## 2. 视觉与产品减法铁律（一票否决）

详细规范见 `docs/product/UI视觉升级与设计规范.md` 与 `docs/product/四期界面减法降噪与双维权限细化方案.md`：

1. **方案 A · 原生克制白**：浅灰画布 `#F5F7FA` + 纯白容器 `#FFFFFF` + `1px solid #E4E7ED` 细边框 + 主色 `#2F6BDE`（暗色模式全部走 `var(--el-*)` 变量映射，严禁写死白底/黑字）。
2. **四零禁令**：
   - **零 Emoji**（全站及 `/m/` 严禁出现任何表情符号或花哨字符图标）；
   - **零花哨渐变与脏重糊影**（禁用 `linear-gradient` 装饰卡与大范围脏重 `box-shadow` 糊影；Apple 版允许使用 `apple-edition.scss` 统一的克制微光学层影 `--ap-shadow-stage/card/ctrl/knob/primary/float/drawer`（透明度 ≤ 12%）与顶部 `1px` 陶瓷/高光切线来拉出层次）；
   - **零嵌套卡片**（白底卡片内严禁再套一层带边框白卡片，内部分组只用标题 + 细分割线）；
   - **零会计/管理黑话**（一律说人话：用「还欠 / 约定价 / 谁干了多少 / 已定待补合同」，不用「销项净额 / 赋能 / 抓手 / 驾驶舱」）。
3. **导航不膨胀原则**：左栏主入口固定极简结构（工作台 / 项目 / 渠道 / 财务 / 复盘 / 设置）。**探索新亮点时严禁新增一级菜单**，新能力必须做成「场景内按需浮现」（如拖入文件时触发、逾期行旁浮现动作、选择器旁一行提示）。
4. **金额与时间格式唯一入口**：Web 端统一走 `useChannelFormat.ts`（`formatWan` / `formatAmount` / `formatDateTime`），金额列一律右对齐 + `font-variant-numeric: tabular-nums`；严禁把 `NULL` 价格当 `0` 计算。

---

## 3. 双维权限铁律（功能权限 × 单据关系）

系统有 **7 个标准角色**（支持一人多职，能力取并集，**严禁用 `if (isFinance) ... else if (isPm)` 互斥分支**）：
`channel_boss`（总控）、`channel_sales_mgr`（商务主管，`data_scope=4` 部门范围但不看老板私账）、`channel_sales`（商务跟单，`data_scope=5`）、`channel_pm`（交付 PM）、`channel_impl`（现场实施，可看最终客户电话、零金额）、`channel_dev`（研发，零客户电话、零金额）、`channel_finance`（财务，起点过滤为已签本方合同或有待办财务指令）。

写任何前后端代码前必须核对以下三条：

1. **只用库里真实存在的权限码，严禁臆造**：
   - 老板底账/电信欠款：`channel:finance:secret`、`channel:debt:query`、`channel:debt:create`（注意：库里**不存在** `channel:ledger:query`，判断私账一律用 `channel:debt:query` 或 `channel:finance:secret`！）
   - 售前与客户电话：`channel:finance:presales`、`channel:customer-contact:view`
   - 合同与财务经办：`channel:finance:contract`、`channel:invoice:create`、`channel:receipt:confirm`、`channel:finance:cost-accounting`
   - 交付派单 vs 流转：`channel:delivery-item:create`（派单，仅总控/PM）与 `channel:delivery-item:update-status`（本人流转，实施/研发可用）必须严格区分
   - 助手与收件：`channel:assistant:query`、`channel:inbox:query`、`channel:inbox:create`、`channel:inbox:adopt`、`channel:inbox:ignore`
2. **跨单脱敏看本单关系（`ChannelAccessContext.Relation`）**：
   - 「商务+实施」兼职员工打开**同事负责的商机**（自己在里面只是 `DELIVERY_ONLY` 交付成员）时，后端必须用 `ChannelPriceMasker.maskFor` 抹除渠道名与全部价格/合同金额，前端按钮必须看行级许可位（`canWriteCommercial === true` / `canManageProject === true`），严禁只看全局 `v-hasPermi` 导致亮着按钮点下去 403。
3. **内外层鉴权一致，原生 SQL 必带租户与可见性**：
   - 外层放行了协作者（如 `requireOpportunityOrAssignee`），内层调用的 Service 严禁再调 `lockOpportunity` 把人拦成 403；
   - 所有 `JdbcTemplate` 原生 SQL 必须显式带 `tenant_id = ? AND deleted = 0` 及 `businessGuard.visibility(...)`。

---

## 4. 安全边界与多会话禁令

- **禁止触碰**：`backend/sales-module-bpm`；严禁在线上库执行删表/清空业务数据等破坏性 SQL（所有增量 SQL 必须幂等可重跑）。
- **自动部署上线要求**：用户要求每次跑完改动必须同步部署到线上环境（`110.40.203.68:13712` / `https://sj.letoak.top:8443`）以便随时打开浏览器看真实效果。统一通过 `bash deploy/deploy-live.sh` 执行备份、原子发布与 HTTP 200 健康检查（启动异常会自动回滚上一版 jar）。
- **多 Worktree 安全**：严禁使用 `git stash`、`git reset --hard` 清空未跟踪文件或强推 `main`。
- **兼容路由**：收敛旧页面只改菜单 `visible = b'0'`，不要物理删除路由组件导致书签 404。
- **HTTP 环境兼容**：前端生成幂等键统一用 `@/utils` 的 `generateUUID()`，严禁裸调 `crypto.randomUUID()`（非 HTTPS 测试站会报错）。
- **大文件拆分原则**：超过 600 行的 `.vue` / `.java` 文件，新增复杂交互必须拆分为职责单一的独立子组件/辅助类，禁止把大文件越堆越臃肿。

---

## 5. 完工必跑门禁与自动上线（Definition of Done）

任何代码修改在宣告完成前，必须依次实跑通过以下本地门禁并完成自动部署上线（不可跳步、不可口头声称通过）：

1. **后端编译与服务集成回归**（需本地 `local-mysql8` 容器运行）：
   ```bash
   bash backend/script/check-channel-services.sh
   ```
2. **Web 前端 TypeScript 类型检查**：
   ```bash
   cd web-admin && pnpm run ts:check
   ```
3. **Web 前端单元测试**（`useChannelFormat` / 路由重定向 / 兼容路由映射等纯逻辑用例）：
   ```bash
   cd web-admin && pnpm run test:unit
   ```
4. **移动端 `/m/` 脚本语法检查**（若改动了 `web-admin/public/m/index.html`）：
   ```bash
   node -e 'const fs=require("fs"),h=fs.readFileSync("web-admin/public/m/index.html","utf8"),m=h.match(/<script>([\s\S]*?)<\/script>/);new Function(m[1]);console.log("MOBILE_JS_OK")'
   ```
5. **自动部署上线并校验 HTTP 200**：
   ```bash
   bash deploy/deploy-live.sh
   ```
6. **全场景真机视觉驱动与四角色协同总审闭环**（不限模块：整站全局样式/壳层导航、全部页面、全部弹出框/抽屉、经典老版零污染与移动端 `/m/` 均适用）：
   - **默认长期协作四角色分工（T3 Code `delegate_task` → `opencode` provider，严禁混用或擅自替换角色）**：
     - **主对话总控（当前主会话 Agent）**：只负责任务拆解、通过 `delegate_task` 调度以下角色、合并问题清单、推动打回循环与最终总结交付，**严禁主对话亲自大面积读写业务源码**（仅允许处理评审后的 1~2 行极小收尾修补或跑只读核验）；
     - **代码开发（`magpie/mistral-vibe/deepseek-v4-1-flash-1017`，`agent: "build"`）**：唯一全栈写码、跑本地门禁、`deploy-live.sh` 上线、`probe-live-ui.mjs` 截屏与回归测试执行者，**严禁自评 `PASS`**；
     - **视觉识别与找茬（双模型并行只读，`agent: "plan"`）**：凡涉及 UI/样式/交互改动，**并行**派发 `magpie/raccoon/sn-deepseek-v4-1-flash-1017` 与 `magpie/raccoon/sn-minimax-m4` 只读审阅 `.openchamber/screenshots/latest/*.png`（及定向截图）与 `.rvtmp/ui-xray-summary.txt`，逐图找茬并输出客观 P0/P1/P2《视觉观察与问题清单》，**只提问题、不改代码、严禁下 `PASS` 终审结论**（纯后端无 UI 改动时自动跳过）；
     - **评审与质量把控（`magpie/kiro/claude-opus-5.5`，`agent: "plan"`，只读）**：独立审阅代码改动、双维权限安全、门禁实跑结果、经典老版零污染保护以及双视觉合并后的问题清单，**唯一拥有 `PASS` / `POLISH_AGAIN` 裁决权，严禁亲自修改业务文件**。
     - （注：完整 SOP 见 `.agents/skills/multi-model-dev-pipeline/SKILL.md` 及本机全局 `~/.gemini/config/skills/multi-model-dev-pipeline/SKILL.md`；如直接在独立 OpenCode CLI 中运行 `/marathon` / `/review` / `/spark` 等旧命令，则继续兼容 `opencode.json` 原有子代理配置。）
   - 凡涉及任何界面、弹窗、按钮或全局样式改动，部署后必由代码开发角色实跑全站+交互态+老版三态无头 Chrome 探针（产出 0-token 像素门禁与 `.rvtmp/ui-xray-summary.txt` 计算样式 X 光报告；涉及移动端 `/m/` 加 `--strict-mobile`，全站终验加 `--strict-all`；若改了特定页面或弹窗，传 `--extra "<路由>|<名称>|<点击打开弹窗选择器>"` 与 `|dark` 定向截屏）：
     ```bash
     node backend/script/probe-live-ui.mjs
     ```
   - 若 Claude Opus 5.5 评审裁决为 `POLISH_AGAIN`，由主控打回 `magpie/mistral-vibe/deepseek-v4-1-flash-1017` 整改、重新跑门禁并 `deploy-live.sh` 上线、必要时双视觉重看，再新建 `delegate_task` 交 Claude Opus 5.5 复审直至 `PASS`（严禁仅靠全局 CSS 敷衍弹窗或改动经典老版默认体验）。

---

## 6. 快捷进化命令索引

- `/marathon`（定义于 `.opencode/commands/marathon.md`）：八期全站像素级重塑与移动端推倒重建巡航（主对话 `zai-glm-5-3` 总控 → `@coder` `deepseek-v4-1-flash-1017` 照图纸落地/上线/截屏 → `@vision` `zai-glm-5-3-flash` 识图挑刺 → `@chief-critic` `zai-glm-5-3` 唯一总审通过后推进，默认连续 14 轮）。
- `/review`（定义于 `.opencode/commands/review.md`）：全站 13+ 场景（含开票固定列、弹窗/抽屉、移动端 `/m/` 与经典老版）真机截屏 + `--strict-all` X 光大体检 + `@vision` 逐图挑刺 + `@chief-critic`（`zai-glm-5-3`）出深度图纸并由 `@coder` 启动首轮优化。
- `/spark`（定义于 `.opencode/commands/spark.md`）：单轮全流程视觉驱动升级（`@coder` 采图 + `@vision` 看图挑刺 → `@chief-critic` 出方案 → `@coder` 落地并上线 → `@vision` 复看 + `@chief-critic` 总审打磨到位）。
- `/heal`（定义于 `.opencode/commands/heal.md`）：分批自动消解 `docs/代码审查问题清单-20261202.md` 中的数据/权限/并发隐患并补齐回归单测。
- `/patrol`（定义于 `.opencode/commands/patrol.md`）：对 7 角色 + 跨单兼职做一轮「零死按钮、零内层 403、零敏感金额泄露」专项巡检。
