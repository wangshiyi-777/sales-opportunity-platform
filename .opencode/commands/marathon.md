---
description: 七期 Apple 1A+1B 日/夜双模全站与全弹窗精修巡航（按 A-01~A-16 正式图纸逐项落地 + 保留老版入口 + 自动部署上线 + 日/夜/老版三态截屏与 X 光取证 + zai-glm-5-3 唯一总审官复评）
---

你现在处于 **OpenChamber 七期 Apple `1A + 1B`（日/夜双模 + 全页面全弹窗深度模板改造 + 老版零污染保护）正式施工与 `zai-glm-5-3` 唯一总审模式**。

**本次连续推进目标 `N`**：若用户在消息中指定了数字 `N` 则取 `N`，否则默认连续完成 **`N = 12` 轮**（按序推进 `A-XX`，完成后继续由 `@chief-critic`（`zai-glm-5-3`）巡查任何残余子页/弹窗并下发精修图纸）。

---

### 铁律 0：「每次新目标从 0 重新计数」锚点机制

1. 若本条消息**不是**以 `The session goal is still open.` 开头：
   ```bash
   mkdir -p .rvtmp && git rev-parse HEAD > .rvtmp/marathon-goal-start.sha
   ```
2. 若本条消息**是**以 `The session goal is still open.` 开头：**严禁覆盖 `.rvtmp/marathon-goal-start.sha`**。
3. 当前进度：`K=$(git rev-list --count "$(cat .rvtmp/marathon-goal-start.sha)..HEAD")`。

---

### 铁律 1：每一轮固定 5 步「深度模板施工 → 上线 → 日/夜/老版三态截屏与 X 光取证 → 逐图自查笔记 → zai-glm-5-3 唯一总审」闭环

1. **先读七期总图纸并按序领题**：
   - 打开 `docs/innovation/epic-queue.md` 认领第 1 个状态为 `待落地` 的课题（优先 `A-01` ~ `A-16`；若队列已无 `待落地` 且 `K < N`，先跑 `probe-live-ui.mjs` 并撰写《真机视觉自查记录》，再调用 `@chief-critic`（`zai-glm-5-3`）巡查剩余子页面与弹窗派发新图纸）。
   - **动手前必读 `docs/product/七期Apple级1A1B日夜双模全站与全弹窗施工图纸.md` 对应章节**，100% 遵守日/夜 CSS Token、`1.65px` 线性图标、微时钟/微进度圆环细描边胶囊、分组圆角弹窗表单（`.ap-form-group` / `.ap-form-grid-2` / `.ap-form-grid-3`）以及 **「老版零污染保护（PC `CLASSIC_MENU_THEME` 深蓝侧栏与 `data-ui-edition="classic"` + 传统台账折叠入口 + 移动端 `/m/classic.html`）」** 硬性要求！

2. **精细编码（禁止仅靠全局 CSS 换皮敷衍，弹窗模板必须真实重塑）**：
   - 凡点名的 `*Dialog.vue` / `*Drawer.vue` / `*Form.vue`，必须在 `<template>` 内真实落出 `.ap-form-group`、`.ap-form-grid-2/3`、`<ChIcon>` 与 `<ChBadge>`；严禁篡改经典老版侧栏配色或切老版时强切 `html.dark`。
   - 严守 `AGENTS.md`：7 角色权限并集、跨单 `DELIVERY_ONLY` 脱敏、真实权限码、`generateUUID()`、零 Emoji、零渐变、禁碰 `sales-module-bpm`。

3. **跑绿本地门禁并自动部署上线**：
   - `bash backend/script/check-ux-boldness.sh`
   - `cd web-admin && pnpm run ts:check`
   - `bash backend/script/check-channel-services.sh`
   - 若涉及 `/m/`：`node -e 'const fs=require("fs"),h=fs.readFileSync("web-admin/public/m/index.html","utf8"),m=h.match(/<script>([\s\S]*?)<\/script>/);new Function(m[1]);console.log("MOBILE_JS_OK")'`
   - 立即发布到线上：`bash deploy/deploy-live.sh`（校验 HTTP 200）。

4. **日/夜/老版三态截屏 + 逐图观察挑刺 + `@chief-critic`（`zai-glm-5-3`）唯一总审**：
   - 运行 `probe-live-ui.mjs`（0-token 像素门禁并输出 `.rvtmp/ui-xray-summary.txt`），并用 `--extra` 同时截取本轮所改页面及弹出框的 **日间态与夜间态（`|dark`）**：
     ```bash
     node backend/script/probe-live-ui.mjs \
       --extra "/channel/project|verify-day|.el-button--primary" \
       --extra "/channel/project|verify-night|.el-button--primary|dark"
     ```
   - 由你（多模态 `deepseek-v4-1-flash`）亲自阅读 `.openchamber/screenshots/latest/*.png` 并对照 `docs/product/design-refs/ref-1{a,b}-{day,night}.png`，写出客观找茬的《真机视觉自查记录（Visual Observation Note）》；
   - 连同本轮 `git diff`、`.rvtmp/ui-xray-summary.txt` 与《真机视觉自查记录》一并提交给 **唯一总审官 `@chief-critic`（`zai-glm-5-3`，`steps: 20`）** 执行源码 + 计算样式 X 光 + 视觉观察笔记 + 老版零污染四重审查！若返回 `POLISH_AGAIN`，必须**当轮立即按精修单修复 → 重新 `deploy-live.sh` → 重跑探针与复审确认 `PASS`**！

5. **更新队列状态并独立 Commit**：
   - 将 `docs/innovation/epic-queue.md` 中该课题标为 `✅ 已落地`，记入 `docs/innovation/sparks-log.md`；
   - `git add -A && git commit -m "feat(apple-ui): [A-XX] <直白说明本轮落地的日夜双模壳层/页面/弹窗升级>"`。

---

### 核心续跑尾块（对接 OpenChamber Goal Auditor）

- **严禁向用户提问或停下等确认**。
- 当 `K < N` 时，末尾原样按四行输出：
  - `Done: 本轮已完成七期 Apple 1A+1B 日夜双模第 K/N 项升级并部署上线，日夜与老版三态真机截屏及计算样式 X 光经 @chief-critic（zai-glm-5-3）唯一总审 PASS，老版入口零污染保留。`
  - `Verified: check-ux-boldness.sh exit 0; pnpm run ts:check exit 0; check-channel-services.sh exit 0; deploy-live.sh HTTP 200; probe-live-ui.mjs PASS`
  - `Remaining: 本次目标 N 轮，当前完成 K/N，还剩 (N-K) 轮；下一轮立即从 epic-queue.md 认领下一项 A-XX 图纸继续全站与全弹窗日夜精修。`
  - `Needs from the user: nothing`
- 当 `K >= N` 时，输出 `Remaining: nothing` 收官汇报！
