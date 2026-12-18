import { defineComponent, h, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import type { PropType } from 'vue'
import echarts from '@/plugins/echarts'
import { useAppStore } from '@/store/modules/app'

/**
 * Generative UI 图表：bar / line / pie / funnel。
 *
 * 颜色全部从 `--el-*` 变量现读，白天 / 夜间 / Apple 版切换后重新 setOption，
 * 保证深色模式下坐标轴可读、tooltip 不是白底。yuan 一律按万元显示（两位小数）。
 */
interface SeriesInput {
  name: string
  values: (number | null)[]
}

const readVar = (name: string, fallback: string): string => {
  if (typeof window === 'undefined') return fallback
  const value = getComputedStyle(document.documentElement).getPropertyValue(name).trim()
  return value || fallback
}

const toWan = (value: number | null): number | null =>
  value === null || value === undefined || Number.isNaN(value)
    ? null
    : Number((value / 10000).toFixed(2))

export default defineComponent({
  name: 'AgentGenuiChart',
  props: {
    kind: { type: String as PropType<'bar' | 'line' | 'pie' | 'funnel'>, required: true },
    title: { type: String, default: '' },
    labels: { type: Array as PropType<string[]>, default: () => [] },
    series: { type: Array as PropType<SeriesInput[]>, default: () => [] },
    values: { type: Array as PropType<(number | null)[]>, default: () => [] },
    unit: { type: String as PropType<'yuan' | 'count'>, default: 'count' },
    onPick: { type: Function as PropType<(name: string) => void>, default: undefined }
  },
  setup(props) {
    const elRef = ref<HTMLElement>()
    const appStore = useAppStore()
    let chart: echarts.ECharts | null = null
    let observer: MutationObserver | null = null
    let resizeObserver: ResizeObserver | null = null

    const amount = () => props.unit === 'yuan'

    const buildOption = () => {
      const textColor = readVar('--el-text-color-regular', '#606266')
      const subColor = readVar('--el-text-color-secondary', '#909399')
      const lineColor = readVar('--el-border-color', '#dcdfe6')
      const bgColor = readVar('--el-bg-color-overlay', '#ffffff')
      const strongColor = readVar('--el-text-color-primary', '#303133')
      const palette = [
        readVar('--el-color-primary', '#2F6BDE'),
        '#8f9bb3',
        readVar('--el-color-success', '#67c23a'),
        readVar('--el-color-warning', '#e6a23c'),
        readVar('--el-color-danger', '#f56c6c')
      ]
      const unitName = amount() ? '万元' : ''
      const series = props.series.length
        ? props.series
        : [{ name: props.title || '数值', values: props.values }]
      const valuesOf = (values: (number | null)[]) =>
        values.map((value) => (amount() ? toWan(value) : value))

      const tooltip = {
        trigger: 'axis' as const,
        backgroundColor: bgColor,
        borderColor: lineColor,
        textStyle: { color: strongColor, fontSize: 12 },
        valueFormatter: (value: unknown) =>
          value === null || value === undefined ? '—' : amount() ? `${value} 万元` : String(value)
      }

      if (props.kind === 'pie' || props.kind === 'funnel') {
        const raw = series[0]?.values ?? props.values
        const data = props.labels.map((label, index) => ({
          name: label,
          value: (amount() ? toWan(raw[index] ?? null) : raw[index]) ?? 0
        }))
        return {
          color: palette,
          tooltip: {
            ...tooltip,
            trigger: 'item' as const,
            formatter: (params: { name?: string; value?: number | string }) =>
              `${params.name ?? ''}：${params.value ?? '—'}${unitName ? ` ${unitName}` : ''}`
          },
          series:
            props.kind === 'pie'
              ? [
                  {
                    type: 'pie',
                    radius: ['38%', '64%'],
                    center: ['50%', '52%'],
                    label: { color: textColor, fontSize: 11 },
                    labelLine: { lineStyle: { color: lineColor } },
                    data
                  }
                ]
              : [
                  {
                    type: 'funnel',
                    left: '6%',
                    right: '6%',
                    top: 8,
                    bottom: 8,
                    label: { color: textColor, fontSize: 11 },
                    itemStyle: { borderColor: bgColor, borderWidth: 1 },
                    data
                  }
                ]
        }
      }

      return {
        color: palette,
        grid: { left: 8, right: 12, top: 16, bottom: 4, containLabel: true },
        tooltip,
        xAxis: {
          type: 'category' as const,
          data: props.labels,
          axisLine: { lineStyle: { color: lineColor } },
          axisTick: { show: false },
          axisLabel: { color: subColor, fontSize: 11, hideOverlap: true }
        },
        yAxis: {
          type: 'value' as const,
          name: unitName,
          nameTextStyle: { color: subColor, fontSize: 11 },
          axisLine: { show: false },
          axisTick: { show: false },
          splitLine: { lineStyle: { color: lineColor, type: 'dashed' as const } },
          axisLabel: { color: subColor, fontSize: 11 }
        },
        series: series.map((item) => ({
          name: item.name,
          type: props.kind,
          smooth: props.kind === 'line',
          barMaxWidth: 34,
          symbolSize: 6,
          lineStyle: { width: 2 },
          data: valuesOf(item.values)
        }))
      }
    }

    const apply = () => {
      if (!chart) return
      chart.setOption(buildOption() as never, true)
    }

    onMounted(() => {
      if (!elRef.value) return
      chart = echarts.init(elRef.value)
      apply()
      chart.on('click', (params: { name?: string }) => {
        if (params?.name) props.onPick?.(params.name)
      })
      if (typeof ResizeObserver !== 'undefined') {
        resizeObserver = new ResizeObserver(() => chart?.resize())
        resizeObserver.observe(elRef.value)
      }
      observer = new MutationObserver(() => apply())
      observer.observe(document.documentElement, {
        attributes: true,
        attributeFilter: ['data-ui-edition', 'class', 'style']
      })
    })

    watch(
      () => [props.kind, props.labels, props.series, props.values, props.unit],
      () => apply(),
      { deep: true }
    )
    watch(
      () => appStore.getIsDark,
      () => apply()
    )

    onBeforeUnmount(() => {
      observer?.disconnect()
      resizeObserver?.disconnect()
      observer = null
      resizeObserver = null
      chart?.dispose()
      chart = null
    })

    return () =>
      h('div', { class: 'agent-genui__chart' }, [
        props.title ? h('div', { class: 'agent-genui__chart-title' }, props.title) : null,
        h('div', { ref: elRef, class: 'agent-genui__chart-canvas' })
      ])
  }
})
