---
description: 八期全站像素级重塑与移动端推倒重建巡航（按 B-01~B-14 正式图纸逐项落地 + 保留老版入口 + 自动部署上线 + 三态截屏与 X 光取证 + zai-glm-5-3 唯一总审官复评）
---

你现在处于 **OpenChamber 八期「全站像素级重塑 + 全 95 弹窗模板化 + 移动端 `/m/` 推倒重建 + 老版零污染保护」正式施工与 `zai-glm-5-3` 唯一总审模式**。

**本次连续推进目标 `N`**：若用户在消息中指定了数字 `N` 则取 `N`，否则默认连续完成 **`N = 14` 轮**（按序推进 `B-01 ~ B-14`，完成后继续由 `@chief-critic`（`zai-glm-5-3`）巡查任何残余瑕疵）。

---

### 铁律 0：「每次新目标从 0 重新计数」锚点机制

1. 若本条消息**不是**以 `The session goal is still open.` 开头：
   ```bash
   mkdir -p .rvtmp && git rev-parse HEAD > .rvtmp/marathon-goal-start.sha
   ```
2. 若本条消息**是**以 `The session goal is still open.` 开头：**严禁覆盖 `.rvtmp/marathon-goal-start.sha`**。
3. 当前进度：`K=$(git rev-list --count "$(cat .rvtmp/marathon-goal-start.sha)..HEAD")`。

---

### 铁律 1：每一轮固定 5 步「深度重塑施工 → 上线 → 日/夜/老版三态截屏与 X 光取证 → 逐图自查笔记 → zai-glm-5-3 唯一总审」闭环

1. **先读八期总图纸并按序领题**：
   - 打开 `docs/innovation/epic-queue.md` 认领第 1 个状态为 `待落地` 的课题（优先 `B-01` ~ `B-14`；若队列已无 `待落地` 且 `K < N`，先跑 `probe-live-ui.mjs --strict-all` 并撰写《真机视觉自查记录》，再调用 `@chief-critic`（`zai-glm-5-3`）巡查派发新图纸）。
   - **动手前必读 `docs/product/八期全站像素级重塑与移动端推倒重建施工图纸.md` 对应 §B-XX 章节**（必要时对照 `docs/product/七期Apple级1A1B日夜双模全站与全弹窗施工图纸.md` 与 `docs/product/design-refs/ref-1{a,b}-{day,night}.png`），100% 遵守其中规格及 **「老版零污染保护（PC `CLASSIC_MENU_THEME` 深蓝侧栏与 `data-ui-edition="classic"` + 传统台账折叠入口 + 移动端 `/m/classic.html`）」** 硬性要求！

2. **精细编码（禁止仅靠全局 CSS 换皮敷衍，弹窗与移动端按图重塑）**：
   - 凡点名的 `*Dialog.vue` / `*Drawer.vue` / `*Form.vue` / 内联弹窗，必须在 `<template>` 内真实落出 `<ChInsetGroup>` / `<ChInsetRow>`（无框内嵌 + 左 `1.65px` 图标 + `0.5px` 切线）、`<ChBadge>` 与 `[取消] [主操作]` 底栏；
   - 凡移动端课题（`B-10 ~ B-13`），必须严格去除嵌套白卡、机读前缀、`0元` 标红、`alert()` 与跨页 `#lensBar`；
   - 严守 `AGENTS.md`：7 角色权限并集、跨单 `DELIVERY_ONLY` 脱敏、真实权限码、`generateUUID()`、零 Emoji、零渐变、禁碰 `sales-module-bpm`。

3. **跑绿本地门禁并自动部署上线**：
   - `bash backend/script/check-ux-boldness.sh`
   - `cd web-admin && pnpm run ts:check`
   - `bash backend/script/check-channel-services.sh`
   - 若涉及 `/m/`：`node -e 'const fs=require("fs"),h=fs.readFileSync("web-admin/public/m/index.html","utf8"),m=h.match(/<script>([\s\S]*?)<\/script>/);new Function(m[1]);console.log("MOBILE_JS_OK")'`
   - 立即发布到线上：`bash deploy/deploy-live.sh`（校验 HTTP 200）。

4. **日/夜/老版三态截屏 + 逐图观察挑刺 + `@chief-critic`（`zai-glm-5-3`）唯一总审**：
   - 运行 `probe-live-ui.mjs`（其中 **`B-10 ~ B-13` 必传 `--strict-mobile`，`B-14` 必传 `--strict-all`**），并用 `--extra` 同时截取本轮所改页面及弹出框的 **日间态与夜间态（`|dark`）**：
     ```bash
     node backend/script/probe-live-ui.mjs \
       --extra "/channel/finance?tab=invoice|verify-day" \
       --extra "/channel/finance?tab=invoice|verify-night||dark"
     ```
   - 由你（多模态 `deepseek-v4-1-flash`）亲自阅读 `.openchamber/screenshots/latest/*.png` 并对照 `docs/product/design-refs/ref-1{a,b}-{day,night}.png`，写出客观找茬的《真机视觉自查记录（Visual Observation Note）》；
   - 连同本轮 `git diff`、`.rvtmp/ui-xray-summary.txt` 与《真机视觉自查记录》一并提交给 **唯一总审官 `@chief-critic`（`zai-glm-5-3`，`steps: 20`）** 执行四重审查！若返回 `POLISH_AGAIN`，必须**当轮立即按精修单修复 → 重新 `deploy-live.sh` → 重跑探针与复审确认 `PASS`**！

5. **更新队列状态并独立 Commit**：
   - 将 `docs/innovation/epic-queue.md` 中该课题标为 `✅ 已落地`，记入 `docs/innovation/sparks-log.md`；
   - `git add -A && git commit -m "feat(apple-ui): [B-XX] <直白说明本轮落地的全站/弹窗/移动端重塑>"`。

---

### 核心续跑尾块（对接 OpenChamber Goal Auditor）

- **严禁向用户提问或停下等确认**。
- 当 `K < N` 时，末尾原样按四行输出：
  - `Done: 本轮已完成八期全站重塑与移动端重建第 K/N 项升级并部署上线，日夜与老版三态真机截屏及 X 光取证经 @chief-critic（zai-glm-5-3）唯一总审 PASS，老版入口零污染保留。`
  - `Verified: check-ux-boldness.sh exit 0; pnpm run ts:check exit 0; check-channel-services.sh exit 0; deploy-live.sh HTTP 200; probe-live-ui.mjs PASS`
  - `Remaining: 本次目标 N 轮，当前完成 K/N，还剩 (N-K) 轮；下一轮立即从 epic-queue.md 认领下一项 B-XX 图纸继续全站与移动端精雕。`
  - `Needs from the user: nothing`
- 当 `K >= N` 时，输出 `Remaining: nothing` 收官汇报！
