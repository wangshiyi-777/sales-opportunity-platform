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
      <ChannelPartySelect
        v-if="props.channelPartyId === undefined"
        v-model="channelPartyId"
        placeholder="渠道（可留空看全部）"
        class="!w-220px"
      />
      <el-button type="primary" :loading="loading" @click="getData">
        <Icon icon="ep:search" class="mr-5px" /> 生成报告
      </el-button>
      <el-button :disabled="!report" @click="copyReport">复制报告</el-button>
    </div>

    <template v-if="report">
      <div class="metrics">
        <div class="metric">
          <div class="metric__label">项目数</div>
          <div class="metric__value">{{ report.projectCount }}</div>
        </div>
        <div class="metric">
          <div class="metric__label">合同额</div>
          <div class="metric__value">{{ formatAmount(report.contractAmount, '') }}</div>
        </div>
        <div class="metric">
          <div class="metric__label">回款</div>
          <div class="metric__value">{{ formatAmount(report.receivedAmount, '') }}</div>
        </div>
        <div class="metric">
          <div class="metric__label">欠款</div>
          <div class="metric__value">{{ formatAmount(report.outstandingAmount, '') }}</div>
        </div>
        <div class="metric">
          <div class="metric__label">平均压价</div>
          <div class="metric__value">{{ percent(report.avgPriceCut) }}</div>
        </div>
        <div class="metric">
          <div class="metric__label">承诺兑现率</div>
          <div class="metric__value">{{ percent(report.promiseFulfillRate) }}</div>
        </div>
        <div class="metric">
          <div class="metric__label">触线次数</div>
          <div class="metric__value">{{ report.ruleBreachCount }}</div>
        </div>
      </div>
      <el-card shadow="never" class="mt-12px">
        <pre class="report-text">{{ report.reportText }}</pre>
      </el-card>
    </template>
    <el-empty v-else description="选择年度与渠道后生成报告" :image-size="80" />
  </ContentWrap>
</template>

<script setup lang="ts">
import { AnnualReview, AnnualReviewApi } from '@/api/channel/annualreview'
import ChannelPartySelect from '../debt/PartySelect.vue'
import { formatAmount } from '../components/useChannelFormat'

defineOptions({ name: 'ChannelAnnualReview' })

/** 从欠款页打开时传入当前渠道，隐藏渠道选择并直接生成 */
const props = defineProps<{ channelPartyId?: number | null }>()

const message = useMessage()
const loading = ref(false)
const year = ref<string>(String(new Date().getFullYear()))
const channelPartyId = ref<number | null>(props.channelPartyId ?? null)
const report = ref<AnnualReview>()

const percent = (value?: number | null) =>
  value === null || value === undefined ? '-' : (Number(value) * 100).toFixed(1) + '%'

const getData = async () => {
  if (!year.value) {
    message.warning('请选择年度')
    return
  }
  loading.value = true
  try {
    report.value = await AnnualReviewApi.report({
      year: Number(year.value),
      channelPartyId: channelPartyId.value ?? undefined
    })
  } finally {
    loading.value = false
  }
}

const copyReport = async () => {
  if (!report.value?.reportText) return
  try {
    await navigator.clipboard.writeText(report.value.reportText)
    message.success('已复制报告')
  } catch {
    message.warning('复制失败，请手动选择文字复制')
  }
}

onMounted(() => {
  if (props.channelPartyId !== undefined) getData()
})
</script>

<style scoped>
.metrics {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}
.metric {
  min-width: 140px;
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
.report-text {
  margin: 0;
  white-space: pre-wrap;
  font-family: inherit;
  line-height: 1.8;
}
</style>
