<template>
  <ContentWrap>
    <el-form :inline="true" label-width="60px" @submit.prevent>
      <el-form-item label="商机">
        <OpportunitySelect v-model="opportunityId" class="!w-320px" />
      </el-form-item>
      <el-form-item>
        <el-button
          type="primary"
          :loading="loading"
          @click="load"
          v-hasPermi="['channel:debt:query']"
        >
          <Icon icon="ep:magic-stick" class="mr-5px" /> 计算建议
        </el-button>
      </el-form-item>
    </el-form>
  </ContentWrap>

  <ContentWrap v-if="advice">
    <el-descriptions :column="3" border>
      <el-descriptions-item label="商机">{{ advice.opportunityName || '—' }}</el-descriptions-item>
      <el-descriptions-item label="渠道">{{ advice.channelName || '未指定' }}</el-descriptions-item>
      <el-descriptions-item label="历史样本">{{ advice.sampleCount ?? 0 }} 个</el-descriptions-item>
      <el-descriptions-item label="成本价">{{
        formatMoneyExact(advice.costPrice)
      }}</el-descriptions-item>
      <el-descriptions-item label="约定价">{{
        formatMoneyExact(advice.agreedPrice)
      }}</el-descriptions-item>
      <el-descriptions-item label="平均压价幅度">{{
        percent(advice.avgCutRate)
      }}</el-descriptions-item>
      <el-descriptions-item label="建议报价">
        <span class="text-16px font-600 text-[var(--el-color-primary)]">{{
          formatMoneyExact(advice.suggestedPrice)
        }}</span>
      </el-descriptions-item>
      <el-descriptions-item label="建议区间">
        {{ formatMoneyExact(advice.suggestedLow) }} ~ {{ formatMoneyExact(advice.suggestedHigh) }}
      </el-descriptions-item>
      <el-descriptions-item label="说明">{{ advice.notes || '—' }}</el-descriptions-item>
    </el-descriptions>
  </ContentWrap>
</template>

<script setup lang="ts">
import { QuoteAdvice, QuoteAdviceApi } from '@/api/channel/quoteadvice'
import OpportunitySelect from '../components/OpportunitySelect.vue'
import { formatMoneyExact } from '../components/useChannelFormat'

defineOptions({ name: 'ChannelQuoteAdvice' })

const message = useMessage()
const loading = ref(false)
const opportunityId = ref<number>()
const advice = ref<QuoteAdvice>()

const percent = (value?: number | null) =>
  value === undefined || value === null ? '—' : (value * 100).toFixed(1) + '%'

const load = async () => {
  if (!opportunityId.value) {
    message.warning('请先选择商机')
    return
  }
  loading.value = true
  try {
    advice.value = await QuoteAdviceApi.opportunity(opportunityId.value)
  } finally {
    loading.value = false
  }
}
</script>
