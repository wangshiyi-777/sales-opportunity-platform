<template>
  <!--
    「确认已到账」前的一步：把这一单还没收清的期次列出来，
    自动配对的那一期高亮在最上面，财务一眼看到「这笔钱该核销到哪一期」，点一下即选定。
  -->
  <div class="rmatch">
    <div class="rmatch__head">
      <span class="rmatch__title">这笔钱核销到哪一期</span>
      <span class="rmatch__hint">商务报称 {{ formatMoneyExact(requestedAmount) }}</span>
    </div>

    <div v-if="!plans.length" class="rmatch__empty">这一单还没有有效的应收计划，确认到账后会自动建到账单再核销。</div>

    <template v-else>
      <div v-if="best" class="rmatch__best" :class="`is-${best.tone}`">
        <span class="rmatch__chip">{{ best.label }}</span>
        <span class="rmatch__name">第 {{ best.plan.installmentNo }} 期 {{ best.plan.name }}</span>
        <span class="rmatch__due">到期 {{ best.plan.dueDate || '未定' }}</span>
        <span class="rmatch__out">还差 {{ formatMoneyExact(best.outstanding) }}</span>
      </div>

      <div class="rmatch__list">
        <button
          v-for="row in rows"
          :key="row.plan.id"
          type="button"
          class="rmatch__row"
          :class="{ 'is-best': row.plan.id === best?.plan.id, 'is-picked': row.plan.id === modelValue }"
          @click="emit('update:modelValue', row.plan.id)"
        >
          <span class="rmatch__no">{{ row.plan.installmentNo }}</span>
          <span class="rmatch__row-name">{{ row.plan.name }}</span>
          <span class="rmatch__row-due">
            {{ row.plan.dueDate || '未定' }}
            <span v-if="overdue(row.plan) > 0" class="rmatch__late">逾期 {{ overdue(row.plan) }} 天</span>
          </span>
          <span class="rmatch__row-amount">{{ formatMoneyExact(row.outstanding) }}</span>
        </button>
      </div>
      <div class="rmatch__note">
        默认选中金额最吻合的一期；差额 ≤ 1 元的会按银行手续费提示。选错不影响之后在回款台账里调整核销。
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import type { ReceivablePlan } from '@/api/channel/receivableplan'
import { formatMoneyExact } from '../components/useChannelFormat'
import { matchReceiptPlan, outstandingOf } from './useReceiptMatch'

defineOptions({ name: 'ReceiptPlanMatcher' })

const props = defineProps<{
  plans: ReceivablePlan[]
  requestedAmount: number
  /** 选中的期次编号（v-model） */
  modelValue?: number | null
}>()

const emit = defineEmits<{ (e: 'update:modelValue', id?: number): void }>()

const best = computed(() => matchReceiptPlan(props.plans, props.requestedAmount))

/** 列表：未收清的按到期排，与配对口径一致 */
const rows = computed(() =>
  props.plans
    .filter((row) => row.status === 'active' && outstandingOf(row) > 0)
    .map((plan) => ({ plan, outstanding: outstandingOf(plan) / 100 }))
    .sort((a, b) => String(a.plan.dueDate ?? '9999-12-31').localeCompare(String(b.plan.dueDate ?? '9999-12-31')))
)

const overdue = (plan: ReceivablePlan) => {
  if (!plan.dueDate) return 0
  const due = new Date(`${String(plan.dueDate).slice(0, 10)}T00:00:00`)
  if (Number.isNaN(due.getTime())) return 0
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return Math.max(0, Math.floor((today.getTime() - due.getTime()) / 86400000))
}

/** 配对结果出来就替用户选好；用户手动点过以后不再覆盖 */
let autoPicked = false
watch(
  best,
  (value) => {
    if (autoPicked || !value) return
    if (props.modelValue == null) {
      emit('update:modelValue', value.plan.id)
      autoPicked = true
    }
  },
  { immediate: true }
)
</script>

<style scoped lang="scss">
.rmatch {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 10px 0 2px;
  border-top: 1px solid var(--el-border-color-lighter);
}

.rmatch__head {
  display: flex;
  align-items: baseline;
  gap: 8px;
}

.rmatch__title {
  font-size: 13px;
  color: var(--el-text-color-primary);
}

.rmatch__hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}

.rmatch__empty {
  font-size: 12px;
  color: var(--el-text-color-placeholder);
}

.rmatch__best {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 8px;
  padding: 6px 10px;
  font-size: 12px;
  border-radius: 6px;
  background: var(--el-fill-color-light);

  &.is-success {
    background: var(--el-color-success-light-9);
  }

  &.is-warning {
    background: var(--el-color-warning-light-9);
  }

  &.is-primary {
    background: var(--el-color-primary-light-9);
  }
}

.rmatch__chip {
  padding: 0 6px;
  font-size: 11px;
  line-height: 18px;
  border-radius: 9px;
  background: var(--el-bg-color);
  color: var(--el-color-primary);
}

.rmatch__name {
  color: var(--el-text-color-primary);
}

.rmatch__due,
.rmatch__out {
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}

.rmatch__list {
  display: flex;
  flex-direction: column;
  gap: 2px;
  max-height: 180px;
  overflow-y: auto;
}

.rmatch__row {
  display: grid;
  grid-template-columns: 18px minmax(0, 1fr) 130px 92px;
  gap: 8px;
  align-items: center;
  padding: 4px 8px;
  font-size: 12px;
  text-align: left;
  color: var(--el-text-color-regular);
  background: transparent;
  border: 1px solid transparent;
  border-radius: 4px;
  cursor: pointer;

  &:hover {
    background: var(--el-fill-color-light);
  }

  &.is-best {
    border-color: var(--el-color-primary-light-5);
  }

  &.is-picked {
    background: var(--el-color-primary-light-9);
  }
}

.rmatch__no {
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}

.rmatch__row-due {
  color: var(--el-text-color-secondary);
}

.rmatch__late {
  margin-left: 4px;
  color: var(--el-color-danger);
}

.rmatch__row-amount {
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.rmatch__note {
  font-size: 11px;
  color: var(--el-text-color-placeholder);
}
</style>
