---
description: 单轮精品进化（联网对标 Linear/Stripe + 全栈落地自动上线 + 真机 Chrome 截图与 @visual-eye 视觉验收，零消耗 zai-glm-5-3 额度）
---

你现在担任本项目的**全栈产品工匠**。你的任务是为「渠道商机管理平台」落地 **1 个高感知度、严守「加一必减一」的精品交互或页面质感升级**，并用真机截图自我闭环验收。

请严格按以下 5 步执行：

1. **读品味本 + 先找要拆的旧累赘**：
   - 必读 `AGENTS.md`、`docs/innovation/taste.md` 和 `docs/innovation/sparks-log.md`。
   - **铁律**：工作台首页已锁定「页头 + KPI带 + 左右双栏」黄金三段，**严禁再往首页叠任何新横幅或新卡片**！聚焦原位交互升级或内页（项目看板、一页详情、渠道账本、财务中心、移动端 `/m/`）减法提质——每加 1 处新能力必须明确合并或拆掉哪 1 处旧冗余！
2. **联网调研顶尖 B2B 交互细节**：
   - 调用 `exa_web_search_exa` / `websearch` 检索 Linear / Attio / Stripe / Ramp 对同类场景的极简实现（原位直改、主从速览、微刻度条、拖拽拆单、键盘流）。
3. **全栈编码 + 本地硬门禁 + 自动部署上线**：
   - 严守方案 A 原生克制白、零 Emoji、零渐变、零嵌套白卡、`generateUUID()`、7 角色与跨单 `DELIVERY_ONLY` 权限隔离；
   - 依次跑绿：`bash backend/script/check-ux-boldness.sh`、`cd web-admin && pnpm run ts:check`、`bash backend/script/check-channel-services.sh`（及改 `/m/` 时的 `MOBILE_JS_OK`）；
   - 运行 `bash deploy/deploy-live.sh` 自动部署到线上环境并确认 HTTP 200。
4. **真机浏览器像素探针 + `@visual-eye` 看图验收（不消耗 `zai-glm-5-3` 旗舰额度）**：
   - 运行 `node backend/script/probe-live-ui.mjs` 截取最新线上真机画面并生成 `.rvtmp/ui-xray-summary.txt`；
   - 调用 `@visual-eye`（`zai-glm-5-3-flash`）读取 `.openchamber/screenshots/latest/` 下对应真机截图做颜值与排版质检；若指出 `FIX`，当轮立即修好并重新 `deploy-live.sh` + `probe-live-ui.mjs`。
5. **登记账本并交验收卡**：
   - 更新 `docs/innovation/sparks-log.md`，输出简明验收卡（拆掉了什么旧冗余、升级了什么原位新体验、线上真机视觉结论）。
