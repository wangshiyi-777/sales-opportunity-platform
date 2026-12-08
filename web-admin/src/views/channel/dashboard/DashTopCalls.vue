<template>
  <!--
    E-68：今天先打哪三个电话。
    从当前可见的待办里挑出最该现在打的三个（逾期越久、拖得越久、金额越大越靠前），
    每行给事由、金额、多久没动、上次怎么谈的；点一行直接打开这一单去记跟进。
    渠道级待办（没有商机）不进这张卡——那不是「打电话」能解决的。
  -->
  <section v-if="picks.length" class="calls">
    <div class="calls__head">
      <span class="calls__title">今天先打这三个电话</span>
      <span class="calls__hint">按拖得多久排的先后，点一行去记跟进</span>
    </div>
    <div class="calls__list">
      <button
        v-for="(item, index) in picks"
        :key="item.key"
        type="button"
        class="calls__row"
        @click="emit('open', item.row)"
      >
        <span class="calls__no">{{ index + 1 }}</span>
        <span class="calls__main">
          <span class="calls__title-text">{{ item.title }}</span>
          <span class="calls__meta">
            <template v-if="item.days > 0">逾期 {{ item.days }} 天</template>
            <template v-else>今天到期</template>
            <template v-if="item.idleDays != null"> · {{ item.idleDays }} 天没动</template>
            <template v-if="item.lastTouch"> · {{ item.lastTouch }}</template>
          </span>
        </span>
        <span v-if="showAmount && item.amount > 0" class="calls__amount">{{ formatWan(item.amount) }}</span>
        <span class="calls__go">记跟进</span>
      </button>
    </div>
  </section>
</template>

<script setup lang="ts">
import type { DashboardRisk } from '@/api/channel/dashboard'
import { formatWan } from '../components/useChannelFormat'

defineOptions({ name: 'DashTopCalls' })

const props = defineProps<{
  rows: DashboardRisk[]
  /** 能否看金额（与待办行同口径） */
  showAmount: boolean
}>()

const emit = defineEmits<{ (e: 'open', row: DashboardRisk): void }>()

/** 逾期天数：到期日早于今天才算；没有到期日算 0 */
const overdueOf = (row: DashboardRisk) => {
  if (!row.dueTime) return 0
  const date = new Date(row.dueTime)
  if (Number.isNaN(date.getTime())) return 0
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  const due = new Date(date.getFullYear(), date.getMonth(), date.getDate())
  return Math.max(0, Math.round((today.getTime() - due.getTime()) / 86400000))
}

/**
 * 三单的挑法：
 *  ① 只看有商机的、还没过静默期的（顺延到以后的不该占用今天的电话名额）；
 *  ② 排序：逾期天数 → 多久没动（越久越先）→ 金额（大额优先）；
 *  ③ 同一单只出现一次（催收 + 开票未收可能是两张待办）。
 */
const picks = computed(() => {
  const seen = new Set<number>()
  return props.rows
    .filter((row) => row.opportunityId && !row.fingerprint?.startsWith?.('__'))
    .map((row) => ({
      key: `${row.kind}-${row.opportunityId}-${row.targetId ?? 0}`,
      row,
      title: row.opportunityName || row.title || '—',
      days: overdueOf(row),
      idleDays: row.daysSinceProgress ?? null,
      lastTouch: row.lastTouchSummary ?? '',
      amount: Number(row.amount ?? 0)
    }))
    .sort((a, b) => {
      if (b.days !== a.days) return b.days - a.days
      const leftIdle = a.idleDays ?? 0
      const rightIdle = b.idleDays ?? 0
      if (rightIdle !== leftIdle) return rightIdle - leftIdle
      return b.amount - a.amount
    })
    .filter((item) => {
      const id = item.row.opportunityId as number
      if (seen.has(id)) return false
      seen.add(id)
      return true
    })
    .slice(0, 3)
})
</script>

<style scoped lang="scss">
.calls {
  margin-bottom: 12px;
  padding: 10px 12px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: var(--el-bg-color);
}

.calls__head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin-bottom: 6px;
}

.calls__title {
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.calls__hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.calls__list {
  display: flex;
  flex-direction: column;
}

.calls__row {
  display: grid;
  grid-template-columns: 18px minmax(0, 1fr) 90px 56px;
  gap: 10px;
  align-items: center;
  padding: 6px 4px;
  text-align: left;
  background: transparent;
  border: none;
  border-top: 1px solid var(--el-border-color-lighter);
  cursor: pointer;

  &:first-child {
    border-top: none;
  }

  &:hover .calls__title-text,
  &:hover .calls__go {
    color: var(--el-color-primary);
  }
}

.calls__no {
  font-size: 12px;
  color: var(--el-text-color-placeholder);
  font-variant-numeric: tabular-nums;
}

.calls__main {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.calls__title-text {
  font-size: 13px;
  color: var(--el-text-color-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.calls__meta {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.calls__amount {
  text-align: right;
  font-size: 13px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  color: var(--el-color-danger);
}

.calls__go {
  text-align: right;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
