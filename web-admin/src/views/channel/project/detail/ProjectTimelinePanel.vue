<template>
  <section id="opp-section-timeline" class="opp-section">
    <div class="opp-section__head">
      <span class="opp-section__title">时间线 {{ visibleEvents.length }}</span>
      <!-- E-28：只在我的动作 / 全部之间切；人多了也能先按人看 -->
      <div class="tl-filters">
        <button
          type="button"
          class="tl-filter"
          :class="{ 'is-active': !onlyMine }"
          @click="onlyMine = false"
        >全部</button>
        <button
          type="button"
          class="tl-filter"
          :class="{ 'is-active': onlyMine }"
          title="只看我自己做的动作（跟单时常用来回顾自己做过什么）"
          @click="onlyMine = true; pickedPerson = undefined"
        >只看我的动作</button>
        <!-- E-47：按人看——下拉里带每人头像色块与条数，选谁只看谁；再选一次取消 -->
        <el-select
          v-if="people.length > 1"
          :model-value="pickedPerson"
          size="small"
          class="tl-person-filter"
          placeholder="看某个人的动作"
          clearable
          @change="(value: number | undefined) => pickPerson(value)"
        >
          <el-option v-for="person in people" :key="person.id" :label="`${person.name}（${person.count}）`" :value="person.id">
            <span class="tl-person-option">
              <span class="tl-person-option__dot" :style="{ background: person.color }"></span>
              {{ person.name }}
              <span class="tl-person-option__count">{{ person.count }} 条</span>
            </span>
          </el-option>
        </el-select>
      </div>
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
              <span class="tl-avatar" :style="{ background: avatarColor(event.actorUserId) }">
                {{ avatarText(event.actorUserId) }}
              </span>
              {{ userName(event.actorUserId) || '系统' }}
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
import { useUserStore } from '@/store/modules/user'

const props = defineProps<{
  events: Event[]
  userName: (id?: number) => string
  partyName: (id?: number) => string
  contractName: (id?: number) => string
}>()

// ---------------------------------------------------------------- E-28 统一时间线

/**
 * 统一时间线用到的两件事：
 *  ① 只看我自己的动作（跟单回顾常用）；
 *  ② 每个操作人一个稳定的头像色块——同一页面里人多了也能一眼分组。
 */
const userStore = useUserStore()
const onlyMine = ref(false)
/** E-47：按人筛选的操作人编号；空 = 不按人筛 */
const pickedPerson = ref<number>()
const myId = computed(() => Number(userStore.user?.id ?? 0))

const visibleEvents = computed(() => {
  // 按人优先：「只看我的」与按人互斥，点按人时自动把「只看我的」放开，避免两个条件打架
  if (pickedPerson.value) {
    return props.events.filter((event) => Number(event.actorUserId ?? 0) === pickedPerson.value)
  }
  return onlyMine.value ? props.events.filter((event) => Number(event.actorUserId ?? 0) === myId.value) : props.events
})

/** E-47：选人 / 清空 */
const pickPerson = (value?: number) => {
  pickedPerson.value = value ?? undefined
  if (value) onlyMine.value = false
}

/** 人 → 条数，按条数倒序；同一人颜色稳定（按 id 取色） */
const people = computed(() => {
  const map = new Map<number, { id: number; name: string; count: number; color: string }>()
  for (const event of props.events) {
    const id = Number(event.actorUserId ?? 0)
    if (!id) continue
    const item = map.get(id) ?? { id, name: props.userName(id) || '同事', count: 0, color: avatarColor(id) }
    item.count += 1
    map.set(id, item)
  }
  return [...map.values()].sort((a, b) => b.count - a.count)
})

const PALETTE = ['#2F6BDE', '#2F9E44', '#B26A00', '#8E44AD', '#0E7490', '#C2410C', '#4B5563']

/** 按用户编号取一个稳定颜色，同一人在任何页面都是同一色 */
const avatarColor = (id?: number) => {
  const key = Number(id ?? 0)
  return PALETTE[key % PALETTE.length]
}

/** 头像里放名字最后一个字：中文名显示「司」，英文名显示首字母 */
const avatarText = (id?: number) => {
  const name = props.userName(id) ?? ''
  if (!name) return '系'
  return name.slice(-1).toUpperCase()
}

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
  for (const event of visibleEvents.value) {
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
.tl-filters {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 4px;
}

.tl-filter {
  height: 22px;
  padding: 0 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  background: transparent;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 4px;
  cursor: pointer;

  &.is-active {
    color: var(--el-color-primary);
    background: var(--el-color-primary-light-9);
    border-color: var(--el-color-primary-light-5);
  }
}

.tl-person-filter {
  width: 160px;
}

.tl-person-option {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.tl-person-option__dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
}

.tl-person-option__count {
  color: var(--el-text-color-placeholder);
  font-size: 12px;
}

.tl-people {
  display: inline-flex;
  gap: 3px;
  margin-left: 4px;
}

.tl-people__dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
}

.tl-avatar {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 16px;
  height: 16px;
  margin-right: 4px;
  font-size: 10px;
  line-height: 1;
  color: #fff;
  border-radius: 50%;
}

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
  transition: border-color 0.2s;
}

.tl-card:hover {
  border-color: var(--el-color-primary-light-5);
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
