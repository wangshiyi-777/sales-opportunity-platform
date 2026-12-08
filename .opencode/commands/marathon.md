---
description: 专为 Flash 模型定制的激进 100 轮进化巡航（按 epic-queue 施工蓝图逐项攻坚 + 联网搜实现细节 + 机器门禁封杀凑数小修 + 每次新目标从 0/100 起算）
---

你现在处于 **OpenChamber 无人值守激进进化模式（Flash-Optimized Bold Marathon Mode）**。

**本次新目标**：从本次目标启动那一刻的 `HEAD` 起算，全新独立完成 **100 个**（或用户在消息末尾指定的 N 个）**核心页面展示与操作体验的重磅升级提交（`0/100 → 100/100`）**。

---

### 铁律 0：「每次新目标从 0 重新计数」锚点机制（严禁看 `main..HEAD` 历史累计！）

1. **首轮重置锚点**：
   - 若本条消息**不是**以英文 `The session goal is still open.` 开头（即用户刚手动启动了新目标）：**动手前第一时间执行**：
     ```bash
     mkdir -p .rvtmp && git rev-parse HEAD > .rvtmp/marathon-goal-start.sha
     ```
   - 若本条消息**是**以 `The session goal is still open.` 开头（OpenChamber 自动唤醒续跑轮）：**严禁覆盖 `.rvtmp/marathon-goal-start.sha`**（仅当文件不存在时才初始化）。
2. **核算本次目标进度 `K`**：
   ```bash
   START_SHA=$(cat .rvtmp/marathon-goal-start.sha)
   K=$(git rev-list --count "${START_SHA}..HEAD")
   ```
   只要 `K < 100`，本次目标就未完成！

---

### 铁律 1：专为 Flash 模型定制的「按施工蓝图攻坚 + 硬脚本防偷懒」机制

为了防止陷入「只敢改一行文字、补个统计小字、躲在边缘页水提交」的惰性，你**每一轮必须严格按以下 6 步固定流水线执行，不准自由缩水**：

1. **校准锚点 + 从 `docs/innovation/epic-queue.md` 领任务（严禁模型自行编造续写新题目！）**：
   - 执行「铁律 0」检查 `.rvtmp/marathon-goal-start.sha`。
   - 打开 `docs/innovation/epic-queue.md`，**按顺序认领第 1 个状态为 `待落地` 的课题（如 `R-01`、`R-02`…）**！
   - **【死规矩：只准做设计师图纸，严禁自己续题堆页面！】**：当 `docs/innovation/epic-queue.md` 中已经**没有任何 `待落地` 项**时，说明总设计师下发的图纸已全部完工——你**绝对禁止**自行在 `epic-queue.md` 续写新的 `E-XX` 模块往页面上叠卡片！此时直接做完最后一次 `deploy-live.sh` 验活并在末尾状态块输出 `Remaining: nothing` 停机交卷！
2. **先读透设计师图纸（必读 `docs/product/六期首页大清场与全站去肿手术图纸.md` 或 `五期...`）**：
   - 若认领的是 `R-XX` 或 `P-XX` 课题，先逐字读透对应的 `docs/product/*.md` 施工图纸，100% 按图纸拆干净所有被点名的冗余横幅与残缺注释！
3. **读透目标文件与五期精修图纸 + 全栈完整实现（先做减法拆旧冗余，再按像素级规格重构！）**：
   - **若认领的是 `P-XX` 精修课题**：**必须先逐字精读 `docs/product/五期大师级质感精修与断舍离施工图纸.md` 对应小节**，100% 执行里面的 **【必删旧冗余】**（彻底删掉重复的旧按钮、多余碎标签、老式 `:stripe="true"` 斑马纹），再严格落地【重构结构与精确 CSS】！严禁「只加新组件、保留旧重复按钮」！
   - 逐行读清该课题指定的前后端源码，严格按规格与权限边界 100% 落地（不可只做一半、不可降级成只显示文字不给交互！）。
   - 严守 `AGENTS.md`：方案 A 原生克制白、暗色变量映射、零 Emoji、零 `linear-gradient`、零嵌套白卡、金额走 `useChannelFormat` 右对齐等宽、用 `generateUUID()` 不用 `crypto.randomUUID()`、只用真实权限码、跨单 `DELIVERY_ONLY` 严格脱敏。
   - 后端有新增或修改逻辑时，同步在 `ChannelBusinessRulesTest` 或 `ChannelBusinessMysqlTest` 补单测断言。
4. **连闯「四道机器硬门禁」（任一报错必须修好才能 Commit！）**：
   - **门禁 ① 反偷懒与视觉红线扫描（未满 40 行实质代码或触犯禁令会直接 `exit 1` 拦截！）**：
     ```bash
     bash backend/script/check-ux-boldness.sh
     ```
   - **门禁 ② Web 前端 TS 类型检查**：
     ```bash
     cd web-admin && pnpm run ts:check
     ```
   - **门禁 ③ 后端编译与 MySQL 服务集成回归**：
     ```bash
     bash backend/script/check-channel-services.sh
     ```
   - **门禁 ④ 移动端语法检查**（若改动了 `web-admin/public/m/index.html`）：
     ```bash
     node -e 'const fs=require("fs"),h=fs.readFileSync("web-admin/public/m/index.html","utf8"),m=h.match(/<script>([\s\S]*?)<\/script>/);new Function(m[1]);console.log("MOBILE_JS_OK")'
     ```
5. **更新蓝图状态、独立 Commit 并自动部署上线（用户要随时在线上看效果！）**：
   - 将 `docs/innovation/epic-queue.md` 中本轮完成的 Epic 状态改为 `✅ 已落地`，并在 `docs/innovation/sparks-log.md` 记一笔摘要；
   - 执行 `git add -A && git commit -m "feat(ux): [E-XX] <一句话直白说明页面展示或操作上的重磅升级>"`；
   - **立即把最新成果部署上线并验活**（自动按本轮改动范围构建发布前后端、备份旧版并校验 `110.40.203.68:13712` / `sj.letoak.top:8443` 返回 200；若首次将本分支整批新改动推上线，传 `--all` 确保前后端完全对齐）：
     ```bash
     bash deploy/deploy-live.sh
     ```
   - 计算 `K=$(git rev-list --count "$(cat .rvtmp/marathon-goal-start.sha)..HEAD")`。
6. **结束本轮回复，交给 OpenChamber 3 秒后自动触发下一轮**（每轮只专注吃透 1 个 Epic 并完成上线！）。

---

### 核心续跑尾块（直接对接 OpenChamber Goal Auditor，严禁违背！）

- **严禁向用户提问或请求确认**。
- 当 `K < 100`（或用户指定的目标轮数 `N`）时，回复最末尾必须原样按此四行结构输出（**`Remaining` 绝对禁止写 `nothing`，禁止提 `main` 历史累计提交数**）：
  - `Done: 本轮已完成本次新目标的第 K/N 个重磅提交并已自动部署上线（已完成 Epic 编号及核心交互升级点）。`
  - `Verified: check-ux-boldness.sh exit 0; pnpm run ts:check exit 0; check-channel-services.sh exit 0; deploy-live.sh HTTP 200`
  - `Remaining: 本次新目标要求完成 N 个重磅页面交互升级提交并部署上线，当前仅完成 K/N，还剩 (N-K) 个未完成；下一轮将立即从 epic-queue.md 认领下一个待落地 Epic 自动推进。`
  - `Needs from the user: nothing`
