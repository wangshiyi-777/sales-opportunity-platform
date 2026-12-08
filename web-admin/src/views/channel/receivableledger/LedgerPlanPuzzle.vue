<template>
  <!--
    E-71：同一单的应收拼图。
    把这一份合同排的每一期按时间顺序摆成一条四格状态：
    还没到触发点 / 待开票 / 已开票待收 / 已收清。缺哪一段一眼看得出来，不用再去应收计划里翻。
    只读：点某一期只是告诉父级「去收这一期」，不改数据。
  -->
  <div class="puzzle">
    <div v-if="!plans.length" class="puzzle__empty">这一单还没排应收计划</div>
    <div v-else class="puzzle__strip">
      <button
        v-for="plan in plans"
        :key="plan.id"
        type="button"
        class="puzzle__cell"
        :class="`is-${stateOf(plan)}`"
        :title="`${planTitle(plan)}：${stateLabel(plan)}`"
        @click="emit('open', plan)"
      >
        <span class="puzzle__no">第 {{ plan.installmentNo }} 期</span>
        <span class="puzzle__state">{{ stateLabel(plan) }}</span>
        <span v-if="showAmount" class="puzzle__amount">{{ formatWan(Number(plan.amount ?? 0)) }}</span>
      </button>
    </div>
    <div class="puzzle__legend">
      <span class="puzzle__dot is-pending"></span>没到触发点
      <span class="puzzle__dot is-todo"></span>待开票
      <span class="puzzle__dot is-invoiced"></span>已开票待收
      <span class="puzzle__dot is-done"></span>已收清
    </div>
  </div>
</template>

<script setup lang="ts">
import type { ReceivablePlan } from '@/api/channel/receivableplan'
import { formatWan } from '../components/useChannelFormat'

defineOptions({ name: 'LedgerPlanPuzzle' })

const props = defineProps<{
  plans: ReceivablePlan[]
  showAmount: boolean
}>()

const emit = defineEmits<{ (e: 'open', plan: ReceivablePlan): void }>()

const num = (value?: number | string | null) => Number(value ?? 0) || 0

/**
 * 一期的状态：
 *  - done：已开票可核销部分把整期收满；
 *  - invoiced：开了票还没收满；
 *  - todo：到点该开票了但还没开（触发类型 date 且到期日已过，或已有验收的 milestone）；
 *  - pending：还没到该开票的时候。
 */
const stateOf = (plan: ReceivablePlan): 'done' | 'invoiced' | 'todo' | 'pending' => {
  const amount = num(plan.amount)
  const invoiced = num(plan.invoicedAmount)
  const settled = num(plan.allocatedAmount) + num(plan.deductedAmount)
  if (amount > 0 && settled >= amount) return 'done'
  if (invoiced > 0) return 'invoiced'
  if (plan.dueDate && new Date(plan.dueDate).getTime() <= Date.now()) return 'todo'
  return 'pending'
}

const stateLabel = (plan: ReceivablePlan) =>
  ({ done: '已收清', invoiced: '已开票待收', todo: '待开票', pending: '没到触发点' })[stateOf(plan)]

const planTitle = (plan: ReceivablePlan) => plan.name || `第 ${plan.installmentNo} 期`
</script>

<style scoped lang="scss">
.puzzle {
  padding: 8px 12px 6px;
  background: var(--el-fill-color-lighter);
  border-radius: 6px;
}

.puzzle__empty {
  font-size: 12px;
  color: var(--el-text-color-placeholder);
}

.puzzle__strip {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.puzzle__cell {
  display: flex;
  flex-direction: column;
  gap: 1px;
  min-width: 92px;
  padding: 5px 8px;
  text-align: left;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-left-width: 3px;
  border-radius: 4px;
  cursor: pointer;

  &:hover {
    border-color: var(--el-color-primary-light-5);
  }

  &.is-pending {
    border-left-color: var(--el-border-color);
  }

  &.is-todo {
    border-left-color: var(--el-color-warning);
  }

  &.is-invoiced {
    border-left-color: var(--el-color-primary);
  }

  &.is-done {
    border-left-color: var(--el-color-success);
  }
}

.puzzle__no {
  font-size: 11px;
  color: var(--el-text-color-placeholder);
}

.puzzle__state {
  font-size: 12px;
  color: var(--el-text-color-primary);
}

.puzzle__amount {
  font-size: 12px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-regular);
}

.puzzle__legend {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 6px;
  font-size: 11px;
  color: var(--el-text-color-placeholder);
}

.puzzle__dot {
  width: 8px;
  height: 8px;
  border-radius: 2px;
  margin-left: 6px;

  &:first-child {
    margin-left: 0;
  }

  &.is-pending {
    background: var(--el-border-color);
  }

  &.is-todo {
    background: var(--el-color-warning);
  }

  &.is-invoiced {
    background: var(--el-color-primary);
  }

  &.is-done {
    background: var(--el-color-success);
  }
}
</style>
