<template>
  <!--
    E-21：项目详情金额「体检」——把这一单钱上的毛病按严重程度排一排。
    胶囊只显示有问题的项（没有就整条不渲染），点一下直接去处理：
      · 财务类去「收」页签 / 回款台账
      · 价格类就地唤出「补约定价 / 补成本价」
    DLIVERY_ONLY 的人在上一层已经拿不到任何金额（字段为 null），这里自然不会出胶囊。
  -->
  <div v-if="items.length" class="anomaly">
    <span class="anomaly__title">账上要处理</span>
    <button
      v-for="item in items"
      :key="item.key"
      type="button"
      class="anomaly__chip"
      :class="`is-${item.tone}`"
      :title="item.hint"
      @click="onClick(item)"
    >
      {{ item.label }}
    </button>
  </div>
</template>

<script setup lang="ts">
defineOptions({ name: 'ProjectMoneyAnomalyStrip' })

/** 与 useChannelFormat 同一口径：金额按万元两位显示 */
const formatWan = (value?: number | null) => {
  const num = Number(value ?? 0)
  if (!Number.isFinite(num)) return '—'
  return `${(num / 10000).toFixed(2)}万`
}

interface AnomalyInput {
  /** 合同额（null = 没权限看或还没签） */
  ownContractAmount?: number | null
  /** 已收 */
  receivedAmount?: number | null
  /** 未收 */
  unpaidAmount?: number | null
  /** 逾期 */
  overdueAmount?: number | null
  /** 未排应收（合同里有、计划里没有） */
  unplannedAmount?: number | null
  /** 开票未收 */
  invoicedUnreceivedAmount?: number | null
  /** 已开票 */
  invoicedAmount?: number | null
  /** 约定价 / 成本价（缺价格时用） */
  agreedPrice?: number | null
  costPrice?: number | null
  /** 是否有已签本方合同 */
  hasSignedContract?: boolean
}

type Tone = 'danger' | 'warning' | 'info'
interface Anomaly {
  key: string
  label: string
  hint: string
  tone: Tone
  action: 'ledger-overdue' | 'ledger-invoiced' | 'collect' | 'fix-agreed' | 'fix-cost' | 'plan-receivable'
}

const props = defineProps<{ input: AnomalyInput }>()

const n = (value?: number | null) => Number(value ?? 0)

const items = computed<Anomaly[]>(() => {
  const i = props.input
  const list: Anomaly[] = []
  if (n(i.overdueAmount) > 0) {
    list.push({
      key: 'overdue',
      label: `逾期 ${formatWan(i.overdueAmount)}`,
      hint: '过了约定日期还没收到的钱，去回款台账逐单催',
      tone: 'danger',
      action: 'ledger-overdue'
    })
  }
  if (n(i.invoicedUnreceivedAmount) > 0) {
    list.push({
      key: 'invoiced',
      label: `开了票没收 ${formatWan(i.invoicedUnreceivedAmount)}`,
      hint: '发票已开出但钱没到，先确认到账再核销',
      tone: 'warning',
      action: 'ledger-invoiced'
    })
  }
  if (i.hasSignedContract && n(i.unplannedAmount) > 0) {
    list.push({
      key: 'unplanned',
      label: `未排应收 ${formatWan(i.unplannedAmount)}`,
      hint: '合同里有这笔钱，但还没排成应收计划，逾期和催收都算不出来',
      tone: 'warning',
      action: 'plan-receivable'
    })
  }
  if (n(i.ownContractAmount) > 0 && n(i.receivedAmount) === 0 && n(i.unpaidAmount) > 0) {
    list.push({
      key: 'not-received',
      label: '签了还没收到一分',
      hint: '已签本方合同，但一笔款都没到，先问客户走款进度',
      tone: 'info',
      action: 'collect'
    })
  }
  if (i.agreedPrice == null && i.costPrice == null) {
    list.push({
      key: 'no-price',
      label: '约定价、成本价都没填',
      hint: '两张价都没有，损益与压价都算不出来',
      tone: 'info',
      action: 'fix-agreed'
    })
  } else if (i.agreedPrice == null) {
    list.push({
      key: 'no-agreed',
      label: '约定价没填',
      hint: '约定价是算开发成本差额的基准',
      tone: 'info',
      action: 'fix-agreed'
    })
  } else if (i.costPrice == null) {
    list.push({
      key: 'no-cost',
      label: '成本价没填',
      hint: '成本价缺了就算不出开发成本差额',
      tone: 'info',
      action: 'fix-cost'
    })
  }
  if (i.costPrice != null && i.agreedPrice != null && n(i.costPrice) > n(i.agreedPrice)) {
    list.push({
      key: 'cost-over',
      label: '成本价高于约定价',
      hint: '这单做下来要倒贴，先确认成本价是不是抄错，或去谈底价',
      tone: 'danger',
      action: 'fix-cost'
    })
  }
  if (i.agreedPrice != null && n(i.ownContractAmount) > 0 && n(i.agreedPrice) > n(i.ownContractAmount)) {
    list.push({
      key: 'agreed-over-contract',
      label: '约定价高于本方合同',
      hint: '本方合同签的比约定的少，差额要补合同或走变更',
      tone: 'warning',
      action: 'collect'
    })
  }
  return list
})

const emit = defineEmits<{
  (e: 'action', action: Anomaly['action']): void
}>()

const onClick = (item: Anomaly) => emit('action', item.action)
</script>

<style scoped lang="scss">
.anomaly {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  margin: -6px 0 12px;
}

.anomaly__title {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.anomaly__chip {
  height: 22px;
  padding: 0 8px;
  font-size: 12px;
  border-radius: 4px;
  border: 1px solid transparent;
  cursor: pointer;
  white-space: nowrap;

  &.is-danger {
    color: var(--el-color-danger);
    background: var(--el-color-danger-light-9);
    border-color: var(--el-color-danger-light-7);
  }

  &.is-warning {
    color: var(--el-color-warning-dark-2);
    background: var(--el-color-warning-light-9);
    border-color: var(--el-color-warning-light-5);
  }

  &.is-info {
    color: var(--el-text-color-regular);
    background: var(--el-fill-color-light);
    border-color: var(--el-border-color-lighter);
  }

  &:hover {
    border-color: var(--el-color-primary-light-5);
    color: var(--el-color-primary);
  }
}
</style>
