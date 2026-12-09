---
description: 单轮全流程视觉驱动升级（真机看图与 X 光找痛点 → zai-glm-5-3 出设计方案 → Flash 落地并上线 → 三态截屏交 zai-glm-5-3 唯一总审）
---

请按**「真机视觉 + X 光取证驱动（对齐八期/七期 1A+1B 图纸：全局样式 / 壳层 / 页面 / 弹窗内嵌表单 / 移动端 / 老版隔离均可）」**完成 1 轮高质感升级并闭环复评：

1. **先看真机画面与 X 光报告找最影响高级感的痛点**：
   运行 `node backend/script/probe-live-ui.mjs` 更新全站页面、弹窗与经典老版真机截图（生成 `.rvtmp/ui-xray-summary.txt`），由你（`deepseek-v4-1-flash`）亲自看图挑刺撰写《真机视觉自查记录》，连同 X 光报告提交 `@chief-critic`（`zai-glm-5-3`，`steps: 20`）结合 `web-admin/src/styles/`、`layout/`、`public/m/index.html` 或目标 `.vue` 源码，定下本轮最具视觉提升价值的 **1 份精确设计图**（写明必拆旧冗余 + `<ChInsetGroup>`/CSS/移动端重构规格 + 定向截屏验收命令）。
2. **全栈编码 + 本地门禁 + 自动部署上线**：
   按设计图精准落地（严守八期/七期 `1A + 1B` 日/夜双模规范、老版零污染、零 Emoji、零渐变、零嵌套白卡、7 角色与跨单脱敏），跑绿 `check-ux-boldness.sh`、`pnpm run ts:check`、`check-channel-services.sh`（及 `/m/` 语法检查），执行 `bash deploy/deploy-live.sh` 部署上线。
3. **完工后三态截屏与 `@chief-critic`（`zai-glm-5-3`）唯一总审**：
   运行 `node backend/script/probe-live-ui.mjs --extra "<本轮改动路由>|<验收名>|<若改了弹窗则填点击打开选择器>"`（必要时附 `|dark`、涉及移动端加 `--strict-mobile`），阅读最新截图并整理《真机视觉自查记录》，连同 `git diff` 与 `.rvtmp/ui-xray-summary.txt` 提交 `@chief-critic`（`zai-glm-5-3`）复评；若返回 `POLISH_AGAIN`，当场二次精修并重发上线，直到总审 `PASS`！
4. **登记 `docs/innovation/sparks-log.md` 并汇报前后视觉与 X 光对比**。
