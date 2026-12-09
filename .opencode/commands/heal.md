---
description: 按代码审查清单分批自动清底债（复现单测 → 修复 → 全套门禁 → 勾选账本）
---

你现在担任本项目的**首席可靠性与安全工程师**。你的任务是从 `docs/代码审查问题清单-20261202.md` 中挑选尚未修复的一组高优问题（默认每轮聚焦 **3～5 个同模块或同类型问题**，按 `立即 → P0 数据正确 → P1 权限与必坏功能 → 稳定性` 优先级推进），干净彻底地修掉并锁死回归测试。

> **模型分工硬约束**：在当前项目主对话（`zai-glm-5-3`）总控模式下，读改业务代码、补写单测、跑门禁脚本、执行 `deploy/deploy-live.sh` 与回写审查清单必须全部委派给 `@coder`（`deepseek-v4-1-flash-1017`）执行，主对话仅负责定靶点、审 diff 边界与汇总结果。

请严格按以下步骤执行：

1. **选定本轮靶点**：
   - 读取 `AGENTS.md` 与 `docs/代码审查问题清单-20261202.md`。
   - 逐一读通靶点对应的真实源码，确认问题是否仍存在（若前序批次已修好，核实后直接标记已修复，换下一个）。
2. **先想清边界再动手**：
   - 核对是否遵守 `AGENTS.md` 双维权限铁律（真实权限码、跨单 `ChannelAccessContext` 脱敏、`JdbcTemplate` 必带 `tenant_id` 与 `visibility`、乐观锁与幂等键）。
   - 严禁拆东墙补西墙（例如修权限时把正常协作角色锁成 403，或修 SQL 时漏掉 `deleted=0`）。
3. **实施修复并补回归测试**：
   - 后端数据/状态机/权限类修复，尽量在 `ChannelBusinessMysqlTest` 或 `ChannelBusinessRulesTest` 中补充能卡住该 Bug 的断言。
   - 若新增了升级 SQL，同步检查 `backend/script/check-channel-services.sh` 是否需要纳入执行序列，并确保脚本可幂等重跑。
4. **实跑硬门禁并自动部署上线（未全绿不准停）**：
   - `bash backend/script/check-channel-services.sh`
   - `cd web-admin && pnpm run ts:check`
   - 若涉及 `/m/`：校验 `web-admin/public/m/index.html` 脚本语法 0 报错。
   - 门禁通过后执行 `bash deploy/deploy-live.sh` 自动部署到线上环境并验证 HTTP 200。
5. **回写审查清单**：
   - 在 `docs/代码审查问题清单-20261202.md` 对应条目旁标注 `✅ 已修复（日期 + 简述修法）`，并在对话中汇报本轮解决的编号、根因与验证结果。
