import { defineComponent } from '@openuidev/vue-lang'
import { SeriesSchema } from '../schemas'

/** 图表数据子组件：只被 Chart 读取，独立渲染时不画任何东西 */
export const Series = defineComponent({
  name: 'Series',
  props: SeriesSchema,
  description: '一个数据系列：name 是系列名，values 与 Chart 的 labels 一一对应',
  component: () => null
})
