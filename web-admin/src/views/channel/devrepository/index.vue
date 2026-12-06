<template>
  <ContentWrap class="dev-page">
    <!-- 概况：4 张数字卡 + 1 张运行状态卡 -->
    <div class="dev-overview">
      <div class="dev-card dev-stat">
        <span class="dev-stat__label">待确认归属</span>
        <span class="dev-stat__value">{{ counts.pending ?? 0 }}</span>
        <span class="dev-stat__extra">其中 {{ statusBar?.confidentCount ?? 0 }} 个 AI 有把握，可批量确认</span>
      </div>
      <div class="dev-card dev-stat">
        <span class="dev-stat__label">已挂项目</span>
        <span class="dev-stat__value">{{ counts.matched ?? 0 }}</span>
        <span class="dev-stat__extra">仓库总数 {{ counts.total ?? 0 }}</span>
      </div>
      <div class="dev-card dev-stat">
        <span class="dev-stat__label">分析队列</span>
        <span class="dev-stat__value">{{ statusBar?.queued ?? 0 }}<small>排队</small>{{ statusBar?.analyzing ?? 0 }}<small>进行中</small></span>
        <span class="dev-stat__extra">{{ statusBar?.queueEta ? `预计 ${statusBar.queueEta} 分析完` : '队列空闲' }}</span>
      </div>
      <div class="dev-card dev-stat">
        <span class="dev-stat__label">今日 AI 用量</span>
        <span class="dev-stat__value">{{ tokenUsedText }}<small>token</small></span>
        <span class="dev-stat__extra">{{ tokenBudgetText }}</span>
        <el-progress v-if="hasTokenBudget" :percentage="tokenPercent" :stroke-width="4" :show-text="false" />
      </div>
      <div class="dev-card dev-stat">
        <span class="dev-stat__label">仓库同步</span>
        <span class="dev-stat__value" style="font-size: 14px">
          <template v-if="statusBar?.runningSync">同步中 {{ statusBar.runningSync.done }} / {{ statusBar.runningSync.total }} 页</template>
          <template v-else>{{ statusBar?.lastSync?.summary || '还没同步过' }}</template>
        </span>
        <span class="dev-stat__extra"><span class="dev-link" @click="openRunLog">查看运行记录</span></span>
      </div>
    </div>

    <div class="dev-repo__head">
      <el-radio-group v-model="queryParams.matchStatus" @change="handleQuery">
        <el-radio-button value="">全部</el-radio-button>
        <el-radio-button value="pending">待确认（{{ counts.pending ?? 0 }}）</el-radio-button>
        <el-radio-button value="matched">已挂项目（{{ counts.matched ?? 0 }}）</el-radio-button>
        <el-radio-button value="internal">内部项目（{{ counts.internal ?? 0 }}）</el-radio-button>
        <el-radio-button value="analysisFailed">分析失败（{{ counts.analysisFailed ?? 0 }}）</el-radio-button>
        <el-radio-button value="shelvedIgnored">搁置·忽略（{{ counts.shelvedIgnored ?? 0 }}）</el-radio-button>
      </el-radio-group>
      <el-input
        v-model="queryParams.keyword"
        placeholder="仓库名 / 路径 / 项目名 / 客户"
        clearable
        class="!w-240px"
        @keyup.enter="handleQuery"
        @clear="handleQuery"
      />
      <el-select v-model="queryParams.role" placeholder="角色" clearable class="!w-100px" @change="handleQuery">
        <el-option v-for="(_, key) in ROLE_LABEL" :key="key" :label="key" :value="key" />
      </el-select>
      <el-select v-model="queryParams.suggestion" placeholder="推荐" clearable class="!w-100px" @change="handleQuery">
        <el-option label="有把握" value="confident" />
        <el-option label="没把握" value="weak" />
        <el-option label="无推荐" value="none" />
      </el-select>
      <!-- 排序：默认最近活动；分析状态能把「没描述的」排到前面，方便挑出来重跑 -->
      <el-select v-model="queryParams.sort" title="排序" class="!w-120px" @change="handleQuery">
        <el-option label="最近活动" value="activity" />
        <el-option label="分析状态" value="analysis" />
        <el-option label="推荐把握度" value="confidence" />
        <el-option label="仓库名" value="name" />
        <el-option label="最近加入" value="newest" />
      </el-select>
      <!-- 批量动作收进一个下拉，工具栏只留一行 -->
      <el-dropdown trigger="click" @command="onBatchCommand">
        <el-button>批量 ▾</el-button>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item v-if="canWrite" command="confirm" :disabled="!selectedIds.length"
              >批量确认（{{ selectedIds.length }}）</el-dropdown-item
            >
            <el-dropdown-item v-if="canWrite" command="analyze" divided>批量分析</el-dropdown-item>
            <el-dropdown-item v-if="canDeep" command="deep" :divided="canWrite">全量深度分析</el-dropdown-item>
            <el-dropdown-item
              v-if="selectedIds.length"
              command="clear"
              :divided="canWrite || canDeep"
              >清空选择（{{ selectedIds.length }}）</el-dropdown-item
            >
            <el-dropdown-item command="collapse" divided>{{ collapseGroups ? '展开同组' : '按组折叠' }}</el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
      <!-- 同步类动作收进一个下拉 -->
      <el-dropdown trigger="click" v-hasPermi="['channel:project-dev:update']" @command="onSyncCommand">
        <el-button>同步 ▾</el-button>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item command="all" :disabled="!!statusBar?.runningSync">同步全部仓库</el-dropdown-item>
            <el-dropdown-item command="commits">同步提交</el-dropdown-item>
            <el-dropdown-item command="branch">回填默认分支</el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
      <!-- 研发设置不单独占菜单，从代码仓库右上角进来 -->
      <el-button
        plain
        v-hasPermi="['channel:dev-setting:query']"
        @click="router.push({ path: '/channel/dev-center/dev-setting' })"
        >研发设置</el-button
      >
    </div>

    <!-- 顶部状态条：只有存在深度分析任务时才出现（暂停 / 继续 / 取消） -->
    <div v-if="deepTaskActive" class="dev-repo__statusbar">
      <span class="dev-dot dev-dot--primary">深度分析进行中</span>
      <span class="dev-repo__muted"
        >待 {{ deepProgress?.queued ?? 0 }} · 跑 {{ deepProgress?.running ?? 0 }} · 已 {{ deepProgress?.done ?? 0 }} · 败
        {{ deepProgress?.failed ?? 0 }}</span
      >
      <span class="dev-repo__spacer"></span>
      <el-button size="small" v-hasPermi="['channel:dev-setting:update']" @click="deepPause">暂停</el-button>
      <el-button size="small" v-hasPermi="['channel:dev-setting:update']" @click="deepResume">继续</el-button>
      <el-button size="small" v-hasPermi="['channel:dev-setting:update']" @click="deepCancel">取消</el-button>
    </div>

    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table v-else ref="tableRef" v-loading="loading" :data="list" stripe @selection-change="onSelect" row-key="id">
      <!-- reserve-selection：翻页 / 换排序后勾选不丢，能跨页攒一批再批量确认 -->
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
          <div class="dev-repo__path" :title="row.pathWithNamespace ?? ''">{{ row.pathWithNamespace }}</div>
        </template>
      </el-table-column>
      <el-table-column label="是做什么的" min-width="220" show-overflow-tooltip>
        <template #default="{ row }">
          <span v-if="row.oneLine">{{ row.oneLine }}</span>
          <span v-else-if="row.analysisStatus === 'queued'" class="dev-repo__muted">排队中</span>
          <span v-else-if="row.analysisStatus === 'running'" class="dev-repo__muted">
            正在读代码<template v-if="row.analysisProgress"> · 已读 {{ row.analysisProgress }}</template>
            <template v-else> ◌</template>
          </span>
          <el-link
            v-else-if="row.analysisStatus === 'failed'"
            type="danger"
            @click="analyze(row)"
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
            <span v-if="row.recommendCustomer" class="dev-repo__muted"> · {{ row.recommendCustomer }}</span>
            <el-tag
              v-if="row.recommendConfidence != null"
              size="small"
              class="ml-5px"
              :type="row.recommendByAi ? 'success' : 'info'"
              >{{ row.recommendByAi ? 'AI' : '规则' }} {{ (Number(row.recommendConfidence) * 100).toFixed(0) }}%</el-tag
            >
            <el-tag v-if="row.autoConfirmable" size="small" type="success" class="ml-5px">可批量</el-tag>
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
          <el-tooltip v-if="row.lastActivityAt" :content="fullTime(row.lastActivityAt)" placement="top">
            <span>{{ relativeTime(row.lastActivityAt) }}<template v-if="row.lastCommitter"> · {{ row.lastCommitter }}</template></span>
          </el-tooltip>
          <span v-else class="dev-repo__muted">—</span>
          <!-- 已挂上项目却半年没提交：多半是交付完没人关或挂错了，冒出来让人处理 -->
          <div
            v-if="row.projectId && idleDays(row.lastActivityAt) >= 180"
            class="dev-repo__idle"
          >
            已停 {{ relativeTime(row.lastActivityAt) }}
          </div>
        </template>
      </el-table-column>
      <el-table-column label="状态 / 操作" align="left" width="200" fixed="right">
        <template #default="{ row }">
          <el-tag size="small" :type="matchStatusTag(row.matchStatus)">{{ matchStatusLabel(row.matchStatus) }}</el-tag>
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
              <el-button v-if="canWrite && !row.projectName" link type="primary" @click="openSwap(row)"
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

  <!-- 批量确认预览：先看每个仓库将挂到哪，再提交 -->
  <el-dialog v-model="previewVisible" title="批量确认预览（可逐行改目标或取消勾选）" width="860px">
    <el-table :data="previewRows" size="small" max-height="420">
      <el-table-column label="确认" width="60">
        <template #default="{ row }">
          <el-checkbox v-model="row.included" :disabled="row.skip" />
        </template>
      </el-table-column>
      <el-table-column label="仓库" min-width="180" prop="repositoryName" />
      <el-table-column label="将挂到" min-width="260">
        <template #default="{ row }">
          <span v-if="row.skip" class="dev-repo__muted">跳过</span>
          <el-select v-else v-model="row.picked" size="small" class="!w-240px" @change="onPickChange(row)">
            <el-option
              v-for="option in row.options || []"
              :key="option.candidateType + '#' + option.candidateId"
              :label="`${option.candidateName}（${option.aiConfidence !== '' && option.aiConfidence != null ? 'AI ' + (Number(option.aiConfidence) * 100).toFixed(0) + '%' : '规则分 ' + option.ruleScore}）`"
              :value="option.candidateType + '#' + option.candidateId"
            />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="依据" align="center" width="90">
        <template #default="{ row }">
          <el-tag v-if="!row.skip" size="small" :type="row.by === 'AI' ? 'success' : 'info'">{{ row.by }}</el-tag>
          <span v-else class="dev-repo__muted">—</span>
        </template>
      </el-table-column>
      <el-table-column label="说明" min-width="180">
        <template #default="{ row }">
          <span v-if="row.skip" class="dev-repo__warn">{{ row.reason }}</span>
          <span v-else>{{ row.candidateName }}</span>
        </template>
      </el-table-column>
    </el-table>
    <template #footer>
      <span class="dev-repo__muted mr-12px"
        >将挂 {{ includedCount }} 个，跳过 {{ previewRows.length - includedCount }} 个</span
      >
      <el-button @click="previewVisible = false">取消</el-button>
      <el-button type="primary" @click="submitBatch">确认提交</el-button>
    </template>
  </el-dialog>

  <!-- 换一个 / 手动挂：搜索项目或赢单商机 -->
  <el-dialog v-model="swapVisible" title="挂到项目或商机" width="560px">
    <el-input v-model="swapKeyword" placeholder="搜索项目 / 商机名称、客户" clearable @keyup.enter="searchCandidates">
      <template #append><el-button @click="searchCandidates">搜索</el-button></template>
    </el-input>
    <div class="dev-swap__list">
      <div v-for="item in swapCandidates" :key="item.candidateType + '#' + item.candidateId" class="dev-swap__item">
        <div>
          <b>{{ item.candidateName }}</b>
          <el-tag size="small" class="ml-5px" :type="item.candidateType === 'opportunity' ? 'warning' : 'info'">{{
            item.candidateType === 'opportunity' ? '商机' : '项目'
          }}</el-tag>
          <div class="dev-repo__muted">
            {{ item.customer || '—' }} · {{ item.stage || '—' }}
            <template v-if="item.amount"> · 合同额 {{ item.amount }}</template>
          </div>
        </div>
        <el-button size="small" type="primary" @click="confirmSwap(item)">挂到这里</el-button>
      </div>
      <el-empty v-if="!swapCandidates.length" description="没有匹配的候选" />
    </div>
  </el-dialog>
</template>

<script setup lang="ts">
import { DevRepositoryApi, type DevRepository } from '@/api/channel/devrepository'
import { DevRunLogApi, type DevStatusBar } from '@/api/channel/devrunlog'
import { openProjectDetail } from '../components/useOpenProject'
import DevRepositoryDrawer from './DevRepositoryDrawer.vue'
import DevAttachConfirm from './DevAttachConfirm.vue'
import { checkPermi } from '@/utils/permission'
import { fullTime, relativeTime, matchStatusLabel, matchStatusTag, ROLE_LABEL } from '../dev/devLabels'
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
const tokenUsedText = computed(() => Number(statusBar.value?.tokensUsed ?? 0).toLocaleString('zh-CN'))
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
const refresh = async () => {
  await Promise.all([getList(), loadCounts()])
}
const openDetail = (row: DevRepository) => drawerRef.value?.open(row)
const openOpportunity = (opportunity: any) => openProjectDetail(opportunity?.id ?? opportunity)
const openRunLog = () => router.push({ path: '/channel/dev-center/dev-run-log' })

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

/** 分析：入队后立即轮询状态 */
const analyze = async (row: DevRepository) => {
  if (!canWrite.value) return
  await DevRepositoryApi.analyze(row.id)
  message.success('已加入分析队列')
  await refresh()
}

/** 批量分析（速览）：所有未分析/分析失败的仓库一次性入队 */
const analyzingAll = ref(false)
const analyzeProgress = ref<Record<string, number>>()
const analyzeAll = async () => {
  analyzingAll.value = true
  try {
    const queued = await DevRepositoryApi.analyzeAll()
    message.success(`已入队 ${queued} 个仓库，后台正在跑`)
    await refreshProgress()
  } finally {
    analyzingAll.value = false
  }
}
/** 全量深度分析 */
const deepAllRunning = ref(false)
const deepProgress = ref<Record<string, number>>()
/** 深度分析队列里还有任务（排队 / 进行中）时，顶部状态条才出现 */
const deepTaskActive = computed(
  () => Number(deepProgress.value?.queued ?? 0) > 0 || Number(deepProgress.value?.running ?? 0) > 0
)
const deepAnalyzeAll = async () => {
  deepAllRunning.value = true
  try {
    // 先给预估，确认后再排（评审 P3：别一上来就烧钱）
    const pending = (statusBar.value as any)?.deepPending ?? null
    if (pending) {
      await message.confirm(
        `将把 ${pending} 个还没深度分析的仓库排进队列。\n单仓库上限 ${(await DevRepositoryApi.deepEstimate(1).then((e) => e.tokenLimit).catch(() => 300000)) / 10000} 万 token，并发 ${(await DevRepositoryApi.deepBackfillProgress().then((p: any) => p.concurrency).catch(() => 2))}。\n确认开始？`
      )
    }
    const result = await DevRepositoryApi.deepAnalyzeAll()
    message.success(`已排入 ${result.queued} 个仓库（4 并发），可在「业务」页签看结果`)
    await refreshProgress()
  } finally {
    deepAllRunning.value = false
  }
}
const refreshProgress = async () => {
  analyzeProgress.value = await DevRepositoryApi.analyzeAllProgress().catch(() => undefined)
  deepProgress.value = await DevRepositoryApi.deepBackfillProgress().catch(() => undefined)
}
const deepPause = async () => {
  const n = await DevRepositoryApi.deepQueuePause()
  message.success(`已暂停 ${n} 个待跑任务`)
  await refreshProgress()
}
const deepResume = async () => {
  const n = await DevRepositoryApi.deepQueueResume()
  message.success(`已继续 ${n} 个任务`)
  await refreshProgress()
}
const deepCancel = async () => {
  await message.confirm('取消所有还没跑的深度分析任务？')
  const n = await DevRepositoryApi.deepQueueCancel()
  message.success(`已取消 ${n} 个任务`)
  await refreshProgress()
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

/** 换一个 / 手动挂 */
const swapVisible = ref(false)
const swapKeyword = ref('')
const swapCandidates = ref<any[]>([])
const swapRepository = ref<DevRepository>()
const openSwap = async (row: DevRepository) => {
  swapRepository.value = row
  swapKeyword.value = ''
  swapVisible.value = true
  await searchCandidates()
}
const searchCandidates = async () => {
  swapCandidates.value = (await DevRepositoryApi.candidateSearch(swapKeyword.value)) ?? []
}
const confirmSwap = (item: any) => {
  swapVisible.value = false
  attachConfirmRef.value?.open(swapRepository.value, {
    type: item.candidateType,
    id: item.candidateId,
    name: item.candidateName ?? '',
    desc: item.customer ? `客户 ${item.customer}` : undefined
  })
}

/** 批量确认：先出预览，确认后才提交 */
const previewRows = ref<any[]>([])
const previewVisible = ref(false)
const includedCount = computed(() => previewRows.value.filter((row) => !row.skip && row.included !== false).length)
const confirmTopBatch = async () => {
  previewRows.value = ((await DevRepositoryApi.confirmBatchPreview(selectedIds.value)) ?? []).map((row) => ({
    ...row,
    included: !row.skip,
    picked: row.skip ? undefined : `${row.candidateType}#${row.candidateId}`
  }))
  previewVisible.value = true
}
const onPickChange = (row: any) => {
  const [candidateType, candidateId] = String(row.picked).split('#')
  row.candidateType = candidateType
  row.candidateId = Number(candidateId)
}
const submitBatch = async () => {
  const rows = previewRows.value.filter((row) => !row.skip && row.included !== false)
  previewVisible.value = false
  if (!rows.length) {
    message.warning('没有可确认的仓库')
    return
  }
  // 一次提交：后端写一条汇总日志，前端一次请求
  const result = await DevRepositoryApi.batchConfirm(
    rows.map((row) => ({
      repositoryId: row.repositoryId,
      candidateType: row.candidateType,
      candidateId: row.candidateId
    }))
  )
  if (result.failed?.length) {
    message.warning(`已确认 ${result.success} 个，失败 ${result.failed.length} 个：${result.failed.join('；')}`)
  } else {
    message.success(`已确认 ${result.success} 个仓库的匹配`)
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

/** 批量回填默认分支：老仓库的空默认分支（同步列表接口不返回默认分支） */
const backfillBranch = async () => {
  backfillingBranch.value = true
  try {
    const runId = await DevRepositoryApi.backfillDefaultBranch()
    message.success('已开始回填默认分支，进度见运行记录')
    if (runId) openRunLog()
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
.dev-overview {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 16px;
  margin-bottom: 16px;
}

.dev-overview .dev-card {
  min-height: 88px;
}

.dev-repo__head {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
  flex-wrap: wrap;
}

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

.dev-repo__warn {
  color: var(--el-color-warning);
}

.dev-repo__path {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dev-swap__list {
  margin-top: 8px;
  max-height: 360px;
  overflow: auto;
}

.dev-swap__item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 0;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
</style>

<style lang="scss" scoped>
.dev-repo__idle {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-color-warning-dark-2);
}
</style>
