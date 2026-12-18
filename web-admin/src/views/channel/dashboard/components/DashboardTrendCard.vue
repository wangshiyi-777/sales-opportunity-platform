<script lang="ts" setup>
/**
 * 九期 Phase 2 · 近 6 个月斜纹胶囊趋势图 + 台账资金 3 段胶囊占比条（data-glass="card"）
 *
 * 铁律：
 *  - 实收 / 开票 / 欠款三条序列全部由父级用真实接口聚合后传入，本组件绝不编造业务数字；
 *  - 某个口径没有权限或一条数据都没有时，只展示真实统计（空态一句话），不画假柱子；
 *  - 切换器走 useSpringPill 的 .liquid-seg 弹簧胶囊，经典老版退回普通按钮。
 */
import { computed, ref, useId, watch } from 'vue'
import { useSpringPill } from '@/design/motion/useSpringPill'
import { formatWan } from '../../components/useChannelFormat'

defineOptions({ name: 'DashboardTrendCard' })

export type TrendMode = 'received' | 'invoiced' | 'debt'

export interface TrendBar {
  /** 月份标签，如「12月」 */
  label: string
  /** 金额（元）；该月没有任何记录时必须为 null（严禁当 0 画假柱） */
  value: number | null
  /** 一句话口径说明，如「实收 5 笔」 */
  note?: string
  /** 当前月高亮 */
  active?: boolean
}

const props = withDefaults(
  defineProps<{
    received?: TrendBar[]
    invoiced?: TrendBar[]
    debt?: TrendBar[]
    /** 三个口径各自是否可用（无权限 / 无数据就为 false，按钮不出） */
    canReceived?: boolean
    canInvoiced?: boolean
    canDebt?: boolean
    /** 资金构成：已回款 / 正常待收 / 逾期欠款（元） */
    paid?: number | string | null
    normalUnpaid?: number | string | null
    overdue?: number | string | null
    /** 总约定（本方合同额，元） */
    totalContract?: number | string | null
    /** 是否加载中 */
    loading?: boolean
  }>(),
  {
    received: () => [],
    invoiced: () => [],
    debt: () => [],
    canReceived: false,
    canInvoiced: false,
    canDebt: false,
    paid: null,
    normalUnpaid: null,
    overdue: null,
    totalContract: null,
    loading: false
  }
)

const MODES: { key: TrendMode; label: string }[] = [
  { key: 'received', label: '实收' },
  { key: 'invoiced', label: '开票' },
  { key: 'debt', label: '欠款' }
]

const modes = computed(() =>
  MODES.filter((item) =>
    item.key === 'received'
      ? props.canReceived
      : item.key === 'invoiced'
        ? props.canInvoiced
        : props.canDebt
  )
)

const mode = ref<TrendMode>('received')
/** 切到「开票 / 欠款」时标题跟着变，不能一直写「回款趋势」 */
const trendTitle = computed(() =>
  mode.value === 'invoiced' ? '开票趋势' : mode.value === 'debt' ? '欠款趋势' : '回款趋势'
)

/** 当前权限下第一个可用口径（一个都没有时保持 received，但整块图表不出） */
watch(
  modes,
  (list) => {
    if (list.length && !list.some((item) => item.key === mode.value)) {
      mode.value = list[0].key
    }
  },
  { immediate: true }
)

const bars = computed<TrendBar[]>(() =>
  mode.value === 'received'
    ? props.received
    : mode.value === 'invoiced'
      ? props.invoiced
      : props.debt
)

const segBox = ref<HTMLElement | null>(null)
useSpringPill(segBox, mode)

const unitLabel = computed(() =>
  mode.value === 'debt' ? '当前还欠' : mode.value === 'received' ? '当月实收' : '当月开票'
)

/** 6 个月里至少有一个月有真实记录才画图（整列全 null 只给一句话） */
const hasAnyReal = computed(() => bars.value.some((bar) => bar.value != null))

/* ---------------- 斜纹胶囊柱：整刻度虚线网格 + 月份标签 ---------------- */
const SVG_W = 520
const SVG_H = 202
const PAD_L = 46
const PAD_R = 12
const PAD_T = 26
const PAD_B = 26
const PLOT_W = SVG_W - PAD_L - PAD_R
const PLOT_H = SVG_H - PAD_T - PAD_B
const uid = useId()

/** null（该月无记录）不参与峰值计算，绝不当 0 */
const peak = computed(() =>
  Math.max(
    1,
    ...bars.value.filter((bar) => bar.value != null).map((bar) => (Number(bar.value) || 0) / 10000)
  )
)

/**
 * 取整刻度：单位统一为「万」。先把金额从元换算成万，再让网格线落在
 * 0 / 10万 / 20万 / 30万 / 40万 这类好读的整刻度上。
 */
const scale = computed(() => {
  const rawTop = peak.value * 1.15
  const candidates: [number, number][] = [
    [1, 4],
    [2, 4],
    [5, 4],
    [10, 4],
    [20, 4],
    [25, 4],
    [50, 4],
    [100, 4]
  ]
  const found = candidates.find(([step, count]) => step * count >= rawTop)
  if (found) return { step: found[0], ticks: found[1] }
  const step = Math.ceil(rawTop / 4 / 100) * 100
  return { step, ticks: 4 }
})

const maxVal = computed(() => scale.value.step * scale.value.ticks)

const gridLines = computed(() =>
  Array.from({ length: scale.value.ticks + 1 }, (_, index) => {
    const value = scale.value.step * index
    const y = PAD_T + PLOT_H * (1 - value / maxVal.value)
    return { value, y: y.toFixed(1), dashed: index !== 0 }
  })
)

const columns = computed(() => {
  const count = Math.max(1, bars.value.length)
  const colW = PLOT_W / count
  return bars.value.map((bar, index) => {
    const isNull = bar.value == null
    // 真实值才换算成「万」；null（该月没有任何记录）一律不画柱、柱顶标「—」，与真实 0 明确区分
    const value = isNull ? null : Number(bar.value) || 0
    const wan = value == null ? null : value / 10000
    const bw = Math.min(38, colW * 0.5)
    const bx = PAD_L + colW * (index + 0.5) - bw / 2
    // 真实 0 只画基线（柱高 0），绝不 Math.max(14, ...) 画出矮柱
    const bh = wan == null ? 0 : (wan / maxVal.value) * PLOT_H
    const by = PAD_T + PLOT_H - bh
    const isActive = bar.active ?? index === bars.value.length - 1
    return {
      key: `${bar.label}-${index}`,
      label: bar.label,
      note: bar.note,
      value,
      wan,
      isNull,
      isActive,
      // R3-12：柱形统一为顶部圆角的常规竖向柱，不再是窄柱被大圆角画成扁椭圆
      hasBar: !isNull && bh > 0.5,
      x: bx.toFixed(1),
      y: by.toFixed(1),
      w: bw.toFixed(1),
      h: bh.toFixed(1),
      // 圆角封顶 8，且不超过柱高一半——矮柱自然收成圆头，高柱统一 8，不会再画成扁椭圆
      rx: Math.min(8, bh / 2).toFixed(1),
      cx: (bx + bw / 2).toFixed(1),
      valueY: (by - 7).toFixed(1),
      // e2e-full v5 P2-13：柱顶数字统一走 formatWan（最多两位小数、去掉末尾 0），
      // 不再同屏混用 30.2 / 57.22 两种不同口径的小数位；单位由图表头「万元」统一给出。
      // e2e-full v5 P2-7：真实 0 不画柱也不留柱顶悬空数字，null 才标「—」。
      valueText: isNull ? '—' : value === 0 ? '' : formatWan(value, '—', { withUnit: false })
    }
  })
})

const hovered = ref<number | null>(null)
const tipOf = computed(() =>
  hovered.value == null ? null : (columns.value[hovered.value] ?? null)
)

/* ---------------- 台账资金 3 段胶囊占比条 ---------------- */
const paidNum = computed(() => Number(props.paid ?? 0))
const normalNum = computed(() => Number(props.normalUnpaid ?? 0))
const overNum = computed(() => Number(props.overdue ?? 0))
const denom = computed(() => Math.max(1, paidNum.value + normalNum.value + overNum.value))

const segments = computed(() => {
  const raw = [
    {
      key: 'paid',
      label: '已回款',
      amount: paidNum.value,
      color: 'var(--cap-paid, var(--el-text-color-primary))'
    },
    {
      key: 'normal',
      label: '正常待收',
      amount: normalNum.value,
      color: 'var(--ac, var(--el-color-primary))'
    },
    {
      key: 'over',
      label: '逾期欠款',
      amount: overNum.value,
      color: 'var(--bad, var(--el-color-danger))'
    }
  ]
  return raw.map((item) => ({
    ...item,
    pct: Math.round((item.amount / denom.value) * 100)
  }))
})

const hasComposition = computed(() => paidNum.value + normalNum.value + overNum.value > 0)
</script>

<template>
  <article class="cd trend-card" data-glass="card">
    <div class="trend-head">
      <div>
        <h2>{{ trendTitle }} <span>近 6 个月</span></h2>
      </div>
      <nav v-if="modes.length > 1" ref="segBox" class="liquid-seg" aria-label="趋势口径">
        <i class="pill"></i>
        <button
          v-for="item in modes"
          :key="item.key"
          type="button"
          :class="{ on: mode === item.key }"
          @click="mode = item.key"
        >
          {{ item.label }}
        </button>
      </nav>
    </div>

    <div v-if="!modes.length" class="trend-empty">
      眼下没有可展示的趋势口径（需要到账 / 开票 / 渠道欠款的查看权限）。
    </div>
    <div v-else-if="!bars.length && !loading" class="trend-empty">
      近 6 个月没有{{ unitLabel }}记录。
    </div>
    <div v-else-if="!hasAnyReal && !loading" class="trend-empty">
      近 6 个月没有{{ unitLabel }}记录。
    </div>
    <div v-else class="chart-wrap">
      <div class="chart-unit">单位：万元</div>
      <div v-if="tipOf" class="chart-tip">
        <b>{{ tipOf.label }}</b> ·
        <template v-if="tipOf.isNull">当月没有记录</template>
        <template v-else>{{ formatWan(tipOf.value) }}</template>
        <template v-if="tipOf.note">（{{ tipOf.note }}）</template>
      </div>
      <svg
        class="hatched-svg viz-svg"
        :viewBox="`0 0 ${SVG_W} ${SVG_H}`"
        role="img"
        :aria-label="`近 6 个月${unitLabel}`"
      >
        <defs>
          <pattern
            :id="`${uid}-hist`"
            width="8"
            height="8"
            patternUnits="userSpaceOnUse"
            patternTransform="rotate(42)"
          >
            <rect width="8" height="8" class="ht-hist-bg" stroke="none" />
            <line x1="0" y1="0" x2="0" y2="8" class="ht-hist-line" stroke-width="3" />
          </pattern>
          <pattern
            :id="`${uid}-act`"
            width="8"
            height="8"
            patternUnits="userSpaceOnUse"
            patternTransform="rotate(42)"
          >
            <rect width="8" height="8" class="ht-act-bg" stroke="none" />
            <line x1="0" y1="0" x2="0" y2="8" class="ht-act-line" stroke-width="3" />
          </pattern>
        </defs>

        <g v-for="line in gridLines" :key="`grid-${line.value}`">
          <line
            :x1="PAD_L"
            :y1="line.y"
            :x2="SVG_W - PAD_R"
            :y2="line.y"
            class="ht-grid"
            stroke-width="1"
            :stroke-dasharray="line.dashed ? '3 4' : undefined"
          />
          <text
            :x="PAD_L - 8"
            :y="Number(line.y) + 4"
            text-anchor="end"
            class="ht-axis"
            stroke="none"
            font-size="11"
          >
            {{ line.value === 0 ? '0' : `${line.value}万` }}
          </text>
        </g>

        <g
          v-for="(col, index) in columns"
          :key="col.key"
          class="dash-col"
          @mouseenter="hovered = index"
          @mouseleave="hovered = null"
        >
          <rect
            v-if="col.hasBar"
            :x="col.x"
            :y="col.y"
            :width="col.w"
            :height="col.h"
            :rx="col.rx"
            :ry="col.rx"
            :fill="`url(#${uid}-${col.isActive ? 'act' : 'hist'})`"
            :class="col.isActive ? 'ht-bar-act' : 'ht-bar-hist'"
            stroke-width="1"
          />
          <text
            :x="col.cx"
            :y="col.valueY"
            text-anchor="middle"
            class="ht-value"
            :class="{ 'is-active': col.isActive }"
            stroke="none"
            font-size="11.5"
            font-weight="600"
          >
            {{ col.valueText }}
          </text>
          <text
            :x="col.cx"
            :y="SVG_H - 7"
            text-anchor="middle"
            class="ht-label"
            :class="{ 'is-active': col.isActive }"
            stroke="none"
            font-size="12"
          >
            {{ col.label }}
          </text>
        </g>
      </svg>
    </div>

    <div v-if="hasComposition" class="ratio-sec">
      <div class="ratio-head">
        <span>钱在哪儿</span>
        <span class="tabular">总约定 {{ formatWan(totalContract) }}</span>
      </div>
      <div class="cap-bar" aria-label="资金分布占比条">
        <div
          v-for="seg in segments"
          :key="seg.key"
          class="cap-seg"
          :style="{ width: `${seg.pct}%`, background: seg.color }"
        ></div>
      </div>
      <div class="cap-leg">
        <span v-for="seg in segments" :key="seg.key" class="cap-leg-it">
          <i class="cap-dot" :style="{ background: seg.color }"></i>
          {{ seg.label }} {{ formatWan(seg.amount) }} ({{ seg.pct }}%)
        </span>
      </div>
    </div>
  </article>
</template>

<style scoped>
.trend-card {
  display: flex;
  flex-direction: column;
  min-width: 0;
  padding: var(--pad-card, 20px 22px);
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: var(--r, 16px);
}

html[data-ui-edition='liquid'] .trend-card {
  background: transparent;
  border: 0;
}

.trend-head {
  display: flex;
  gap: 10px;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}

.trend-head h2 {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
  color: var(--tx, var(--el-text-color-primary));
}

.trend-head h2 span {
  margin-left: 6px;
  font-size: 12px;
  font-weight: 400;
  color: var(--tx3, var(--el-text-color-secondary));
}

.trend-empty {
  padding: 34px 0;
  font-size: 13px;
  color: var(--tx3, var(--el-text-color-secondary));
  text-align: center;
}

.chart-wrap {
  position: relative;
  margin: 2px 0 12px;
}

.chart-unit {
  position: absolute;
  top: 0;
  right: 0;
  z-index: 10;
  font-size: 11px;
  color: var(--tx3, var(--el-text-color-secondary));
}

.chart-tip {
  position: absolute;
  top: 0;
  left: 50%;
  z-index: 20;
  padding: 7px 11px;
  font-size: 12px;
  color: var(--tip-tx, var(--el-color-white));
  white-space: nowrap;
  pointer-events: none;
  background: var(--tip-bg, var(--el-text-color-primary));
  border-radius: 9px;
  transform: translate(-50%, -100%);
}

.hatched-svg {
  display: block;
  width: 100%;
  height: auto;
  overflow: visible;
}

.ht-grid {
  stroke: var(--chart-grid, var(--el-border-color-lighter));
}

.ht-axis {
  fill: var(--tx3, var(--el-text-color-secondary));
}

.ht-label {
  fill: var(--tx3, var(--el-text-color-secondary));
}

.ht-label.is-active {
  font-weight: 600;
  fill: var(--tx, var(--el-text-color-primary));
}

.ht-value {
  fill: var(--tx2, var(--el-text-color-regular));
}

.ht-value.is-active {
  fill: var(--tx, var(--el-text-color-primary));
}

.ht-hist-bg {
  fill: var(--el-fill-color);
}

.ht-hist-line {
  stroke: var(--el-bg-color);
}

.ht-bar-hist {
  stroke: var(--el-border-color-lighter);
}

/* 深色模式：原生 fill-color 太黑，斜纹胶囊柱整块糊在玻璃卡上，
   用亮蓝白半透明重新拉出「胶囊底 + 斜纹线 + 描边」三层通透结构 */
html[data-ui-edition='liquid'][data-theme='dark'] .ht-hist-bg,
html[data-ui-edition='liquid'].dark .ht-hist-bg {
  fill: rgba(210, 228, 255, 0.18);
}

html[data-ui-edition='liquid'][data-theme='dark'] .ht-hist-line,
html[data-ui-edition='liquid'].dark .ht-hist-line {
  stroke: rgba(235, 244, 255, 0.28);
}

html[data-ui-edition='liquid'][data-theme='dark'] .ht-bar-hist,
html[data-ui-edition='liquid'].dark .ht-bar-hist {
  stroke: rgba(210, 228, 255, 0.3);
}

.ht-act-bg {
  fill: var(--ink-ctl, var(--el-text-color-primary));
}

.ht-act-line {
  stroke: rgb(255 255 255 / 20%);
}

.ht-bar-act {
  stroke: var(--el-border-color);
}

.dash-col rect {
  transition:
    filter 0.16s,
    opacity 0.16s;
}

.dash-col:hover rect {
  filter: brightness(1.06);
}

.ratio-sec {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding-top: 12px;
  margin-top: auto;
  border-top: 1px solid var(--line, var(--el-border-color-lighter));
}

.ratio-head {
  display: flex;
  gap: 8px;
  align-items: center;
  justify-content: space-between;
  font-size: 12px;
  color: var(--tx2, var(--el-text-color-regular));
}

.ratio-head .tabular {
  font-variant-numeric: tabular-nums;
  color: var(--tx3, var(--el-text-color-secondary));
}

.cap-bar {
  display: flex;
  gap: 2px;
  height: 10px;
  overflow: hidden;
  background: var(--trk, var(--el-fill-color-light));
  border-radius: 999px;
}

.cap-seg {
  height: 100%;
  border-radius: 999px;
  transition: width 0.5s cubic-bezier(0.2, 0.8, 0.2, 1);
}

.cap-leg {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 12px;
  align-items: center;
  justify-content: space-between;
  font-size: 12px;
  color: var(--tx2, var(--el-text-color-regular));
}

.cap-leg-it {
  display: inline-flex;
  gap: 5px;
  align-items: center;
  font-variant-numeric: tabular-nums;
}

.cap-dot {
  flex: none;
  width: 7px;
  height: 7px;
  border-radius: 50%;
}
</style>
