<template>
  <ContentWrap>
    <div class="mb-8px flex flex-wrap items-center gap-8px">
      <el-date-picker
        v-model="month"
        type="month"
        value-format="YYYY-MM"
        placeholder="选择月份"
        class="!w-240px"
        :clearable="false"
        @change="load"
      />
      <el-button plain :loading="loading" @click="load">查看</el-button>
      <el-button
        type="primary"
        :loading="saving"
        v-hasPermi="['channel:debt:create']"
        @click="generate"
      >
        生成并保存复盘
      </el-button>
      <el-button plain :disabled="!review?.content" @click="copy(review?.content || '')">
        <Icon icon="ep:document-copy" class="mr-5px" /> 复制文字版
      </el-button>
      <el-tag v-if="review" size="small" :type="review.saved ? 'success' : 'info'" effect="plain">
        {{ review.saved ? '已保存' : '实时计算（未保存）' }}
      </el-tag>
    </div>

    <div v-loading="loading">
      <el-row :gutter="12" class="mb-12px">
        <el-col :span="6">
          <el-card shadow="never">
            <div class="stat-label">本月签约</div>
            <div class="stat-value">{{ review?.signedCount ?? 0 }} 份</div>
            <div class="stat-sub">{{ formatWan(review?.signedAmount) }}</div>
          </el-card>
        </el-col>
        <el-col :span="6">
          <el-card shadow="never">
            <div class="stat-label">本月回款</div>
            <div class="stat-value">{{ formatWan(review?.receivedAmount) }}</div>
            <div class="stat-sub">电信还款 {{ formatWan(review?.repaymentAmount) }}</div>
          </el-card>
        </el-col>
        <el-col :span="6">
          <el-card shadow="never">
            <div class="stat-label">当前欠款</div>
            <div class="stat-value">{{ formatWan(review?.debtCurrent) }}</div>
            <div class="stat-sub" :class="changeClass">
              <template v-if="review?.debtChange != null">
                较上次复盘 {{ review.debtChange >= 0 ? '+' : ''
                }}{{ formatWan(review.debtChange) }}
              </template>
              <template v-else>暂无对比</template>
            </div>
          </el-card>
        </el-col>
        <el-col :span="6">
          <el-card shadow="never">
            <div class="stat-label">风险要点</div>
            <div class="stat-value">{{ review?.risks?.length ?? 0 }} 条</div>
            <div class="stat-sub">见下方明细</div>
          </el-card>
        </el-col>
      </el-row>

      <el-card shadow="never" class="mb-12px">
        <template #header><b>风险</b></template>
        <ul class="risk-list">
          <li v-for="(risk, index) in review?.risks || []" :key="index">{{ tidyAmounts(risk) }}</li>
          <!-- 一条风险都没有时给一句明确的话：空白区域会被当成「没加载出来」 -->
          <li v-if="!review?.risks?.length" class="risk-empty">这个月没有需要单独说的风险。</li>
        </ul>
      </el-card>

      <el-card shadow="never">
        <template #header><b>复盘正文</b></template>
        <div class="review-content">{{
          tidyAmounts(review?.content) || '暂无内容，点击「生成并保存复盘」'
        }}</div>
      </el-card>
    </div>
  </ContentWrap>
</template>

<script setup lang="ts">
import { MonthlyReview, MonthlyReviewApi } from '@/api/channel/monthlyreview'
import { copyPlainText, formatWan } from '../components/useChannelFormat'
import { tidyAmounts } from '../components/useMoneyText'

defineOptions({ name: 'ChannelMonthlyReview' })

const message = useMessage()
const loading = ref(false)
const saving = ref(false)
const review = ref<MonthlyReview>()

const currentMonth = () => {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`
}
const month = ref(currentMonth())

const changeClass = computed(() => {
  if (review.value?.debtChange == null) return ''
  return review.value.debtChange > 0 ? 'text-red-500' : 'text-green-600'
})

const load = async () => {
  if (!month.value) return
  loading.value = true
  try {
    review.value = await MonthlyReviewApi.get(month.value)
  } finally {
    loading.value = false
  }
}

const generate = async () => {
  saving.value = true
  try {
    review.value = await MonthlyReviewApi.generate(month.value)
    message.success('已生成并保存')
  } finally {
    saving.value = false
  }
}

const copy = async (content: string) => {
  if (!content) return
  const ok = await copyPlainText(content)
  if (ok) message.success('已复制')
  else message.warning('复制失败，请手动选择文本')
}

onMounted(load)
</script>

<style scoped>
.stat-label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.stat-value {
  margin-top: 4px;
  font-size: 20px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}
.stat-sub {
  margin-top: 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.risk-list {
  margin: 0;
  padding-left: 18px;
  line-height: 1.9;
}
.review-content {
  font-size: 14px;
  line-height: 1.8;
  white-space: pre-wrap;
}
</style>

<style lang="scss" scoped>
.risk-empty {
  color: var(--el-text-color-secondary);
}
</style>
