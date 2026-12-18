<template>
  <!--
    E-45：目标 vs 实际「节奏条」。
    每条横条：已完成占目标的多少（实心），细竖线标出「按今天该做到哪」（节奏线），
    右侧写清「按现在节奏全年约 X（Y%）」与「剩 N 天每天要 V」，落后时整条转警示色。
    数字是推算值，条里用浅色虚线段表示，不与实绩混淆。
  -->
  <section v-if="rows.length" class="pace">
    <div class="pace__head">
      <span class="pace__title">目标 vs 实际</span>
      <span class="pace__asof">截至 {{ asOfText }}</span>
    </div>
    <div v-for="row in rows" :key="row.key" class="pace__row" :class="[`is-${row.tone}`]">
      <div class="pace__label">
        <span class="pace__name">{{ row.label }}</span>
        <span class="pace__rate">{{ row.rate }}%</span>
      </div>
      <div class="pace__track" :title="row.title">
        <span class="pace__fill" :style="{ width: row.rateBar + '%' }"></span>
        <span
          class="pace__forecast"
          :style="{ left: row.rateBar + '%', width: row.forecastBar + '%' }"
        ></span>
        <span class="pace__mark" :style="{ left: row.pace * 100 + '%' }"></span>
      </div>
      <div class="pace__foot">
        <span class="pace__actual"
          >已 {{ formatWan(row.actual) }} / 目标 {{ formatWan(row.target) }}</span
        >
        <span class="pace__forecast-text"
          >按现在节奏全年约 {{ formatWan(row.forecast) }}（{{ row.forecastRate }}%）</span
        >
        <span v-if="row.perDay > 0" class="pace__perday"
          >剩 {{ row.daysLeft }} 天，每天要 {{ formatWan(row.perDay) }}</span
        >
        <span v-else class="pace__done">已完成全年目标</span>
      </div>
    </div>
    <div class="pace__note">
      竖线 = 按今天该做到的进度；浅色虚线段是按当前节奏推算的全年数，只作参考，不含季节与周内波动。
    </div>
  </section>
</template>

<script setup lang="ts">
import { formatWan } from '../components/useChannelFormat'

defineOptions({ name: 'ReviewPaceStrip' })

interface PaceInput {
  key: string
  label: string
  actual: number
  target: number
}

const props = defineProps<{ rows: PaceInput[] }>()

/** 年内已经过了多少（0~1）：用天数，不按月份，避免「2 月只有 28 天」的偏差 */
const yearNow = () => {
  const now = new Date()
  const start = new Date(now.getFullYear(), 0, 1)
  const end = new Date(now.getFullYear() + 1, 0, 1)
  return (now.getTime() - start.getTime()) / (end.getTime() - start.getTime())
}

const elapsed = computed(() => Math.min(1, Math.max(0, yearNow())))
const asOfText = computed(() => {
  const now = new Date()
  return `${now.getMonth() + 1} 月 ${now.getDate()} 日`
})
const daysLeft = computed(() => {
  const now = new Date()
  const end = new Date(now.getFullYear() + 1, 0, 1)
  return Math.max(0, Math.ceil((end.getTime() - now.getTime()) / 86400000))
})

const rows = computed(() =>
  props.rows
    .filter((row) => Number(row.target) > 0)
    .map((row) => {
      const actual = Number(row.actual || 0)
      const target = Number(row.target)
      const rate = target > 0 ? actual / target : 0
      // 按当前节奏线性外推：已经走了 elapsed 的时间，全年约为实际 / elapsed
      const forecast = elapsed.value > 0 ? actual / elapsed.value : 0
      const forecastRate = target > 0 ? forecast / target : 0
      const perDay = daysLeft.value > 0 ? Math.max(0, (target - actual) / daysLeft.value) : 0
      // 落后：预测达不到目标，或当前完成率低于时间进度 5 个点以上
      const behind = forecastRate < 0.95 || rate < elapsed.value - 0.05
      return {
        ...row,
        actual,
        target,
        rate: Math.round(rate * 100),
        rateBar: Math.min(100, Math.round(rate * 100)),
        // 推算段：从当前实绩延伸到预测值，最多画到 100%
        forecastBar: Math.min(
          100 - Math.min(100, Math.round(rate * 100)),
          Math.max(0, Math.round((forecastRate - rate) * 100))
        ),
        forecast,
        forecastRate: Math.round(forecastRate * 100),
        perDay,
        pace: elapsed.value,
        daysLeft: daysLeft.value,
        tone: behind ? 'behind' : 'ahead',
        title: `按今天该做到 ${Math.round(elapsed.value * 100)}%，实际 ${Math.round(rate * 100)}%`
      }
    })
)
</script>

<style scoped lang="scss">
.pace {
  margin: 0 0 12px;
  padding: 12px 14px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: var(--el-bg-color);
}

.pace__head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin-bottom: 8px;
}

.pace__title {
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.pace__asof {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.pace__row {
  padding: 8px 0;
  border-top: 1px solid var(--el-border-color-lighter);

  &:first-of-type {
    border-top: none;
  }
}

.pace__label {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  font-size: 12px;
  margin-bottom: 4px;
}

.pace__name {
  color: var(--el-text-color-regular);
}

.pace__rate {
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-primary);
}

.pace__row.is-behind .pace__rate {
  color: var(--el-color-warning-dark-2);
}

.pace__track {
  position: relative;
  height: 8px;
  border-radius: 4px;
  background: var(--el-fill-color-dark);
  overflow: hidden;
}

.pace__fill {
  position: absolute;
  left: 0;
  top: 0;
  height: 100%;
  background: var(--el-color-primary);
}

.pace__row.is-behind .pace__fill {
  background: var(--el-color-warning);
}

/* 推算段：浅色条纹，暗示「不是实绩」 */
.pace__forecast {
  position: absolute;
  top: 0;
  height: 100%;
  background: var(--el-color-primary-light-7);
  opacity: 0.6;
}

.pace__mark {
  position: absolute;
  top: -2px;
  bottom: -2px;
  width: 2px;
  background: var(--el-text-color-primary);
  opacity: 0.7;
}

.pace__foot {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}

.pace__row.is-behind .pace__forecast-text,
.pace__row.is-behind .pace__perday {
  color: var(--el-color-warning-dark-2);
}

.pace__done {
  color: var(--el-color-success);
}

.pace__note {
  margin-top: 8px;
  font-size: 11px;
  color: var(--el-text-color-placeholder);
}
</style>

<style scoped lang="scss">
/* ------------------------------------------------------------------ */
/* 九期 Phase 3：节奏条 LiquidGlass 令牌（classic 老版零污染）          */
/* ------------------------------------------------------------------ */
html[data-ui-edition='liquid'] .pace {
  padding: 12px 0 0;
  background: transparent;
  border: 0;
  border-top: 1px solid var(--line);
  border-radius: 0;
}

html[data-ui-edition='liquid'] .pace__title {
  font-size: 15px;
  font-weight: 600;
  color: var(--tx);
}

html[data-ui-edition='liquid'] .pace__asof,
html[data-ui-edition='liquid'] .pace__foot,
html[data-ui-edition='liquid'] .pace__note {
  color: var(--tx3);
}

html[data-ui-edition='liquid'] .pace__row {
  border-top-color: var(--line);
}

html[data-ui-edition='liquid'] .pace__name {
  color: var(--tx2);
}

html[data-ui-edition='liquid'] .pace__rate {
  color: var(--tx);
  font-variant-numeric: tabular-nums;
  font-feature-settings: 'tnum' 1;
}

html[data-ui-edition='liquid'] .pace__track {
  background: var(--trk);
  border-radius: 999px;
}

html[data-ui-edition='liquid'] .pace__fill {
  background: var(--cap-paid);
}

html[data-ui-edition='liquid'] .pace__row.is-behind .pace__fill {
  background: var(--warn);
}

/* 推算段：浅色虚线段，暗示「不是实绩」 */
html[data-ui-edition='liquid'] .pace__forecast {
  background: var(--ink-ctl-s2);
  opacity: 1;
}

html[data-ui-edition='liquid'] .pace__mark {
  background: var(--ink-ctl);
  opacity: 1;
}

html[data-ui-edition='liquid'] .pace__row.is-behind .pace__rate,
html[data-ui-edition='liquid'] .pace__row.is-behind .pace__forecast-text,
html[data-ui-edition='liquid'] .pace__row.is-behind .pace__perday {
  color: var(--warn);
}

html[data-ui-edition='liquid'] .pace__done {
  color: var(--ok);
}
</style>
