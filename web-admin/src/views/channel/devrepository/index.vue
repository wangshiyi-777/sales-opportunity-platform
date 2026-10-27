<template>
  <ContentWrap>
    <div class="dev-repo__head">
      <el-radio-group v-model="queryParams.matchStatus" @change="handleQuery">
        <el-radio-button value="">全部</el-radio-button>
        <el-radio-button value="unanalyzed">待分析（{{ counts.unanalyzed ?? 0 }}）</el-radio-button>
        <el-radio-button value="pending">待匹配（{{ counts.pending ?? 0 }}）</el-radio-button>
        <el-radio-button value="matched">已匹配（{{ counts.matched ?? 0 }}）</el-radio-button>
        <el-radio-button value="shelved">已搁置（{{ counts.shelved ?? 0 }}）</el-radio-button>
        <el-radio-button value="internal">内部项目（{{ counts.internal ?? 0 }}）</el-radio-button>
        <el-radio-button value="ignored">已忽略（{{ counts.ignored ?? 0 }}）</el-radio-button>
      </el-radio-group>
      <el-radio-group v-model="analysisFilter" @change="handleQuery">
        <el-radio-button value="">全部分析状态</el-radio-button>
        <el-radio-button value="running">分析中</el-radio-button>
        <el-radio-button value="failed">分析失败</el-radio-button>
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
      <span v-if="syncProgress" class="dev-repo__muted">{{ syncProgress }}</span>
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
      <el-switch v-model="collapseGroups" active-text="按组折叠" @change="handleQuery" />
    </div>

    <!-- 状态栏：同步 / 分析 / 审查 / 今日用量 -->
    <div v-if="statusBar" class="dev-status">
      <span>
        最近同步：
        <b>{{ statusBar.lastSync?.summary || '还没同步过' }}</b>
      </span>
      <span
        >排队分析 <b>{{ statusBar.queued ?? 0 }}</b></span
      >
      <span
        >分析中 <b>{{ statusBar.analyzing ?? 0 }}</b></span
      >
      <span
        >今日已分析 <b>{{ statusBar.analyzedToday ?? 0 }}</b></span
      >
      <span :class="{ 'dev-status__bad': (statusBar.analysisFailed ?? 0) > 0 }"
        >分析失败 <b>{{ statusBar.analysisFailed ?? 0 }}</b></span
      >
      <span
        >待审 <b>{{ statusBar.reviewPending ?? 0 }}</b></span
      >
      <span
        >今日 AI 用量 <b>{{ statusBar.tokensUsed ?? 0 }}</b> /
        {{ statusBar.tokensBudget ?? 0 }}</span
      >
    </div>

    <el-table v-loading="loading" :data="displayList" stripe @selection-change="onSelect">
      <el-table-column type="selection" width="44" />
      <el-table-column label="仓库" min-width="260">
        <template #default="{ row }">
          <el-link v-if="row.webUrl" type="primary" :href="row.webUrl" target="_blank">{{
            row.name
          }}</el-link>
          <span v-else>{{ row.name }}</span>
          <el-tag
            v-if="row.groupSize > 1 && !expandedGroups.includes(row.groupKey!)"
            size="small"
            type="info"
            class="ml-5px"
            @click="expandGroup(row)"
            >同组 {{ row.groupSize }} 个（展开）</el-tag
          >
          <div class="dev-repo__path">{{ row.pathWithNamespace }}</div>
        </template>
      </el-table-column>
      <el-table-column label="AI 一句话" min-width="220" show-overflow-tooltip prop="oneLine">
        <template #default="{ row }">
          <span v-if="row.oneLine">{{ row.oneLine }}</span>
          <span v-else class="dev-repo__muted">—</span>
        </template>
      </el-table-column>
      <el-table-column label="角色" align="center" width="110">
        <template #default="{ row }">
          <el-tag v-if="row.role" size="small">{{ row.role }}</el-tag>
          <span v-else class="dev-repo__muted">—</span>
        </template>
      </el-table-column>
      <el-table-column label="推荐项目（置信度）" min-width="180">
        <template #default="{ row }">
          <span v-if="row.recommendName">
            <el-tag v-if="row.recommendByAi" size="small" type="success" class="mr-5px"
              >AI 推荐</el-tag
            >
            {{ row.recommendName }}
            <span v-if="row.recommendConfidence != null" class="dev-repo__muted"
              >{{ (Number(row.recommendConfidence) * 100).toFixed(0) }}%</span
            >
          </span>
          <span v-else class="dev-repo__muted">—</span>
        </template>
      </el-table-column>
      <el-table-column label="已挂项目" min-width="160">
        <template #default="{ row }">
          <span v-if="row.projectName">{{ row.projectName }}</span>
          <span v-else class="dev-repo__muted">—</span>
        </template>
      </el-table-column>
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
      <el-table-column label="操作" align="center" width="150">
        <template #default="{ row }">
          <el-button link type="primary" @click="drawerRef.open(row)">详情</el-button>
          <el-button
            v-if="row.matchStatus === 'shelved' || row.matchStatus === 'ignored'"
            link
            type="primary"
            @click="restore(row)"
            >恢复</el-button
          >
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

  <DevRepositoryDrawer ref="drawerRef" @changed="refresh" @open-opportunity="openOpportunity" />
  <OpportunityDetailDrawer ref="opportunityRef" @changed="refresh" />

  <!-- 批量确认预览：先看每个仓库将挂到哪，再提交 -->
  <el-dialog v-model="previewVisible" title="批量确认预览（可逐行改目标或取消勾选）" width="820px">
    <el-table :data="previewRows" size="small" max-height="420">
      <el-table-column label="确认" width="60">
        <template #default="{ row }">
          <el-checkbox v-model="row.included" :disabled="row.skip" />
        </template>
      </el-table-column>
      <el-table-column label="仓库" min-width="180" prop="repositoryName" />
      <el-table-column label="将挂到" min-width="240">
        <template #default="{ row }">
          <span v-if="row.skip" class="dev-repo__muted">跳过</span>
          <el-select
            v-else
            v-model="row.picked"
            size="small"
            class="!w-220px"
            @change="onPickChange(row)"
          >
            <el-option
              v-for="option in row.options || []"
              :key="option.candidateType + '#' + option.candidateId"
              :label="`${option.candidateName}（${option.aiConfidence !== '' && option.aiConfidence != null ? 'AI ' + (Number(option.aiConfidence) * 100).toFixed(0) + '%' : '规则分 ' + option.ruleScore}）`"
              :value="option.candidateType + '#' + option.candidateId"
            />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="依据" align="center" width="100">
        <template #default="{ row }">
          <el-tag v-if="!row.skip" size="small" :type="row.by === 'AI' ? 'success' : 'info'">{{
            row.by
          }}</el-tag>
          <span v-else class="dev-repo__muted">—</span>
        </template>
      </el-table-column>
      <el-table-column label="说明" min-width="200">
        <template #default="{ row }">
          <span v-if="row.skip" class="dev-repo__warn">{{ row.reason }}</span>
          <span v-else>置信度 {{ row.confidence ?? '—' }} / 规则分 {{ row.ruleScore }}</span>
        </template>
      </el-table-column>
    </el-table>
    <template #footer>
      <el-button @click="previewVisible = false">取消</el-button>
      <el-button type="primary" @click="submitBatch">确认提交</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import {
  DevRepositoryApi,
  type DevAttachPreviewRow,
  type DevRepository
} from '@/api/channel/devrepository'
import { DevRunLogApi, type DevStatusBar } from '@/api/channel/devrunlog'
import OpportunityDetailDrawer from '../opportunity/OpportunityDetailDrawer.vue'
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
const collapseGroups = ref(true)
const expandedGroups = ref<string[]>([])
/** 折叠时后端一组只返回一行，这里直接用；展开的组把成员插到该行后面 */
const displayList = computed(() => list.value)
const statusBar = ref<DevStatusBar>()
const syncProgress = ref('')
const analysisFilter = ref('')
const opportunityRef = ref()
const openOpportunity = (opportunity: any) => opportunityRef.value?.open(opportunity)
const onSelect = (rows: DevRepository[]) => {
  selectedIds.value = rows.map((row) => row.id)
}
const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  matchStatus: '',
  analysisStatus: ''
})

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
  status === 'matched'
    ? 'success'
    : status === 'ignored'
      ? 'info'
      : status === 'pending'
        ? 'warning'
        : undefined

const getList = async () => {
  loading.value = true
  try {
    // 折叠时后端一组只算一行，分页也在后端按组切
    const params = { ...queryParams, groupCollapse: collapseGroups.value }
    const data = await DevRepositoryApi.page(params)
    list.value = data.list ?? []
    total.value = data.total ?? 0
    expandedGroups.value = []
  } finally {
    loading.value = false
  }
}
/** 展开一组：把同组的其余仓库拉到这一行后面（后端按组分页，被折起来的也能看到） */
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
  queryParams.analysisStatus = analysisFilter.value
  getList()
}
const refresh = async () => {
  await Promise.all([getList(), loadCounts()])
}
/** 同步是异步的：拿到运行记录编号后轮询进度 */
const syncAll = async () => {
  syncing.value = true
  syncProgress.value = ''
  try {
    const runId = await DevRepositoryApi.sync()
    const started = Date.now()
    while (Date.now() - started < 600000) {
      await new Promise((resolve) => setTimeout(resolve, 2000))
      const detail = await DevRunLogApi.get(runId)
      const log = detail?.log
      if (!log) break
      if (log.progressTotal) {
        syncProgress.value = `同步中 ${log.progressDone} / ${log.progressTotal} 页`
      }
      if (log.status !== 'running') {
        if (log.status === 'success') {
          message.success(log.summary ?? '同步完成')
        } else {
          message.warning(log.error || log.summary || '同步未完成')
        }
        await refresh()
        return
      }
    }
    message.warning('同步还在进行，稍后回来看进度')
  } finally {
    syncing.value = false
    syncProgress.value = ''
  }
}

/** 恢复：已搁置/已忽略 → 待匹配 */
const restore = async (row: DevRepository) => {
  await DevRepositoryApi.mark(row.id, 'pending')
  message.success('已恢复为待匹配')
  await refresh()
}

/** 批量确认：先出预览，确认后才提交 */
const previewRows = ref<DevAttachPreviewRow[]>([])
const previewVisible = ref(false)
const confirmTopBatch = async () => {
  previewRows.value = ((await DevRepositoryApi.confirmBatchPreview(selectedIds.value)) ?? []).map(
    (row) => ({
      ...row,
      included: !row.skip,
      picked: row.skip ? undefined : `${row.candidateType}#${row.candidateId}`
    })
  )
  previewVisible.value = true
}
const onPickChange = (row: DevAttachPreviewRow) => {
  const [candidateType, candidateId] = String(row.picked).split('#')
  row.candidateType = candidateType
  row.candidateId = Number(candidateId)
}
/** 逐行提交（预览里改过的目标按改后的走） */
const submitBatch = async () => {
  const rows = previewRows.value.filter((row) => !row.skip && row.included !== false)
  previewVisible.value = false
  if (!rows.length) {
    message.warning('没有可确认的仓库')
    return
  }
  let confirmed = 0
  const failed: string[] = []
  for (const row of rows) {
    try {
      await DevRepositoryApi.attach({
        repositoryIds: [row.repositoryId],
        candidateType: row.candidateType!,
        candidateId: row.candidateId!
      })
      confirmed++
    } catch (error: any) {
      // 一条失败不影响后面的
      failed.push(`${row.repositoryName}：${error?.msg ?? error?.message ?? '挂载失败'}`)
    }
  }
  if (failed.length) {
    message.warning(`已确认 ${confirmed} 个，失败 ${failed.length} 个：${failed.join('；')}`)
  } else {
    message.success(`已确认 ${confirmed} 个仓库的匹配`)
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

.dev-status {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  padding: 8px 12px;
  margin-bottom: 12px;
  font-size: 13px;
  background: var(--el-fill-color-light);
  border-radius: 4px;
}

.dev-status__bad b {
  color: var(--el-color-danger);
}

.dev-repo__muted {
  color: var(--el-text-color-placeholder);
}

.dev-repo__warn {
  color: var(--el-color-warning);
}

.dev-repo__path {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
