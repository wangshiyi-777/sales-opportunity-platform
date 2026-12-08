<template>
  <!--
    E-69：财务队列「按渠道」——同一条渠道的指令聚成一组，
    一次和一个渠道把话说完（问一张发票、还是查一笔账），不必在两堆指令里来回跳。
    组头给件数、合计、最久等了几天；点组头展开明细，点某一条去详情。
  -->
  <div v-if="groups.length" class="by-channel">
    <div class="by-channel__head">
      <span class="by-channel__title">按渠道看</span>
      <span class="by-channel__hint">同一渠道的指令聚在一起，好一次讲清</span>
      <div class="by-channel__tabs">
        <button type="button" :class="{ 'is-active': kind === 'issue_invoice' }" @click="kind = 'issue_invoice'">
          待开票
        </button>
        <button type="button" :class="{ 'is-active': kind === 'check_receipt' }" @click="kind = 'check_receipt'">
          待查账
        </button>
      </div>
    </div>

    <div v-if="!groups.length" class="by-channel__empty">这一档现在没有待处理</div>

    <div class="by-channel__list">
      <div v-for="group in groups" :key="group.key" class="by-channel__group">
        <button type="button" class="by-channel__group-head" @click="toggle(group.key)">
          <span class="by-channel__chev" :class="{ 'is-open': isOpen(group.key) }">{{ isOpen(group.key) ? '−' : '+' }}</span>
          <span class="by-channel__name">{{ group.name }}</span>
          <span class="by-channel__count">{{ group.rows.length }} 件</span>
          <span class="by-channel__amount">{{ formatWan(group.amount) }}</span>
          <span v-if="group.oldestDays != null" class="by-channel__days" :class="{ 'is-late': group.oldestDays >= 3 }">
            最久 {{ group.oldestDays }} 天
          </span>
        </button>
        <ul v-if="isOpen(group.key)" class="by-channel__rows">
          <li v-for="row in group.rows" :key="row.id" class="by-channel__row">
            <span class="by-channel__row-name">{{ row.opportunity_name || row.contract_name || '未命名项目' }}</span>
            <span class="by-channel__row-plan">{{ row.plan_name || '—' }}</span>
            <span class="by-channel__row-days">{{ daysSince(row.create_time) == null ? '' : `${daysSince(row.create_time)} 天` }}</span>
            <span class="by-channel__row-amount">{{ formatWan(Number(row.requested_amount ?? 0)) }}</span>
            <button type="button" class="by-channel__row-go" @click="emit('peek', row.instruction_type === 'issue_invoice' ? 'invoice' : 'receivable-ledger', row.id)">
              去看
            </button>
          </li>
        </ul>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import type { FinanceInstruction } from '@/api/channel/financeinstruction'
import { formatWan } from '../components/useChannelFormat'

defineOptions({ name: 'FinanceChannelGroups' })

const props = defineProps<{
  /** 全部待处理指令（父级已按权限过滤过） */
  rows: FinanceInstruction[]
}>()

const emit = defineEmits<{
  (e: 'peek', key: 'invoice' | 'receivable-ledger', id: number): void
}>()

type Kind = 'issue_invoice' | 'check_receipt'
const kind = ref<Kind>('issue_invoice')
const opened = ref<string[]>([])

const isOpen = (key: string) => opened.value.includes(key)
const toggle = (key: string) => {
  opened.value = isOpen(key) ? opened.value.filter((item) => item !== key) : [...opened.value, key]
}

const daysSince = (time?: string) => {
  if (!time) return null
  const then = new Date(time).getTime()
  if (Number.isNaN(then)) return null
  return Math.max(0, Math.floor((Date.now() - then) / 86400000))
}

/** 按渠道聚：没认到渠道的归「未指定渠道」，排最后 */
const groups = computed(() => {
  const map = new Map<string, { key: string; name: string; amount: number; rows: FinanceInstruction[] }>()
  for (const row of props.rows.filter((item) => item.instruction_type === kind.value)) {
    const key = row.channel_party_id ? String(row.channel_party_id) : 'none'
    const name = row.channel_name || '未指定渠道'
    const group = map.get(key) ?? { key, name, amount: 0, rows: [] }
    group.amount += Number(row.requested_amount ?? 0) || 0
    group.rows.push(row)
    map.set(key, group)
  }
  return [...map.values()]
    .map((group) => {
      const oldest = group.rows
        .map((row) => daysSince(row.create_time))
        .filter((days): days is number => days != null)
        .sort((a, b) => b - a)[0]
      return { ...group, oldestDays: oldest ?? null, rows: group.rows.slice().sort((a, b) => (daysSince(b.create_time) ?? 0) - (daysSince(a.create_time) ?? 0)) }
    })
    .sort((a, b) => {
      if (a.key === 'none') return 1
      if (b.key === 'none') return -1
      return (b.oldestDays ?? 0) - (a.oldestDays ?? 0) || b.amount - a.amount
    })
})
</script>

<style scoped lang="scss">
.by-channel {
  margin-bottom: 12px;
  padding: 10px 12px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: var(--el-bg-color);
}

.by-channel__head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
}

.by-channel__title {
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.by-channel__hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.by-channel__tabs {
  display: inline-flex;
  gap: 2px;
  margin-left: auto;
  padding: 2px;
  background: var(--el-fill-color-light);
  border-radius: 6px;

  button {
    height: 22px;
    padding: 0 10px;
    font-size: 12px;
    color: var(--el-text-color-regular);
    background: transparent;
    border: none;
    border-radius: 4px;
    cursor: pointer;

    &.is-active {
      color: var(--el-color-primary);
      background: var(--el-bg-color);
      font-weight: 500;
    }
  }
}

.by-channel__empty,
.by-channel__note {
  font-size: 12px;
  color: var(--el-text-color-placeholder);
}

.by-channel__group {
  border-top: 1px solid var(--el-border-color-lighter);

  &:first-child {
    border-top: none;
  }
}

.by-channel__group-head {
  display: grid;
  grid-template-columns: 16px minmax(0, 1fr) 56px 96px 84px;
  gap: 8px;
  align-items: center;
  width: 100%;
  padding: 7px 0;
  text-align: left;
  background: transparent;
  border: none;
  cursor: pointer;
}

.by-channel__chev {
  font-size: 13px;
  color: var(--el-text-color-placeholder);
  text-align: center;
}

.by-channel__name {
  font-size: 13px;
  color: var(--el-text-color-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.by-channel__count,
.by-channel__days {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}

.by-channel__days.is-late {
  color: var(--el-color-danger);
}

.by-channel__amount,
.by-channel__row-amount {
  text-align: right;
  font-size: 13px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-primary);
}

.by-channel__rows {
  margin: 0 0 6px;
  padding: 0 0 0 24px;
  list-style: none;
}

.by-channel__row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 110px 56px 96px 48px;
  gap: 8px;
  align-items: center;
  padding: 4px 0;
  font-size: 12px;
  color: var(--el-text-color-regular);
}

.by-channel__row-name,
.by-channel__row-plan {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.by-channel__row-plan,
.by-channel__row-days {
  color: var(--el-text-color-secondary);
}

.by-channel__row-go {
  padding: 0;
  font-size: 12px;
  color: var(--el-color-primary);
  background: transparent;
  border: none;
  cursor: pointer;
}
</style>
