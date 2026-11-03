<template>
  <ContentWrap>
    <!-- 页头 -->
    <div class="board-head">
      <div>
        <b class="board-title">项目</b>
      </div>
      <el-button
        type="primary"
        @click="openForm('create')"
        v-hasPermi="['channel:opportunity:create']"
      >
        <Icon icon="ep:plus" class="mr-5px" /> 新建项目
      </el-button>
    </div>

    <!-- 阶段视图 -->
    <div class="board-tabs">
      <button
        v-for="tab in TABS"
        :key="tab.key"
        class="board-tab"
        :class="{ 'is-active': query.tab === tab.key }"
        @click="switchTab(tab.key)"
      >
        {{ tab.label }}
        <span class="board-tab__count">{{ counts[tab.key] ?? 0 }}</span>
        <span
          v-if="tab.key === 'collecting' && counts.overdue"
          class="board-tab__badge"
        >逾期 {{ counts.overdue }}</span>
      </button>
    </div>

    <!-- 再筛 -->
    <div class="board-filters">
      <span class="board-filters__label">再筛：</span>
      <button
        class="board-chip"
        :class="{ 'is-active': query.flag === 'stuck' }"
        @click="toggleFlag('stuck')"
      >
        卡住 30 天以上
      </button>
      <button
        class="board-chip"
        :class="{ 'is-active': query.flag === 'missing-price' }"
        @click="toggleFlag('missing-price')"
      >
        缺价格
      </button>
      <button
        class="board-chip"
        :class="{ 'is-active': !!query.milestoneOverdue }"
        @click="toggleMilestoneOverdue"
      >
        里程碑超期
      </button>
      <el-select
        v-model="query.channelPartyId"
        placeholder="按渠道"
        clearable
        filterable
        class="!w-200px"
        @change="reload"
      >
        <el-option
          v-for="item in channels"
          :key="item.id"
          :label="item.name"
          :value="item.id!"
        />
      </el-select>
      <el-input
        v-model="query.keyword"
        placeholder="项目、客户、渠道"
        clearable
        class="!w-260px ml-auto"
        @keyup.enter="reload"
        @clear="reload"
      >
        <template #prefix><Icon icon="ep:search" /></template>
      </el-input>
    </div>

    <!-- 列表 -->
    <el-skeleton v-if="firstLoading" :rows="8" animated class="mt-10px" />
    <el-table
      v-else
      v-loading="loading"
      :data="rows"
      :stripe="true"
      class="board-table"
      row-key="opportunityId"
      @row-click="openDetail"
    >
      <el-table-column label="项目" min-width="230">
        <template #default="{ row }">
          <div class="proj-name">{{ row.name }}</div>
          <div class="proj-sub">
            {{ row.channelName || '未指定渠道' }}<template v-if="row.customerName">
              · {{ row.customerName }}</template>
          </div>
        </template>
      </el-table-column>

      <el-table-column label="阶段" min-width="220">
        <template #header>
          <span>阶段</span>
          <el-tooltip
            content="四格依次是：谈 · 签 · 交付 · 收。绿 = 做完，蓝 = 进行中，橙 = 卡住，红 = 逾期或延期"
            placement="top"
          >
            <Icon icon="ep:info-filled" class="ml-4px proj-muted" />
          </el-tooltip>
        </template>
        <template #default="{ row }">
          <div class="segments">
            <span
              v-for="step in SEGMENTS"
              :key="step.key"
              class="segment"
              :class="'is-' + (row.segments?.[step.key] ?? 'todo')"
              :title="step.label"
            ></span>
          </div>
          <div class="stage-text">{{ stageText(row) }}</div>
          <div v-if="row.currentMilestone" class="stage-milestone">
            {{ row.currentMilestone }}
            <span v-if="Number(row.milestoneOverdueDays) > 0" class="is-danger">
              · 超期 {{ row.milestoneOverdueDays }} 天
            </span>
          </div>
        </template>
      </el-table-column>

      <el-table-column label="合同额" width="120" align="right">
        <template #default="{ row }">
          <span v-if="Number(row.contractAmount) > 0">{{ formatWan(row.contractAmount) }}</span>
          <span v-else-if="estimateOf(row)" class="proj-muted">
            预计 {{ formatWan(estimateOf(row)!.expected) }}
          </span>
          <span v-else class="proj-muted">—</span>
        </template>
      </el-table-column>

      <el-table-column label="已收" width="110" align="right">
        <template #default="{ row }">
          <span v-if="Number(row.contractAmount) > 0" class="proj-received">
            {{ formatWan(row.receivedAmount) }}
          </span>
          <span v-else class="proj-muted">—</span>
        </template>
      </el-table-column>

      <el-table-column label="还欠" width="110" align="right">
        <template #default="{ row }">
          <span v-if="Number(row.owedAmount) > 0" class="proj-owed">
            {{ formatWan(row.owedAmount) }}
          </span>
          <span v-else class="proj-muted">—</span>
        </template>
      </el-table-column>

      <el-table-column label="卡在哪" min-width="150">
        <template #default="{ row }">
          <span v-if="stuckOf(row)" class="stuck proj-ellipsis" :class="'is-' + stuckOf(row)!.tone">
            {{ stuckOf(row)!.text }}
          </span>
          <span v-else class="proj-muted">—</span>
        </template>
      </el-table-column>

      <el-table-column label="最近跟进" width="120">
        <template #default="{ row }">
          <span v-if="row.lastFollowUpTime">{{ formatFollowDate(row.lastFollowUpTime) }}</span>
          <span v-else class="proj-muted">—</span>
        </template>
      </el-table-column>

      <el-table-column label="操作" width="110" align="center" fixed="right">
        <template #default="{ row }">
          <el-button
            link
            type="primary"
            size="small"
            @click.stop="openMilestoneProgress(row)"
          >
            更新进度
          </el-button>
        </template>
      </el-table-column>

      <template #empty>
        <el-empty description="这个视图下还没有项目" :image-size="90" />
      </template>
    </el-table>

    <el-pagination
      v-if="total > 0"
      v-model:current-page="query.pageNo"
      v-model:page-size="query.pageSize"
      :total="total"
      :page-sizes="[20, 50, 100]"
      layout="total, sizes, prev, pager, next"
      class="mt-12px justify-end"
      @current-change="load"
      @size-change="reload"
    />

    <div class="board-note">
      阶段条四格依次是：谈 · 签 · 交付 · 收。绿 = 做完，蓝 = 进行中，橙 = 卡住，红 = 逾期或延期。
    </div>

    <OpportunityForm ref="formRef" @success="reload" />
    <MilestoneProgressDrawer ref="milestoneProgressRef" @success="reload" />
  </ContentWrap>
</template>

<script setup lang="ts">
import { formatWan } from '../components/useChannelFormat'
import { ProjectApi, ProjectBoardRow } from '@/api/channel/project'
import { PartyApi, Party } from '@/api/channel/party'
import OpportunityForm from '../opportunity/OpportunityForm.vue'
import MilestoneProgressDrawer from '../components/MilestoneProgressDrawer.vue'

/**
 * 项目列表（新方案主入口）。
 *
 * 一个商机就是一个项目：从线索一直到收完钱。原来的商机、合同、交付项目、应收合成这一张表，
 * 按阶段切成「在谈 / 已签待交付 / 交付中 / 待收款 / 已结清 / 丢单」几个视图。
 * 口径见后端 ChannelProjectBoardService。
 */
defineOptions({ name: 'ChannelProjectBoard' })

const router = useRouter()

const TABS = [
  { key: 'all', label: '全部' },
  { key: 'talking', label: '在谈' },
  { key: 'signed', label: '已签待交付' },
  { key: 'delivering', label: '交付中' },
  { key: 'collecting', label: '待收款' },
  { key: 'settled', label: '已结清' },
  { key: 'lost', label: '丢单' }
]

const SEGMENTS = [
  { key: 'talk', label: '谈' },
  { key: 'sign', label: '签' },
  { key: 'deliver', label: '交付' },
  { key: 'collect', label: '收' }
]

const PROJECT_STATUS_LABELS: Record<string, string> = {
  planned: '计划中',
  delivering: '交付中',
  accepting: '验收中',
  accepted: '已验收',
  closed: '已完结',
  cancelled: '已取消'
}

const query = reactive({
  tab: 'all',
  flag: undefined as string | undefined,
  channelPartyId: undefined as number | undefined,
  keyword: '',
  milestoneOverdue: undefined as boolean | undefined,
  pageNo: 1,
  pageSize: 20
})

const loading = ref(false)
const firstLoading = ref(true)
const rows = ref<ProjectBoardRow[]>([])
const counts = ref<Record<string, number>>({})
const total = ref(0)
const channels = ref<Party[]>([])

const formRef = ref()

const load = async () => {
  loading.value = true
  try {
    const result = await ProjectApi.getBoard({ ...query })
    rows.value = result.rows || []
    counts.value = result.counts || {}
    total.value = result.total || 0
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

const reload = () => {
  query.pageNo = 1
  load()
}

const switchTab = (tab: string) => {
  query.tab = tab
  reload()
}

const toggleFlag = (flag: string) => {
  query.flag = query.flag === flag ? undefined : flag
  reload()
}

/** 只看里程碑超期的行 */
const toggleMilestoneOverdue = () => {
  query.milestoneOverdue = query.milestoneOverdue ? undefined : true
  reload()
}

const loadChannels = async () => {
  try {
    const page = await PartyApi.getPartyPage({ pageNo: 1, pageSize: 200 })
    channels.value = (page.list || []).filter((item) => item.kind === 'channel')
  } catch {
    channels.value = []
  }
}

/** 阶段文字：把「在哪一步」说清楚 */
const stageText = (row: ProjectBoardRow) => {
  switch (row.tab) {
    case 'talking':
      return row.stage === 'won' ? '电信已签，本方未签' : `在谈 · ${row.stageLabel ?? ''}`
    case 'signed':
      return '已签待交付'
    case 'delivering':
      return `交付中 · ${PROJECT_STATUS_LABELS[row.projectStatus ?? ''] ?? '推进中'}`
    case 'collecting':
      return '待收款'
    case 'settled':
      return '已结清'
    default:
      return '丢单'
  }
}

/** 还没签本方合同时，钱一栏显示「预计 · 客户预算」；两个都没有就不显示 */
const estimateOf = (row: ProjectBoardRow) => {
  const expected = row.agreedPrice ?? row.expectedContractAmount
  if (expected == null && row.customerBudget == null) {
    return undefined
  }
  return { expected, budget: row.customerBudget }
}

/** 卡在哪：逾期 > 未签 > 未收 > 研发停滞 > 风险原因 > 缺价格 */
const stuckOf = (row: ProjectBoardRow): { text: string; tone: string } | undefined => {
  if (Number(row.overdueAmount) > 0) {
    return { text: `逾期 ${formatWan(row.overdueAmount)}`, tone: 'danger' }
  }
  if (row.stuckType === 'unsigned_contract') {
    return {
      text: row.stuckDays ? `本方合同 ${row.stuckDays} 天没签` : '本方合同没签',
      tone: 'warning'
    }
  }
  if (row.stuckType === 'signed_not_received') {
    return {
      text: row.stuckDays
        ? `还欠 ${formatWan(row.owedAmount)} · ${row.stuckDays} 天没动`
        : `还欠 ${formatWan(row.owedAmount)} 未收`,
      tone: 'warning'
    }
  }
  if ((row.devStaleDays ?? 0) >= 14) {
    return { text: `研发 ${row.devStaleDays} 天没提交`, tone: 'warning' }
  }
  if (row.riskReason && row.riskReason !== '暂无明显风险信号') {
    return { text: row.riskReason, tone: row.riskLevel === 'high' ? 'danger' : 'warning' }
  }
  if (row.missing) {
    return { text: `缺 ${row.missing}`, tone: 'muted' }
  }
  return undefined
}

/** 下一步日期：近处显示「今天 / 明天」，其余显示月-日 */
const formatFollowDate = (time?: number | null) => {
  if (!time) return ''
  const date = new Date(time)
  const today = new Date()
  const pad = (n: number) => String(n).padStart(2, '0')
  const sameDay = (a: Date, b: Date) =>
    a.getFullYear() === b.getFullYear() && a.getMonth() === b.getMonth() && a.getDate() === b.getDate()
  if (sameDay(date, today)) return '今天'
  const tomorrow = new Date(today.getTime() + 24 * 3600 * 1000)
  if (sameDay(date, tomorrow)) return '明天'
  return `${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

const openForm = (type: 'create' | 'update', id?: number) => formRef.value?.open(type, id)

/** 更新进度：按商机找到本项目，打开里程碑进度抽屉（取不到就退回项目详情交付页签） */
const milestoneProgressRef = ref()
const openMilestoneProgress = (row: ProjectBoardRow) => {
  milestoneProgressRef.value?.open({ opportunityId: row.opportunityId, name: row.name })
}

/** 点开一行 = 进项目详情（从线索到收完钱一页到底） */
const openDetail = (row: ProjectBoardRow) => {
  router.push({ path: '/channel/project/detail', query: { id: row.opportunityId } })
}

onMounted(() => {
  loadChannels()
  load()
})
</script>

<style scoped lang="scss">
.board-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;

  .board-title {
    font-size: 15px;
  }

  .board-sub {
    margin-left: 8px;
    font-size: 13px;
    color: var(--el-text-color-secondary);
  }
}

.board-tabs {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 2px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.board-tab {
  position: relative;
  padding: 8px 12px;
  font-size: 14px;
  color: var(--el-text-color-regular);
  background: none;
  border: none;
  border-bottom: 2px solid transparent;
  cursor: pointer;

  &:hover {
    color: var(--el-color-primary);
  }

  &.is-active {
    color: var(--el-color-primary);
    font-weight: 600;
    border-bottom-color: var(--el-color-primary);
  }

  &__count {
    margin-left: 4px;
    font-variant-numeric: tabular-nums;
    color: var(--el-text-color-secondary);
  }

  &__badge {
    margin-left: 6px;
    padding: 0 6px;
    font-size: 12px;
    line-height: 18px;
    color: var(--el-color-danger);
    background: var(--el-color-danger-light-9);
    border-radius: 9px;
  }
}

.board-filters {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin: 12px 0;

  &__label {
    font-size: 13px;
    color: var(--el-text-color-secondary);
  }
}

.board-chip {
  padding: 4px 12px;
  font-size: 13px;
  color: var(--el-text-color-regular);
  background: var(--el-fill-color-light);
  border: 1px solid transparent;
  border-radius: 14px;
  cursor: pointer;

  &:hover {
    color: var(--el-color-primary);
  }

  &.is-active {
    color: var(--el-color-primary);
    background: var(--el-color-primary-light-9);
    border-color: var(--el-color-primary-light-5);
  }
}

.board-table {
  :deep(.el-table__row) {
    cursor: pointer;
  }
}

.proj-name {
  font-weight: 600;
  color: var(--el-color-primary);
}

.proj-sub {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.segments {
  display: flex;
  gap: 3px;
  width: 180px;
  max-width: 100%;
}

.segment {
  flex: 1;
  height: 6px;
  border-radius: 3px;
  background: var(--el-fill-color-dark);

  &.is-done {
    background: var(--el-color-success);
  }

  &.is-doing {
    background: var(--el-color-primary);
  }

  &.is-stuck {
    background: var(--el-color-danger);
  }
}

.stage-text {
  margin-top: 5px;
  font-size: 12px;
  color: var(--el-text-color-regular);
}

.stage-milestone {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.stuck {
  font-size: 13px;

  &.is-danger {
    color: var(--el-color-danger);
  }

  &.is-warning {
    color: var(--el-color-warning-dark-2);
  }

  &.is-muted {
    color: var(--el-text-color-secondary);
  }
}

.is-danger {
  color: var(--el-color-danger);
}

.next-action {
  font-size: 13px;
}

.next-date {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.board-note {
  margin-top: 12px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

/* 列表收敛：三列钱各自右对齐；「卡在哪」一行省略 */
.proj-muted {
  color: var(--el-text-color-secondary);
}

.proj-received {
  color: var(--el-color-success);
}

.proj-owed {
  color: var(--el-color-danger);
}

.proj-ellipsis {
  display: inline-block;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
