<template>
  <!-- E-65：上周 vs 本周（口径与周报同源） -->
  <div class="wk-cmp">
    <span class="wk-cmp__title">上周 vs 本周</span>
    <span v-if="!weekCompare.lastWeek" class="wk-cmp__muted">上周还没有周报，暂无对比</span>
    <template v-else>
      <span v-for="item in weekCompare.items" :key="item.key" class="wk-cmp__item">
        <span class="wk-cmp__label">{{ item.label }}</span>
        <b class="wk-cmp__value">{{ formatWan(item.cur) }}</b>
        <span
          v-if="item.mode === 'pct' && item.pct != null"
          class="wk-cmp__pct"
          :class="item.pct >= 0 ? 'is-up' : 'is-down'"
          :title="`上周 ${formatWan(item.prev)}`"
          >{{ item.pct >= 0 ? '+' : '−' }}{{ Math.abs(item.pct) }}%</span
        >
        <span v-else-if="item.mode === 'zero'" class="wk-cmp__pct is-up" title="上周为 0"
          >上周 0</span
        >
        <span v-else-if="item.mode === 'flat'" class="wk-cmp__pct is-muted" title="上周也是 0"
          >持平</span
        >
        <span
          v-else-if="item.mode === 'dash'"
          class="wk-cmp__pct is-muted"
          title="本周还没有这项数据"
          >—</span
        >
        <span v-else class="wk-cmp__pct is-muted" title="上周没有这一项的快照数据">上周无数据</span>
      </span>
      <span class="wk-cmp__last">{{ weekCompare.lastWeek }}</span>
    </template>
  </div>
</template>

<script setup lang="ts">
import { formatWan } from '../components/useChannelFormat'

/**
 * E-65「上周 vs 本周」对比条（从 reviewboard/index.vue 机械抽出，结构与类名原样搬）。
 * 口径与周报同源：签约 / 到账 / 还款，涨跌状态由父组件算好，这里只负责按原样渲染。
 */
defineOptions({ name: 'ReviewWeekCompare' })

defineProps<{ weekCompare: { lastWeek?: string; items: any[] } }>()
</script>

<style scoped lang="scss">
.wk-cmp {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 14px;
  margin-bottom: 12px;
  padding: 8px 12px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: var(--el-bg-color);
}

.wk-cmp__title {
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.wk-cmp__item {
  display: inline-flex;
  align-items: baseline;
  gap: 6px;
}

.wk-cmp__value {
  font-size: 13px;
  color: var(--el-text-color-primary);
  font-variant-numeric: tabular-nums;
}

.wk-cmp__pct {
  padding: 0 5px;
  line-height: 17px;
  border-radius: 3px;
  font-variant-numeric: tabular-nums;

  &.is-up {
    color: var(--el-color-success);
    background: var(--el-color-success-light-9);
  }

  &.is-down {
    color: var(--el-color-danger);
    background: var(--el-color-danger-light-9);
  }

  &.is-muted {
    color: var(--el-text-color-placeholder);
  }
}

.wk-cmp__last {
  margin-left: auto;
  color: var(--el-text-color-placeholder);
}

html[data-ui-edition='liquid'] .wk-cmp {
  color: var(--tx2);
  background: var(--subtle-bg);
  border: 0;
  border-radius: var(--rc);
}

html[data-ui-edition='liquid'] .wk-cmp__title,
html[data-ui-edition='liquid'] .wk-cmp__value {
  color: var(--tx);
  font-variant-numeric: tabular-nums;
  font-feature-settings: 'tnum' 1;
}

html[data-ui-edition='liquid'] .wk-cmp__pct.is-up {
  color: var(--ok);
  background: var(--ok-s);
  border-radius: 999px;
}

html[data-ui-edition='liquid'] .wk-cmp__pct.is-down {
  color: var(--bad);
  background: var(--bad-s);
  border-radius: 999px;
}

html[data-ui-edition='liquid'] .wk-cmp__pct.is-muted,
html[data-ui-edition='liquid'] .wk-cmp__last {
  color: var(--tx3);
}
</style>
