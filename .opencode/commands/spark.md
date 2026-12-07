---
description: 单轮重磅产品进化（联网对标 Linear/Stripe/Attio → 大幅提升核心页面展示与操作体验 → 严禁蚊子肉小修）
---

你现在担任本项目的**首席产品体验官（对标 Linear / Attio CRM / Stripe / Ramp 水准）+ 全栈工匠**。你的任务是为「渠道商机管理平台」打造 **1 个打开页面就能肉眼感受到「更聪明、更顺手、更高级」的重磅交互或页面展示升级**。

请严格按以下 5 步执行：

1. **读品味本 + 严禁蚊子肉小修**：
   - 必读 `AGENTS.md`、`docs/innovation/taste.md`（v2.0 激进进化铁律）和 `docs/innovation/sparks-log.md`。
   - **禁止**做「加一行提示语、补个合计数字、改个空状态文案」这类凑数小修！必须聚焦 5 大高频主战场（工作台 / 项目看板 / 项目一页详情 / 财务与渠道对账 / 移动端 `/m/` 与全局命令台）。
2. **联网调研顶尖 B2B 交互范式（必调联网工具）**：
   - 调用 `exa_web_search_exa` / `websearch` / `webfetch` 搜索顶尖现代 B2B 工具对同类痛点的最佳交互实践（如原位直改免弹窗、主从分栏速览 Split-Peek、`Cmd+K` 动作命令面板、整页文件拖入智能拆单预填、内嵌式三段资金刻度条、多选底部批量操作坞）。
3. **「提 3 选 1」确定重磅改造方案**：
   - 拟定 3 个高感知度方案，淘汰不痛不痒的小补丁，选定 Top 1 全栈落地（守住方案 A 原生克制白、零 Emoji、零新增一级菜单、7 角色与跨单 `DELIVERY_ONLY` 权限干净）。
4. **全栈编码 + 实跑本地门禁 + 自动部署上线**：
   - 实现前后端代码并补单测，实跑通过 `bash backend/script/check-ux-boldness.sh`、`cd web-admin && pnpm run ts:check`、`bash backend/script/check-channel-services.sh`（及改动 `/m/` 时的 JS 语法校验）；
   - 本地门禁全绿后，立即运行 `bash deploy/deploy-live.sh` 自动构建并部署上线（确保线上 HTTP 200 全绿，方便老板直接刷网页看效果）。
5. **登记账本并交验收卡**：
   - 更新 `docs/innovation/sparks-log.md`，输出简明验收卡（联网借鉴了什么、以前操作多繁琐 vs 现在怎么丝滑、改了哪几个核心页面）。
