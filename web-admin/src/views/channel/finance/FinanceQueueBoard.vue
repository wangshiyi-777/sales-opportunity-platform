<template>
  <!--
    E-25：财务首屏「今日待办看板」。
    两块队列各一张卡：件数、金额合计、最久等了几天、最急的一条是谁的；
    点卡片直接去对应子页（容器页持有切换子页的能力），并把待办挑出来。
  -->
  <div v-if="show" class="queue-board">
    <div class="queue-board__head">
      <span class="queue-board__title">财务今天要处理</span>
      <span class="queue-board__hint">点卡片进入对应台账逐件处理</span>
    </div>
    <div class="queue-board__cards">
      <button
        v-for="card in cards"
        :key="card.key"
        type="button"
        class="qcard"
        :class="{ 'is-empty': card.count === 0 }"
        @click="emit('open', card.key)"
      >
        <div class="qcard__top">
          <span class="qcard__label">{{ card.label }}</span>
          <span v-if="card.count > 0" class="qcard__badge">{{ card.count }}</span>
        </div>
        <div class="qcard__amount">{{ card.amount == null ? '—' : formatWan(card.amount) }}</div>
        <div class="qcard__foot">
          <template v-if="card.count > 0">
            <span v-if="card.oldestDays != null">最久等了 {{ card.oldestDays }} 天</span>
            <span v-else>刚交过来</span>
            <span v-if="card.sample" class="qcard__sample">· {{ card.sample }}</span>
          </template>
          <template v-else>没有待处理</template>
        </div>
      </button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { FinanceInstructionApi, FinanceInstruction } from '@/api/channel/financeinstruction'
import { formatWan } from '../components/useChannelFormat'
import { checkPermi } from '@/utils/permission'

defineOptions({ name: 'FinanceQueueBoard' })

const emit = defineEmits<{ (e: 'open', key: 'invoice' | 'receivable-ledger'): void }>()

const show = computed(() => checkPermi(['channel:finance:instruction:handle']))
const pending = ref<FinanceInstruction[]>([])
const loading = ref(false)

const load = async () => {
  if (!show.value) return
  loading.value = true
  try {
    pending.value = (await FinanceInstructionApi.pending()) ?? []
  } catch {
    pending.value = []
  } finally {
    loading.value = false
  }
}

/** 一天等于 86400000 毫秒：按创建时间算「最久等了几天」 */
const daysSince = (time?: string) => {
  if (!time) return null
  const then = new Date(time).getTime()
  if (Number.isNaN(then)) return null
  return Math.max(0, Math.floor((Date.now() - then) / 86400000))
}

const cardOf = (type: 'issue_invoice' | 'check_receipt', key: 'invoice' | 'receivable-ledger', label: string) => {
  const rows = pending.value.filter((row) => row.instruction_type === type)
  const amount = rows.reduce((acc, row) => acc + (Number(row.requested_amount ?? 0) || 0), 0)
  const oldest = rows
    .map((row) => daysSince(row.create_time))
    .filter((days): days is number => days != null)
    .sort((a, b) => b - a)[0]
  return {
    key,
    label,
    count: rows.length,
    amount: rows.length ? Math.round(amount * 100) / 100 : null,
    oldestDays: oldest ?? null,
    sample: rows[0]?.opportunity_name ?? null
  }
}

const cards = computed(() => [
  cardOf('issue_invoice', 'invoice', '待开票指令'),
  cardOf('check_receipt', 'receivable-ledger', '待查账指令')
])

onMounted(load)
defineExpose({ reload: load })
</script>

<style scoped lang="scss">
.queue-board {
  margin-bottom: 12px;
}

.queue-board__head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin-bottom: 8px;
}

.queue-board__title {
  font-size: 14px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.queue-board__hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.queue-board__cards {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: 10px;
}

.qcard {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 12px 14px;
  text-align: left;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color);
  border-radius: 8px;
  cursor: pointer;

  &:hover {
    border-color: var(--el-color-primary-light-5);
  }

  &.is-empty {
    cursor: default;
    opacity: 0.75;
  }
}

.qcard__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.qcard__label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.qcard__badge {
  min-width: 20px;
  padding: 0 6px;
  font-size: 12px;
  line-height: 18px;
  text-align: center;
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  border-radius: 9px;
  font-variant-numeric: tabular-nums;
}

.qcard__amount {
  font-size: 20px;
  font-weight: 600;
  color: var(--el-text-color-primary);
  font-variant-numeric: tabular-nums;
}

.qcard__foot {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.qcard__sample {
  color: var(--el-text-color-placeholder);
}
</style>
