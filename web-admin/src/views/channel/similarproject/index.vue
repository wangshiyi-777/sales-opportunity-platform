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
          <Icon icon="ep:search" class="mr-5px" /> 查找相似项目
        </el-button>
      </el-form-item>
    </el-form>
  </ContentWrap>

  <ContentWrap>
    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table v-else v-loading="loading" :data="list" stripe :show-overflow-tooltip="true">
      <el-table-column label="项目名称" prop="name" min-width="200" />
      <el-table-column label="阶段" prop="stage" width="120" />
      <el-table-column label="渠道" min-width="140">
        <template #default="{ row }">{{ row.channelName || '未指定' }}</template>
      </el-table-column>
      <el-table-column label="合同额" align="right" min-width="130">
        <template #default="{ row }">{{ formatMoneyExact(row.contractAmount) }}</template>
      </el-table-column>
      <el-table-column label="成本价" align="right" min-width="120">
        <template #default="{ row }">{{ formatMoneyExact(row.costPrice) }}</template>
      </el-table-column>
      <el-table-column label="约定价" align="right" min-width="120">
        <template #default="{ row }">{{ formatMoneyExact(row.agreedPrice) }}</template>
      </el-table-column>
      <el-table-column label="赢单/丢单时间" align="center" width="170">
        <template #default="{ row }">{{
          row.closedTime ? formatDateTime(row.closedTime) : '—'
        }}</template>
      </el-table-column>
      <el-table-column label="相似原因" prop="matchReason" min-width="160" />
      <template #empty>
        <el-empty :description="opportunityId ? '暂无相似项目' : '先在上方选一个商机，再看历史上做过的相似项目'" :image-size="80" />
      </template>
    </el-table>
  </ContentWrap>
</template>

<script setup lang="ts">
import { SimilarProject, SimilarProjectApi } from '@/api/channel/similarproject'
import OpportunitySelect from '../components/OpportunitySelect.vue'
import { formatDateTime, formatMoneyExact } from '../components/useChannelFormat'

defineOptions({ name: 'ChannelSimilarProject' })

const message = useMessage()
const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(false)
const opportunityId = ref<number>()
const list = ref<SimilarProject[]>([])

const load = async () => {
  if (!opportunityId.value) {
    message.warning('请先选择商机')
    return
  }
  loading.value = true
  try {
    list.value = await SimilarProjectApi.list(opportunityId.value)
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}
</script>
