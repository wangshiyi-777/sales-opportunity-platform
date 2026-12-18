<template>
  <!-- 往来：还款承诺 / 催款 / 对账单 混排，按时间倒序 -->
  <div class="card">
    <div class="card-head">
      <b>往来</b>
      <el-button
        link
        type="primary"
        size="small"
        v-hasPermi="['channel:debt:create']"
        @click="emit('openPromise')"
      >
        登记承诺
      </el-button>
    </div>
    <div v-if="timeline.length === 0" class="muted-line">还没有往来记录</div>
    <div v-for="item in timeline" :key="item.key" class="line">
      <span class="line__main">
        <span class="line__date">{{ formatDay(item.date) }}</span>
        <el-tag size="small" :type="item.tagType" class="ml-6px">{{ item.kindLabel }}</el-tag>
        <span class="ml-6px">{{ item.main }}</span>
      </span>
      <span class="line__side" :class="item.sideTone">{{ item.side }}</span>
    </div>
  </div>
</template>

<script setup lang="ts">
/**
 * 渠道账「往来」卡（从 ledger/index.vue 机械抽出，结构与类名原样搬）：
 * 还款承诺 / 催款 / 对账单混排；日期只到天（今年 MM-DD、跨年 YYYY-MM-DD）。
 */
defineOptions({ name: 'LedgerTimelineCard' })

defineProps<{
  timeline: {
    key: string
    date: string
    kindLabel: string
    tagType: 'primary' | 'warning' | 'info'
    main: string
    side: string
    sideTone?: string
  }[]
}>()
const emit = defineEmits<{ openPromise: [] }>()

/** 业务日期只到天：今年 MM-DD、跨年 YYYY-MM-DD（同 formatDateTime 的年份口径，不带无意义的 00:00） */
const formatDay = (value?: string | null) => {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  const pad = (n: number) => String(n).padStart(2, '0')
  const md = `${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
  return date.getFullYear() === new Date().getFullYear() ? md : `${date.getFullYear()}-${md}`
}
</script>

<style scoped lang="scss">
.card {
  padding: 12px;
  margin-bottom: 12px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
}

.card-head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 8px;

  &__hint {
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }
}

.line {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
  padding: 4px 0;
  font-size: 13px;

  &__main {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &__date {
    font-variant-numeric: tabular-nums;
    color: var(--el-text-color-secondary);
  }

  &__side {
    flex-shrink: 0;
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }
}

.proj-link {
  color: var(--el-color-primary);
  cursor: pointer;
}

.flow-type {
  &.is-danger {
    color: var(--el-color-danger);
  }

  &.is-success {
    color: var(--el-color-success);
  }

  &.is-warning {
    color: var(--el-color-warning-dark-2);
  }

  &.is-primary {
    color: var(--el-color-primary);
  }
}

.is-primary {
  color: var(--el-color-primary);
}

.muted-line {
  padding: 6px 0;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.is-danger {
  color: var(--el-color-danger);
}

.is-success {
  color: var(--el-color-success);
}

.is-warning {
  color: var(--el-color-warning-dark-2);
}

html[data-ui-edition='liquid'] .card {
  padding: 12px 0 0;
  margin-bottom: 12px;
  border: 0;
  border-top: 1px solid var(--line);
  border-radius: 0;
}

html[data-ui-edition='liquid'] .card-head b {
  font-size: 15px;
  font-weight: 600;
  color: var(--tx);
}

html[data-ui-edition='liquid'] .card-head__hint,
html[data-ui-edition='liquid'] .muted-line,
html[data-ui-edition='liquid'] .line__side,
html[data-ui-edition='liquid'] .line__date {
  color: var(--tx3);
}

html[data-ui-edition='liquid'] .line__main {
  color: var(--tx);
}

html[data-ui-edition='liquid'] .proj-link {
  color: var(--tx);
}

html[data-ui-edition='liquid'] .proj-link:hover {
  color: var(--ac);
}

html[data-ui-edition='liquid'] .flow-type.is-danger,
html[data-ui-edition='liquid'] .is-danger {
  color: var(--bad);
}

html[data-ui-edition='liquid'] .flow-type.is-success,
html[data-ui-edition='liquid'] .is-success {
  color: var(--ok);
}

html[data-ui-edition='liquid'] .flow-type.is-warning,
html[data-ui-edition='liquid'] .is-warning {
  color: var(--warn);
}

html[data-ui-edition='liquid'] .flow-type.is-primary,
html[data-ui-edition='liquid'] .is-primary {
  color: var(--ac);
}

html[data-ui-edition='liquid'] .card[data-glass='table'] {
  background: transparent;
  border-radius: var(--r);
}
</style>
