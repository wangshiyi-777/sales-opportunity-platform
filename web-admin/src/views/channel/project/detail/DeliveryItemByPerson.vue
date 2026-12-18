<template>
  <!--
    E-75：交付事项「按人看板」。
    谁手上还压着几条、还差多少人天、里面几条已经超期——一眼就能看出该去催谁。
    人天只给 PM / 总控看；其他人只看到条数与超期数。
  -->
  <div class="byperson">
    <div v-if="!groups.length" class="byperson__empty">没有未关闭的事项，手上都清干净了。</div>
    <template v-else>
      <div class="byperson__grid">
        <div
          v-for="group in groups"
          :key="group.key"
          class="byperson__card"
          :class="{ 'is-heavy': group.count >= 5, 'is-late': group.overdue > 0 }"
        >
          <div class="byperson__name">{{ group.name }}</div>
          <div class="byperson__nums">
            <b class="byperson__count">{{ group.count }} 条</b>
            <span v-if="showManDays" class="byperson__days">{{ group.manDays }} 人天</span>
          </div>
          <div class="byperson__foot">
            <span v-if="group.overdue > 0" class="byperson__late"
              >{{ group.overdue }} 条已超期</span
            >
            <span v-else class="byperson__ok">都在期内</span>
            <span v-if="group.nextDue" class="byperson__due">最近 {{ group.nextDue }}</span>
          </div>
          <!-- 条数一多就给「压」的直观感：横向比例条，按全组最多的人定满格 -->
          <div class="byperson__bar">
            <div
              class="byperson__bar-fill"
              :style="{ width: `${(group.count / maxCount) * 100}%` }"
            ></div>
          </div>
        </div>
      </div>
      <div class="byperson__legend">
        <span
          >按未关闭的事项算；超期指过了期望完成日还没关{{
            showManDays ? '，人天是期望人天合计' : ''
          }}。</span
        >
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import type { DeliveryItem } from '@/api/channel/deliveryitem'

defineOptions({ name: 'DeliveryItemByPerson' })

const props = defineProps<{
  items: DeliveryItem[]
  /** 人天只给 PM / 总控（channel:delivery-item:create 或 secret） */
  showManDays: boolean
  /** 超期天数（父级同一口径：过了期望完成日几天） */
  overdueOf: (item: DeliveryItem) => number
}>()

const groups = computed(() => {
  const map = new Map<
    string,
    { key: string; name: string; count: number; manDays: number; overdue: number; nextDue?: string }
  >()
  for (const item of props.items) {
    if (item.status === 'closed') continue
    const key = item.assignee_user_id ? String(item.assignee_user_id) : 'none'
    const name = item.assignee_name || '还没派给人'
    const group = map.get(key) ?? {
      key,
      name,
      count: 0,
      manDays: 0,
      overdue: 0,
      nextDue: undefined
    }
    group.count += 1
    group.manDays += Number(item.estimated_man_days ?? 0) || 0
    if (props.overdueOf(item) > 0) group.overdue += 1
    const due = item.due_date ? String(item.due_date).slice(0, 10) : undefined
    if (due && (!group.nextDue || due < group.nextDue)) group.nextDue = due
    map.set(key, group)
  }
  return [...map.values()]
    .map((group) => ({ ...group, manDays: Math.round(group.manDays * 10) / 10 }))
    .sort((a, b) => {
      // 没派人的永远排最后，其余先看超期，再看条数，再看人天
      if (a.key === 'none') return 1
      if (b.key === 'none') return -1
      if (b.overdue !== a.overdue) return b.overdue - a.overdue
      return b.count - a.count
    })
})

const maxCount = computed(() => Math.max(1, ...groups.value.map((group) => group.count)))
</script>

<style scoped lang="scss">
.byperson__empty {
  padding: 12px;
  font-size: 13px;
  color: var(--el-text-color-placeholder);
}

.byperson__grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(180px, 1fr));
  gap: 8px;
}

.byperson__card {
  padding: 10px 12px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  background: var(--el-bg-color);

  &.is-late {
    border-color: var(--el-color-danger-light-5);
  }

  &.is-heavy .byperson__count {
    color: var(--el-color-warning-dark-2);
  }
}

.byperson__name {
  font-size: 13px;
  color: var(--el-text-color-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.byperson__nums {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin: 2px 0;
}

.byperson__count {
  font-size: 16px;
  font-variant-numeric: tabular-nums;
  color: var(--el-color-primary);
}

.byperson__days {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}

.byperson__foot {
  display: flex;
  justify-content: space-between;
  font-size: 11px;
  color: var(--el-text-color-placeholder);
}

.byperson__late {
  color: var(--el-color-danger);
}

.byperson__ok {
  color: var(--el-color-success);
}

.byperson__bar {
  height: 4px;
  margin-top: 6px;
  background: var(--el-fill-color);
  border-radius: 2px;
}

.byperson__bar-fill {
  height: 100%;
  background: var(--el-color-primary-light-3);
  border-radius: 2px;
}

.byperson__legend {
  margin-top: 6px;
  font-size: 11px;
  color: var(--el-text-color-placeholder);
}
</style>
