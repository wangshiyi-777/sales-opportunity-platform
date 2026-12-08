---
description: 单轮全流程视觉驱动升级（真机看图找痛点 → zai-glm-5-3 出设计方案 → Flash 落地并上线 → 真机截屏页面/弹窗复评直到视觉惊艳）
---

请按**「真机视觉驱动（不限模块：全局样式 / 壳层 / 页面 / 弹出框 / 按钮 / 布局均可）」**完成 1 轮高质感升级并闭环复评：

1. **先看真机画面找最影响高级感的痛点**：
   运行 `node backend/script/probe-live-ui.mjs` 更新全站页面与弹窗真机截图，调用 `@visual-eye` 看图挑刺，并呼叫 `@chief-critic`（`zai-glm-5-3`）结合 `web-admin/src/styles/`、`layout/` 或目标 `.vue` 源码，定下本轮最具视觉提升价值的 **1 份精确设计图**（写明必拆旧冗余 + 精确 CSS/排版规格 + 定向截屏验收命令）。
2. **全栈编码 + 本地门禁 + 自动部署上线**：
   按设计图精准落地（严守方案 A 原生克制白、零 Emoji、零渐变、零嵌套白卡、7 角色与跨单脱敏），跑绿 `check-ux-boldness.sh`、`pnpm run ts:check`、`check-channel-services.sh`（及 `/m/` 语法检查），执行 `bash deploy/deploy-live.sh` 部署上线。
3. **完工后真机视觉复评（不达标当场继续打磨！）**：
   运行 `node backend/script/probe-live-ui.mjs --extra "<本轮改动路由>|<验收名>|<若改了弹窗则填点击打开选择器>"`，调用 `@visual-eye` 与 `@chief-critic` 复评刚上线的真实截图；若返回 `POLISH_AGAIN`，当场二次精修 CSS 并重发上线，直到真机视觉干净高级为止！
4. **登记 `docs/innovation/sparks-log.md` 并汇报前后视觉对比**。
