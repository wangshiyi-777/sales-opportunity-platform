<template>
  <div v-if="before && after" class="debt-change">
    <span class="debt-change__label">电信还欠</span>
    <b>{{ formatMoneyExact(before.outstanding) }}</b>
    <span class="debt-change__arrow">→</span>
    <b>{{ formatMoneyExact(after.outstanding) }}</b>
    <span
      v-if="delta(before.outstanding, after.outstanding)"
      :class="tone(before.outstanding, after.outstanding)"
    >
      （{{ signed(before.outstanding, after.outstanding) }}）
    </span>
    <span v-for="item in channelChanges" :key="item.name" class="debt-change__channel">
      {{ item.name }} {{ formatMoneyExact(item.before) }} → {{ formatMoneyExact(item.after) }}
      <em :class="tone(item.before, item.after)">{{ signed(item.before, item.after) }}</em>
    </span>
  </div>
</template>

<script setup lang="ts">
import type { DebtSnapshot } from '@/api/channel/import'
import { formatAmount, formatMoneyExact } from '../components/useChannelFormat'

/** 导入前后欠款对比：总额与有变化的渠道 */
defineOptions({ name: 'ChannelDebtChange' })

const props = defineProps<{ before?: DebtSnapshot | null; after?: DebtSnapshot | null }>()

const delta = (a?: number, b?: number) => Math.round((Number(b ?? 0) - Number(a ?? 0)) * 100) / 100
const signed = (a?: number, b?: number) => {
  const d = delta(a, b)
  return (d > 0 ? '+' : '') + formatAmount(d, '')
}
const tone = (a?: number, b?: number) =>
  delta(a, b) > 0 ? 'is-up' : delta(a, b) < 0 ? 'is-down' : ''

const channelChanges = computed(() => {
  const names = new Map<string, { name: string; before: number; after: number }>()
  for (const item of props.before?.byChannel ?? []) {
    names.set(item.channelName, {
      name: item.channelName,
      before: Number(item.outstanding),
      after: 0
    })
  }
  for (const item of props.after?.byChannel ?? []) {
    const current = names.get(item.channelName) ?? { name: item.channelName, before: 0, after: 0 }
    current.after = Number(item.outstanding)
    names.set(item.channelName, current)
  }
  return [...names.values()].filter((item) => delta(item.before, item.after) !== 0)
})
</script>

<style scoped>
.debt-change {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 4px 8px;
  padding: 8px 12px;
  border-radius: 6px;
  background: var(--el-fill-color-light);
  font-size: 13px;
}

.debt-change b {
  font-variant-numeric: tabular-nums;
}

.debt-change__label,
.debt-change__arrow {
  color: var(--el-text-color-secondary);
}

.debt-change__channel {
  margin-left: 8px;
  font-size: 12px;
  color: var(--el-text-color-regular);
}

.debt-change__channel em {
  font-style: normal;
}

.is-up {
  color: var(--el-color-danger);
}

.is-down {
  color: var(--el-color-success);
}
</style>
