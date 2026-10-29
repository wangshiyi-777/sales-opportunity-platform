<template>
  <ContentWrap>
    <el-tabs v-model="type" @tab-change="load">
      <el-tab-pane label="渠道" name="channel" />
      <el-tab-pane label="客户" name="customer" />
      <el-tab-pane label="回款通道" name="collection" />
      <el-tab-pane label="全部" name="all" />
    </el-tabs>

    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table v-else v-loading="loading" :data="list" stripe @row-click="openDetail">
      <el-table-column label="名称" min-width="200">
        <template #default="{ row }">
          <el-button link type="primary">{{ row.name }}</el-button>
          <el-tag v-if="row.aliasCount" size="small" type="info" class="ml-5px"
            >别名 {{ row.aliasCount }}</el-tag
          >
        </template>
      </el-table-column>
      <el-table-column label="项目数" align="center" width="180">
        <template #default="{ row }">
          <span v-if="row.projectCount === null || row.projectCount === undefined" class="pv-muted"
            >—</span
          >
          <template v-else
            >在谈 {{ row.projectCount ?? 0 }} / 赢单 {{ row.wonCount ?? 0 }} / 丢单
            {{ row.lostCount ?? 0 }}</template
          >
        </template>
      </el-table-column>
      <el-table-column label="合同额 / 已收" align="right" width="200">
        <template #default="{ row }">
          {{ formatWan(row.contractAmount) }} / {{ formatWan(row.received) }}
        </template>
      </el-table-column>
      <el-table-column label="还欠" align="right" width="120">
        <template #default="{ row }">
          <span v-if="row.owed === null || row.owed === undefined" class="pv-muted">—</span>
          <span v-else :class="Number(row.owed) > 0 ? 'pv-danger' : ''">{{
            formatWan(row.owed)
          }}</span>
        </template>
      </el-table-column>
      <el-table-column label="承诺兑现率" align="right" width="120">
        <template #default="{ row }">
          <span
            v-if="row.promiseFulfillRate === null || row.promiseFulfillRate === undefined"
            class="pv-muted"
            >—</span
          >
          <span v-else>{{ (Number(row.promiseFulfillRate) * 100).toFixed(0) }}%</span>
        </template>
      </el-table-column>
      <el-table-column label="最近联系" align="center" width="120">
        <template #default="{ row }">
          <span v-if="row.lastContactDate">{{ row.lastContactDate }}</span>
          <span v-else class="pv-muted">—</span>
        </template>
      </el-table-column>
      <el-table-column label="主要联系人" min-width="160">
        <template #default="{ row }">
          <span v-if="row.mainContactName"
            >{{ row.mainContactName }} {{ row.mainContactPhone }}</span
          >
          <span v-else class="pv-muted">—</span>
        </template>
      </el-table-column>
    </el-table>
  </ContentWrap>

  <PartyDetailDrawer ref="detailRef" @changed="load" @opportunity="openOpportunity" />
  <OpportunityDetailDrawer ref="opportunityRef" @changed="load" />
</template>

<script setup lang="ts">
import { PartyOverviewApi, type PartyOverview } from '@/api/channel/partyoverview'
import { formatWan } from '../components/useChannelFormat'
import PartyDetailDrawer from './PartyDetailDrawer.vue'
import OpportunityDetailDrawer from '../opportunity/OpportunityDetailDrawer.vue'
import { CHANNEL_DATA_CHANGED } from '../components/agent/useAgentContext'

defineOptions({ name: 'ChannelPartyOverview' })

const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<PartyOverview[]>([])
const type = ref('channel')
const detailRef = ref()
const opportunityRef = ref()

const load = async () => {
  loading.value = true
  try {
    list.value = (await PartyOverviewApi.overview(type.value)) ?? []
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}
const openDetail = (row: PartyOverview) => detailRef.value?.open(row)
const openOpportunity = (opportunity: any) => opportunityRef.value?.open(opportunity)

const refreshOnChange = () => load()
onMounted(async () => {
  await load()
  window.addEventListener(CHANNEL_DATA_CHANGED, refreshOnChange)
})
onUnmounted(() => window.removeEventListener(CHANNEL_DATA_CHANGED, refreshOnChange))
</script>

<style lang="scss" scoped>
.pv-muted {
  color: var(--el-text-color-placeholder);
}

.pv-danger {
  color: var(--el-color-danger);
}
</style>
