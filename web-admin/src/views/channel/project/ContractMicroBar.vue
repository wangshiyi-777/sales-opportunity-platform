<template>
  <!--
    合同 → 开票 → 实收 三段微刻度条（5px 高）。
    底槽 = 本方合同额；中段 = 已开票占合同；顶段 = 已实收占合同。
    渗色效果用「一层压在另一层上」实现，不用渐变（方案 A 四零禁令）。
  -->
  <div
    v-if="stats"
    class="micro-bar"
    :class="{ 'is-over': stats.overReceived }"
    role="img"
    :aria-label="ariaText"
  >
    <div class="micro-bar__track">
      <span class="micro-bar__fill micro-bar__fill--invoiced" :style="{ width: stats.invoicedPct + '%' }"></span>
      <span class="micro-bar__fill micro-bar__fill--received" :style="{ width: stats.receivedPct + '%' }"></span>
      <span
        v-if="stats.overduePct > 0"
        class="micro-bar__overdue"
        :style="{ width: stats.overduePct + '%' }"
        :title="`逾期未收 ${formatWan(stats.overdueAmount)}`"
      ></span>
    </div>

    <el-tooltip placement="top" :show-after="200" popper-class="micro-bar__tip">
      <template #content>
        <div class="micro-bar__tip-body">
          <div class="micro-bar__tip-row">
            <span>本方合同</span><b>{{ formatWan(stats.contractAmount) }}</b>
          </div>
          <div class="micro-bar__tip-row">
            <span>已开票</span><b>{{ formatWan(stats.invoicedAmount) }}</b>
          </div>
          <div class="micro-bar__tip-row">
            <span>已实收</span><b>{{ formatWan(stats.receivedAmount) }}</b>
          </div>
          <div v-if="stats.uninvoiced > 0" class="micro-bar__tip-row">
            <span>签了没开票</span><b>{{ formatWan(stats.uninvoiced) }}</b>
          </div>
          <div v-if="stats.invoicedUnreceived > 0" class="micro-bar__tip-row">
            <span>开了票没收到</span><b>{{ formatWan(stats.invoicedUnreceived) }}</b>
          </div>
          <div v-if="stats.overdueAmount > 0" class="micro-bar__tip-row is-danger">
            <span>其中逾期</span><b>{{ formatWan(stats.overdueAmount) }}</b>
          </div>
        </div>
      </template>
      <span class="micro-bar__hit" @click.stop></span>
    </el-tooltip>
  </div>

  <!--
    P-04：还没签本方合同（在谈 / 已定待补），但已有约定价或客户预算时，
    给一条极淡的虚线「预计槽」，金额列不至于一片空白；不画成刻度（没签就没有进度）。
  -->
  <div
    v-else-if="estimate"
    class="micro-bar micro-bar--estimate"
    :title="`预计 / 预算 ${formatWan(estimate.amount)} · 待签本方合同`"
  >
    <div class="micro-bar__track micro-bar__track--estimate"></div>
    <span class="micro-bar__estimate-text">预计 {{ formatWan(estimate.amount) }} · 待签</span>
  </div>
</template>

<script setup lang="ts">
import { ProjectBoardRow } from '@/api/channel/project'
import { formatWan } from '../components/useChannelFormat'

defineOptions({ name: 'ContractMicroBar' })

const props = defineProps<{
  row: ProjectBoardRow
  /** 生成本条前的口径提示：NULL 价格不当 0，直接不出条 */
  emptyWhenNull?: boolean
}>()

interface Stats {
  contractAmount: number
  invoicedAmount: number
  receivedAmount: number
  overdueAmount: number
  uninvoiced: number
  invoicedUnreceived: number
  invoicedPct: number
  receivedPct: number
  overduePct: number
  overReceived: boolean
}

const num = (value?: number | null) => (value == null ? 0 : Number(value))

const stats = computed<Stats | null>(() => {
  const contract = props.row.contractAmount
  // 规则：没有本方合同（NULL 或 0）就不画条——空槽和「合同为 0」是一回事，但后者是数据缺失，不该被画成 0%
  if (contract == null || Number(contract) <= 0) return null
  const total = Number(contract)
  const invoiced = num(props.row.invoicedAmount)
  const received = num(props.row.receivedAmount)
  const overdue = num(props.row.overdueAmount)
  const clamp = (value: number) => Math.max(0, Math.min(100, (value / total) * 100))
  return {
    contractAmount: total,
    invoicedAmount: invoiced,
    receivedAmount: received,
    overdueAmount: overdue,
    uninvoiced: Math.max(0, total - invoiced),
    invoicedUnreceived: Math.max(0, invoiced - received),
    invoicedPct: clamp(invoiced),
    receivedPct: clamp(received),
    // 逾期段只画在「已开票/未开票」里真正还欠的那一截上，宁短不误标
    overduePct: clamp(Math.min(overdue, Math.max(0, total - received))),
    overReceived: received > total
  }
})

/** 未签时用约定价优先、其次客户预算；两个都没有就不画预计槽 */
const estimate = computed(() => {
  if (props.row.contractAmount != null && Number(props.row.contractAmount) > 0) return null
  const amount = Number(props.row.agreedPrice ?? props.row.expectedContractAmount ?? props.row.customerBudget ?? 0)
  return amount > 0 ? { amount } : null
})

const ariaText = computed(() => {
  if (!stats.value) return ''
  const s = stats.value
  return `本方合同 ${formatWan(s.contractAmount)}，已开票 ${Math.round(s.invoicedPct)}%，已实收 ${Math.round(s.receivedPct)}%`
})
</script>

<style scoped lang="scss">
.micro-bar {
  position: relative;
  padding: 2px 0 1px;

  &__track {
    position: relative;
    height: 5px;
    border-radius: 3px;
    background: var(--el-fill-color-dark);
    overflow: hidden;
  }

  &__fill {
    position: absolute;
    top: 0;
    left: 0;
    height: 100%;
    border-radius: 3px;
    transition: width 0.18s ease;

    &--invoiced {
      background: var(--el-color-primary-light-7);
    }

    &--received {
      background: var(--el-color-primary);
    }
  }

  /* 逾期段贴在右端：醒目的警示色落在「还欠的那一截尾端」 */
  &__overdue {
    position: absolute;
    top: 0;
    right: 0;
    height: 100%;
    background: var(--el-color-danger);
    opacity: 0.85;
    border-radius: 0 3px 3px 0;
  }

  /* 整条变细的透明命中层：让 hover 提示不因 5px 高而难以对准 */
  &__hit {
    position: absolute;
    inset: -4px 0 -4px 0;
    cursor: default;
  }

  /* 预计槽：虚线不动，只是提示「这里将来会有刻度」 */
  &__track--estimate {
    background: var(--el-fill-color-lighter);
    border: 1px dashed var(--el-border-color);
    box-sizing: border-box;
  }

  &__estimate-text {
    display: block;
    margin-top: 2px;
    font-size: 11px;
    line-height: 1.2;
    color: var(--el-text-color-placeholder);
    text-align: right;
    font-variant-numeric: tabular-nums;
  }

  &.is-over &__track {
    /* 多收了（退款/调整未冲）：右端留一个金色小记号，不在条内再拉长 */
    box-shadow: inset -2px 0 0 var(--el-color-warning);
  }
}

.micro-bar__tip-body {
  min-width: 180px;
  font-size: 12px;
}

.micro-bar__tip-row {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  line-height: 20px;

  b {
    font-variant-numeric: tabular-nums;
  }

  &.is-danger {
    color: var(--el-color-danger);
  }
}
</style>
