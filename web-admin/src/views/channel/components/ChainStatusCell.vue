<template>
  <el-tooltip v-if="status" placement="top" :show-after="200">
    <template #content>
      <div class="chain-tip">
        <div>已签合同：{{ money(status.contractAmount) }}</div>
        <div>已开票：{{ money(status.invoicedAmount) }}</div>
        <div>应收计划：{{ money(status.receivableAmount) }}</div>
        <div>已回款：{{ money(status.receivedAmount) }}</div>
        <div v-if="Number(status.overdueAmount) > 0" class="is-danger">
          逾期未收：{{ money(status.overdueAmount) }}
        </div>
      </div>
    </template>
    <div class="chain-cell">
      <span v-for="step in steps" :key="step.label" class="chain-step" :class="'is-' + step.state">
        {{ step.label }}
      </span>
      <span v-if="Number(status.overdueAmount) > 0" class="chain-overdue">逾期</span>
    </div>
  </el-tooltip>
  <span v-else class="chain-empty">-</span>
</template>

<script setup lang="ts">
import type { OpportunityChainStatus } from '@/api/channel/opportunity'
import { formatAmount } from './useChannelFormat'

/** 商机业务链路进度：合同 → 开票 → 回款，三段状态色块 + 悬浮金额明细 */
const props = defineProps<{ status?: OpportunityChainStatus }>()

type StepState = 'todo' | 'doing' | 'done'

const ratioState = (done: unknown, total: unknown): StepState => {
  const d = Number(done) || 0
  const t = Number(total) || 0
  if (d <= 0) return 'todo'
  return t > 0 && d >= t ? 'done' : 'doing'
}

const steps = computed(() => {
  const s = props.status
  if (!s) return []
  const contract: StepState =
    s.signedContractCount > 0 ? 'done' : s.pendingContractCount > 0 ? 'doing' : 'todo'
  return [
    { label: contract === 'doing' ? '待签' : '合同', state: contract },
    {
      label: '开票',
      state: contract === 'done' ? ratioState(s.invoicedAmount, s.contractAmount) : 'todo'
    },
    {
      label: '回款',
      state: contract === 'done' ? ratioState(s.receivedAmount, s.contractAmount) : 'todo'
    }
  ]
})

const money = (value: unknown) => formatAmount(value as any, '0')
</script>

<style scoped lang="scss">
.chain-cell {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.chain-step {
  padding: 0 6px;
  font-size: 12px;
  line-height: 20px;
  color: var(--el-text-color-placeholder);
  background: var(--el-fill-color-light);
  border-radius: 4px;

  &.is-doing {
    color: var(--el-color-warning-dark-2);
    background: var(--el-color-warning-light-9);
  }

  &.is-done {
    color: var(--el-color-success-dark-2);
    background: var(--el-color-success-light-9);
  }
}

.chain-overdue {
  padding: 0 6px;
  font-size: 12px;
  line-height: 20px;
  color: var(--el-color-danger);
  background: var(--el-color-danger-light-9);
  border-radius: 4px;
}

.chain-empty {
  color: var(--el-text-color-placeholder);
}

.chain-tip {
  font-variant-numeric: tabular-nums;
  line-height: 1.7;

  .is-danger {
    color: var(--el-color-danger-light-5);
  }
}
</style>
