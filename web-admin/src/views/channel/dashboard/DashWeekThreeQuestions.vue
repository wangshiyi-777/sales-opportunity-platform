<template>
  <!--
    E-39：本周三问条。
    ① 必签？= 已定但本方没签的合同数（win 单 + 待补合同）
    ② 必收？= 本周到期的应收期次笔数
    ③ 必交付？= 本周到期的里程碑 / 交付事项数
    三格都可点，点了直接落到对应筛选。没有任何一项时整条不出现。
  -->
  <div v-if="items.some((item) => item.count > 0)" class="week3">
    <button
      v-for="item in items"
      :key="item.key"
      type="button"
      class="week3__cell"
      :class="[`is-${item.tone}`, { 'is-zero': item.count === 0 }]"
      :title="item.hint"
      @click="emit('go', item.key)"
    >
      <span class="week3__label">{{ item.label }}</span>
      <b class="week3__count">{{ item.count }}</b>
      <span class="week3__unit">{{ item.unit }}</span>
    </button>
  </div>
</template>

<script setup lang="ts">
defineOptions({ name: 'DashWeekThreeQuestions' })

const props = defineProps<{
  /** 已定待补合同的单数 */
  toSign: number
  /** 本周到期的应收期次笔数 */
  toCollect: number
  /** 本周到期的交付节点数 */
  toDeliver: number
}>()

const emit = defineEmits<{ (e: 'go', key: 'sign' | 'collect' | 'deliver'): void }>()

const items = computed(() => [
  {
    key: 'sign' as const,
    label: '本周必签',
    count: Number(props.toSign || 0),
    unit: '单',
    tone: 'sign',
    hint: '上游已定、本方合同还没签：这周能签就签'
  },
  {
    key: 'collect' as const,
    label: '本周必收',
    count: Number(props.toCollect || 0),
    unit: '笔',
    tone: 'collect',
    hint: '本周到期的应收期次，过了今天就变逾期'
  },
  {
    key: 'deliver' as const,
    label: '本周必交付',
    count: Number(props.toDeliver || 0),
    unit: '件',
    tone: 'deliver',
    hint: '本周到期的里程碑与交付事项，排一下这一周的人手'
  }
])
</script>

<style scoped lang="scss">
.week3 {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
  margin-bottom: 12px;
}

.week3__cell {
  display: flex;
  align-items: baseline;
  gap: 6px;
  padding: 10px 14px;
  text-align: left;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  cursor: pointer;

  &:hover:not(.is-zero) {
    border-color: var(--el-color-primary-light-5);
  }

  &.is-zero {
    opacity: 0.6;
  }

  &.is-sign .week3__count {
    color: var(--el-color-warning-dark-2);
  }

  &.is-collect .week3__count {
    color: var(--el-color-danger);
  }

  &.is-deliver .week3__count {
    color: var(--el-color-primary);
  }
}

.week3__label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.week3__count {
  font-size: 20px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.week3__unit {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
