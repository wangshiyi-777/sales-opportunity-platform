<template>
  <ContentWrap>
    <el-form :inline="true" label-width="60px" @submit.prevent>
      <el-form-item label="渠道">
        <ChannelPartySelect v-model="channelPartyId" class="!w-320px" />
      </el-form-item>
      <el-form-item>
        <el-button
          type="primary"
          :loading="loading"
          @click="load"
          v-hasPermi="['channel:debt:query']"
        >
          <Icon icon="ep:scale-to-original" class="mr-5px" /> 开始校准
        </el-button>
      </el-form-item>
    </el-form>
  </ContentWrap>

  <ContentWrap v-if="result">
    <el-descriptions :column="4" border class="mb-12px">
      <el-descriptions-item label="渠道">{{ result.channelName || '未指定' }}</el-descriptions-item>
      <el-descriptions-item label="项目数">{{ result.sampleCount }}</el-descriptions-item>
      <el-descriptions-item label="报价成本合计">{{
        formatMoneyExact(result.totalQuoted)
      }}</el-descriptions-item>
      <el-descriptions-item label="实际成本合计">{{
        formatMoneyExact(result.totalActual)
      }}</el-descriptions-item>
      <el-descriptions-item label="平均偏差率" :span="4">
        <el-tag :type="deviationTag(result.avgDeviationRate)">{{
          percent(result.avgDeviationRate)
        }}</el-tag>
      </el-descriptions-item>
    </el-descriptions>
    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table v-else v-loading="loading" :data="result.items" stripe>
      <el-table-column label="项目" prop="opportunityName" min-width="200" />
      <el-table-column label="报价成本" align="right" min-width="130">
        <template #default="{ row }">{{ formatMoneyExact(row.quotedCost) }}</template>
      </el-table-column>
      <el-table-column label="来源" width="110">
        <template #default="{ row }">{{
          row.quotedCostSource === 'quote'
            ? '确认报价'
            : row.quotedCostSource === 'opportunity'
              ? '商机填写'
              : '—'
        }}</template>
      </el-table-column>
      <el-table-column label="实际成本" align="right" min-width="130">
        <template #default="{ row }">{{ formatMoneyExact(row.actualCost) }}</template>
      </el-table-column>
      <el-table-column label="偏差" align="right" min-width="130">
        <template #default="{ row }">
          <span :class="row.deviation > 0 ? 'text-[var(--el-color-danger)]' : ''">{{
            formatMoneyExact(row.deviation)
          }}</span>
        </template>
      </el-table-column>
      <el-table-column label="偏差率" align="right" width="110">
        <template #default="{ row }">{{ percent(row.deviationRate) }}</template>
      </el-table-column>
      <template #empty>
        <el-empty description="该渠道暂无可校准的项目" :image-size="80" />
      </template>
    </el-table>
  </ContentWrap>
</template>

<script setup lang="ts">
import { CostCalibration, CostCalibrationApi } from '@/api/channel/costcalibration'
import ChannelPartySelect from '../debt/PartySelect.vue'
import { formatMoneyExact } from '../components/useChannelFormat'

defineOptions({ name: 'ChannelCostCalibration' })

const message = useMessage()
const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const channelPartyId = ref<number | null>(null)
const result = ref<CostCalibration>()

const percent = (value?: number | null) =>
  value === undefined || value === null ? '—' : (value * 100).toFixed(1) + '%'
const deviationTag = (value?: number | null) =>
  value === undefined || value === null ? 'info' : value > 0 ? 'danger' : 'success'

const load = async () => {
  if (!channelPartyId.value) {
    message.warning('请先选择渠道')
    return
  }
  loading.value = true
  try {
    result.value = await CostCalibrationApi.get(channelPartyId.value)
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}
</script>
