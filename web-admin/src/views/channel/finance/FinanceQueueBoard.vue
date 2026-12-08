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
    <!-- E-69：按渠道看（同渠道一次处理完）；默认收起，需要时才展开 -->
    <div class="queue-board__mode">
      <button type="button" :class="{ 'is-active': viewMode === 'card' }" @click="viewMode = 'card'">按指令</button>
      <button type="button" :class="{ 'is-active': viewMode === 'channel' }" @click="viewMode = 'channel'">按渠道</button>
    </div>

    <!-- E-85：本周处理量与上周对比 -->
    <FinanceWeekThroughput />

    <FinanceChannelGroups v-if="viewMode === 'channel'" :rows="pending" @peek="(key, id) => emit('peek', key, id)" />

    <div v-else class="queue-board__cards">
      <button
        v-for="card in cards"
        :key="card.key"
        type="button"
        class="qcard"
        :class="{ 'is-empty': card.count === 0, 'is-late': card.late }"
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
            <span v-if="card.late" class="qcard__late-inline">该催一下了</span>
          </template>
          <template v-else>没有待处理</template>
        </div>
        <!-- E-48：前三件是谁提的、多少钱：财务看一眼就知道先从哪件下手 -->
        <ul v-if="card.top.length" class="qcard__list">
          <!-- E-58：点某一条看详情（项目 / 金额 / 备注 / 等了几天），可直接去处理 -->
          <li v-for="item in card.top" :key="item.id" class="qcard__item" @click.stop="emit('peek', card.key, item.id)">
            <span class="qcard__item-name">{{ item.name }}</span>
            <span class="qcard__item-days">{{ item.days == null ? '' : `${item.days} 天` }}</span>
            <span class="qcard__item-amount">{{ item.amount == null ? '—' : formatWan(item.amount) }}</span>
          </li>
        </ul>
      </button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { FinanceInstructionApi, FinanceInstruction } from '@/api/channel/financeinstruction'
import { formatWan } from '../components/useChannelFormat'
import { checkPermi } from '@/utils/permission'
import FinanceChannelGroups from './FinanceChannelGroups.vue'
import FinanceWeekThroughput from './FinanceWeekThroughput.vue'

/** E-69：两种看法（本机记忆）：按指令（卡）/ 按渠道（分组） */
const viewMode = ref<'card' | 'channel'>(
  (localStorage.getItem('channel-finance-queue-mode') as 'card' | 'channel') || 'card'
)
watch(viewMode, (value) => localStorage.setItem('channel-finance-queue-mode', value))

defineOptions({ name: 'FinanceQueueBoard' })

const emit = defineEmits<{
  (e: 'open', key: 'invoice' | 'receivable-ledger'): void
  /** E-58：点卡内某一条，弹右侧详情 */
  (e: 'peek', key: 'invoice' | 'receivable-ledger', id: number): void
}>()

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
  // E-48：按「等了最久」排，前三件列出来；同一件不必重复出现
  const top = rows
    .map((row) => ({
      id: row.id,
      name: row.opportunity_name || row.contract_name || '未命名项目',
      amount: row.requested_amount == null ? null : Number(row.requested_amount),
      days: daysSince(row.create_time)
    }))
    .sort((a, b) => (b.days ?? 0) - (a.days ?? 0))
    .slice(0, 3)
  return {
    key,
    label,
    count: rows.length,
    amount: rows.length ? Math.round(amount * 100) / 100 : null,
    oldestDays: oldest ?? null,
    // E-48：超过 3 天没处理就是该提醒的程度（财务隔天都会看一次）
    late: oldest != null && oldest >= 3,
    sample: rows[0]?.opportunity_name ?? null,
    top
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

/* E-69：按指令 / 按渠道 */
.queue-board__mode {
  display: inline-flex;
  gap: 2px;
  margin-bottom: 8px;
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

  &.is-late {
    border-color: var(--el-color-danger-light-5);
    background: var(--el-color-danger-light-9);

    .qcard__badge {
      color: var(--el-color-danger);
      background: var(--el-bg-color);
    }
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

.qcard__late-inline {
  margin-left: 6px;
  color: var(--el-color-danger);
}

/* E-48：前三件清单（左名 / 中等天 / 右钱） */
.qcard__list {
  margin: 4px 0 0;
  padding: 4px 0 0;
  list-style: none;
  border-top: 1px dashed var(--el-border-color-lighter);
}

.qcard__item {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 48px 92px;
  gap: 8px;
  align-items: baseline;
  padding: 2px 0;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.qcard__item {
  cursor: pointer;

  &:hover .qcard__item-name {
    color: var(--el-color-primary);
  }
}

.qcard__item-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--el-text-color-regular);
}

.qcard__item-days,
.qcard__item-amount {
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.qcard__item-amount {
  color: var(--el-text-color-primary);
}

.qcard__sample {
  color: var(--el-text-color-placeholder);
}
</style>
