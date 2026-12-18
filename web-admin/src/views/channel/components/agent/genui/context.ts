import type { InjectionKey } from 'vue'

/** 图表点击「查看某条明细」：由 AgentGenui 提供，Chart 组件注入后转成一次追问 */
export const GENUI_ASK: InjectionKey<(message: string) => void> = Symbol('genui-ask')

/** 当前 Card 的嵌套深度：0 是顶层，>0 自动降级为「标题 + 细分割线」 */
export const CARD_DEPTH: InjectionKey<number> = Symbol('genui-card-depth')
