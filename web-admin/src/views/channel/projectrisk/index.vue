<template>
  <ContentWrap>
    <el-form :inline="true" label-width="80px" @submit.prevent>
      <el-form-item label="显示条数">
        <el-input-number v-model="topN" :min="1" :max="50" />
      </el-form-item>
      <el-form-item>
        <el-button
          type="primary"
          :loading="loading"
          @click="getList"
          v-hasPermi="['channel:debt:query']"
        >
          <Icon icon="ep:warning" class="mr-5px" /> 刷新风险榜
        </el-button>
      </el-form-item>
    </el-form>
  </ContentWrap>

  <ContentWrap>
    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table v-else v-loading="loading" :data="list" stripe :show-overflow-tooltip="true">
      <el-table-column label="排名" type="index" width="70" align="center" />
      <el-table-column label="项目" prop="opportunityName" min-width="200" />
      <el-table-column label="阶段" prop="stage" width="110" />
      <el-table-column label="渠道" min-width="140">
        <template #default="{ row }">{{ row.channelName || '未指定' }}</template>
      </el-table-column>
      <el-table-column label="风险分" align="center" width="100">
        <template #default="{ row }">
          <span class="font-600">{{ row.score }}</span>
        </template>
      </el-table-column>
      <el-table-column label="等级" align="center" width="80">
        <template #default="{ row }">
          <el-tag :type="projectRiskLevel(row.level).type">{{
            projectRiskLevel(row.level).label
          }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="停留天数" align="right" width="110">
        <template #default="{ row }">{{ row.staleDays ?? '-' }}</template>
      </el-table-column>
      <el-table-column label="欠款" align="right" min-width="130">
        <template #default="{ row }">{{ formatAmount(row.owed) }}</template>
      </el-table-column>
      <el-table-column label="承诺兑现率" align="right" width="120">
        <template #default="{ row }">{{ percent(row.promiseFulfillRate) }}</template>
      </el-table-column>
      <el-table-column label="风险原因" prop="reason" min-width="220" />
      <template #empty>
        <el-empty description="暂无风险项目" :image-size="80" />
      </template>
    </el-table>
  </ContentWrap>
</template>

<script setup lang="ts">
import { ProjectRisk, ProjectRiskApi, projectRiskLevel } from '@/api/channel/projectrisk'
import { formatAmount } from '../components/useChannelFormat'

defineOptions({ name: 'ChannelProjectRisk' })

const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const topN = ref(10)
const list = ref<ProjectRisk[]>([])

const percent = (value?: number | null) =>
  value === undefined || value === null ? '-' : (value * 100).toFixed(1) + '%'

const getList = async () => {
  loading.value = true
  try {
    list.value = await ProjectRiskApi.list(topN.value)
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

onMounted(getList)
</script>
