import { defineAsyncComponent, defineComponent as defineVueComponent, h, inject } from 'vue'
import {
  componentRenderProps,
  defineComponent,
  type ComponentRenderProps,
  useIsStreaming
} from '@openuidev/vue-lang'
import { z } from 'zod'
import { GENUI_ASK } from '../context'
import { Series } from './Series'

/** 图表：kind 取 bar / line / pie / funnel；yuan 由 GenuiChart 换算成万元 */
const ChartSchema = z.object({
  kind: z.enum(['bar', 'line', 'pie', 'funnel']),
  title: z.string(),
  labels: z.array(z.string()).optional(),
  series: z.array(Series.ref).optional(),
  values: z.array(z.union([z.number(), z.null()])).optional(),
  unit: z.enum(['yuan', 'count']).optional()
})

/** 懒加载，避免 prompt 生成脚本把 echarts 一并拉进进程 */
const GenuiChart = defineAsyncComponent(() => import('../GenuiChart'))

interface SeriesShape {
  name: string
  values: (number | null)[]
}

export const Chart = defineComponent({
  name: 'Chart',
  props: ChartSchema,
  description: '一张图表；series 用 Series(name, values) 传入，values 与 labels 对齐',
  component: defineVueComponent({
    props: componentRenderProps,
    setup: (p: ComponentRenderProps<typeof ChartSchema>) => {
      const ask = inject(GENUI_ASK, undefined)
      const isStreaming = useIsStreaming()
      return () => {
        const raw = (p.props.series ?? []) as { props?: SeriesShape }[]
        const series = raw.map((item) => ({
          name: item?.props?.name ?? '',
          values: item?.props?.values ?? []
        }))
        return h(GenuiChart, {
          kind: p.props.kind,
          title: p.props.title,
          labels: p.props.labels ?? [],
          series,
          values: p.props.values ?? [],
          unit: p.props.unit ?? 'count',
          onPick: (name: string) => {
            if (!isStreaming.value) ask?.(`查看「${name}」的明细`)
          }
        })
      }
    }
  })
})
