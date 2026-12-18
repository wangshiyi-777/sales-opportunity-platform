---
name: multi-model-dev-pipeline
description: >-
  Project-scoped multi-model orchestration SOP for 渠道商机管理平台: Coordinator
  dispatches coding to opencode magpie/mistral-vibe/deepseek-v4-1-flash-1017,
  parallel visual QA to magpie/raccoon/sn-deepseek-v4-1-flash-1017 and
  magpie/raccoon/sn-minimax-m4, and final review/gating to magpie/kiro/claude-opus-5.5.
---

# 多模型协作开发与视觉评审流水线（项目固化版）

本项目（渠道商机管理平台）默认采用以下 4 角色协作闭环（通过 `t3-code` MCP `delegate_task` 调度 `opencode` provider）：

## 1. 固定模型分工

| 角色 | Provider / Model ID | `options` | 核心职责 |
| :--- | :--- | :--- | :--- |
| **总控协调者** | 当前主对话 Agent | — | 拆单、派发任务、合并双视觉问题、推动打回循环、收尾总结（不亲自大面积写业务代码） |
| **代码开发** | `opencode` / `magpie/mistral-vibe/deepseek-v4-1-flash-1017` | `{ "agent": "build" }` | 唯一全栈编码、跑门禁（`check-channel-services.sh` / `pnpm run ts:check` / `/m/` 语法检查）、`bash deploy/deploy-live.sh` 上线、`node backend/script/probe-live-ui.mjs` 采图 |
| **视觉识别 A** | `opencode` / `magpie/raccoon/sn-deepseek-v4-1-flash-1017` | `{ "agent": "plan" }` | 只读看 `.openchamber/screenshots/` 截图与 `.rvtmp/ui-xray-summary.txt`，从视觉/排版/暗黑可读性/老版对比找茬，输出 P0/P1/P2 清单 |
| **视觉识别 B** | `opencode` / `magpie/raccoon/sn-minimax-m4` | `{ "agent": "plan" }` | 与视觉识别 A **并行**运行，独立看图挑刺补漏，输出 P0/P1/P2 清单 |
| **评审与把控** | `opencode` / `magpie/kiro/claude-opus-5.5` | `{ "agent": "plan" }` | 只读终审源码 diff、双维权限安全、门禁实跑结果、经典老版零污染及双视觉问题清单；唯一拥有 `PASS` / `POLISH_AGAIN` 裁决权 |

## 2. 执行流程

1. **开发 + 门禁 + 上线 + 采图**：派 `magpie/mistral-vibe/deepseek-v4-1-flash-1017`（`agent: "build"`）落地实现，必跑项目 DoD 门禁并上线截屏。
2. **双视觉并行找茬**（纯后端无 UI 改动可跳过）：**并行**派 `magpie/raccoon/sn-deepseek-v4-1-flash-1017` 与 `magpie/raccoon/sn-minimax-m4`（`agent: "plan"`）只读看图提问题，总控合并去重。
3. **Claude 5.5 终审把控**：将改动清单 + 门禁日志 + 合并后的视觉问题清单交给 `magpie/kiro/claude-opus-5.5`（`agent: "plan"`）：
   - `POLISH_AGAIN` → 打回 `magpie/mistral-vibe/deepseek-v4-1-flash-1017` 整改、重部署、重采图（UI 变更重跑双视觉）→ 新建 `delegate_task` 交 Claude 5.5 复审；
   - `PASS` → 进入收尾。
4. **总控总结交付**：汇总分工过程、改动文件链接、门禁与实测结果，以及可选的 P2 后续建议。
