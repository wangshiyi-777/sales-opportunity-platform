<template>
  <!--
    E-82：承诺兑现率小卡。
    渠道嘴上催出来的每一句「下周还」都算一次承诺；这张卡看近 8 周兑现率怎么走，
    以及本周又新压了几条还没兑现的。走势往下 + 新承诺堆着，就是该收紧催收口径的时候。
  -->
  <section class="promise">
    <div class="promise__head">
      <span class="promise__title">承诺兑现率</span>
      <span class="promise__hint">近 8 周按承诺到期周统计</span>
      <el-button link type="primary" size="small" @click="emit('go')">看欠款明细</el-button>
    </div>
    <div v-if="weeks.every((item) => item.total === 0)" class="promise__empty">近 8 周还没有到期的还款承诺</div>
    <template v-else>
      <div class="promise__body">
        <svg class="promise__spark" viewBox="0 0 160 44" preserveAspectRatio="none" role="img" aria-label="近 8 周承诺兑现率走势">
          <polyline :points="points" fill="none" stroke="var(--el-color-success)" stroke-width="2" stroke-linejoin="round" />
          <circle :cx="lastPoint.x" :cy="lastPoint.y" r="2.5" fill="var(--el-color-success)" />
        </svg>
        <div class="promise__nums">
          <div>
            <b class="promise__rate">{{ rateText(weeks[weeks.length - 1]) }}</b>
            <span class="promise__label">本周兑现率</span>
          </div>
          <div>
            <b class="promise__open">{{ openThisWeek }} 条</b>
            <span class="promise__label">本周新承诺还没兑现</span>
          </div>
        </div>
      </div>
      <div class="promise__foot">
        <span v-if="worst" class="promise__worst">最差的是 {{ worst.channelName || '未指定渠道' }}：{{ Math.round(Number(worst.onTimeRate) * 100) }}%</span>
        <span v-else class="promise__muted">各家兑现情况差不多</span>
      </div>
    </template>
  </section>
</template>

<script setup lang="ts">
import type { DebtPromise, DebtPromiseStats } from '@/api/channel/debtpromise'

defineOptions({ name: 'DashPromiseTrend' })

const props = defineProps<{
  /** 全部/当前可达的承诺（含已兑现与未兑现） */
  promises: DebtPromise[]
  /** 各渠道兑现统计（用于找最差一家） */
  stats: DebtPromiseStats[]
}>()

const emit = defineEmits<{ (e: 'go'): void }>()

/** 本周一（周一为一周起点，与周报同口径） */
const weekStart = (date: Date) => {
  const copy = new Date(date.getFullYear(), date.getMonth(), date.getDate())
  const day = (copy.getDay() + 6) % 7
  copy.setDate(copy.getDate() - day)
  return copy
}
const fmt = (date: Date) => `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`

/** 近 8 周：每条承诺按「承诺到期日」归周，算该周兑现比例（只有到期的才计入分母） */
const weeks = computed(() => {
  const today = new Date()
  const buckets: { key: string; label: string; fulfilled: number; total: number }[] = []
  for (let i = 7; i >= 0; i -= 1) {
    const start = weekStart(today)
    start.setDate(start.getDate() - i * 7)
    buckets.push({ key: fmt(start), label: `${start.getMonth() + 1}/${start.getDate()}`, fulfilled: 0, total: 0 })
  }
  const map = new Map(buckets.map((bucket) => [bucket.key, bucket]))
  for (const promise of props.promises) {
    if (!promise.promisedDate) continue
    const bucket = map.get(fmt(weekStart(new Date(promise.promisedDate))))
    if (!bucket) continue
    bucket.total += 1
    if (promise.status === 'fulfilled' || promise.displayStatus === '已兑现') bucket.fulfilled += 1
  }
  return buckets
})

const points = computed(() => {
  const width = 160
  const height = 44
  const step = weeks.value.length > 1 ? width / (weeks.value.length - 1) : width
  return weeks.value
    .map((week, index) => {
      // 没有到期承诺的周连到前一周比例，免得线掉到 0 造成误读
      const rate = week.total ? week.fulfilled / week.total : null
      const value = rate == null ? null : rate
      const y = value == null ? height / 2 : height - value * (height - 4) - 2
      return `${index * step},${y}`
    })
    .join(' ')
})

const lastPoint = computed(() => {
  const width = 160
  const height = 44
  const weeks01 = weeks.value
  const last = weeks01[weeks01.length - 1]
  const rate = last.total ? last.fulfilled / last.total : 0
  return { x: width, y: height - rate * (height - 4) - 2 }
})

const rateText = (week: { fulfilled: number; total: number }) => {
  if (!week.total) return '—'
  return `${Math.round((week.fulfilled / week.total) * 100)}%`
}

/** 本周内新做出的、还没兑现的承诺条数 */
const openThisWeek = computed(() => {
  const start = fmt(weekStart(new Date()))
  return props.promises.filter(
    (promise) =>
      promise.madeDate === start &&
      (promise.status === 'open' || promise.status === 'partial' || promise.status === 'broken')
  ).length
})

const worst = computed(() =>
  props.stats
    .filter((item) => item.onTimeRate != null && item.dueCount > 0)
    .sort((a, b) => Number(a.onTimeRate) - Number(b.onTimeRate))[0]
)
</script>

<style scoped lang="scss">
.promise {
  margin-bottom: 12px;
  padding: 10px 12px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: var(--el-bg-color);
}

.promise__head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 4px;
}

.promise__title {
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.promise__hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.promise__empty {
  font-size: 12px;
  color: var(--el-text-color-placeholder);
}

.promise__body {
  display: flex;
  align-items: center;
  gap: 16px;
}

.promise__spark {
  flex: 1;
  max-width: 240px;
  height: 44px;
}

.promise__nums {
  display: flex;
  gap: 24px;
}

.promise__nums > div {
  display: flex;
  flex-direction: column;
}

.promise__rate {
  font-size: 18px;
  color: var(--el-color-success);
  font-variant-numeric: tabular-nums;
}

.promise__open {
  font-size: 18px;
  color: var(--el-color-warning-dark-2);
  font-variant-numeric: tabular-nums;
}

.promise__label {
  font-size: 11px;
  color: var(--el-text-color-secondary);
}

.promise__foot {
  margin-top: 4px;
  font-size: 12px;
}

.promise__worst {
  color: var(--el-color-danger);
}

.promise__muted {
  color: var(--el-text-color-placeholder);
}
</style>
