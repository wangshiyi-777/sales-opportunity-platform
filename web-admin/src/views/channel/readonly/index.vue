<template>
  <ContentWrap v-loading="loading" v-hasPermi="['channel:debt:query']">
    <div class="mb-12px flex items-center justify-between">
      <div class="text-16px font-600">老板视图</div>
      <div class="text-13px text-[var(--el-text-color-secondary)]">
        截至 {{ summary?.asOfDate || '-' }} · 只读
      </div>
    </div>

    <el-row :gutter="16">
      <el-col :span="6">
        <el-card shadow="never" class="num-card">
          <div class="num-label">电信签了未跟我们签</div>
          <div class="num-value"
            >{{ summary?.unsignedCount ?? '-' }}<span class="num-unit">个</span></div
          >
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="never" class="num-card">
          <div class="num-label">签了未收</div>
          <div class="num-value"
            >{{ summary?.signedNotReceivedCount ?? '-' }}<span class="num-unit">个</span></div
          >
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="never" class="num-card">
          <div class="num-label">合同总额</div>
          <div class="num-value small">{{ formatAmount(summary?.contractAmount) }}</div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="never" class="num-card">
          <div class="num-label">已收 / 未收</div>
          <div class="num-value small">
            {{ formatAmount(summary?.receivedAmount) }} /
            {{ formatAmount(summary?.unreceivedAmount) }}
          </div>
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="16" class="mt-16px">
      <el-col :span="12">
        <el-card shadow="never" class="num-card debt">
          <div class="num-label">电信欠我们</div>
          <div class="num-value">{{ formatAmount(summary?.outstandingAmount) }}</div>
        </el-card>
      </el-col>
      <el-col :span="12">
        <el-card shadow="never" class="num-card">
          <div class="num-label">欠款合计 / 已还</div>
          <div class="num-value small">
            {{ formatAmount(summary?.owedAmount) }} / {{ formatAmount(summary?.repaidAmount) }}
          </div>
        </el-card>
      </el-col>
    </el-row>
  </ContentWrap>
</template>

<script setup lang="ts">
import { ReadonlyApi, ReadonlySummary } from '@/api/channel/readonly'
import { formatAmount } from '@/views/channel/components/useChannelFormat'

defineOptions({ name: 'ChannelReadonlyView' })

const loading = ref(false)
const summary = ref<ReadonlySummary>()

const getSummary = async () => {
  loading.value = true
  try {
    summary.value = await ReadonlyApi.summary()
  } finally {
    loading.value = false
  }
}

onMounted(getSummary)
</script>

<style scoped>
.num-card {
  text-align: center;
}
.num-card.debt {
  background: var(--el-color-danger-light-9);
}
.num-label {
  color: var(--el-text-color-secondary);
}
.num-value {
  margin-top: 8px;
  font-size: 28px;
  font-weight: 700;
  color: var(--el-color-primary);
}
.num-card.debt .num-value {
  color: var(--el-color-danger);
}
.num-value.small {
  font-size: 20px;
}
.num-unit {
  margin-left: 4px;
  font-size: 14px;
  font-weight: 400;
  color: var(--el-text-color-secondary);
}
</style>
