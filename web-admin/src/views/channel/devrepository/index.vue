<template>
  <ContentWrap class="dev-page">
    <DevOverview
      :counts="counts"
      :status-bar="statusBar"
      :token-used-text="tokenUsedText"
      :token-percent="tokenPercent"
      :has-token-budget="hasTokenBudget"
      :token-budget-text="tokenBudgetText"
      :deep-progress="deepProgress"
      @open-run-log="openRunLog"
    />

    <DevToolbar
      v-model:match-status="queryParams.matchStatus"
      v-model:keyword="queryParams.keyword"
      v-model:role="queryParams.role"
      v-model:suggestion="queryParams.suggestion"
      v-model:sort="queryParams.sort"
      :collapse-groups="collapseGroups"
      :can-write="canWrite"
      :can-deep="canDeep"
      :selected-count="selectedIds.length"
      :counts="counts"
      :running-sync="!!statusBar?.runningSync"
      @handle-query="handleQuery"
      @batch-command="onBatchCommand"
      @sync-command="onSyncCommand"
    />

    <!-- 顶部状态条：只有存在深度分析任务时才出现（暂停 / 继续 / 取消） -->
    <div v-if="deepTaskActive" class="dev-repo__statusbar">
      <span class="dev-dot dev-dot--primary">深度分析进行中</span>
      <span class="dev-repo__muted"
        >待 {{ deepProgress?.queued ?? 0 }} · 跑 {{ deepProgress?.running ?? 0 }} · 已
        {{ deepProgress?.done ?? 0 }} · 败 {{ deepProgress?.failed ?? 0 }}</span
      >
      <span class="dev-repo__spacer"></span>
      <el-button size="small" v-hasPermi="['channel:dev-setting:update']" @click="deepPause"
        >暂停</el-button
      >
      <el-button size="small" v-hasPermi="['channel:dev-setting:update']" @click="deepResume"
        >继续</el-button
      >
      <el-button size="small" v-hasPermi="['channel:dev-setting:update']" @click="deepCancel"
        >取消</el-button
      >
    </div>

    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table
      v-else
      ref="tableRef"
      v-loading="loading"
      :data="list"
      stripe
      @selection-change="onSelect"
      row-key="id"
    >
      <el-table-column type="selection" width="44" reserve-selection />
      <el-table-column label="仓库" min-width="220">
        <template #default="{ row }">
          <el-link type="primary" @click="openDetail(row)">{{ row.name }}</el-link>
          <el-link v-if="row.webUrl" :href="row.webUrl" target="_blank" class="ml-5px">↗</el-link>
          <el-tag v-if="row.role" size="small" class="ml-5px">{{ row.role }}</el-tag>
          <el-tag
            v-if="row.groupSize > 1 && !expandedGroups.includes(row.groupKey!)"
            size="small"
            type="info"
            class="ml-5px"
            @click="expandGroup(row)"
            >{{ groupTitle(row) }}（展开）</el-tag
          >
          <div class="dev-repo__path" :title="row.pathWithNamespace ?? ''">{{
            row.pathWithNamespace
          }}</div>
        </template>
      </el-table-column>
      <el-table-column label="是做什么的" min-width="220" show-overflow-tooltip>
        <template #default="{ row }">
          <span v-if="row.oneLine">{{ row.oneLine }}</span>
          <span v-else-if="row.analysisStatus === 'queued'" class="dev-repo__muted">排队中</span>
          <span v-else-if="row.analysisStatus === 'running'" class="dev-repo__muted">
            正在读代码<template v-if="row.analysisProgress">
              · 已读 {{ row.analysisProgress }}</template
            >
            <template v-else> ◌</template>
          </span>
          <el-link v-else-if="row.analysisStatus === 'failed'" type="danger" @click="analyze(row)"
            >分析失败 · 重试</el-link
          >
          <el-link v-else type="primary" @click="analyze(row)">立即分析</el-link>
        </template>
      </el-table-column>
      <el-table-column label="归属 / 推荐" min-width="240" align="left">
        <template #default="{ row }">
          <span v-if="row.projectName">
            <el-tag size="small" type="success" class="mr-5px">已挂</el-tag>{{ row.projectName }}
          </span>
          <template v-else-if="row.recommendName">
            <el-tooltip :content="row.recommendHits || '按名称/客户相似度推荐'" placement="top">
              <span>{{ row.recommendName }}</span>
            </el-tooltip>
            <span v-if="row.recommendCustomer" class="dev-repo__muted">
              · {{ row.recommendCustomer }}</span
            >
            <el-tag
              v-if="row.recommendConfidence != null"
              size="small"
              class="ml-5px"
              :type="row.recommendByAi ? 'success' : 'info'"
              >{{ row.recommendByAi ? 'AI' : '规则' }}
              {{ (Number(row.recommendConfidence) * 100).toFixed(0) }}%</el-tag
            >
            <el-tag v-if="row.autoConfirmable" size="small" type="success" class="ml-5px"
              >可批量</el-tag
            >
            <div v-if="row.recommendBreakdownTop?.length" class="dev-repo__path">
              <span v-for="(item, index) in row.recommendBreakdownTop" :key="index" class="mr-8px"
                >+{{ item.points }} {{ item.rule }}：{{ item.text }}</span
              >
            </div>
          </template>
          <span v-else class="dev-repo__muted">没有把握的候选</span>
        </template>
      </el-table-column>
      <el-table-column label="最近活动" align="center" width="170">
        <template #default="{ row }">
          <el-tooltip
            v-if="row.lastActivityAt"
            :content="fullTime(row.lastActivityAt)"
            placement="top"
          >
            <span
              >{{ relativeTime(row.lastActivityAt)
              }}<template v-if="row.lastCommitter"> · {{ row.lastCommitter }}</template></span
            >
          </el-tooltip>
          <span v-else class="dev-repo__muted">—</span>
          <!-- 已挂上项目却半年没提交：多半是交付完没人关或挂错了，冒出来让人处理 -->
          <div v-if="row.projectId && idleDays(row.lastActivityAt) >= 180" class="dev-repo__idle">
            已停 {{ relativeTime(row.lastActivityAt) }}
          </div>
        </template>
      </el-table-column>
      <el-table-column label="状态 / 操作" align="left" width="200">
        <template #default="{ row }">
          <el-tag size="small" :type="matchStatusTag(row.matchStatus)">{{
            matchStatusLabel(row.matchStatus)
          }}</el-tag>
          <div class="dev-repo__actions">
            <template v-if="canWrite && row.matchStatus === 'pending' && row.recommendName">
              <el-button link type="primary" @click="confirmRow(row)">确认挂上</el-button>
              <el-button link type="primary" @click="openSwap(row)">换一个</el-button>
            </template>
            <template v-else>
              <el-button link type="primary" @click="openDetail(row)">详情</el-button>
              <el-button
                v-if="canWrite && (row.matchStatus === 'shelved' || row.matchStatus === 'ignored')"
                link
                type="primary"
                @click="restore(row)"
                >恢复</el-button
              >
              <el-button
                v-if="canWrite && !row.projectName"
                link
                type="primary"
                @click="openSwap(row)"
                >手动挂…</el-button
              >
            </template>
          </div>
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

  <DevRepositoryDrawer
    ref="drawerRef"
    :nav-list="list"
    @changed="refresh"
    @open-opportunity="openOpportunity"
    @next="goNext"
  />
  <DevAttachConfirm ref="attachConfirmRef" @confirmed="onAttachConfirmed" />

  <DevSwapDialogs
    v-model:swap-visible="swapVisible"
    v-model:swap-keyword="swapKeyword"
    :swap-candidates="swapCandidates"
    :preview-rows="previewRows"
    v-model:preview-visible="previewVisible"
    :included-count="includedCount"
    @search-candidates="searchCandidates"
    @confirm-swap="confirmSwap"
    @on-pick-change="onPickChange"
    @submit-batch="submitBatch"
  />
</template>

<script setup lang="ts">
import { DevRepositoryApi, type DevRepository } from '@/api/channel/devrepository'
import { DevRunLogApi, type DevStatusBar } from '@/api/channel/devrunlog'
import { openProjectDetail } from '../components/useOpenProject'
import DevRepositoryDrawer from './DevRepositoryDrawer.vue'
import DevAttachConfirm from './DevAttachConfirm.vue'
import DevSwapDialogs from './DevSwapDialogs.vue'
import DevOverview from './DevOverview.vue'
import DevToolbar from './DevToolbar.vue'
import { useDevSwap } from './useDevSwap'
import { useDevDeepAnalysis } from './useDevDeepAnalysis'
import { checkPermi } from '@/utils/permission'
import { fullTime, relativeTime, matchStatusLabel, matchStatusTag } from '../dev/devLabels'
import { usePoll } from '../dev/usePoll'

defineOptions({ name: 'ChannelDevRepository' })

const message = useMessage()

/** 最近活动距今天数；半年内、没有时间或解析不出都返回 0 */
const idleDays = (value?: string | null): number => {
  if (!value) return 0
  const at = new Date(value)
  if (Number.isNaN(at.getTime())) return 0
  return Math.max(0, Math.floor((Date.now() - at.getTime()) / 86_400_000))
}
const route = useRoute()
const router = useRouter()
const drawerRef = ref()
const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const syncing = ref(false)
const syncingCommits = ref(false)
const backfillingBranch = ref(false)
const list = ref<DevRepository[]>([])
const total = ref(0)
const counts = ref<Record<string, number>>({})
const selectedIds = ref<number[]>([])
const tableRef = ref()
const collapseGroups = ref(true)
const expandedGroups = ref<string[]>([])
const statusBar = ref<DevStatusBar>()
const attachConfirmRef = ref()
const canWrite = computed(() => checkPermi(['channel:project-dev:update']))
const canDeep = computed(() => checkPermi(['channel:dev-setting:update']))
const tokenPercent = computed(() => {
  const used = Number(statusBar.value?.tokensUsed ?? 0)
  const budget = Number(statusBar.value?.tokensBudget ?? 0)
  return budget > 0 ? Math.min(100, Math.round((used / budget) * 100)) : 0
})
/** 今日 token 用千分位展示；0 上限表示未设上限 */
const tokenUsedText = computed(() =>
  Number(statusBar.value?.tokensUsed ?? 0).toLocaleString('zh-CN')
)
const hasTokenBudget = computed(() => Number(statusBar.value?.tokensBudget ?? 0) > 0)
const tokenBudgetText = computed(() =>
  hasTokenBudget.value
    ? `上限 ${Number(statusBar.value?.tokensBudget).toLocaleString('zh-CN')} · 已用 ${tokenPercent.value}%`
    : '未设上限'
)

const queryParams = reactive({
  pageNo: Number(route.query.pageNo ?? 1),
  pageSize: 20,
  keyword: (route.query.keyword as string) ?? '',
  matchStatus: (route.query.matchStatus as string) ?? '',
  analysisStatus: '',
  role: (route.query.role as string) ?? '',
  suggestion: (route.query.suggestion as string) ?? '',
  sort: (route.query.sort as string) ?? 'activity',
  groupCollapse: true
})

const onSelect = (rows: DevRepository[]) => {
  selectedIds.value = rows.map((row) => row.id)
}
const groupTitle = (row: DevRepository) =>
  `同组 ${row.groupSize} 个${row.groupRoles?.length ? '：' + [...new Set(row.groupRoles)].join(' · ') : ''}`

const getList = async () => {
  loading.value = true
  try {
    const params: any = {
      pageNo: queryParams.pageNo,
      pageSize: queryParams.pageSize,
      keyword: queryParams.keyword,
      role: queryParams.role,
      suggestion: queryParams.suggestion,
      sort: queryParams.sort,
      groupCollapse: collapseGroups.value
    }
    // 特殊页签
    if (queryParams.matchStatus === 'shelvedIgnored') {
      params.matchStatus = undefined
      params.matchStatusList = ['shelved', 'ignored']
    } else if (queryParams.matchStatus === 'analysisFailed') {
      params.analysisStatus = 'failed'
    } else {
      params.matchStatus = queryParams.matchStatus || undefined
    }
    if (queryParams.matchStatus === 'unanalyzed') {
      params.analysisStatus = undefined
    }
    const data = await DevRepositoryApi.page(params)
    list.value = data.list ?? []
    total.value = data.total ?? 0
    expandedGroups.value = []
    syncUrl()
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

const syncUrl = () => {
  router.replace({
    query: {
      pageNo: queryParams.pageNo > 1 ? String(queryParams.pageNo) : undefined,
      matchStatus: queryParams.matchStatus || undefined,
      keyword: queryParams.keyword || undefined,
      role: queryParams.role || undefined,
      suggestion: queryParams.suggestion || undefined,
      sort: queryParams.sort && queryParams.sort !== 'activity' ? queryParams.sort : undefined
    }
  })
}

/** 展开一组：把同组的其余仓库拉到这一行后面 */
const expandGroup = async (row: DevRepository) => {
  if (!row.groupKey) return
  const data = await DevRepositoryApi.page({ pageNo: 1, pageSize: 100, groupKey: row.groupKey })
  const members = (data.list ?? []).filter((item) => item.id !== row.id)
  const index = list.value.findIndex((item) => item.id === row.id)
  if (index >= 0) {
    list.value.splice(index + 1, 0, ...members)
  }
  expandedGroups.value.push(row.groupKey)
}

const loadCounts = async () => {
  counts.value = (await DevRepositoryApi.counts()) ?? {}
  statusBar.value = await DevRunLogApi.statusBar().catch(() => undefined)
}
const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}
const refresh = async (): Promise<void> => {
  await Promise.all([getList(), loadCounts()])
}
const refreshProgress = async () => {
  analyzeProgress.value = await DevRepositoryApi.analyzeAllProgress().catch(() => undefined)
  deepProgress.value = await DevRepositoryApi.deepBackfillProgress().catch(() => undefined)
}
const {
  analyzeProgress,
  deepProgress,
  deepTaskActive,
  analyze,
  analyzeAll,
  deepAnalyzeAll,
  deepPause,
  deepResume,
  deepCancel
} = useDevDeepAnalysis({ message, canWrite, statusBar, refresh, refreshProgress })
const openDetail = (row: DevRepository) => drawerRef.value?.open(row)
const openOpportunity = (opportunity: any) => openProjectDetail(opportunity?.id ?? opportunity)
const openRunLog = () => router.push({ path: '/dev-space/dev-run-log' })
/** 直达某一条运行记录：dev-run-log 是合并页，单条明细用 query 传 id（复用已存在的详情抽屉） */
const openRunLogDetail = (runId?: number) =>
  router.push(
    runId
      ? { path: '/dev-space/dev-run-log', query: { id: String(runId) } }
      : { path: '/dev-space/dev-run-log' }
  )

/** 「下一个」：按当前列表顺序走 */
const goNext = (currentId: number) => {
  const index = list.value.findIndex((item) => item.id === currentId)
  if (index >= 0 && index < list.value.length - 1) {
    drawerRef.value?.open(list.value[index + 1])
    return true
  }
  if ((queryParams.pageNo ?? 1) * (queryParams.pageSize ?? 20) < total.value) {
    queryParams.pageNo = (queryParams.pageNo ?? 1) + 1
    getList().then(() => {
      if (list.value.length) drawerRef.value?.open(list.value[0])
    })
    return true
  }
  return false
}

const syncAll = async () => {
  syncing.value = true
  try {
    await DevRepositoryApi.sync()
    message.success('已开始同步，进度见上方概况条')
    await loadCounts()
  } finally {
    syncing.value = false
  }
}

const restore = async (row: DevRepository) => {
  await DevRepositoryApi.mark(row.id, 'pending')
  message.success('已恢复为待匹配')
  await refresh()
}

/** 行内确认：先列出同组里待匹配/未分析的成员，默认勾上，一起提交 */
const confirmRow = (row: DevRepository) => {
  if (!row.recommendType || !row.recommendId) return
  attachConfirmRef.value?.open(row, {
    type: row.recommendType,
    id: row.recommendId,
    name: row.recommendName ?? '',
    desc: row.recommendCustomer ? `客户 ${row.recommendCustomer}` : undefined
  })
}
const onAttachConfirmed = async (rows: DevRepository[]) => {
  message.success(`已挂上 ${rows.length} 个仓库`)
  await refresh()
  const first = rows[0]
  if (first) goNext(first.id)
}

const {
  swapVisible,
  swapKeyword,
  swapCandidates,
  openSwap,
  searchCandidates,
  confirmSwap,
  previewRows,
  previewVisible,
  includedCount,
  confirmTopBatch,
  onPickChange,
  submitBatch
} = useDevSwap({
  selectedIds,
  onAttached: (row, payload) => attachConfirmRef.value?.open(row, payload),
  onBatchSubmitted: refresh
})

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

/** 批量回填默认分支：老仓库的空默认分支（同步列表接口不返回默认分支） */
const backfillBranch = async () => {
  backfillingBranch.value = true
  try {
    const runId = await DevRepositoryApi.backfillDefaultBranch()
    message.success('已开始回填默认分支，进度见运行记录')
    if (runId) openRunLogDetail(runId)
  } finally {
    backfillingBranch.value = false
  }
}

/** 「批量 ▾」下拉：把原来一排按钮收进来 */
const onBatchCommand = (command: string) => {
  if (command === 'confirm') confirmTopBatch()
  else if (command === 'analyze') analyzeAll()
  else if (command === 'deep') deepAnalyzeAll()
  else if (command === 'clear') {
    tableRef.value?.clearSelection()
    selectedIds.value = []
  } else if (command === 'collapse') {
    collapseGroups.value = !collapseGroups.value
    handleQuery()
  }
}

/** 「同步 ▾」下拉 */
const onSyncCommand = (command: string) => {
  if (command === 'all') syncAll()
  else if (command === 'commits') syncCommits()
  else if (command === 'branch') backfillBranch()
}

/** 概况条：只在有进行中的同步/分析时每 5 秒刷新 */
const overviewPoll = usePoll()
onMounted(async () => {
  await getList()
  await loadCounts()
  await refreshProgress()
  overviewPoll.start({
    interval: 5000,
    run: async () => {
      await loadCounts()
      await refreshProgress()
      return (
        Boolean(statusBar.value?.runningSync) ||
        (statusBar.value?.queued ?? 0) > 0 ||
        (statusBar.value?.analyzing ?? 0) > 0 ||
        deepTaskActive.value
      )
    }
  })
})

defineExpose({ confirmTopBatch, selectedIds })
</script>

<style lang="scss" scoped>
.dev-repo__statusbar {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 8px 12px;
  margin-bottom: 12px;
  font-size: 13px;
  background: var(--el-fill-color-light);
  border-radius: 4px;
}

.dev-repo__spacer {
  flex: 1;
}

.dev-repo__actions {
  margin-top: 4px;
}

.dev-repo__muted {
  color: var(--el-text-color-secondary);
}

.dev-repo__path {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>

<style lang="scss" scoped>
.dev-repo__idle {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-color-warning-dark-2);
}
</style>
