<template>
  <ContentWrap>
    <div class="mb-8px flex items-center justify-between">
      <span class="text-13px text-[var(--el-text-color-secondary)]"
        >健康度由平均压价、当前欠款、承诺兑现率、回款周期加权合成，按日留存快照，下降超过阈值标记预警。</span
      >
      <el-button
        type="primary"
        plain
        :loading="loading"
        @click="getList"
        v-hasPermi="['channel:debt:query']"
      >
        <Icon icon="ep:refresh" class="mr-5px" /> 刷新
      </el-button>
    </div>
    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table v-else v-loading="loading" :data="list" stripe :show-overflow-tooltip="true">
      <el-table-column label="渠道" prop="channelName" min-width="160" />
      <el-table-column label="健康分" align="center" width="110">
        <template #default="{ row }">
          <span class="font-600">{{ row.score }}</span>
        </template>
      </el-table-column>
      <el-table-column label="等级" align="center" width="100">
        <template #default="{ row }">
          <el-tag :type="partyHealthLevel(row.level).type">{{
            partyHealthLevel(row.level).label
          }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="趋势" align="center" width="120">
        <template #default="{ row }">
          <span
            v-if="row.trend === null || row.trend === undefined"
            class="text-[var(--el-text-color-secondary)]"
            >-</span
          >
          <span v-else-if="row.trend > 0" class="text-[var(--el-color-success)]"
            >↑ {{ row.trend }}</span
          >
          <span v-else-if="row.trend < 0" class="text-[var(--el-color-danger)]"
            >↓ {{ row.trend }}</span
          >
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column label="预警" align="center" width="90">
        <template #default="{ row }">
          <el-tag v-if="row.warn" type="danger" size="small">预警</el-tag>
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column label="当前欠款" align="right" min-width="130">
        <template #default="{ row }">{{ formatAmount(row.currentDebt) }}</template>
      </el-table-column>
      <el-table-column label="平均压价" align="right" width="110">
        <template #default="{ row }">{{ percent(row.avgPriceCut) }}</template>
      </el-table-column>
      <el-table-column label="承诺兑现率" align="right" width="120">
        <template #default="{ row }">{{ percent(row.promiseFulfillRate) }}</template>
      </el-table-column>
      <el-table-column label="回款周期(天)" align="right" width="120">
        <template #default="{ row }">{{ row.avgCollectionDays ?? '-' }}</template>
      </el-table-column>
      <template #empty>
        <el-empty description="暂无渠道健康度数据" :image-size="80" />
      </template>
    </el-table>
  </ContentWrap>
</template>

<script setup lang="ts">
import { PartyHealth, PartyHealthApi, partyHealthLevel } from '@/api/channel/partyhealth'
import { formatAmount } from '../components/useChannelFormat'

defineOptions({ name: 'ChannelPartyHealth' })

const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<PartyHealth[]>([])

const percent = (value?: number | null) =>
  value === undefined || value === null ? '-' : (value * 100).toFixed(1) + '%'

const getList = async () => {
  loading.value = true
  try {
    list.value = await PartyHealthApi.list()
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

onMounted(getList)
</script>
