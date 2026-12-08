<template>
  <!--
    E-55：按到期周分组的回款台账。
    每组组头给「周次 · 笔数 · 欠款合计」，默认展开「已逾期」与「本周」，其余折叠；
    行内容复用表格的「项目 / 渠道 · 金额 · 何时该处理」三段，点行仍进项目详情。
  -->
  <div class="wgroup">
    <div v-for="group in groups" :key="group.key" class="wgroup__block">
      <button type="button" class="wgroup__head" :class="`is-${group.tone}`" @click="toggle(group.key)">
        <span class="wgroup__caret">{{ open.has(group.key) ? '▾' : '▸' }}</span>
        <span class="wgroup__label">{{ group.label }}</span>
        <span class="wgroup__amount">{{ formatWan(group.amount) }}</span>
      </button>
      <div v-if="open.has(group.key)" class="wgroup__body">
        <div
          v-for="row in group.rows"
          :key="row.contractId"
          class="wgroup__row"
          @click="emit('open', row)"
        >
          <span class="wgroup__name">{{ row.opportunityName || row.contractCode || '未命名合同' }}</span>
          <span class="wgroup__sub">{{ row.channelName || '—' }}<template v-if="row.overdue"> · 逾期 {{ formatWan(row.overdue) }}</template></span>
          <span class="wgroup__due">{{ row.primarySince || row.stuckSince || '日期未定' }}</span>
          <el-button link type="primary" size="small" @click.stop="emit('chase', row)">催办</el-button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import type { ReceivableLedger } from '@/api/channel/receivableledger'
import { formatWan } from '../components/useChannelFormat'
import { groupByDueWeek } from './useDueWeekGroup'

defineOptions({ name: 'LedgerDueWeekGroups' })

const props = defineProps<{ rows: ReceivableLedger[] }>()

const emit = defineEmits<{
  (e: 'open', row: ReceivableLedger): void
  (e: 'chase', row: ReceivableLedger): void
}>()

const groups = computed(() => groupByDueWeek(props.rows))
/** 手动展开/折叠过的组；初始只开默认组 */
const collapsed = reactive(new Set<string>())
const expanded = reactive(new Set<string>())

const open = computed(() => {
  const result = new Set<string>()
  for (const group of groups.value) {
    if (expanded.has(group.key) || (group.openByDefault && !collapsed.has(group.key))) result.add(group.key)
  }
  return result
})

const toggle = (key: string) => {
  if (open.value.has(key)) {
    expanded.delete(key)
    collapsed.add(key)
  } else {
    collapsed.delete(key)
    expanded.add(key)
  }
}
</script>

<style scoped lang="scss">
.wgroup {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.wgroup__block {
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  overflow: hidden;
}

.wgroup__head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  width: 100%;
  padding: 8px 12px;
  text-align: left;
  background: var(--el-fill-color-lighter);
  border: none;
  cursor: pointer;
  font-size: 12px;
  color: var(--el-text-color-secondary);

  &.is-danger {
    color: var(--el-color-danger);
  }

  &.is-primary {
    color: var(--el-color-primary);
  }
}

.wgroup__caret {
  width: 10px;
}

.wgroup__label {
  flex: 1;
  font-weight: 500;
}

.wgroup__amount {
  font-variant-numeric: tabular-nums;
}

.wgroup__row {
  display: grid;
  grid-template-columns: minmax(160px, 1.6fr) minmax(0, 1fr) 110px auto;
  gap: 10px;
  align-items: baseline;
  padding: 8px 12px;
  font-size: 13px;
  border-top: 1px solid var(--el-border-color-lighter);
  cursor: pointer;

  &:hover {
    background: var(--el-fill-color-lighter);
  }
}

.wgroup__name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.wgroup__sub,
.wgroup__due {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}
</style>
