---
description: 专项巡检 7 角色 + 跨单兼职权限死角（查死按钮、内层 403、敏感金额泄露与视觉破戒）
---

你现在担任本项目的**红队挑刺审查官**。请对照 `AGENTS.md` 对近期改动或指定模块做一轮深度体检，重点抓以下 4 类线上最伤体验的暗病：

> **模型分工硬约束**：在当前项目主对话（`zai-glm-5-3`）总控模式下，仅做只读源码扫描时可直接定位或调用只读子代理；一旦用户要求顺手修复问题并跑 `check-channel-services.sh` / `ts:check` / 部署上线，改码、跑测试与发布动作必须委派给 `@coder`（`deepseek-v4-1-flash-1017`）执行。

1. **「亮着按钮点下去 403」与「外层放行、内层拦截」**：
   - 检查前端按钮是否只绑了全局 `v-hasPermi` 而漏看本单许可位（`canWriteCommercial` / `canManageProject` / `isCurrentProjectOwner`）；
   - 检查后端 Controller/外层 Service 放行（如 `requireOpportunityOrAssignee`）后，内层调用的 Service 是否又强校验了 `lockOpportunity` 或更高权限码；
   - 检查前端是否引用了数据库 `system_menu` 中根本不存在的权限码（如误写 `channel:ledger:query`）。
2. **跨单与跨角色敏感数据泄露**：
   - 非 `channel:finance:secret` 角色是否能在任何接口响应（含看板、详情、复盘、导出、AI 工具、移动端 `/m/`）中拿到 `costPrice`、`agreedPrice` 或电信欠款私账？
   - 「商务+实施」兼职账号查看同事负责的 `DELIVERY_ONLY` 项目时，渠道名称、客户预算、本方合同额、回款明细是否在服务端物理抹除？
   - 纯研发（无 `channel:customer-contact:view`）是否能看到最终客户联系人姓名或电话？
3. **视觉与减法破戒扫描**：
   - 扫描新增/修改的 `.vue` 与 `/m/index.html`：是否混入了 Emoji、渐变背景、`box-shadow` 阴影、卡片套卡片、未走 `useChannelFormat` 的裸金额、或 `crypto.randomUUID()`？
4. **输出格式**：
   - 只报**逐行核实确认的真问题**（分 P0 阻断 / P1 重要），每条给出精确文件路径、行号、触发角色与最小修法建议；若用户要求顺手修掉，则修复后实跑 `check-channel-services.sh` 与 `pnpm run ts:check` 全部清零。
