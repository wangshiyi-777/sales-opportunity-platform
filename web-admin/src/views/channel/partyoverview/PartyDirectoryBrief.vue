<template>
  <!--
    E-54：渠道名录「健康度 + 最近合作」两行摘要。
    名录本身已有表格，这里在表上方给一张速览：合作单数、最近一次成交、90 天以上欠款条，
    点任意一块跳到渠道账/名录。欠款那一条只在有欠款权限时出现。
  -->
  <section v-if="total > 0" class="party-brief">
    <div class="party-brief__cell">
      <span class="party-brief__label">合作单数</span>
      <b class="party-brief__value">{{ total }}</b>
      <span class="party-brief__meta"
        >在谈 {{ talkCount }} · 赢单 {{ wonCount }} · 丢单 {{ lostCount }}</span
      >
    </div>
    <div class="party-brief__cell">
      <span class="party-brief__label">最近一次成交</span>
      <b class="party-brief__value">{{ lastWonDate || '—' }}</b>
      <span class="party-brief__meta">{{ lastWonName || '还没有赢单记录' }}</span>
    </div>
    <div v-if="canSeeDebt" class="party-brief__cell">
      <span class="party-brief__label">老账占比</span>
      <div
        class="party-brief__bar"
        :title="`还欠 ${formatWan(totalOwed)}；红色段是联系超过 90 天仍欠着的渠道`"
      >
        <span class="is-ok" :style="{ width: pct(totalOwed - silentOwed) + '%' }"></span>
        <span class="is-bad" :style="{ width: pct(silentOwed) + '%' }"></span>
      </div>
      <span class="party-brief__meta">
        老账 {{ pct(silentOwed) }}% · 还欠 {{ formatWan(totalOwed)
        }}<template v-if="silentOwed > 0"> · 90 天没联系仍欠 {{ formatWan(silentOwed) }}</template>
      </span>
    </div>
    <div class="party-brief__cell">
      <span class="party-brief__label">联系最久</span>
      <b class="party-brief__value">{{ silentText }}</b>
      <span class="party-brief__meta">{{ silentName || '都有近期联系' }}</span>
    </div>
  </section>
</template>

<script setup lang="ts">
import { formatWan } from '../components/useChannelFormat'

defineOptions({ name: 'PartyDirectoryBrief' })

interface Row {
  name?: string
  projectCount?: number | null
  wonCount?: number | null
  lostCount?: number | null
  owed?: number | string | null
  lastContactDate?: string | null
  lastWonDate?: string | null
}

const props = defineProps<{ rows: Row[]; canSeeDebt: boolean }>()

const total = computed(() => props.rows.length)
const talkCount = computed(() =>
  props.rows.reduce((acc, row) => acc + Number(row.projectCount ?? 0), 0)
)
const wonCount = computed(() => props.rows.reduce((acc, row) => acc + Number(row.wonCount ?? 0), 0))
const lostCount = computed(() =>
  props.rows.reduce((acc, row) => acc + Number(row.lostCount ?? 0), 0)
)

/** 最近一次成交：在赢单 > 0 的行里取最新日期 */
const latestWon = computed(() => {
  const rows = props.rows
    .filter((row) => Number(row.wonCount ?? 0) > 0 && row.lastWonDate)
    .sort((a, b) => String(b.lastWonDate).localeCompare(String(a.lastWonDate)))
  return rows[0]
})
const lastWonDate = computed(() => latestWon.value?.lastWonDate ?? '')
const lastWonName = computed(() => latestWon.value?.name ?? '')

const totalOwed = computed(() =>
  props.rows.reduce((acc, row) => acc + Math.max(0, Number(row.owed ?? 0)), 0)
)
/** 红色段：欠着钱、但已经 90 天没联系过的渠道合计（比「账龄」更可控的替代口径） */
const silentOwed = computed(() =>
  props.rows.reduce((acc, row) => {
    const owed = Math.max(0, Number(row.owed ?? 0))
    if (!owed) return acc
    const date = row.lastContactDate ? new Date(`${row.lastContactDate}T00:00:00`).getTime() : 0
    const days = date ? Math.floor((Date.now() - date) / 86400000) : Number.POSITIVE_INFINITY
    return days >= 90 ? acc + owed : acc
  }, 0)
)
/** 条长按还欠总额分：老账越厚越该施压 */
const pct = (value: number) =>
  totalOwed.value > 0 ? Math.max(0, Math.round((value / totalOwed.value) * 100)) : 0

/** 联系最久：最后联系日越早越久；没联系过的按「从未」排最前（提醒先问候） */
const silentRow = computed(() => {
  const rows = props.rows.slice().sort((a, b) => {
    const ta = a.lastContactDate ? new Date(`${a.lastContactDate}T00:00:00`).getTime() : -Infinity
    const tb = b.lastContactDate ? new Date(`${b.lastContactDate}T00:00:00`).getTime() : -Infinity
    return ta - tb
  })
  return rows[0]
})
const silentDays = computed(() => {
  const date = silentRow.value?.lastContactDate
  if (!date) return null
  const time = new Date(`${date}T00:00:00`).getTime()
  if (Number.isNaN(time)) return null
  return Math.max(0, Math.floor((Date.now() - time) / 86400000))
})
const silentText = computed(() =>
  silentDays.value == null ? '还没联系过' : `${silentDays.value} 天`
)
const silentName = computed(() => silentRow.value?.name ?? '')
</script>

<style scoped lang="scss">
.party-brief {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  gap: 1px;
  margin-bottom: 12px;
  background: var(--el-border-color-lighter);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  overflow: hidden;
}

.party-brief__cell {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 10px 14px;
  background: var(--el-bg-color);
  min-width: 0;
}

.party-brief__label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.party-brief__value {
  font-size: 18px;
  font-weight: 600;
  color: var(--el-text-color-primary);
  font-variant-numeric: tabular-nums;
}

.party-brief__meta {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.party-brief__bar {
  display: flex;
  height: 6px;
  border-radius: 3px;
  background: var(--el-fill-color-dark);
  overflow: hidden;

  .is-ok {
    background: var(--el-color-success);
  }

  .is-bad {
    background: var(--el-color-danger);
  }
}
</style>
