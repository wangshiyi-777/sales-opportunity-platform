---
description: 全站真机视觉大体检 + zai-glm-5-3 出整站设计图与优化方案（覆盖全局壳层样式、页面、弹出框/抽屉、按钮排版与移动端，不限模块）
---

请立即对线上真实系统执行一次**「全场景（页面 + 弹出框 + 抽屉 + 手机端）真机视觉大体检 + `zai-glm-5-3` 深度设计出图」**：

1. **第一步：全站 10 场景（含打开弹窗/抽屉交互态）真机截屏与几何 X 光扫描**
   运行：
   ```bash
   rm -f .openchamber/screenshots/latest/*.png && node backend/script/probe-live-ui.mjs
   ```
   （若用户指定了额外页面或弹窗，追加 `--extra "<路由>|<截图名>|<点击选择器>"`）。

2. **第二步：`@visual-eye` 多模态逐图挑刺**
   调用 `@visual-eye` 读取 `.openchamber/screenshots/latest/` 下的全部真机截图（含工作台、顶栏助手抽屉、项目看板、新建项目弹窗、项目详情、渠道账本、财务中心、复盘页、移动端 `/m/` 首页与页签），从全局壳层导航、配色克制度、列截断与对齐、弹窗表单排版、按钮主次权重 6 个维度输出完整视觉诊断。

3. **第三步：`@chief-critic`（`zai-glm-5-3`）结合全局样式与组件源码出系统级设计图**
   将 `@visual-eye` 的完整视觉诊断传给 `@chief-critic`，请它深入查看 `web-admin/src/styles/`、`web-admin/src/layout/` 及各相关页面/弹窗 `.vue` 代码，不受模块限制（全局样式排版、侧边栏/顶栏壳层、对话框/抽屉皮肤、按钮层级、业务页布局、`/m/` 视觉统一均可），设计 **5 张** 保姆级视觉与交互升级图纸（`V-XX`），并同步写入 `docs/innovation/epic-queue.md`（状态设为 `待落地`）。

4. **若用户未仅要求出图（如直接输入 `/review` 而非 `/review plan-only`）**：
   立即认领第 1 张最紧迫的视觉图纸当场编码落地 → 跑绿门禁 → `bash deploy/deploy-live.sh` 上线 → 再次运行 `probe-live-ui.mjs` + `@visual-eye` 视觉复评确认变美！
