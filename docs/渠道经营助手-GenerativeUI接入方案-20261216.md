# 渠道经营助手 Generative UI 接入方案

- 日期：2026-12-16
- 状态：方案待确认（未开始实施）
- 涉及模块：`web-admin`（Vue 3.5 + Element Plus + ECharts 6）、`backend`（Spring Boot 4.1 + AgentScope）
- 关联助手：`channel_assistant`（渠道经营助手）

## 1. 背景与目标

### 1.1 现状

渠道经营助手目前的回答由两部分组成：

1. 工具步骤与只读工具结果卡片（`AgentResultCard`：pipeline / opportunities / summary / debt / missing 等固定卡片），以及写操作确认卡片（`USER_CONFIRM_REQUIRED` → `AgentPendingForm`）；
2. 最终回答文本，以 Markdown 渲染（`AgentMarkdown`）。

后端链路：AgentScope `TEXT_BLOCK_DELTA` → `AgentScopeEventMapper` 映射为 `CONTENT` → `AgentRunQueryService.projectNow()` 透传到 `AiChatStreamRespVO.content` → 前端 `ChannelAgentPanel.vue` 累积到 `seg.text`。

### 1.2 目标

将最终回答升级为 **Generative UI**：模型根据用户问题与工具返回的真实数据，输出一段 **OpenUI Lang** 声明式界面程序，由前端使用白名单组件流式渲染。模型可以自由组合布局、指标卡、图表、表格、追问按钮（后续扩展到 Tabs、表单等），而不是由前端预先固定一种卡片。

### 1.3 边界

**保持不变**

- 现有 SSE 协议（`CONTENT` / `TOOL_CALL_STARTED` / `TOOL_CALL` / `TOOL_FINISHED` / `USER_CONFIRM_REQUIRED` / `DONE` / `ERROR` / `CANCELLED`）与断线重连、取消、确认流程；
- 现有 AgentScope 工具链、工具结果卡片、写操作确认卡片与权限校验；
- 现有聊天抽屉外壳与交互（输入、附件、问答留痕、复制等）。

**明确不做**

- 不让模型生成 HTML / JS / CSS；
- 不替换聊天抽屉外壳，不更换模型网关；
- 生成界面不能直接触发写操作（写操作仍由模型调用写工具，走现有确认卡片）；
- 不引入 React 组件库。

## 2. 技术选型

### 2.1 结论

采用 **OpenUI Lang + `@openuidev/vue-lang@1.3.0`**。

| 方案 | 定位 | 与本项目匹配度 | 结论 |
|---|---|---|---|
| OpenUI（OpenUI Lang + `@openuidev/vue-lang`） | 声明式 UI 语言 + Vue 3.5 运行时：流式解析、组件白名单、动作回传 | 组件库用 Vue + ECharts 自定义；后端只加一段 prompt 文本，不换 SSE、不换模型网关 | **推荐** |
| Thesys C1 | 商业生成式 UI API | 模型和渲染都在厂商侧，要走外部网关，数据与成本不可控 | 不选 |
| Vercel json-render / AI SDK UI | React 生态为主 | Vue 接入成本高，流式 JSON 局部解析弱 | 不选 |
| AG-UI | Agent 与前端的事件协议 | 现有 SSE 事件已覆盖，不解决渲染 | 不需要 |
| 自研 JSON 组件协议 | 模型输出 JSON，前端递归渲染 | 可控，但解析、流式、校验、动作、prompt 生成都要自己实现 | 备选 |

### 2.2 选型理由

- **模型真正组合界面**：OpenUI Lang 是一行一条的声明式程序，支持变量引用与组件嵌套，模型可以自由组合布局与组件，而不是填固定卡片字段；
- **Vue 官方运行时**：`@openuidev/vue-lang@1.3.0` 支持 Vue ≥ 3.5（项目为 3.5.47），自带流式解析、组件白名单校验、`action` 动作机制；
- **样式与图表完全可控**：内置组件库是 React 的，不使用；Vue 侧用 zod 定义 schema + 渲染函数，ECharts 复用 `@/plugins/echarts`，样式保持项目现有的白底克制风格；
- **后端零 SDK**：Java 没有官方 server SDK，也不需要——前端 `library.prompt()` 生成 system prompt 文本，落到后端资源文件即可。

### 2.3 依赖与成本

- 前端新增依赖：`@openuidev/vue-lang@1.3.0`（锁精确版本）、`zod@^4`；
- 前端 dev 依赖：`tsx`（仅用于运行 prompt 生成脚本）；
- 后端不新增依赖；
- system prompt 增加约 1.5–2K token；
- 项目较新、版本迭代快，升级前需回归。

## 3. 总体架构

### 3.1 数据流

```openui-lang
root = Stack([phases])
phases = Steps([
  {title: "模型调工具", markdown: "沿用现有 AgentScope 工具，拿真实数据"},
  {title: "模型输出 OpenUI Lang", markdown: "随现有 CONTENT 分片下发，后端原样透传"},
  {title: "前端流式渲染", markdown: "root = 开头的文本交给 Renderer，组件白名单 + zod 校验"},
  {title: "交互回流", markdown: "Button/图表点击 → onAction → 复用 send() 发起下一轮"},
  {title: "写操作", markdown: "仍由模型调写工具 → 现有确认卡片，不经过生成界面"}
], "column")
```

### 3.2 前后端职责

| 层 | 职责 |
|---|---|
| 模型 | 调工具取真实数据；按 system prompt 输出 OpenUI Lang 界面程序或纯中文确认 |
| 后端 | 加载 system prompt（业务规则 + 生成的 OpenUI Lang 规范）；原样透传 `CONTENT`；持久化回答原文 |
| 前端组件库 | 定义白名单组件 schema 与 Vue/ECharts 渲染；导出 `library.prompt()` 生成 prompt |
| 前端渲染层 | 识别 OpenUI Lang、流式渲染、禁用 streaming 期间交互、把动作转成追问或打开链接 |
| 前端业务层 | `onAction` 复用现有 `send()`，沿用会话、上下文、权限与确认流程 |

### 3.3 单一事实来源

前端 `genui/library.ts` 同时负责：

1. 运行时渲染：`genuiLibrary = createLibrary({ components, root: 'Stack' })`；
2. Prompt 生成：`GENUI_PROMPT = genuiLibrary.prompt({ preamble, additionalRules, examples })`。

脚本 `web-admin/scripts/gen-genui-prompt.ts` 把 `GENUI_PROMPT` 写入后端 `backend/sales-module-agent/src/main/resources/prompts/agents/channel-assistant.genui.md`，产物提交到仓库。修改组件 schema、描述或示例后重跑 `pnpm run gen:genui-prompt`，保证前后端一致。

## 4. 后端接入设计（已核对）

### 4.1 现有链路核对结果

| 检查项 | 现状 | 对方案的影响 |
|---|---|---|
| Prompt 加载 | `AiAgentRegistry.loadPrompt()` 从 classpath `prompts/agents/` 读取并 `trim()`；`registerChannelAssistantAgent()` 第 111 行 `.systemPrompt(loadPrompt("channel-assistant.system.md"))`；构造时一次性加载 | 只需在此拼接生成的 `channel-assistant.genui.md`；改 prompt 需重新打包/重启 |
| 客户端覆盖 prompt | `AgentPipelineController.channelRequest()` 强制 `agentType=channel_assistant`、`systemPrompt=null`、`instruction=null`、`enabledSkills=null`、`modelId=null` | prompt 只能由服务端决定，安全 |
| 输出透传 | `TEXT_BLOCK_DELTA` → `CONTENT`（带 `replyId`/`blockId`）；`AgentRunQueryService.projectNow()` 直接取 `content`/`delta`；无 Markdown 后处理、截断、转义；`AgentEventChunkCoalescer` 仅合并分片 | OpenUI Lang 原样流到前端，SSE 协议零改动 |
| 结构化输出 | `AiAgentDefinition.outputSchema` 为空时 `AgentKernelSpecFactory.withOutputSchema()` 不生效；`channel_assistant` 未配置 | **保持为空**，不要配置，否则与 OpenUI Lang 冲突 |
| 默认模型 | `channelRequest` 置空 `modelId` → `modelService.getDefaultByType(1)`；种子数据为 `deepseek-chat`（context 65536） | 输出稳定性取决于默认模型；一期先用默认模型验证 |
| 模板变量 | `AgentScopePipelineRunService.systemPrompt()` 只对 `instruction` 做 `AgentPromptVariables.render`，system prompt 原样使用；模块 pom 未开启资源过滤 | OpenUI Lang 示例中的 `{}`、`@ToAssistant(...)`、`@OpenUrl(...)` 不会被替换 |
| 消息持久化 | `AgentMessageProjectionService.projectAssistantSegment()` 把同一回复的所有 `CONTENT` 拼起来写入 `afv_agent_message.content`（MySQL `text`，64KB） | 需控制界面程序长度；超限风险见第 9 节 |
| 对话记忆 | AgentScope 按 `AgentStateSessionIds.conversation(conversationId, agentKey)` 保存多轮历史 | 历史会包含之前生成的 OpenUI Lang，模型可延续格式，但上下文增长略快 |
| 写操作确认 | `USER_CONFIRM_REQUIRED` → `pending` / `confirm`，渠道侧有 `ChannelAgentConfirmService` 复核钩子 | 完全复用，不改动 |

### 4.2 后端改动清单

| 文件 | 动作 | 内容 |
|---|---|---|
| `backend/sales-module-agent/src/main/resources/prompts/agents/channel-assistant.genui.md` | 新增（脚本生成） | OpenUI Lang 组件签名、规则、few-shot 示例 |
| `backend/sales-module-agent/src/main/resources/prompts/agents/channel-assistant.system.md` | 修改 | 第 7 条补充：涉及数据展示、对比、趋势、明细或可追问选项时，按下方 OpenUI Lang 规范输出整个回答界面；简单文字确认仍用纯中文 |
| `backend/sales-module-agent/src/main/java/com/company/sales/module/agent/config/ai/AiAgentRegistry.java` | 修改 | 第 111 行拼接两个 prompt 文件 |

`AiAgentRegistry.java` 改动示意：

```java
.systemPrompt(loadPrompt("channel-assistant.system.md")
        + "\n\n"
        + loadPrompt("channel-assistant.genui.md"))
```

`channel-assistant.system.md` 第 7 条调整示意：

```md
7. 回答用简洁中文：先给结论（数量、合计金额），再点出最需要关注的 2～3 项；涉及数据展示、对比、趋势、明细或可追问选项时，按下方 OpenUI Lang 规范输出整个回答界面；简单文字确认仍用纯中文。
```

**后端不改**：SSE 协议、事件映射、工具注册、确认流程、`outputSchema`。

## 5. 前端接入设计

### 5.1 新增与修改文件

| 文件 | 动作 | 内容 |
|---|---|---|
| `web-admin/src/views/channel/components/agent/genui/library.ts` | 新增 | zod 组件 schema + Vue 渲染函数；导出 `genuiLibrary` 与 `GENUI_PROMPT` |
| `web-admin/src/views/channel/components/agent/genui/genui.scss` | 新增 | `.agent-genui` 作用域样式，Element Plus 变量、白底细边框，无渐变、无 emoji |
| `web-admin/src/views/channel/components/agent/AgentGenui.vue` | 新增 | 包装 `<Renderer>`，处理 `onAction` 与 `onError` |
| `web-admin/src/views/channel/components/agent/ChannelAgentPanel.vue` | 修改 | 文本片段识别 OpenUI Lang 并渲染 `AgentGenui`；`@ask` 复用 `send()`；适配 `copyAnswer` / `saveQa` |
| `web-admin/scripts/gen-genui-prompt.ts` | 新增 | 生成后端 `channel-assistant.genui.md` |
| `web-admin/package.json` | 修改 | 新增依赖与 `gen:genui-prompt` 脚本 |

### 5.2 组件库规范（一期 8 个组件）

参数顺序即模型调用时的位置参数顺序，由 zod schema 字段顺序与 `description` 共同约束。

| 组件 | 参数（按位置） | 说明 |
|---|---|---|
| `Stack` | `children, direction?(row/column), gap?(none/s/m/l), wrap?` | 弹性布局容器；横排时指标/卡片/图表/表格/嵌套 Stack 等分宽度 |
| `Card` | `children, title?` | 带边框和标题的卡片区块，不嵌套 Card |
| `Text` | `text, variant?(body/title/hint)` | 文本段落 |
| `Stat` | `label, value, hint?, tone?(default/danger/success)` | 指标卡，`value` 为展示文本（如 `"20 万"`） |
| `Series` | `name, values: (number\|null)[]` | 图表数据子组件，不直接渲染 |
| `Chart` | `kind(bar/line/pie/funnel), title, labels?, series?, values?, unit?(yuan/count)` | 接 `@/plugins/echarts`；`yuan` 自动换算万元；高度 240px；`ResizeObserver` 自适应；点击图形可触发追问（streaming 时忽略） |
| `Table` | `columns, rows` | 原生 table + 横向滚动；prompt 约束最多 10 行 |
| `Button` | `label, action?, variant?(primary/secondary)` | `@ToAssistant("...")` 触发追问；不传 action 默认发送 label；streaming 中禁用 |

**渲染要点**

- `Chart` 的 ECharts 实例在 `onMounted` 初始化、`watch(option)` 增量更新、`onBeforeUnmount` dispose，使用 `ResizeObserver` 适配抽屉宽度变化；
- 金额统一：工具返回单位为元；`Chart` 传 `unit: "yuan"` 时数据按万元展示（`value / 10000`，保留两位小数），坐标轴名称 `万元`；`Stat/Text` 由模型换算成“万元”文本；
- 样式全部挂在 `.agent-genui` 下，不污染全局；颜色使用 `--el-*` 变量，不新增设计体系；
- 组件 props 全部经 zod 校验，非法参数由 Renderer 报错并跳过该组件，不影响其他组件。

### 5.3 渲染接入

`AgentGenui.vue` 核心职责：

- Props：`code: string`（累积后的 OpenUI Lang 文本）、`streaming?: boolean`；
- 模板：`<Renderer :response="code" :library="genuiLibrary" :is-streaming="streaming" :on-action="onAction" :on-error="onError" />`；
- `onAction(event)`：
  - `type === 'continue_conversation'`：`emit('ask', event.humanFriendlyMessage)`；
  - `type === 'open_url'`：仅放行 `/^https?:\/\//` 的 URL，`window.open(url, '_blank', 'noopener')`；
- `onError(errors)`：仅记录 `console.warn('[genui]', errors)`，不弹窗。

`ChannelAgentPanel.vue` 改动：

- 模板中原来的 `AgentMarkdown` 分支改为：

```vue
<template v-else>
  <AgentGenui
    v-if="isGenuiText(seg.text)"
    :code="seg.text"
    :streaming="item.status === 'streaming' && si === item.segments.length - 1"
    @ask="(msg) => send(msg)"
  />
  <AgentMarkdown
    v-else
    class="agent-answer"
    :class="{ 'is-typing': item.status === 'streaming' && si === item.segments.length - 1 }"
    :content="seg.text"
  />
</template>
```

- 判定函数：

```ts
/** 模型按 OpenUI Lang 输出界面时，第一行固定是 root = Stack(...) */
const isGenuiText = (text: string) => /^\s*root\s*=/.test(text)
```

- `@ask` 直接调用现有 `send(msg)`：复用会话 ID、当前商机上下文、权限与 busy 判断，不需要新增接口。

### 5.4 动作协议

| 模型写法 | `onAction` 事件 | 前端处理 |
|---|---|---|
| `Button("看逾期明细", @ToAssistant("列出逾期的应收项目"), "primary")` | `{ type: 'continue_conversation', humanFriendlyMessage: '列出逾期的应收项目', ... }` | `emit('ask', humanFriendlyMessage)` → `send()` |
| `@OpenUrl("https://...")` | `{ type: 'open_url', params: { url } }` | 校验 `http(s)` 后新窗口打开 |
| 不传 `action` 的 Button | `continue_conversation`，消息为 `label` | 同 `@ToAssistant(label)` |
| 图表点击（柱/线/饼/漏斗） | 调用 `triggerAction(\`查看「${name}」的明细\`, formName, undefined)` | 同 `continue_conversation` |

**二期预留**：通过 `defineAction` 定义自定义动作（如打开商机详情、切换筛选条件），在 `onAction` 中映射到现有能力（如 `openProjectDetail`）；写操作仍然不通过自定义动作执行。

### 5.5 流式与降级

- 判定：`/^\s*root\s*=/`。模型输出第一行 `root = Stack(...)` 后立即进入界面渲染；streaming 期间 `isStreaming=true`，`Button` 自动禁用，图表点击忽略；
- 首块到达时可能短暂按 Markdown 显示（例如只有 `roo`），随后切换为界面；一期可接受，必要时放宽为 `/^\s*root\b/` 减少闪烁，或二期在后端增加块类型标记；
- 解析失败/组件参数非法：`Renderer` 仍渲染合法部分，`onError` 记录结构化错误；若回答结束（`status === 'done'`）且解析结果为空，回退展示原始文本，避免白屏；
- 现有 `USER_CONFIRM_REQUIRED` / `pending` / `reconnect` / `CANCELLED` 流程不改动；写操作确认卡片仍渲染在 `AgentGenui` 之外，互不影响。

### 5.6 复制与问答留痕适配

因为后端保存的是回答原文（OpenUI Lang），前端两处需要适配：

- `copyAnswer(item)`：对 `isGenuiText(item.text)` 的消息，复制提取后的纯文本（`Text` / `Stat` / `Table` / `Chart` 标题与系列名），或隐藏复制按钮；避免把整段 OpenUI Lang 代码复制给用户；
- `saveQa(item)`：问答留痕一期建议保存提取后的可读文本（与复制共用提取函数），`src/views/channel/qalog/index.vue` 无需改动；如果产品希望留痕页也能看界面，再考虑存原文并在留痕页识别渲染。

## 6. Prompt 设计

### 6.1 生成方式

`genuiLibrary.prompt({ preamble, additionalRules, examples })` 生成，包含：

- 组件签名（自动从 zod schema 与 description 生成）；
- OpenUI Lang 语法规则、参数位置规则、变量引用规则、流式输出顺序建议（自动生成）；
- 项目自定义的 preamble、additionalRules、examples。

### 6.2 自定义规则

**preamble**

> 你是「渠道商机管理平台」的渠道经营助手。涉及数据展示、对比、趋势、明细或可继续追问的回答，整个回答只输出一段 OpenUI Lang 程序，由前端渲染成指标卡、图表、表格和按钮；数据必须来自本轮工具返回的真实结果，绝不编造。

**additionalRules**

1. 只输出 OpenUI Lang 程序，第一行必须是 `root = Stack(...)`，不要 Markdown 代码块，不要在程序外写解释文字；
2. 简单文字确认（例如写操作提交后的说明）可以只用纯中文，不要输出程序；
3. 金额单位是元；`Stat/Text` 展示时换算成“万元”，`Chart` 传 `unit "yuan"` 会自动按万元显示；
4. 回答先给结论：用 `Stat` 放关键数字，再用 `Chart` 展示趋势/对比/分布，需要明细时用 `Table`（最多 10 行）；
5. 在界面末尾放 2～3 个 `Button` 追问选项，`action` 用 `@ToAssistant("完整问题")`；
6. 工具卡片已展示全部明细时，界面里只做结论、关键指标和图表，不要重复贴全量列表。

**examples** 至少覆盖 3 类典型问题：

- 欠款汇总：指标卡（`Stat`）+ 柱状图（`Chart` + `Series`）+ 追问按钮（`Button`）；
- 逾期明细：`Table` + 追问按钮；
- 简单确认：纯中文文本（不输出程序）。

### 6.3 输出示例

```openui-lang
root = Stack([kpiRow, chartCard, actions], "column", "m")
kpiRow = Stack([s1, s2], "row", "m", true)
s1 = Stat("还欠合计", "20 万", "2 个渠道", "default")
s2 = Stat("逾期未收", "3.2 万", "1 个项目", "danger")
chartCard = Card([chart], "各渠道还欠（万元）")
chart = Chart("bar", "各渠道还欠", ["太仓电信", "苏州电信"], [Series("还欠", [120000, 80000])], null, "yuan")
actions = Stack([b1, b2], "row", "s", true)
b1 = Button("看逾期明细", @ToAssistant("列出逾期的应收项目"), "primary")
b2 = Button("按渠道拆分", @ToAssistant("按渠道拆分还欠金额"), "secondary")
```

### 6.4 维护流程

1. 修改 `library.ts` 中的组件 schema、description 或 examples；
2. 执行 `pnpm run gen:genui-prompt`（`tsx scripts/gen-genui-prompt.ts`）；
3. 提交 `channel-assistant.genui.md`；
4. 单测断言 `GENUI_PROMPT` 与仓库中的 `channel-assistant.genui.md` 一致，防止只改前端忘了重新生成。

## 7. 安全设计

| 项 | 措施 |
|---|---|
| 组件白名单 | 模型只能使用 `genuiLibrary` 中注册的 8 个组件，未知组件被 Renderer 拒绝 |
| 参数校验 | 每个组件 props 由 zod schema 校验，非法参数跳过该组件 |
| 禁止脚本/HTML | 不使用 `v-html`，模型无法注入任意 HTML/JS/CSS |
| 外链 | `open_url` 仅放行 `http(s)`，新窗口打开并带 `noopener` |
| 写操作 | 写工具仍走 `USER_CONFIRM_REQUIRED` 确认卡片与渠道侧复核钩子，生成界面无法直接执行写操作 |
| Prompt 防篡改 | `channelRequest()` 强制清空客户端传入的 `systemPrompt`、`instruction`、`modelId`、`enabledSkills`、`enabledMcpTools` |
| 数据真实性 | Prompt 要求只引用本轮工具结果，禁止编造商机、金额、日期、人员 |

## 8. 数据与持久化

- `afv_agent_message.content` 为 MySQL `text`（64KB），后端 `AgentMessageProjectionService` 会拼接整段回答写入；一期通过 prompt 限制表格 ≤10 行、不输出全量列表来控制长度；若实测接近上限，评估升级为 `mediumtext`；
- AgentScope 对话记忆包含模型之前生成的 OpenUI Lang，多轮对话可保持格式一致；上下文窗口 65536，需关注长对话 token 增长；
- 问答留痕与复制按 5.6 节适配。

## 9. 分期计划

| 阶段 | 范围 | 交付物 |
|---|---|---|
| **一期 · MVP** | 首批 8 个组件、流式渲染、按钮追问、prompt 生成与后端接入、降级兜底、复制/问答留痕适配 | 可演示的生成式界面：指标 + 图表 + 表格 + 追问按钮 |
| **二期 · 增强** | 表单类组件（Input/Select/Form）、自定义动作（打开商机详情等）、只读工具卡片是否收起、组件库单测 | 更完整的交互能力，减少与固定卡片重复展示 |
| **三期 · 优化** | OpenUI `Query()`/`Mutation()` + Renderer `toolProvider` 按需调用只读工具、会话历史回放、解析错误率/成本可观测 | 大列表不再由模型复述，成本与稳定性可控 |

### 9.1 一期任务拆解

| 序号 | 任务 | 文件 |
|---|---|---|
| 1 | 安装依赖：`@openuidev/vue-lang@1.3.0`、`zod@^4`、dev `tsx` | `web-admin/package.json` |
| 2 | 实现组件库与 `GENUI_PROMPT` | `web-admin/src/views/channel/components/agent/genui/library.ts` |
| 3 | 实现生成界面样式 | `web-admin/src/views/channel/components/agent/genui/genui.scss` |
| 4 | 实现 `AgentGenui.vue` 渲染包装 | `web-admin/src/views/channel/components/agent/AgentGenui.vue` |
| 5 | 接入 `ChannelAgentPanel.vue`（渲染路由、`@ask`、复制/留痕适配） | `web-admin/src/views/channel/components/agent/ChannelAgentPanel.vue` |
| 6 | 编写 prompt 生成脚本与 npm script | `web-admin/scripts/gen-genui-prompt.ts`、`web-admin/package.json` |
| 7 | 生成并提交后端 prompt 文件 | `backend/sales-module-agent/src/main/resources/prompts/agents/channel-assistant.genui.md` |
| 8 | 调整原 system prompt 第 7 条 | `backend/sales-module-agent/src/main/resources/prompts/agents/channel-assistant.system.md` |
| 9 | 后端拼接 prompt | `backend/sales-module-agent/src/main/java/com/company/sales/module/agent/config/ai/AiAgentRegistry.java` |
| 10 | 新增组件库单测（examples 解析、prompt 一致性） | `web-admin/src/views/channel/components/agent/genui/library.test.ts` |
| 11 | 联调与验收 | — |

## 10. 测试与验收

### 10.1 自动化检查

- `cd web-admin && pnpm run ts:check`
- `cd web-admin && pnpm run test:unit`
- 组件库单测：
  - 用 `createParser(genuiLibrary.toJSONSchema(), genuiLibrary.root)` 解析 `examples`，断言 `errors` 为空；
  - 断言 `GENUI_PROMPT` 与 `channel-assistant.genui.md` 内容一致；
- `bash backend/script/check-channel-services.sh`（依赖本机 Docker `local-mysql8` 容器）；
- 后端可选单测：读取 `channel-assistant.genui.md`，断言包含关键组件签名。

### 10.2 手工验收

1. 问“各渠道还欠多少、有哪些逾期” → 流式出现指标卡 + 图表 + 追问按钮；点击按钮发起新一轮追问并正常回答；
2. 问“记一笔跟进” → 仍弹写操作确认卡片，确认/拒绝后流程正常，界面消息不干扰；
3. 简单文字确认（如“好的”）→ 仍以 Markdown 文本展示；
4. 生成过程中点取消、断网后 `reconnect` → 界面最终正确；
5. 样式符合项目规范：白底、细边框、无渐变、无 emoji；抽屉窄屏下布局不溢出；
6. 问答留痕、复制按钮对界面消息表现合理，不出现整段 OpenUI Lang 代码。

## 11. 风险与对策

| 风险 | 影响 | 对策 |
|---|---|---|
| 模型输出不稳定（漏 `root`、命名参数、编造组件） | 界面不显示或残缺 | 严格 prompt + 3 类 few-shot；examples 单测；解析失败回退原文；必要时调整规则或模型 |
| 默认模型为 `deepseek-chat`（`channelRequest` 固定 `modelId=null`） | 输出质量受默认模型能力限制 | 一期先用默认模型实测；若不稳，评估给 `channel_assistant` 单独指定模型（需改 `AgentScopePipelineRunService.model()`） |
| Token 成本与延迟增加 | 单轮回答更长 | 表格 ≤10 行；工具固定卡片承担大列表；三期用 `Query()` 按需取数 |
| 同一数据展示两遍（固定工具卡片 + 生成界面） | 信息冗余 | 一期 prompt 约束界面不重复明细；二期评估收起只读工具卡片，只保留写确认卡片 |
| `afv_agent_message.content` 为 `text`（64KB） | 超长界面程序落库失败 | 控制输出规模；实测接近上限时升级为 `mediumtext` |
| `@openuidev/vue-lang` 迭代快 | 升级可能破坏 API | 锁 `1.3.0`；升级前重跑 prompt 生成 + 单测 + 回归样例 |
| 多轮历史包含之前生成的 OpenUI Lang | 上下文增长加快 | 控制 examples 与界面规模；关注长对话（context 65536） |
| 首块到达时短暂按 Markdown 显示 | 轻微闪烁 | 一期可接受；必要时放宽判定或二期增加块类型标记 |

## 12. 待确认事项

1. **默认模型策略**：一期先用现有默认模型 `deepseek-chat` 联调验证，还是同时准备给 `channel_assistant` 单独指定更强模型的改造？
2. **只读工具固定卡片**：一期先保留（作为查询依据），还是直接在一期把只读卡片收起、只留写操作确认卡片？

## 13. 参考文件

**前端**

- `web-admin/src/views/channel/components/agent/ChannelAgentPanel.vue`
- `web-admin/src/views/channel/components/agent/AgentResultCard.vue`
- `web-admin/src/views/channel/components/agent/AgentMarkdown.vue`
- `web-admin/src/views/channel/components/agent/agentCard.scss`
- `web-admin/src/api/channel/agent/index.ts`
- `web-admin/src/plugins/echarts/index.ts`
- `web-admin/src/components/Echart/src/Echart.vue`
- `web-admin/src/views/channel/qalog/index.vue`

**后端**

- `backend/sales-module-agent/src/main/java/com/company/sales/module/agent/config/ai/AiAgentRegistry.java`
- `backend/sales-module-agent/src/main/resources/prompts/agents/channel-assistant.system.md`
- `backend/sales-module-agent/src/main/java/com/company/sales/module/agent/controller/admin/AgentPipelineController.java`
- `backend/sales-module-agent/src/main/java/com/company/sales/module/agent/service/ai/run/AgentScopeEventMapper.java`
- `backend/sales-module-agent/src/main/java/com/company/sales/module/agent/service/ai/run/AgentRunQueryService.java`
- `backend/sales-module-agent/src/main/java/com/company/sales/module/agent/service/ai/run/AgentMessageProjectionService.java`
- `backend/sales-module-agent/src/main/java/com/company/sales/module/agent/service/ai/agentscope/AgentScopePipelineRunService.java`
- `backend/sales-module-agent/src/main/java/com/company/sales/module/agent/service/ai/agentscope/kernel/AgentKernelSpecFactory.java`
- `backend/sales-module-channel/src/main/java/com/company/sales/module/channel/controller/admin/agent/ChannelAgentController.java`
- `backend/sql/mysql/agent-module.sql`
- `backend/sql/mysql/agent-model-seed.sql`
