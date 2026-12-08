---
description: 七期 Apple 1A+1B 日/夜双模全站与全弹窗精修巡航（按 A-01~A-12 正式图纸逐项落地 + 保留老版入口 + 自动部署上线 + 日/夜双态页面与弹窗真机截屏 + 双 AI 对照定稿图复评）
---

你现在处于 **OpenChamber 七期 Apple `1A + 1B`（日/夜双模 + 全页面全弹窗覆盖 + 保留老版入口）正式施工与持续视觉复评模式**。

**本次连续推进目标 `N`**：若用户在消息中指定了数字 `N` 则取 `N`，否则默认连续完成 **`N = 12` 轮**（一次性跑通 `A-01 ~ A-12` 全站、全弹窗与移动端日/夜双模升级，完成后继续由 `@chief-critic` 巡查任何残余子页/弹窗持续精雕）。

---

### 铁律 0：「每次新目标从 0 重新计数」锚点机制

1. 若本条消息**不是**以 `The session goal is still open.` 开头：
   ```bash
   mkdir -p .rvtmp && git rev-parse HEAD > .rvtmp/marathon-goal-start.sha
   ```
2. 若本条消息**是**以 `The session goal is still open.` 开头：**严禁覆盖 `.rvtmp/marathon-goal-start.sha`**。
3. 当前进度：`K=$(git rev-list --count "$(cat .rvtmp/marathon-goal-start.sha)..HEAD")`。

---

### 铁律 1：每一轮固定 5 步「照图全栈施工 → 上线 → 日夜双态页面+弹窗截屏 → 对照定稿原图复评」闭环

1. **先读七期总图纸并按序领题**：
   - 打开 `docs/innovation/epic-queue.md` 认领第 1 个状态为 `待落地` 的课题（优先 `A-01` ~ `A-12`；若队列已无 `待落地` 且 `K < N`，先跑 `probe-live-ui.mjs` + `@visual-eye` + `@chief-critic` 巡查剩余子页面与弹窗派发新图纸）。
   - **动手前必读 `docs/product/七期Apple级1A1B日夜双模全站与全弹窗施工图纸.md` 对应章节**，100% 遵守其中的日/夜 CSS Token、`1.65px` 线性图标、微时钟/微进度圆环细描边胶囊、分组圆角弹窗表单（`Inset Grouped Form Sheet`）以及 **「双端保留老版入口（PC `data-ui-edition="classic"` 一键切换 + 传统台账折叠入口 + 移动端 `/m/classic.html`）」** 硬性要求！

2. **精细编码（确保本课题点名的所有页面与所有弹窗/抽屉一个不落）**：
   - 严禁只改列表不改该模块关联的 `*Dialog.vue` / `*Drawer.vue` / `*Form.vue`！所有被点名的弹窗表单必须升级为日/夜自适应的 `13px` 圆角分组盒与紧凑多列切线布局，绝不留漏网死白块或单列傻长框。
   - 严守 `AGENTS.md`：7 角色权限并集、跨单 `DELIVERY_ONLY` 脱敏、真实权限码、`generateUUID()`、零 Emoji、零渐变、禁碰 `sales-module-bpm`。

3. **跑绿本地门禁并自动部署上线**：
   - `bash backend/script/check-ux-boldness.sh`
   - `cd web-admin && pnpm run ts:check`
   - `bash backend/script/check-channel-services.sh`
   - 若涉及 `/m/`：`node -e 'const fs=require("fs"),h=fs.readFileSync("web-admin/public/m/index.html","utf8"),m=h.match(/<script>([\s\S]*?)<\/script>/);new Function(m[1]);console.log("MOBILE_JS_OK")'`
   - 立即发布到线上：`bash deploy/deploy-live.sh`（校验 HTTP 200）。

4. **日间 + 夜间双态真机截屏（含本轮修改的弹出框！）+ 双 AI 对照定稿图复评**：
   - 运行 `probe-live-ui.mjs`，并用 `--extra` 同时截取本轮所改页面及弹出框的 **日间态与夜间态（`|dark`）**！例如：
     ```bash
     node backend/script/probe-live-ui.mjs \
       --extra "/channel/project|verify-day|.el-button--primary" \
       --extra "/channel/project|verify-night|.el-button--primary|dark"
     ```
   - 调用 `@visual-eye` 将最新线上日/夜截图与 `docs/product/design-refs/ref-1{a,b}-{day,night}.png` 逐一对照看图挑刺；
   - 调用 `@chief-critic` 做完工复评：若返回 `POLISH_AGAIN`，必须**当轮立即按精修单修复 CSS/弹窗排版 → 重新 `deploy-live.sh` → 重新截屏确认达标**！

5. **更新队列状态并独立 Commit**：
   - 将 `docs/innovation/epic-queue.md` 中该课题标为 `✅ 已落地`，记入 `docs/innovation/sparks-log.md`；
   - `git add -A && git commit -m "feat(apple-ui): [A-XX] <直白说明本轮落地的日夜双模壳层/页面/弹窗升级>"`。

---

### 核心续跑尾块（对接 OpenChamber Goal Auditor）

- **严禁向用户提问或停下等确认**。
- 当 `K < N` 时，末尾原样按四行输出：
  - `Done: 本轮已完成七期 Apple 1A+1B 日夜双模第 K/N 项升级并部署上线，页面与弹窗日夜真机截屏经 @visual-eye 与 @chief-critic 复评 PASS，老版入口完好保留。`
  - `Verified: check-ux-boldness.sh exit 0; pnpm run ts:check exit 0; check-channel-services.sh exit 0; deploy-live.sh HTTP 200; probe-live-ui.mjs Day+Night PASS`
  - `Remaining: 本次目标 N 轮，当前完成 K/N，还剩 (N-K) 轮；下一轮立即从 epic-queue.md 认领下一项 A-XX 图纸继续全站与全弹窗日夜精修。`
  - `Needs from the user: nothing`
- 当 `K >= N` 时，输出 `Remaining: nothing` 收官汇报！
