<template>
  <ContentWrap>
    <div class="mb-12px flex flex-wrap items-center gap-8px">
      <el-date-picker
        v-model="year"
        type="year"
        value-format="YYYY"
        placeholder="选择年度"
        class="!w-150px"
      />
      <el-button type="primary" :loading="loading" @click="getData">
        <Icon icon="ep:search" class="mr-5px" /> 生成总结
      </el-button>
      <el-button :disabled="!summary" @click="copyReport">复制总结</el-button>
    </div>

    <template v-if="summary">
      <div class="metrics">
        <div class="metric">
          <div class="metric__label">签约</div>
          <div class="metric__value">{{ summary.contractCount }} 份</div>
          <div class="metric__hint">{{ formatAmount(summary.contractAmount, '') }}</div>
        </div>
        <div class="metric">
          <div class="metric__label">回款</div>
          <div class="metric__value">{{ formatAmount(summary.receivedAmount, '') }}</div>
        </div>
        <div class="metric">
          <div class="metric__label">新增渠道</div>
          <div class="metric__value">{{ summary.newChannelCount }} 个</div>
        </div>
        <div class="metric">
          <div class="metric__label">追回欠款</div>
          <div class="metric__value">{{ formatAmount(summary.recoveredDebtAmount, '') }}</div>
        </div>
        <div class="metric">
          <div class="metric__label">风险项</div>
          <div class="metric__value">
            未签 {{ summary.unsignedCount }} / 未收 {{ summary.signedNotReceivedCount }}
          </div>
          <div class="metric__hint"
            >当前电信欠款 {{ formatAmount(summary.outstandingAmount, '') }}</div
          >
        </div>
      </div>
      <el-card shadow="never" class="mt-12px">
        <pre class="report-text">{{ summary.reportText }}</pre>
      </el-card>
    </template>
    <el-empty v-else description="选择年度后生成年终总结" :image-size="80" />
  </ContentWrap>
</template>

<script setup lang="ts">
import { YearSummary, YearSummaryApi } from '@/api/channel/yearsummary'
import { formatAmount } from '../components/useChannelFormat'

defineOptions({ name: 'ChannelYearSummary' })

const message = useMessage()
const loading = ref(false)
const year = ref<string>(String(new Date().getFullYear()))
const summary = ref<YearSummary>()

const getData = async () => {
  if (!year.value) {
    message.warning('请选择年度')
    return
  }
  loading.value = true
  try {
    summary.value = await YearSummaryApi.get(Number(year.value))
  } finally {
    loading.value = false
  }
}

const copyReport = async () => {
  if (!summary.value?.reportText) return
  try {
    await navigator.clipboard.writeText(summary.value.reportText)
    message.success('已复制总结')
  } catch {
    message.warning('复制失败，请手动选择文字复制')
  }
}
</script>

<style scoped>
.metrics {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}
.metric {
  min-width: 150px;
  flex: 1;
  padding: 12px 16px;
  border-radius: 8px;
  background: var(--el-fill-color-light);
}
.metric__label {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
.metric__value {
  margin-top: 6px;
  font-size: 18px;
  font-weight: 600;
}
.metric__hint {
  margin-top: 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.report-text {
  margin: 0;
  white-space: pre-wrap;
  font-family: inherit;
  line-height: 1.8;
}
</style>
