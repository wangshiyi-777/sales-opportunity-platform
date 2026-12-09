---
description: 全站真机视觉与计算样式 X 光大体检 + zai-glm-5-3 出整站设计图与优化方案（对照八期图纸，覆盖 PC 全页/固定列/95弹窗/移动端/老版隔离，不限模块）
---

请立即对线上真实系统执行一次**「全场景（Apple 日/夜 + 经典老版 + 财务/设置子页 + 弹窗/抽屉 + 移动端 /m/）真机视觉与 X 光大体检 + `zai-glm-5-3` 深度设计出图」**：

1. **第一步：全站 13+ 场景（含开票固定列、弹窗/抽屉、移动端与经典老版日/夜）真机截屏与计算样式 X 光扫描**
   运行：
   ```bash
   rm -f .openchamber/screenshots/latest/*.png && node backend/script/probe-live-ui.mjs --strict-all
   ```
   （若仅常规检查未跑通 `--strict-all`，先定位 `.rvtmp/ui-xray-summary.txt` 与失败项；若用户指定了额外页面或弹窗，追加 `--extra "<路由>|<截图名>|<点击选择器>"`）。

2. **第二步：多模态执行者逐图挑刺形成《真机视觉自查记录》**
   由你（`deepseek-v4-1-flash`）亲自读取 `.openchamber/screenshots/latest/` 下的全部真机截图并对照 `docs/product/design-refs/ref-1{a,b}-{day,night}.png`、`docs/product/八期全站像素级重塑与移动端推倒重建施工图纸.md` 与 `.rvtmp/ui-xray-summary.txt`，从全局壳层导航、固定列/单选框硬伤、弹窗内嵌分组表单、移动端首屏高度与底栏入口、老版隔离无污染 6 个维度写出客观找茬《真机视觉自查记录》。

3. **第三步：`@chief-critic`（`zai-glm-5-3`，唯一总设计师与总审官）结合源码与 X 光报告出系统级设计图**
   将 `.rvtmp/ui-xray-summary.txt` 与《真机视觉自查记录》传给 `@chief-critic`（`zai-glm-5-3`，`steps: 20`），请它深入查看 `web-admin/src/styles/`、`layout/`、各业务页面/弹窗 `.vue` 与 `public/m/index.html` 源码，结合八期图纸缺失点，设计精确的深度模板与移动端重塑方案，并同步写入 `docs/innovation/epic-queue.md`（状态设为 `待落地`）。

4. **若用户未仅要求出图（如直接输入 `/review` 而非 `/review plan-only`）**：
   立即认领队列第 1 张 `待落地` 图纸当场编码落地 → 跑绿门禁 → `bash deploy/deploy-live.sh` 上线 → 再次运行 `probe-live-ui.mjs` + 自查记录 + `@chief-critic`（`zai-glm-5-3`）总审确认 `PASS`！
