<template>
  <ContentWrap>
    <div class="dev-repo__head">
      <el-radio-group v-model="queryParams.matchStatus" @change="handleQuery">
        <el-radio-button value="">全部</el-radio-button>
        <el-radio-button value="unanalyzed">待分析（{{ counts.unanalyzed ?? 0 }}）</el-radio-button>
        <el-radio-button value="pending">待匹配（{{ counts.pending ?? 0 }}）</el-radio-button>
        <el-radio-button value="matched">已匹配（{{ counts.matched ?? 0 }}）</el-radio-button>
        <el-radio-button value="ignored">已忽略（{{ counts.ignored ?? 0 }}）</el-radio-button>
      </el-radio-group>
      <el-input
        v-model="queryParams.keyword"
        placeholder="仓库名 / 代码组路径"
        clearable
        class="!w-260px"
        @keyup.enter="handleQuery"
        @clear="handleQuery"
      />
      <el-button
        type="primary"
        :loading="syncing"
        v-hasPermi="['channel:project-dev:update']"
        @click="syncAll"
        >同步全部仓库</el-button
      >
      <el-button
        :loading="syncingCommits"
        v-hasPermi="['channel:project-dev:update']"
        @click="syncCommits"
        >同步提交</el-button
      >
      <el-button
        type="primary"
        plain
        :disabled="!selectedIds.length"
        v-hasPermi="['channel:project-dev:update']"
        @click="confirmTopBatch"
        >批量确认匹配（{{ selectedIds.length }}）</el-button
      >
    </div>

    <el-table v-loading="loading" :data="list" stripe @selection-change="onSelect">
      <el-table-column type="selection" width="44" />
      <el-table-column label="仓库" min-width="260">
        <template #default="{ row }">
          <el-link v-if="row.webUrl" type="primary" :href="row.webUrl" target="_blank">{{
            row.name
          }}</el-link>
          <span v-else>{{ row.name }}</span>
          <div class="dev-repo__path">{{ row.pathWithNamespace }}</div>
        </template>
      </el-table-column>
      <el-table-column label="描述" min-width="220" show-overflow-tooltip prop="description" />
      <el-table-column label="最近活动" align="center" width="170">
        <template #default="{ row }">{{ formatDate(row.lastActivityAt) || '—' }}</template>
      </el-table-column>
      <el-table-column label="状态" align="center" width="120">
        <template #default="{ row }">
          <el-tag size="small" :type="statusTag(row.matchStatus)">{{
            statusLabel(row.matchStatus)
          }}</el-tag>
          <el-tag v-if="row.archived" size="small" type="info" class="ml-5px">已归档</el-tag>
          <el-tag v-if="row.remoteDeleted" size="small" type="danger" class="ml-5px">已删除</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" align="center" width="120">
        <template #default="{ row }">
          <el-button link type="primary" @click="drawerRef.open(row)">详情</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      v-model:current-page="queryParams.pageNo"
      v-model:page-size="queryParams.pageSize"
      :total="total"
      layout="total, prev, pager, next, sizes"
      class="mt-12px justify-end"
      @current-change="getList"
      @size-change="handleQuery"
    />
  </ContentWrap>

  <DevRepositoryDrawer ref="drawerRef" @changed="refresh" />
</template>

<script setup lang="ts">
import { DevRepositoryApi, type DevRepository } from '@/api/channel/devrepository'
import { formatDate } from '@/utils/formatTime'
import DevRepositoryDrawer from './DevRepositoryDrawer.vue'

defineOptions({ name: 'ChannelDevRepository' })

const message = useMessage()
const drawerRef = ref()
const loading = ref(false)
const syncing = ref(false)
const syncingCommits = ref(false)
const list = ref<DevRepository[]>([])
const total = ref(0)
const counts = ref<Record<string, number>>({})
const selectedIds = ref<number[]>([])
const onSelect = (rows: DevRepository[]) => {
  selectedIds.value = rows.map((row) => row.id)
}
const queryParams = reactive({ pageNo: 1, pageSize: 20, keyword: '', matchStatus: '' })

const statusLabel = (status: string) =>
  (
    ({
      unanalyzed: '待分析',
      pending: '待匹配',
      matched: '已匹配',
      shelved: '已搁置',
      ignored: '已忽略',
      internal: '内部项目'
    }) as Record<string, string>
  )[status] ?? status
const statusTag = (status: string): 'success' | 'info' | 'warning' | 'primary' | undefined =>
  status === 'matched' ? 'success' : status === 'ignored' ? 'info' : status === 'pending' ? 'warning' : undefined

const getList = async () => {
  loading.value = true
  try {
    const data = await DevRepositoryApi.page(queryParams)
    list.value = data.list ?? []
    total.value = data.total ?? 0
  } finally {
    loading.value = false
  }
}
const loadCounts = async () => {
  counts.value = (await DevRepositoryApi.counts()) ?? {}
}
const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}
const refresh = async () => {
  await Promise.all([getList(), loadCounts()])
}
const syncAll = async () => {
  syncing.value = true
  try {
    const result = await DevRepositoryApi.sync()
    message.success(
      `同步完成：拉取 ${result.fetched}，新增 ${result.created}，更新 ${result.updated}，标记已删除 ${result.removed}`
    )
    await Promise.all([getList(), loadCounts()])
  } finally {
    syncing.value = false
  }
}

/** 批量确认：每个仓库取规则分最高的推荐 */
const confirmTopBatch = async () => {
  const result = await DevRepositoryApi.confirmTopBatch(selectedIds.value)
  if (result.skipped) {
    message.warning(
      `已确认 ${result.confirmed} 个，跳过 ${result.skipped} 个（AI 没把握或分数太低，需要逐个看）`
    )
  } else {
    message.success(`已确认 ${result.confirmed} 个仓库的匹配`)
  }
  selectedIds.value = []
  await refresh()
}

const syncCommits = async () => {
  syncingCommits.value = true
  try {
    const result = await DevRepositoryApi.syncCommits()
    message.success(
      `已同步 ${result.repositories} 个仓库：提交 ${result.commits}，合并请求 ${result.changeRequests}`
    )
    await refresh()
  } finally {
    syncingCommits.value = false
  }
}

onMounted(() => {
  getList()
  loadCounts()
})
</script>

<style lang="scss" scoped>
.dev-repo__head {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
  flex-wrap: wrap;
}

.dev-repo__path {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
