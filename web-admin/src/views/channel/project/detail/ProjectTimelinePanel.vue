<template>
  <section id="opp-section-timeline" class="opp-section">
    <div class="opp-section__head">
      <span class="opp-section__title">时间线 {{ events.length }}</span>
    </div>
    <div v-if="events.length" class="channel-timeline">
      <template v-for="group in eventGroups" :key="group.date">
        <div class="tl-date">{{ group.label }}</div>
        <div v-for="event in group.items" :key="event.id" class="tl-row">
          <div class="tl-time">{{ timeOf(event.occurredTime) }}</div>
          <div class="tl-axis">
            <span class="tl-node" :class="`is-${actionMeta(event).color}`">
              <Icon :icon="actionMeta(event).icon" />
            </span>
          </div>
          <div class="tl-card">
            <div class="tl-head">
              <el-tag :type="actionMeta(event).tagType" size="small" effect="light">
                {{ actionMeta(event).label }}
              </el-tag>
              <span class="tl-summary">{{ event.summary }}</span>
              <span v-if="event.count > 1" class="tl-count">
                ×{{ event.count }}
              </span>
            </div>
            <div v-if="statePairs(event).length" class="tl-states">
              <span v-for="pair in statePairs(event)" :key="pair.label" class="tl-state">
                <span class="tl-state-label">{{ pair.label }}</span>
                <span class="tl-from">{{ pair.from }}</span>
                <Icon icon="ep:right" class="tl-arrow" />
                <span class="tl-to">{{ pair.to }}</span>
              </span>
            </div>
            <div class="tl-meta">
              <Icon icon="ep:user" class="mr-3px" />{{ userName(event.actorUserId) || '系统' }}
              <span v-if="targetLabel(event.targetType)" class="tl-target">
                {{ targetLabel(event.targetType) }}
              </span>
            </div>
          </div>
        </div>
      </template>
    </div>
  </section>
</template>

<script setup lang="ts">
import type { Event } from '@/api/channel/event'
import { actionMeta, targetLabel, statePairs as eventStatePairs } from '../../components/useChannelEvent'

const props = defineProps<{
  events: Event[]
  userName: (id?: number) => string
  partyName: (id?: number) => string
  contractName: (id?: number) => string
}>()

const statePairs = (event: Event) => eventStatePairs(event, { partyName: props.partyName, contractName: props.contractName })

const toDate = (value?: string | number | null): Date | null => {
  if (value === null || value === undefined || value === '') return null
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? null : date
}
const timeOf = (value?: string | number | null) => {
  const date = toDate(value)
  if (!date) return ''
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${pad(date.getHours())}:${pad(date.getMinutes())}`
}
const dayOf = (value?: string | number | null) => {
  const date = toDate(value)
  if (!date) return '未知'
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}
const dayLabel = (day: string) => {
  const pad = (n: number) => String(n).padStart(2, '0')
  const now = new Date()
  const today = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
  const yest = new Date(now.getTime() - 86400000)
  const yesterday = `${yest.getFullYear()}-${pad(yest.getMonth() + 1)}-${pad(yest.getDate())}`
  if (day === today) return `今天 · ${day}`
  if (day === yesterday) return `昨天 · ${day}`
  return day
}
const eventGroups = computed(() => {
  type GroupedEvent = Event & { count: number }
  const map = new Map<string, GroupedEvent[]>()
  for (const event of props.events) {
    const day = dayOf(event.occurredTime)
    if (!map.has(day)) map.set(day, [])
    const list = map.get(day)!
    // 同一天、同一动作、同一对象、同一句话的合并成一条（「创建了 4 次分享链接」）
    const same = list.find(
      (item) =>
        item.action === event.action &&
        item.targetType === event.targetType &&
        item.targetId === event.targetId &&
        item.summary === event.summary
    )
    if (same) same.count += 1
    else list.push({ ...event, count: 1 })
  }
  return Array.from(map.entries())
    .sort((a, b) => b[0].localeCompare(a[0]))
    .map(([date, items]) => ({ date, label: dayLabel(date), items }))
})
</script>

<style scoped src="./section.css"></style>

<style scoped>
.channel-timeline {
  padding: 4px 4px 20px;
}

.tl-date {
  margin: 16px 0 8px;
  padding-left: 4px;
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-regular);
}

.tl-date:first-child {
  margin-top: 4px;
}

.tl-row {
  display: flex;
  align-items: stretch;
  gap: 12px;
}

.tl-time {
  flex: none;
  width: 44px;
  padding-top: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.tl-axis {
  position: relative;
  display: flex;
  flex: none;
  justify-content: center;
  width: 20px;
}

.tl-axis::before {
  content: '';
  position: absolute;
  top: 0;
  bottom: 0;
  width: 2px;
  background: var(--el-border-color-lighter);
}

.tl-row:last-child .tl-axis::before {
  bottom: 50%;
}

.tl-node {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 20px;
  height: 20px;
  margin-top: 6px;
  font-size: 12px;
  color: #fff;
  background: var(--el-color-info);
  border-radius: 50%;
  box-shadow: 0 0 0 3px var(--el-bg-color);
}

.tl-node.is-primary {
  background: var(--el-color-primary);
}

.tl-node.is-success {
  background: var(--el-color-success);
}

.tl-node.is-warning {
  background: var(--el-color-warning);
}

.tl-node.is-danger {
  background: var(--el-color-danger);
}

.tl-card {
  flex: 1;
  margin-bottom: 12px;
  padding: 10px 12px;
  background: var(--el-fill-color-blank);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  transition:
    box-shadow 0.2s,
    border-color 0.2s;
}

.tl-card:hover {
  border-color: var(--el-color-primary-light-5);
  box-shadow: 0 2px 10px rgb(0 0 0 / 6%);
}

.tl-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.tl-summary {
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.tl-count {
  margin-left: 6px;
  padding: 0 6px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  background: var(--el-fill-color-light);
  border-radius: 10px;
}

.tl-states {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 16px;
  margin-top: 8px;
}

.tl-state {
  display: inline-flex;
  align-items: center;
  font-size: 13px;
}

.tl-state-label {
  margin-right: 4px;
  color: var(--el-text-color-secondary);
}

.tl-from {
  color: var(--el-text-color-secondary);
  text-decoration: line-through;
}

.tl-arrow {
  margin: 0 4px;
  color: var(--el-text-color-placeholder);
}

.tl-to {
  font-weight: 600;
  color: var(--el-color-primary);
}

.tl-meta {
  display: flex;
  align-items: center;
  margin-top: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.tl-target {
  margin-left: 10px;
  padding: 1px 8px;
  color: var(--el-text-color-regular);
  background: var(--el-fill-color-light);
  border-radius: 10px;
}
</style>
