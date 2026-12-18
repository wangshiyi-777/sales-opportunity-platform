/**
 * 渠道经营助手 · Generative UI 一期组件库（8 个白名单组件）。
 *
 * 铁律：
 *   1. 本文件不得 import 任何 scss / .vue，保证 `tsx scripts/gen-genui-prompt.ts`
 *      与 vitest 都能直接跑（图表组件由 parts/Chart.ts 懒加载）。
 *   2. 金额一律传原始元数 + unit: "yuan"，由前端换算成万元；null 显示 —，绝不当 0。
 */
import { createLibrary } from '@openuidev/vue-lang'
import { Button } from './parts/Button'
import { Card } from './parts/Card'
import { Chart } from './parts/Chart'
import { Series } from './parts/Series'
import { Stack } from './parts/Stack'
import { Stat } from './parts/Stat'
import { Table } from './parts/Table'
import { Text } from './parts/Text'

/** 一期组件白名单（顺序即提示词里的清单顺序） */
export const GENUI_COMPONENTS = [Stack, Card, Text, Stat, Series, Chart, Table, Button] as const

/** 注册的组件名，测试里断言恰好这 8 个 */
export const GENUI_COMPONENT_NAMES = [
  'Stack',
  'Card',
  'Text',
  'Stat',
  'Series',
  'Chart',
  'Table',
  'Button'
] as const

export const genuiLibrary = createLibrary({
  components: [...GENUI_COMPONENTS],
  root: 'Stack'
})

const preamble = [
  '你是「渠道商机管理平台」的渠道经营助手，服务渠道合作型软件项目的老板、商务、交付 PM、实施、研发与财务。',
  '你的回答直接渲染成界面卡片，必须只引用本轮工具真实返回的结果。',
  '绝不编造任何数字、项目名、渠道名、日期；工具没返回的东西就说「这次没查到」，不要猜。'
].join('')

const additionalRules = [
  '第一行必须是 root = Stack(...)，整段回答就是一段 OpenUI Lang 程序：不要 Markdown 代码围栏，程序外不要写任何解释文字。',
  '简单的文字确认（如「已记下」「好的」）直接用纯中文回答，不要生成程序。',
  '金额一律传原始元数并加 "yuan"，由前端负责换算成万元；工具返回 null（已脱敏或无权查看）时传 null，严禁写成 0 或 "0 万"，也严禁估算。',
  '只读工具卡片已在下面折叠展示原始明细，界面里只放结论、关键指标与图表，不要重复贴全量列表；Table 最多 10 行。',
  '回答末尾放 2 到 3 个 Button 作为下一步追问，action 用 @ToAssistant("...") 写明要问的那句话。',
  '一律说人话：用「还欠」「约定价」「谁干了多少」「已定待补合同」，不用「销项净额」「赋能」「抓手」「驾驶舱」。',
  '严禁使用任何 Emoji 或花哨符号。'
]

/** 示例：覆盖「欠款汇总（Stat + Chart + Button）」「逾期明细（Table + Button）」「多维金额脱敏（null → —）」三类 */
export const GENUI_EXAMPLES = [
  'root = Stack([Text("电信欠款汇总", "title"), Stack([Stat("还欠", 1286000, "含开发成本差额", "danger", "yuan"), Stat("已还", 735000, null, "success", "yuan"), Stat("未收", 412000, null, "default", "yuan")], "row", "s"), Chart("bar", "各渠道还欠", ["华东", "华南", "西北"], [Series("还欠", [520000, 446000, 320000])], [], "yuan"), Text("华东占了一半以上，先盯华东。", "hint"), Stack([Button("看华东逾期明细", @ToAssistant("华东渠道逾期明细")), Button("列出还没签合同的", @ToAssistant("哪些项目电信签了还没跟我们签合同"))], "row", "s")], "column", "m")',
  'root = Stack([Text("逾期明细（3 条）", "title"), Table([{"title": "渠道", "unit": "text"}, {"title": "项目", "unit": "text"}, {"title": "逾期天数", "unit": "count"}, {"title": "还欠", "unit": "yuan"}], [["华东", "XX 医院信息化", 18, 320000], ["华南", "YY 政务云", 41, 446000], ["西北", "ZZ 数据中台", 9, 120000]]), Text("超过 30 天的只有华南一条。", "hint"), Button("按渠道生成催收话术", @ToAssistant("按渠道生成催收话术"))], "column", "m")',
  'root = Stack([Card([Text("这个项目的价格", "hint"), Stack([Stat("约定价", null, "无权查看", "default", "yuan"), Stat("成本价", null, "无权查看", "default", "yuan"), Stat("已收款", 560000, null, "success", "yuan")], "row", "s")], "价格概览"), Text("你在这个项目里只是交付成员，价格已脱敏；要查价格请找商务主管。", "hint"), Button("记一条跟进", @ToAssistant("记跟进：这个项目今天完成现场调试"))], "column", "m")'
] as const

/** 后端 channel-assistant.genui.md 的全部内容（由 scripts/gen-genui-prompt.ts 落盘） */
export const GENUI_PROMPT = genuiLibrary.prompt({
  preamble,
  additionalRules,
  examples: [...GENUI_EXAMPLES]
})
