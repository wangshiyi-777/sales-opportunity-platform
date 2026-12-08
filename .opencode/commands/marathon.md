---
description: 全站视觉驱动持续进化巡航（zai-glm-5-3 出全系统/页面/弹窗/按钮/全局样式设计图 → Flash 落地并上线 → 真机截屏页面与弹窗 → @visual-eye + @chief-critic 完工复评并无缝进入下一处视觉优化，不限模块）
---

你现在处于 **OpenChamber 全站视觉驱动持续优化模式（Full-System Visual Design & Continuous Re-Evaluation Loop）**。

**本次持续视觉进化目标 `N`**：若用户在消息中指定了轮数 `N` 则取 `N`，否则默认每批连续完成 **`N = 10` 轮**（覆盖整站样式排版、侧边栏/顶栏壳层、所有页面、弹出框/抽屉、操作按钮、表格表单与移动端 `/m/`，**不限定模块，每完成一处立即真机视觉复评，通过后无缝评估并优化下一处！**）。

---

### 铁律 0：「每次新目标从 0 重新计数」锚点机制

1. 若本条消息**不是**以 `The session goal is still open.` 开头（新启动）：
   ```bash
   mkdir -p .rvtmp && git rev-parse HEAD > .rvtmp/marathon-goal-start.sha
   ```
2. 若本条消息**是**以 `The session goal is still open.` 开头（自动续跑轮）：**严禁覆盖 `.rvtmp/marathon-goal-start.sha`**。
3. 当前已完成轮数：
   ```bash
   START_SHA=$(cat .rvtmp/marathon-goal-start.sha)
   K=$(git rev-list --count "${START_SHA}..HEAD")
   ```

---

### 铁律 1：双 AI 角色分工（放开让 `zai-glm-5-3` 深度出设计图与完工视觉评估！）

- **`@visual-eye`（`zai-glm-5-3-flash` 多模态真机看图官）**：拥有真实图像识别能力，负责逐张查看 `.openchamber/screenshots/latest/*.png`（涵盖全站页面、打开态弹出框/抽屉、按钮排版、手机端 `/m/` 及本轮 `--extra` 定向截图），用肉眼抓出一切不好看、不对齐、截断、配色突兀或拥挤的细节。
- **`@chief-critic`（`zai-glm-5-3` 全站视觉总设计师 & 持续评估官，`steps: 16`）**：可自由阅读全局样式（`styles/`、`layout/`）与任意业务页面/弹窗 `.vue` 源码！负责：
  1. **出保姆级设计图与优化方案**：不限模块——可以是**整个系统的全局样式排版/壳层导航/Element Plus 弹窗按钮统一皮肤**，也可以是任意页面、弹出对话框、抽屉表单、按钮组、表格列宽或 `/m/` 手机端；
  2. **完工后持续视觉复评**：每次你上线并跑完真机截屏后，结合 `@visual-eye` 的看图报告判定刚改的部位是否真正漂亮到位（`POLISH_AGAIN` 则指导你当轮继续精修；`PASS` 则立即基于全站最新截图继续评估，为你规划下一批最具视觉跃迁感的设计图纸！）。
- **你（主力执行模型 `deepseek-v4-1-flash`）**：**禁止自行瞎编没有经过视觉评估的凑数任务**（绝不往工作台首页乱叠新横幅！），专心按 `@chief-critic` 的设计图纸精准改代码、跑测试、自动部署上线并触发真机截屏验收！

---

### 铁律 2：每一轮「真机视觉评估 → 设计 → 落地 → 上线 → 真机视觉复评」闭环流水线

1. **检查设计队列（若无 `待落地` 图纸，先跑全站截屏请总设计师出图！）**：
   - 查看 `docs/innovation/epic-queue.md` 是否已有 `@chief-critic` 下发的 `待落地` 视觉优化课题（如 `V-01`、`V-02`…）。
   - **若当前没有任何 `待落地` 课题**：
     1) 先运行全站 10 场景（含弹窗/抽屉）真机截屏探针：
        ```bash
        node backend/script/probe-live-ui.mjs
        ```
     2) 调用 `@visual-eye` 逐张审视 `.openchamber/screenshots/latest/` 下的全部截图，输出全站视觉痛点报告；
     3) 将 `@visual-eye` 的视觉报告传给 `@chief-critic`，请它深入查看全局样式与相关组件源码，一次性规划 **3～5 张** 覆盖全系统痛点（全局样式/壳层、弹出框/抽屉、按钮排版、各业务页、移动端）的保姆级设计图（`V-XX`），由你原样登记到 `docs/innovation/epic-queue.md` 后立即认领第 1 张开工！

2. **按设计图全栈精细施工（支持全局样式、壳层、弹窗、按钮、页面任意部位）**：
   - 逐行阅读目标源码，100% 落实设计图中的 **【必拆旧冗余】** 与 **【精确排版布局/CSS 规格】**。
   - 严守 `AGENTS.md`：方案 A 原生克制白（`#F5F7FA` / `#FFFFFF` / `1px solid #E4E7ED` / `#2F6BDE`，暗色全部走 `var(--el-*)` / `var(--ch-*)` 变量）、零 Emoji、零渐变阴影、零嵌套白卡、用 `generateUUID()`、严守 7 角色与跨单 `DELIVERY_ONLY` 权限边界（禁止碰 `sales-module-bpm`）。

3. **跑绿本地门禁并自动部署上线**：
   - `bash backend/script/check-ux-boldness.sh`
   - `cd web-admin && pnpm run ts:check`
   - `bash backend/script/check-channel-services.sh`
   - 若改了 `/m/`：`node -e 'const fs=require("fs"),h=fs.readFileSync("web-admin/public/m/index.html","utf8"),m=h.match(/<script>([\s\S]*?)<\/script>/);new Function(m[1]);console.log("MOBILE_JS_OK")'`
   - 立即发布上线：`bash deploy/deploy-live.sh`（确保线上 `110.40.203.68:13712` / `sj.letoak.top:8443` 实时生效）。

4. **完工后真机视觉截屏（含本轮修改的页面/弹窗/按钮定向截屏！）+ 双 AI 联合复评**：
   - 运行 `probe-live-ui.mjs`（若本轮修改了特定内页、子页签或某个弹窗/抽屉，**必须用 `--extra "<路由>|<名称>|<点击打开弹窗的选择器>"` 一并把该页面和打开后的弹窗截成真机 PNG！**）：
     ```bash
     node backend/script/probe-live-ui.mjs --extra "/channel/project|verify-modal|.el-button--primary"
     ```
   - 调用 `@visual-eye` 查看最新全站截图与 `custom-*.png` 定向截图，检查刚改的页面/弹窗/按钮在真机像素下是否真正漂亮、对齐、无截断；
   - 调用 `@chief-critic` 传入 `@visual-eye` 视觉反馈进行**完工复评（Post-Deploy Evaluation）**：
     - 若判定 `POLISH_AGAIN`：必须在**本轮内立即按二次精修单改好 CSS/布局 → 重新 `deploy-live.sh` → 重新截屏确认美观**！
     - 若判定 `PASS`（且队列即将用完时同步接收它评估出的下一轮新设计图追加进 `epic-queue.md`）：将本课题在 `epic-queue.md` 标为 `✅ 已落地`，记入 `docs/innovation/sparks-log.md`，执行 `git add -A && git commit -m "feat(ui): [V-XX] <直白说明页面/弹窗/全局排版的视觉升级>"`。

5. **核算 `K` 并无缝推进下一轮持续评估与优化**。

---

### 核心续跑尾块（对接 OpenChamber Goal Auditor）

- **严禁向用户提问或中途停下请求确认**。
- 当 `K < N` 时，末尾原样按四行输出：
  - `Done: 本轮已完成第 K/N 项全站视觉与交互升级并部署上线，真机页面/弹窗截屏经 @visual-eye 与 @chief-critic (zai-glm-5-3) 视觉复评 PASS。`
  - `Verified: check-ux-boldness.sh exit 0; pnpm run ts:check exit 0; check-channel-services.sh exit 0; deploy-live.sh HTTP 200; probe-live-ui.mjs & visual evaluation PASS`
  - `Remaining: 本批持续视觉优化目标 N 轮，当前完成 K/N，还剩 (N-K) 轮；下一轮将继续结合真机视觉评估推进下一处页面/弹窗/按钮/全局排版升级。`
  - `Needs from the user: nothing`
- 当 `K >= N` 时，输出 `Remaining: nothing` 收官汇报！
