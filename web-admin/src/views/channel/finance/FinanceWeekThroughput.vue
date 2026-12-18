<template>
  <!--
    E-85：财务「本周处理量」。
    这不是考核表，而是让财务自己知道这周的节奏：开了几张票、核了几笔账、每件平均等了多久；
    旁边给上周同口径对比，涨了跌了一眼看出。只看能处理指令的人给看。
  -->
  <div v-if="data" class="through">
    <div class="through__head">
      <span class="through__title">本周处理量</span>
      <span class="through__hint">{{ data.weekStart }} 起算 · 对比上周</span>
    </div>
    <div class="through__grid">
      <div v-for="item in cells" :key="item.key" class="through__cell">
        <span class="through__label">{{ item.label }}</span>
        <b class="through__value">{{ item.value }}</b>
        <span class="through__delta" :class="item.tone">{{ item.text }}</span>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { FinanceInstructionApi } from '@/api/channel/financeinstruction'

defineOptions({ name: 'FinanceWeekThroughput' })

interface Bucket {
  invoiceCount: number
  receiptCount: number
  avgHours: number
}

const data = ref<{ weekStart: string; current: Bucket; previous: Bucket } | null>(null)

const load = async () => {
  data.value = (await FinanceInstructionApi.weeklyThroughput().catch(() => null)) as {
    weekStart: string
    current: Bucket
    previous: Bucket
  } | null
}

/** 差值文案：件数给绝对差，小时数给「快了 / 慢了」 */
const diffCount = (cur: number, last: number) => {
  const diff = cur - last
  if (diff === 0) return { text: '与上周持平', tone: 'is-mute' }
  return {
    text: diff > 0 ? `比上周多 ${diff}` : `比上周少 ${Math.abs(diff)}`,
    tone: diff > 0 ? 'is-up' : 'is-down'
  }
}

const cells = computed(() => {
  if (!data.value) return []
  const { current, previous } = data.value
  const inv = diffCount(current.invoiceCount, previous.invoiceCount)
  const rcv = diffCount(current.receiptCount, previous.receiptCount)
  const hourDiff = Number((current.avgHours - previous.avgHours).toFixed(1))
  return [
    { key: 'invoice', label: '开了几张票', value: `${current.invoiceCount} 张`, ...inv },
    { key: 'receipt', label: '核了几笔账', value: `${current.receiptCount} 笔`, ...rcv },
    {
      key: 'hours',
      label: '每件平均等',
      value: `${current.avgHours} 小时`,
      text:
        hourDiff === 0
          ? '与上周持平'
          : hourDiff < 0
            ? `比上周快 ${Math.abs(hourDiff)} 小时`
            : `比上周慢 ${hourDiff} 小时`,
      tone: hourDiff === 0 ? 'is-mute' : hourDiff < 0 ? 'is-up' : 'is-down'
    }
  ]
})

onMounted(load)
defineExpose({ reload: load })
</script>

<style scoped lang="scss">
.through {
  margin-bottom: 12px;
  padding: 10px 12px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: var(--el-bg-color);
}

.through__head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin-bottom: 6px;
}

.through__title {
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.through__hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.through__grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(140px, 1fr));
  gap: 10px;
}

.through__cell {
  display: flex;
  flex-direction: column;
  gap: 1px;
  padding: 8px 10px;
  background: var(--el-fill-color-blank);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
}

.through__label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.through__value {
  font-size: 16px;
  color: var(--el-text-color-primary);
  font-variant-numeric: tabular-nums;
}

.through__delta {
  font-size: 11px;
}

.is-up {
  color: var(--el-color-success);
}

.is-down {
  color: var(--el-color-danger);
}

.is-mute {
  color: var(--el-text-color-placeholder);
}
</style>
