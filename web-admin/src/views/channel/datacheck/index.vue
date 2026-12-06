<template>
  <ContentWrap v-loading="loading">
    <div class="mb-12px text-13px text-[var(--el-text-color-secondary)]">
      让系统成为唯一数据来源：下面统计系统内已有的数据，并列出仍需补录的项目。补录完成后，
      日常查看与对账就不必再维护 Excel。
    </div>

    <el-row :gutter="12" class="mb-16px">
      <el-col :span="6" v-for="item in counters" :key="item.label">
        <el-card shadow="never">
          <div class="text-13px text-[var(--el-text-color-secondary)]">{{ item.label }}</div>
          <div class="mt-6px text-22px font-bold">{{ item.value }}</div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 只说一句总体结论：几项达标、几项要补，翻不翻表都心里有数 -->
    <div v-if="!firstLoading && summary" class="check-overall" :class="{ 'is-warn': pendingCount > 0 }">
      {{ overallText }}
    </div>

    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table v-else :data="summary?.checks ?? []" :stripe="true">
      <el-table-column label="自检项" prop="label" min-width="200" />
      <el-table-column label="数量" prop="count" width="100" align="right" />
      <el-table-column label="状态" width="110" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.level === 'ok'" type="success" size="small">已达标</el-tag>
          <el-tag v-else type="warning" size="small">需补录</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="建议" prop="hint" min-width="280" show-overflow-tooltip />
    </el-table>

    <div class="mt-12px flex items-center justify-between">
      <span class="text-13px text-[var(--el-text-color-secondary)]"
        >统计日期：{{ summary?.asOfDate || '-' }}</span
      >
      <el-button plain :loading="loading" @click="load">
        <Icon icon="ep:refresh" class="mr-5px" /> 重新自检
      </el-button>
    </div>
  </ContentWrap>
</template>

<script setup lang="ts">
import { DataCheckApi, DataCheckSummary } from '@/api/channel/datacheck'

defineOptions({ name: 'ChannelDataCheck' })

const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const summary = ref<DataCheckSummary | null>(null)

const counters = computed(() => [
  { label: '商机', value: summary.value?.opportunityCount ?? 0 },
  { label: '合同', value: summary.value?.contractCount ?? 0 },
  { label: '到账流水', value: summary.value?.receiptCount ?? 0 },
  { label: '还款承诺', value: summary.value?.promiseCount ?? 0 }
])

/** 还需补录的自检项数量；0 表示全部达标 */
const pendingCount = computed(() => (summary.value?.checks ?? []).filter((item) => item.level !== 'ok').length)
const okCount = computed(() => (summary.value?.checks ?? []).filter((item) => item.level === 'ok').length)
const overallText = computed(() => {
  const checks = summary.value?.checks ?? []
  if (!checks.length) return '还没有可自检的数据'
  return pendingCount.value === 0
    ? `自检 ${checks.length} 项全部达标，系统里已有的是完整的一份。`
    : `自检 ${checks.length} 项：${okCount.value} 项达标、${pendingCount.value} 项还需补录（见下表）。`
})

const load = async () => {
  loading.value = true
  try {
    summary.value = await DataCheckApi.summary()
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

onMounted(load)
</script>

<style lang="scss" scoped>
.check-overall {
  margin-bottom: 10px;
  font-size: 13px;
  color: var(--el-text-color-regular);
}

.check-overall.is-warn {
  color: var(--el-color-warning-dark-2);
}
</style>
