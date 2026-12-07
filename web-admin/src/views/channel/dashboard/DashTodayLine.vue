<template>
  <!--
    E-44：工作台「今天怎么样」一句话 + 三个可点的数字。
    一句话说清两件事（本周到账多少、今天几件过期），后面跟三个胶囊：过期待处理 / 今日待跟进 / 本周必收，
    点了直接筛。没有数字时整行只留那句人话，不摆 0。
  -->
  <div class="today">
    <span class="today__text">{{ headline }}</span>
    <button
      v-for="chip in chips"
      :key="chip.key"
      type="button"
      class="today__chip"
      :class="[`is-${chip.tone}`, { 'is-zero': chip.count === 0 }]"
      :title="chip.hint"
      @click="emit('go', chip.key)"
    >
      {{ chip.label }}<b>{{ chip.count }}</b>
    </button>
  </div>
</template>

<script setup lang="ts">
defineOptions({ name: 'DashTodayLine' })

const props = defineProps<{
  headline: string
  overdueCount: number
  followTodayCount: number
  weekCollectCount: number
}>()

const emit = defineEmits<{ (e: 'go', key: 'overdue' | 'follow' | 'collect'): void }>()

const chips = computed(() => [
  { key: 'overdue' as const, label: '过期未处理', count: Number(props.overdueCount || 0), tone: 'danger', hint: '截至今天已过期、还没办掉的待办' },
  { key: 'follow' as const, label: '今日待跟进', count: Number(props.followTodayCount || 0), tone: 'warning', hint: '计划跟进日落在今天或更早的单子' },
  { key: 'collect' as const, label: '本周必收', count: Number(props.weekCollectCount || 0), tone: 'info', hint: '本周到期或已逾期的应收期次' }
])
</script>

<style scoped lang="scss">
.today {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-top: 4px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.today__text {
  margin-right: 4px;
}

.today__chip {
  height: 22px;
  padding: 0 8px;
  font-size: 12px;
  color: var(--el-text-color-regular);
  background: var(--el-fill-color-light);
  border: 1px solid transparent;
  border-radius: 4px;
  cursor: pointer;
  font-variant-numeric: tabular-nums;

  b {
    margin-left: 2px;
    font-weight: 600;
  }

  &:hover:not(.is-zero) {
    border-color: var(--el-color-primary-light-5);
  }

  &.is-zero {
    opacity: 0.55;
  }

  &.is-danger b {
    color: var(--el-color-danger);
  }

  &.is-warning b {
    color: var(--el-color-warning-dark-2);
  }

  &.is-info b {
    color: var(--el-color-primary);
  }
}
</style>
