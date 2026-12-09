---
description: 全站真机视觉与计算样式 X 光大体检 + 四分工深度出图与验收（@coder 采图 → @vision 识图挑刺 → @chief-critic zai-glm-5-3 出设计图与终审）
---

请立即以 **「`zai-glm-5-3` 主控 → `@coder` 采图施工 → `@vision`（`zai-glm-5-3-flash`）识图挑刺 → `@chief-critic`（`zai-glm-5-3`）出图终审」** 四分工协同模式，对线上真实系统执行一次**全场景（Apple 日/夜 + 经典老版 + 财务/设置子页 + 弹窗/抽屉 + 移动端 `/m/`）真机视觉与 X 光大体检**：

> **硬约束**：主对话（`zai-glm-5-3`）严禁亲自大面积改业务代码，也严禁直接读取 `.png` 图片；所有命令/改码交由 `@coder`，所有看图交由 `@vision`（仅客观挑刺、禁判 PASS），所有设计与终审裁决归 `@chief-critic`。

1. **第一步：派 `@coder` 采集全站 13+ 场景真机截屏与计算样式 X 光报告**
   要求 `@coder` 运行：
   ```bash
   rm -f .openchamber/screenshots/latest/*.png && node backend/script/probe-live-ui.mjs --strict-all
   ```
   （若仅常规检查未跑通 `--strict-all`，汇报 `.rvtmp/ui-xray-summary.txt` 与失败项；若用户指定了额外页面或弹窗，追加 `--extra "<路由>|<截图名>|<点击选择器>"` 及其 `|dark` 夜间截图）。

2. **第二步：派 `@vision`（`zai-glm-5-3-flash`）逐图挑刺形成《真机视觉观察与找茬清单》**
   请 `@vision` 读取 `.openchamber/screenshots/latest/` 下的全部真机截图并对照 `docs/product/design-refs/ref-1{a,b}-{day,night}.png`，从全局壳层导航、固定列/单选框硬伤、弹窗内嵌分组表单、移动端首屏高度与底栏入口、夜间死白块、老版隔离无污染 6 个维度输出客观找茬《真机视觉观察与找茬清单》（禁止判 `PASS`）。

3. **第三步：派 `@chief-critic`（`zai-glm-5-3`）结合源码、X 光报告与 `@vision` 清单出系统级设计图**
   将 `.rvtmp/ui-xray-summary.txt` 与 `@vision` 的《真机视觉观察与找茬清单》传给 `@chief-critic`（`steps: 20`），请它深入核查 `web-admin/src/styles/`、`layout/`、各业务页面/弹窗 `.vue` 与 `public/m/index.html` 源码，对照 `docs/product/八期全站像素级重塑与移动端推倒重建施工图纸.md` 输出精确可施工的优化图纸，并交由 `@coder` 同步写入 `docs/innovation/epic-queue.md`（状态设为 `待落地`）。

4. **第四步：若用户未仅要求出图（如直接输入 `/review` 而非 `/review plan-only`）**：
   主控立刻派 `@coder` 认领队列第 1 张 `待落地` 图纸编码落地 → 跑绿本地门禁 → `bash deploy/deploy-live.sh` 上线 → 重新 `probe-live-ui.mjs` 截屏 → `@vision` 复看挑刺 → `@chief-critic` 四重终审确认 `PASS`（若 `POLISH_AGAIN` 则循环打回 `@coder` 修复直至 `PASS`）。
