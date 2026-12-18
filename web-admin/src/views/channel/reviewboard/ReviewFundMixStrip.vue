<template>
  <!--
    九期 Phase 3 / F-28：台账资金 3 段构成条，全部在本方合同额内切分，三段合计 = 总额（R2-19）：
    · 已回款 = 真实已收（已核销到账）
    · 逾期未收 = 应收计划真实逾期（有约定日、已过期仍没收的部分），来自回款台账 plan-stats
    · 待收（有逾期权限叫「未到期待收」）= 合同额 − 已收 − 逾期（兜底非负），不再把电信欠款差额混进来
    颜色全部走 LiquidGlass 令牌，随 data-theme / html.dark 自动切换；
    classic 老版不渲染（v-if 由父级 isLiquid 控制），零污染。
  -->
  <section v-if="total > 0" class="cap">
    <div class="cap__head">
      <span class="cap__title">本方合同资金分布</span>
      <span class="cap__total">合同额 {{ formatWan(total) }}</span>
    </div>
    <div class="cap-bar" role="img" :aria-label="ariaLabel">
      <div class="cap-seg" :style="{ width: `${paidPct}%` }"></div>
      <div class="cap-seg is-normal" :style="{ width: `${normalPct}%` }"></div>
      <div
        v-if="showOverdue && overdue > 0"
        class="cap-seg is-over"
        :style="{ width: `${overPct}%` }"
      ></div>
    </div>
    <div class="cap-leg">
      <span class="cap-leg-it"
        ><i class="cap-dot is-paid"></i>已回款 {{ formatWan(paid) }}（{{ paidPct }}%）</span
      >
      <span class="cap-leg-it"
        ><i class="cap-dot is-normal"></i>{{ normalLabel }} {{ formatWan(normal) }}（{{
          normalPct
        }}%）</span
      >
      <span v-if="showOverdue && overdue > 0" class="cap-leg-it"
        ><i class="cap-dot is-over"></i>逾期未收 {{ formatWan(overdue) }}（{{ overPct }}%）</span
      >
    </div>
  </section>
</template>

<script setup lang="ts">
import { formatWan } from '../components/useChannelFormat'

defineOptions({ name: 'ReviewFundMixStrip' })

const props = defineProps<{
  /** 已签本方合同总额（约定口径） */
  contractAmount: number
  /** 已收回款 */
  receivedAmount: number
  /** 应收计划真实逾期（有约定日、已过期仍未收的部分；无权限时传 0 且 showOverdue=false） */
  overdueAmount: number
  /** 是否显示「逾期未收」段（应收逾期口径，只给有回款台账权限的人） */
  showOverdue?: boolean
}>()

const num = (v: unknown) => (Number.isFinite(Number(v)) ? Number(v) : 0)

/** 三段口径（F-28）：已回款 / 待收 / 逾期未收，在合同额内切分；缺价格的单不按 0 硬算 */
const paid = computed(() => Math.max(0, num(props.receivedAmount)))
const total = computed(() => Math.max(0, num(props.contractAmount)))
// 逾期上限：不能超过「合同额 − 已收」，否则中段会变负、三段合计对不上
const overdue = computed(() =>
  props.showOverdue ? Math.max(0, Math.min(num(props.overdueAmount), total.value - paid.value)) : 0
)
const normal = computed(() => Math.max(0, total.value - paid.value - overdue.value))

/** 中间段文案：有逾期权限时叫「未到期待收」，没有就叫「待收」（两种都是合同额减去已收/逾期后的余额） */
const normalLabel = computed(() => (props.showOverdue ? '未到期待收' : '待收'))

/**
 * 百分比用最大余数法：三段按比例四舍五入后，把误差补到小数部分最大的段，
 * 保证三段百分比加起来正好 100%（末段也可取 100 − 其余，二者结果一致）。
 */
const percents = computed(() => {
  const totalV = total.value
  if (totalV <= 0) return { paid: 0, normal: 0, over: 0 }
  const parts = [paid.value, normal.value, overdue.value]
  const raw = parts.map((p) => (p / totalV) * 100)
  const floors = raw.map((r) => Math.floor(r))
  let remainder = 100 - floors.reduce((a, b) => a + b, 0)
  // 按小数部分从大到小补 1，直到加满 100
  const order = raw
    .map((r, index) => ({ index, frac: r - Math.floor(r) }))
    .sort((a, b) => b.frac - a.frac)
  const result = [...floors]
  for (const item of order) {
    if (remainder <= 0) break
    result[item.index] += 1
    remainder -= 1
  }
  return { paid: result[0], normal: result[1], over: result[2] }
})
const paidPct = computed(() => percents.value.paid)
const normalPct = computed(() => percents.value.normal)
const overPct = computed(() => percents.value.over)

const ariaLabel = computed(
  () =>
    `已回款 ${paidPct.value}%，${normalLabel.value} ${normalPct.value}%` +
    (props.showOverdue && overdue.value > 0 ? `，逾期未收 ${overPct.value}%` : '')
)
</script>

<style scoped lang="scss">
.cap {
  padding: 12px 0 0;
  margin-bottom: 12px;
  border-top: 1px solid var(--line);
}

.cap__head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 8px;
}

.cap__title {
  font-size: 15px;
  font-weight: 600;
  color: var(--tx);
}

.cap__total {
  font-size: 12.5px;
  color: var(--tx2);
  font-variant-numeric: tabular-nums;
  font-feature-settings: 'tnum' 1;
}

.cap-bar {
  display: flex;
  gap: 2px;
  height: 10px;
  overflow: hidden;
  background: var(--trk);
  border-radius: 999px;
}

.cap-seg {
  height: 100%;
  background: var(--cap-paid);
  border-radius: 999px;
  transition: width 0.5s cubic-bezier(0.2, 0.8, 0.2, 1);

  &.is-normal {
    background: var(--ac);
  }

  &.is-over {
    background: var(--bad);
  }
}

.cap-leg {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 12px;
  align-items: center;
  justify-content: space-between;
  margin-top: 8px;
  font-size: 12px;
  color: var(--tx2);
  font-variant-numeric: tabular-nums;
}

.cap-leg-it {
  display: inline-flex;
  gap: 5px;
  align-items: center;
}

.cap-dot {
  flex: none;
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--cap-paid);

  &.is-normal {
    background: var(--ac);
  }

  &.is-over {
    background: var(--bad);
  }
}

@media (prefers-reduced-motion: reduce) {
  .cap-seg {
    transition: none;
  }
}
</style>
