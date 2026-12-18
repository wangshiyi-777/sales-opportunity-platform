<template>
  <!--
    账龄三段热力比例条：30 天内 / 31–90 天 / 90 天以上。
    宽度按金额占比，颜色只用 success / warning / danger，暗色模式同一套变量。
    悬停给每段的金额与占比，不铺浮层。
  -->
  <div v-if="total > 0" class="aging-bar">
    <div class="aging-bar__track">
      <span
        v-for="seg in segments"
        v-show="seg.amount > 0"
        :key="seg.key"
        class="aging-bar__seg"
        :class="`is-${seg.tone}`"
        :style="{ width: percent(seg) + '%' }"
        :title="`${seg.label}：${formatMoneyExact(seg.amount)}（${percent(seg)}%）`"
      ></span>
    </div>
    <div class="aging-bar__legend">
      <span
        v-for="seg in segments.filter((item) => item.amount > 0)"
        :key="seg.key"
        class="aging-bar__item"
      >
        <i class="aging-bar__dot" :class="`is-${seg.tone}`"></i>
        {{ seg.label }}
        <b>{{ formatMoneyExact(seg.amount) }}</b>
      </span>
    </div>
  </div>
  <div v-else class="aging-bar__empty">还没有账龄可算的欠款</div>
</template>

<script setup lang="ts">
import type { DebtAgingBucket } from '@/api/channel/debt'
import { formatMoneyExact } from '../components/useChannelFormat'
import { agingSegments, totalOf } from './useDebtStatement'

defineOptions({ name: 'DebtAgingBar' })

const props = defineProps<{ buckets: DebtAgingBucket[] }>()

const segments = computed(() => agingSegments(props.buckets))
const total = computed(() => totalOf(segments.value))

/** 占比按分算，保证三段加起来正好 100%（尾差给最后一段） */
const percent = (seg: { amount: number }) => {
  if (total.value <= 0) return 0
  return Math.max(0, Math.round((seg.amount / total.value) * 1000) / 10)
}
</script>

<style scoped lang="scss">
.aging-bar {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.aging-bar__track {
  display: flex;
  height: 8px;
  border-radius: 4px;
  overflow: hidden;
  background: var(--el-fill-color-dark);
}

.aging-bar__seg {
  height: 100%;
  transition: width 0.18s ease;

  &.is-success {
    background: var(--el-color-success);
  }

  &.is-warning {
    background: var(--el-color-warning);
  }

  &.is-danger {
    background: var(--el-color-danger);
  }

  &.is-info {
    background: var(--el-color-info);
  }
}

.aging-bar__legend {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}

.aging-bar__item {
  display: inline-flex;
  align-items: center;
  gap: 4px;

  b {
    color: var(--el-text-color-regular);
    font-weight: 500;
  }
}

.aging-bar__dot {
  width: 8px;
  height: 8px;
  border-radius: 2px;

  &.is-success {
    background: var(--el-color-success);
  }

  &.is-warning {
    background: var(--el-color-warning);
  }

  &.is-danger {
    background: var(--el-color-danger);
  }

  &.is-info {
    background: var(--el-color-info);
  }
}

.aging-bar__empty {
  font-size: 12px;
  color: var(--el-text-color-placeholder);
}
</style>
