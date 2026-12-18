<template>
  <!--
    一期的状态胶囊 + 已收进度微条。
    「未触发 / 待开票 / 已开票待收 / 逾期 X 天 / 已收齐」一眼能分清，
    颜色只用 success / primary / warning / danger 四个语义色（暗色模式下走同一套变量）。
  -->
  <div class="inst-state">
    <span class="inst-state__chip" :class="`is-${state.tone}`">{{ state.label }}</span>
    <div class="inst-state__bar" :title="`已收 ${state.receivedText} / ${state.amountText}`">
      <span
        class="inst-state__fill"
        :class="`is-${state.tone}`"
        :style="{ width: state.percent + '%' }"
      ></span>
    </div>
  </div>
</template>

<script setup lang="ts">
import type { ReceivablePlan } from '@/api/channel/receivableplan'
import { formatAmount } from '../../components/useChannelFormat'

defineOptions({ name: 'ReceivablePlanState' })

const props = defineProps<{ plan: ReceivablePlan }>()

type Tone = 'success' | 'primary' | 'warning' | 'danger' | 'info'

/**
 * 一期的状态机（只做展示，不改任何账）：
 *  已取消 / 已收齐 → 未触发（没到期且没开票）/ 已开票待收 / 待开票（到期或已过期但没票）/ 逾期 X 天
 */
const state = computed(() => {
  const plan = props.plan
  const amount = Number(plan.amount ?? 0)
  const received = Number(plan.allocatedAmount ?? 0) + Number(plan.deductedAmount ?? 0)
  const invoiced = Number(plan.invoicedAmount ?? 0)
  const percent = amount > 0 ? Math.min(100, Math.round((received / amount) * 100)) : 0
  const base = {
    percent,
    receivedText: formatAmount(received, ''),
    amountText: formatAmount(amount, ''),
    tone: 'info' as Tone,
    label: ''
  }

  if (plan.status !== 'active') {
    return { ...base, tone: 'info' as Tone, label: '已取消' }
  }
  if (received >= amount && amount > 0) {
    return { ...base, tone: 'success' as Tone, label: '已收齐' }
  }
  // 还没到期、也没票：条件没触发，提醒也没意义
  const days = overdueDays()
  if (days > 0) {
    return { ...base, tone: 'danger' as Tone, label: `逾期 ${days} 天` }
  }
  if (invoiced > received) {
    return { ...base, tone: 'warning' as Tone, label: '已开票待收' }
  }
  if (invoiced > 0) {
    // 开过票但发票被红冲/部分：仍以「已开票待收」的口吻，进度条会显示已收部分
    return { ...base, tone: 'warning' as Tone, label: '已开票待收' }
  }
  if (!plan.dueDate) {
    return { ...base, tone: 'info' as Tone, label: '未触发' }
  }
  const due = new Date(`${String(plan.dueDate).slice(0, 10)}T00:00:00`)
  if (Number.isNaN(due.getTime())) {
    return { ...base, tone: 'info' as Tone, label: '未触发' }
  }
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  if (due.getTime() <= today.getTime()) {
    return { ...base, tone: 'primary' as Tone, label: '待开票' }
  }
  return { ...base, tone: 'info' as Tone, label: '未到期' }
})

const overdueDays = () => {
  const plan = props.plan
  if (plan.status !== 'active' || !plan.dueDate) return 0
  const settled = Number(plan.allocatedAmount ?? 0) + Number(plan.deductedAmount ?? 0)
  if (settled >= Number(plan.amount ?? 0)) return 0
  const due = new Date(
    `${String(plan.dueDate).slice(0, 4)}-${String(plan.dueDate).slice(5, 7)}-${String(plan.dueDate).slice(8, 10)}T00:00:00`
  )
  if (Number.isNaN(due.getTime())) return 0
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return Math.max(0, Math.floor((today.getTime() - due.getTime()) / 86400000))
}
</script>

<style scoped lang="scss">
.inst-state {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 96px;
}

.inst-state__chip {
  align-self: flex-start;
  padding: 0 6px;
  font-size: 11px;
  line-height: 18px;
  border-radius: 9px;
  white-space: nowrap;

  &.is-success {
    color: var(--el-color-success);
    background: var(--el-color-success-light-9);
  }

  &.is-primary {
    color: var(--el-color-primary);
    background: var(--el-color-primary-light-9);
  }

  &.is-warning {
    color: var(--el-color-warning-dark-2);
    background: var(--el-color-warning-light-9);
  }

  &.is-danger {
    color: var(--el-color-danger);
    background: var(--el-color-danger-light-9);
  }

  &.is-info {
    color: var(--el-text-color-secondary);
    background: var(--el-fill-color-light);
  }
}

.inst-state__bar {
  height: 4px;
  border-radius: 2px;
  background: var(--el-fill-color-dark);
  overflow: hidden;
}

.inst-state__fill {
  display: block;
  height: 100%;
  border-radius: 2px;
  transition: width 0.18s ease;

  &.is-success {
    background: var(--el-color-success);
  }

  &.is-primary {
    background: var(--el-color-primary);
  }

  &.is-warning {
    background: var(--el-color-warning);
  }

  &.is-danger {
    background: var(--el-color-danger);
  }

  &.is-info {
    background: var(--el-color-info);
  }
}
</style>
