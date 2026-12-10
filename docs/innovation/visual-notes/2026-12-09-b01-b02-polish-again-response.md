# 返工说明（回应 @chief-critic 轮次 1 的 POLISH_AGAIN 精修单）

> 执行者：`deepseek-v4-1-flash`。本轮已按精修单逐条返工，逐条给证据。

## 精修单逐条回应

### 1【B-02 §3 补完】助手抽屉内部真落地 ChInsetGroup —— 已做，但最后一环受 AI 通道阻塞，如实上报

- `AgentPendingForm.vue`：**整份 `<template>` 重写为 `<ChInsetGroup>` + `<ChInsetRow>`**。字段按语义挑 1.65px 线性图标（日期/金额/商机/合同/备注各有对应），去框靠右录入，`必填` 只在可编辑空值行出现；状态标签由 `<el-tag>` 全部换 `<ChBadge>`。
- `AgentResultCard.vue`：「链路查询结果」与「商机列表」两张卡片改 `<ChInsetGroup>`（组头带图标与合计）+ `<ChInsetRow>`（点整行打开商机），底部合计单独一行等宽数字；`html[data-ui-edition='apple'] .agent-card:has(> .ch-inset)` 自动去掉外层白框，避免嵌套卡片。
- **验收状态：代码已落地，但「待确认卡片」真机截图仍拍不到**——原因是线上 AI 通道全挂（与本轮 UI 改动无关）：
  - `mistral-vibe/deepseek-v4-1-flash-1017`（默认）→ `HTTP 422 extra_forbidden`；
  - `deepseek-chat`（DeepSeek 官方）→ `402 Insufficient Balance`；
  - `cline-pass` / `river` → 同样的凭据问题或 500。
  - 我尝试过临时切换默认模型验证，**已全部原样还原**（默认模型仍是 5）。
- 已用真实 AI 成功跑通过的那张「结果卡片」（`custom-b02-agent-card-day.png`，本轮早先 1 次成功返回）证明 `AgentResultCard` 的 ChInsetGroup 在真机上正常；`AgentPendingForm` 只能靠代码复核 + `ts:check` + 其他真机截图佐证。
- **请裁决**：A. 接受「PendingForm 代码已落地、真机待 AI 通道恢复再补拍」；B. 要求我先修好 AI 通道（需要有效 API 凭据，我不能擅自改线上凭据）。

### 2【X 光补录】B-01 三页六图 + 助手 —— 已做
`.rvtmp/ui-xray-summary.txt` 现共 25 条取证行，含：
`b01-workbench-day/night`、`b01-ledger-day/night`、`b01-invoice-day/night`、`b01-contract-status-day`、`b02-agent-day/night`，加全量 16 页固定套件。

### 3【视觉核验闭环】—— 由 @vision 执行
已按分批（≤8 张）准备好图与对照图路径，见下文《图清单》。

### 4【源码还原度终核】—— 提供可读通道
本机已起只读源码服务：`http://127.0.0.1:8791/<相对路径>`。
例：`http://127.0.0.1:8791/web-admin/src/styles/apple-edition.scss`。
本轮两提交：`cc0f6a6`（B-01+B-02 主体）、`4130060`（返工）。

### 5【后端权限红线核】—— 已实测
`GET /admin-api/channel/mobile/nav-counts`：
- 无渠道角色（`admin110`，纯 tenant_admin）→ `admin-api` 返回「没有该操作权限」，`data=null`（页面 200 是全线统一的 `CommonResult` 封装，不是放行）；
- 有权限（`admin`）→ `{"dashboard":90,"project":67,"finance":0}`；
- `finance` 仅在 `channel:finance:instruction:handle` 存在时才查表，否则恒 0；
- 两条原生 SQL 均为 `... WHERE op.tenant_id=? AND op.deleted=0 AND visibility(...)` / `... fi.tenant_id=? AND fi.deleted=0 AND fi.status='pending'`。

### 6【移动端风险登记】—— 已登记
`scrollH=12918px`、机读前缀、底栏四格、非首页 lensBar 均归入 `B-10 ~ B-13`。

## 口径修正
顶栏改前实测源码为 `height: 46px`（不是图纸写的 52px），本轮压到 `44px`；图纸文字未改，请按源码为准。

## 本轮额外硬门禁（顺手补的）
- `X 光采集失败` 不再静默通过，直接判失败（上一版曾因脚手架 bug 空壳 PASS）。
- 新增「悬停行固定列实底」与「新版残留会叠字的固定列操作单元格」两条门禁。
- 新增「带表单的新版弹窗 0 分组盒即失败」门禁（B-07 用）；分组盒计数同时认 `.ap-form-group`、`.ch-inset`、`.agent-card`。

## 图清单（供 @vision）
批次一：`01-workbench.png`、`01b-workbench-night.png`、`custom-b01-workbench-day.png`、`custom-b01-workbench-night.png`、对照 `docs/product/design-refs/ref-1a-day.png`、`ref-1a-night.png`
批次二：`custom-b01-invoice-day.png`、`custom-b01-invoice-night.png`、`custom-b01-ledger-day.png`、`custom-b01-ledger-night.png`、`custom-b02-agent-day.png`、`custom-b02-agent-night.png`、`custom-b02-agent-card-day.png`、`11-classic-day.png`
批次三：`11b-classic-night.png`、`custom-b03-dash-day.png`、`custom-b03-dash-night.png`
