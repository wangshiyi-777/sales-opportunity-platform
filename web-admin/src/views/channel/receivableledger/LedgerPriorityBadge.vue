<template>
  <!--
    E-66：催收优先级徽标。分数高=先打，悬停给出三条打分理由，
    让人知道「为什么这单排在前面」，而不是只看到一个数字。
  -->
  <el-tooltip placement="top" :show-after="120">
    <template #content>
      <div class="pri__tip">
        <div class="pri__tip-head">{{ priority.score }} 分 · {{ levelLabel }}</div>
        <div v-for="reason in priority.reasons" :key="reason" class="pri__tip-row">{{ reason }}</div>
      </div>
    </template>
    <span class="pri" :class="`is-${priority.level}`">{{ priority.score }}</span>
  </el-tooltip>
</template>

<script setup lang="ts">
import type { PriorityScore } from './useCollectionPriority'

defineOptions({ name: 'LedgerPriorityBadge' })

const props = defineProps<{ priority: PriorityScore }>()

const levelLabel = computed(
  () => ({ high: '优先打', medium: '排着催', low: '可以等等' })[props.priority.level] ?? ''
)
</script>

<style scoped lang="scss">
.pri {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 26px;
  height: 20px;
  padding: 0 6px;
  font-size: 12px;
  font-weight: 600;
  border-radius: 4px;
  font-variant-numeric: tabular-nums;
  cursor: help;

  &.is-high {
    color: var(--el-color-danger);
    background: var(--el-color-danger-light-9);
  }

  &.is-medium {
    color: var(--el-color-warning-dark-2);
    background: var(--el-color-warning-light-9);
  }

  &.is-low {
    color: var(--el-text-color-secondary);
    background: var(--el-fill-color-light);
  }
}

.pri__tip {
  max-width: 220px;
  font-size: 12px;
  line-height: 1.7;
}

.pri__tip-head {
  font-weight: 600;
  margin-bottom: 2px;
}

.pri__tip-row {
  opacity: 0.9;
}
</style>
