<template>
  <div class="net-band">
    <div class="net-band__cell is-owed">
      <span class="net-band__label"> <ChIcon name="alert-circle" :size="12" />还欠我们 </span>
      <!-- 只有还款、没有在账项目的渠道：还欠不给负值，改说「已还未分配」 -->
      <b v-if="currentRepaymentOnly" class="net-band__value">—</b>
      <b v-else class="net-band__value">{{ formatWan(current.outstandingAmount) }}</b>
      <span v-if="currentRepaymentOnly" class="net-band__hint">
        已还未分配 {{ formatWan(current.repaidAmount) }}（这个渠道没有在账项目）
      </span>
      <span v-else-if="stuckCount > 0" class="net-band__hint is-danger">
        卡住 {{ stuckCount }} 笔<template v-if="maxStuckDays > 0">
          · 最长 {{ maxStuckDays }} 天</template
        >
      </span>
    </div>
    <div class="net-band__cell is-repaid">
      <span class="net-band__label"> <ChIcon name="check" :size="12" />今年已还 </span>
      <b class="net-band__value is-success">{{ formatWan(current.repaidThisYearAmount) }}</b>
      <span class="net-band__hint">
        现金 {{ formatWan(current.cashRepaidThisYearAmount) }} · 项目抵债
        {{ formatWan(current.offsetRepaidThisYearAmount) }}
      </span>
    </div>
    <div class="net-band__cell is-aging">
      <span class="net-band__label"> <ChIcon name="clock" :size="12" />账龄分布 </span>
      <span class="net-band__aging-text">{{ agingSummary.text }}</span>
      <div class="net-band__rail" :title="agingSummary.title">
        <i class="is-lt30" :style="{ width: `${agingSummary.lt30}%` }"></i>
        <i class="is-mid" :style="{ width: `${agingSummary.mid}%` }"></i>
        <i class="is-old" :style="{ width: `${agingSummary.old}%` }"></i>
      </div>
      <div class="net-band__legend">
        <span><i class="is-lt30"></i>30内 {{ agingSummary.lt30 }}%</span>
        <span><i class="is-mid"></i>31-90 {{ agingSummary.mid }}%</span>
        <span><i class="is-old"></i>90+ {{ agingSummary.old }}%</span>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import ChIcon from '../components/ChIcon.vue'
import { formatWan } from '../components/useChannelFormat'

/**
 * 渠道账净额头（从 ledger/index.vue 机械抽出，结构与类名原样搬）：
 * 还欠净额 / 今年已还 / 三色账龄分布轨三格并排。数据由父组件算好传入。
 */
defineOptions({ name: 'LedgerNetBand' })

defineProps<{
  current: any
  currentRepaymentOnly: boolean
  stuckCount: number
  maxStuckDays: number
  agingSummary: { lt30: number; mid: number; old: number; text: string; title: string }
}>()
</script>

<style scoped lang="scss">
.net-band {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr) minmax(0, 1.22fr);
  margin-bottom: 12px;
  background: var(--ap-bg-card, var(--el-bg-color));
  border: 0.5px solid var(--ap-line, var(--el-border-color-lighter));
  border-radius: var(--ap-r-group, 13px);
}

.net-band__cell {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
  padding: 12px 16px;
}

.net-band__cell + .net-band__cell::before {
  position: absolute;
  top: 10px;
  bottom: 10px;
  left: 0;
  width: 0.5px;
  content: '';
  background: var(--ap-line-soft, var(--el-border-color-lighter));
}

.net-band__label {
  display: inline-flex;
  gap: 5px;
  align-items: center;
  font-size: 12px;
  color: var(--ap-ink-2, var(--el-text-color-secondary));
}

.net-band__value {
  overflow: hidden;
  font-family: var(--ap-font-num, inherit);
  font-size: 22px;
  font-weight: 500;
  line-height: 1.2;
  color: var(--ap-ink-1, var(--el-text-color-primary));
  font-variant-numeric: tabular-nums;
  text-overflow: ellipsis;
  white-space: nowrap;

  &.is-success {
    color: var(--ap-emerald, var(--el-color-success));
  }
}

.net-band__hint {
  overflow: hidden;
  font-size: 11.5px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
  text-overflow: ellipsis;
  white-space: nowrap;

  &.is-danger {
    color: var(--ap-ruby, var(--el-color-danger));
  }
}

.net-band__aging-text {
  font-family: var(--ap-font-num, inherit);
  font-size: 15px;
  font-weight: 500;
  color: var(--ap-ink-1, var(--el-text-color-primary));
}

/* 三色圆角账龄分布轨：30 天内绿 / 31-90 天琥珀 / 90 天以上红 */
.net-band__rail {
  display: flex;
  gap: 1.5px;
  height: 6px;
  margin-top: 4px;
  overflow: hidden;
  border-radius: 3px;
}

.net-band__rail i,
.net-band__legend i {
  display: block;
  height: 100%;
}

.net-band__rail i {
  border-radius: 3px;
}

.net-band__legend {
  display: flex;
  flex-wrap: nowrap;
  gap: 0 8px;
  overflow: hidden;
  font-size: 9.5px;
  white-space: nowrap;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
}

.net-band__legend span {
  display: inline-flex;
  gap: 4px;
  align-items: center;
}

.net-band__legend i {
  width: 6px;
  height: 6px;
  border-radius: 2px;
}
.net-band__cell.is-owed .net-band__label {
  color: var(--ap-ruby, var(--el-color-danger));
}

.net-band__cell.is-owed .net-band__value {
  color: var(--ap-ruby, var(--el-color-danger));
}

.net-band__rail .is-lt30,
.net-band__legend .is-lt30,
.net-band__legend i.is-lt30 {
  background: var(--ap-emerald, var(--el-color-success));
}

.net-band__rail .is-mid,
.net-band__legend i.is-mid {
  background: var(--ap-amber, var(--el-color-warning));
}

.net-band__rail .is-old,
.net-band__legend i.is-old {
  background: var(--ap-ruby, var(--el-color-danger));
}

@media (max-width: 900px) {
  .net-band {
    grid-template-columns: 1fr;
  }

  .net-band__cell + .net-band__cell::before {
    top: 0;
    right: 12px;
    bottom: auto;
    left: 12px;
    width: auto;
    height: 0.5px;
  }
}

html[data-ui-edition='liquid'] .net-band__cell.is-owed .net-band__label,
html[data-ui-edition='liquid'] .net-band__cell.is-owed .net-band__value {
  color: var(--bad);
}

html[data-ui-edition='liquid'] .net-band__rail .is-lt30,
html[data-ui-edition='liquid'] .net-band__legend i.is-lt30 {
  background: var(--cap-paid);
}

html[data-ui-edition='liquid'] .net-band__rail .is-mid,
html[data-ui-edition='liquid'] .net-band__legend i.is-mid {
  background: var(--warn);
}

html[data-ui-edition='liquid'] .net-band__rail .is-old,
html[data-ui-edition='liquid'] .net-band__legend i.is-old {
  background: var(--bad);
}
</style>
