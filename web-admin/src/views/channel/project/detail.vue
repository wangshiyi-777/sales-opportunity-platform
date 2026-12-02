<template>
  <ContentWrap v-loading="loading">
    <!-- 面包屑 -->
    <div class="detail-crumb">
      <el-breadcrumb separator="/">
        <el-breadcrumb-item :to="{ path: '/channel/project' }">项目</el-breadcrumb-item>
        <el-breadcrumb-item>{{ opp?.name ?? '项目详情' }}</el-breadcrumb-item>
      </el-breadcrumb>
      <div class="detail-crumb__nav">
        <el-button link :disabled="!hasPrev" @click="goPrev">‹ 上一个</el-button>
        <el-button link :disabled="!hasNext" @click="goNext">下一个 ›</el-button>
      </div>
    </div>

    <!-- 标题：项目名 + 渠道 · 客户 -->
    <div class="detail-head">
      <div class="detail-head__main">
        <b class="detail-title">{{ opp?.name }}</b>
        <span v-if="canPresales" class="detail-sub">
          {{ channelName }}<template v-if="customerName"> · {{ customerName }}</template>
        </span>
      </div>
      <el-tag v-if="stageLabel && canPresales" size="small" type="info">{{ stageLabel }}</el-tag>
    </div>

    <!-- 阶段条：谈 · 签 · 交付 · 收 -->
    <div class="stage-bars">
      <div v-for="step in visibleStages" :key="step.key" class="stage-bar">
        <div class="stage-bar__track" :class="'is-' + step.state"></div>
        <div class="stage-bar__text">
          <b>{{ step.label }}</b>
          <span>· {{ step.text }}</span>
        </div>
      </div>
    </div>

    <!-- 钱：客户预算 / 约定价 / 本方合同 / 已开票 / 已收 / 还欠 -->
    <div v-if="canPresales || canContract || canSecret" class="money-cards">
      <div v-if="canPresales" class="money-card">
        <span class="money-card__label">客户预算</span>
        <b class="money-card__value">{{ formatWan(amounts?.customerBudget) }}</b>
      </div>
      <div v-if="canSecret" class="money-card">
        <span class="money-card__label">约定价</span>
        <b class="money-card__value">{{ formatWan(opp?.agreedPrice) }}</b>
        <span v-if="evidenceCount > 0" class="money-card__hint is-success">有凭证</span>
      </div>
      <div v-if="canContract" class="money-card">
        <span class="money-card__label">本方合同</span>
        <b class="money-card__value">{{ formatWan(amounts?.ownContractAmount) }}</b>
        <span v-if="pendingContractCount > 0" class="money-card__hint">
          待签 {{ pendingContractCount }} 份
        </span>
      </div>
      <div v-if="canContract" class="money-card">
        <span class="money-card__label">已开票</span>
        <b class="money-card__value">{{ formatWan(amounts?.invoicedAmount) }}</b>
      </div>
      <div v-if="canContract" class="money-card">
        <span class="money-card__label">已收</span>
        <b class="money-card__value is-success">{{ formatWan(amounts?.receivedAmount) }}</b>
      </div>
      <div v-if="canContract" class="money-card" :class="{ 'is-warn': Number(amounts?.unpaidAmount) > 0 }">
        <span class="money-card__label">还欠</span>
        <b class="money-card__value">{{ formatWan(amounts?.unpaidAmount) }}</b>
        <span v-if="Number(amounts?.overdueAmount) > 0" class="money-card__hint is-danger">
          逾期 {{ formatWan(amounts?.overdueAmount) }}
        </span>
      </div>
      <div v-if="canContract && Number(amounts?.deductedAmount) > 0" class="money-card">
        <span class="money-card__label">已批扣减</span>
        <b class="money-card__value">{{ formatWan(amounts?.deductedAmount) }}</b>
      </div>
    </div>

    <!-- 一页到底：谈 / 签 / 收 / 记录 直接复用商机详情（inline 形态，不弹抽屉） -->
    <!-- 四期：三块常驻面板（拿单卡 / 损益 / 成员产出）已移入详情页签内，不再压在这里 -->
    <el-divider />
    <OpportunityDetailDrawer
      ref="bodyRef"
      inline
      compact
      :inline-id="id"
      :nav-list="navList"
      @changed="reload"
    />
  </ContentWrap>
</template>

<script setup lang="ts">
import { useChannelPerm } from '../components/useChannelPerm'
import { formatWan } from '../components/useChannelFormat'
import { DICT_TYPE, getStrDictOptions } from '@/utils/dict'
import {
  OpportunityApi,
  Opportunity,
  OpportunityAmountSummary,
  OpportunityChainStatus
} from '@/api/channel/opportunity'
import { ProjectApi } from '@/api/channel/project'
import { AcceptanceApi, Acceptance } from '@/api/channel/acceptance'
import { OpportunityPartyApi } from '@/api/channel/opportunityparty'
import { PartyApi } from '@/api/channel/party'
import { EvidenceApi } from '@/api/channel/evidence'
import OpportunityDetailDrawer from '../opportunity/OpportunityDetailDrawer.vue'

/**
 * 项目详情：从线索到收完钱一页到底。
 *
 * 顶上把「谈 / 签 / 交付 / 收」四步的状态和六项关键金额摊开，下面直接复用商机详情的内容
 * （inline 形态，不弹抽屉），所以商机、合同、交付、应收的明细都在同一页里。
 */
defineOptions({ name: 'ChannelProjectDetail' })

const { canSecret, canPresales, canContract } = useChannelPerm()

const route = useRoute()
const router = useRouter()

/** 内嵌的商机详情（用来从别的页面跳进来时直接落到某个页签 / 弹某个表单） */
const bodyRef = ref()

const id = computed(() => Number(route.query.id))
const loading = ref(false)
const opp = ref<Opportunity>()
const amounts = ref<OpportunityAmountSummary>()
const chain = ref<OpportunityChainStatus>()
const projectStatus = ref<string>()
const projectId = ref<number>()
const channelName = ref('')
const customerName = ref('')
const evidenceCount = ref(0)
const navList = ref<Opportunity[]>([])
/** 本项目的里程碑（交付阶段条显示当前里程碑与超期） */
const milestones = ref<Acceptance[]>([])

const navIndex = computed(() => navList.value.findIndex((item) => item.id === id.value))
const hasPrev = computed(() => navIndex.value > 0)
const hasNext = computed(() => navIndex.value >= 0 && navIndex.value < navList.value.length - 1)

const goPrev = () => {
  const target = navList.value[navIndex.value - 1]
  if (target) {
    router.push({ path: '/channel/project/detail', query: { id: target.id } })
  }
}
const goNext = () => {
  const target = navList.value[navIndex.value + 1]
  if (target) {
    router.push({ path: '/channel/project/detail', query: { id: target.id } })
  }
}

const stageLabel = computed(
  () =>
    getStrDictOptions(DICT_TYPE.CHANNEL_OPPORTUNITY_STAGE).find(
      (item) => item.value === opp.value?.stage
    )?.label ?? ''
)

const PROJECT_STATUS_LABELS: Record<string, string> = {
  planned: '计划中',
  delivering: '交付中',
  accepting: '验收中',
  accepted: '已验收',
  closed: '已完结',
  cancelled: '已取消'
}

const pendingContractCount = computed(() => Number(chain.value?.pendingContractCount ?? 0))

/** 当前里程碑：进行中的优先，没有就第一个未开始 */
const currentMilestone = computed(
  () =>
    milestones.value.find((item) => item.status === 'in_progress') ??
    milestones.value.find((item) => item.status === 'not_started')
)

/** 里程碑超期天数：计划日期早于今天且还没完成 */
const milestoneOverdueDays = (milestone?: Acceptance) => {
  if (!milestone?.plannedDate || milestone.status === 'passed') return 0
  const pad = (n: number) => String(n).padStart(2, '0')
  const now = new Date()
  const today = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
  if (milestone.plannedDate >= today) return 0
  return Math.round((Date.parse(today) - Date.parse(milestone.plannedDate)) / 86400000)
}

/** 交付阶段小字：有里程碑就说里程碑（超期带天数），否则沿用项目状态中文 */
const deliverText = computed(() => {
  const milestone = currentMilestone.value
  if (milestone?.name) {
    const overdue = milestoneOverdueDays(milestone)
    return overdue > 0 ? `${milestone.name}（超期 ${overdue} 天）` : milestone.name
  }
  return projectStatus.value ? PROJECT_STATUS_LABELS[projectStatus.value] ?? '推进中' : '未开始'
})

const stages = computed(() => {
  const stage = opp.value?.stage
  const signed = Number(chain.value?.signedContractCount ?? 0) > 0
  const pending = pendingContractCount.value > 0
  const contract = Number(chain.value?.contractAmount ?? 0)
  const received = Number(chain.value?.receivedAmount ?? 0)
  const overdue = Number(amounts.value?.overdueAmount ?? 0)

  const talkState = signed || stage === 'won' ? 'done' : stage === 'lost' ? 'todo' : 'doing'
  const signState = signed ? 'done' : pending ? 'doing' : stage === 'won' ? 'stuck' : 'todo'
  const deliverState = !projectStatus.value
    ? 'todo'
    : ['accepted', 'closed'].includes(projectStatus.value)
      ? 'done'
      : projectStatus.value === 'planned'
        ? 'doing'
        : 'doing'
  const collectState =
    contract > 0 && received + Number(amounts.value?.deductedAmount ?? 0) >= contract
      ? 'done'
      : overdue > 0
        ? 'stuck'
        : received > 0
          ? 'doing'
          : 'todo'

  return [
    { key: 'talk', label: '谈', state: talkState, text: stageLabel.value },
    {
      key: 'sign',
      label: '签',
      state: signState,
      text: signed ? `本方合同已签 ${chain.value?.signedContractCount} 份` : pending ? '待签' : '本方合同未签'
    },
    {
      key: 'deliver',
      label: '交付',
      state: deliverState,
      text: deliverText.value
    },
    {
      key: 'collect',
      label: '收',
      state: collectState,
      text:
        (received > 0 ? `已收 ${formatWan(received)}` : '未收') +
        (overdue > 0 ? `，逾期 ${formatWan(overdue)}` : '')
    }
  ]
})

const visibleStages = computed(() =>
  stages.value.filter((step) => {
    if (step.key === 'talk') return canPresales.value
    if (step.key === 'sign' || step.key === 'collect') return canContract.value
    return true
  })
)

const load = async () => {
  if (!id.value) {
    return
  }
  loading.value = true
  try {
    const [detail, summary, chainList, projects, parties, evidence] = await Promise.all([
      OpportunityApi.getOpportunity(id.value),
      OpportunityApi.getAmountSummary(id.value).catch(() => undefined),
      OpportunityApi.getChainStatus([id.value]).catch(() => []),
      ProjectApi.getProjectPage({ pageNo: 1, pageSize: 1, opportunityId: id.value }).catch(() => ({
        list: []
      })),
      OpportunityPartyApi.getOpportunityPartyPage({ pageNo: 1, pageSize: 50, opportunityId: id.value }).catch(
        () => ({ list: [] })
      ),
      EvidenceApi.list(id.value).catch(() => [])
    ])
    opp.value = detail
    amounts.value = summary
    chain.value = chainList?.[0]
    projectStatus.value = projects?.list?.[0]?.status
    evidenceCount.value = Array.isArray(evidence) ? evidence.length : 0
    projectId.value = projects?.list?.[0]?.id
    milestones.value = projectId.value
      ? ((await AcceptanceApi.listByProject(projectId.value).catch(() => [])) ?? [])
      : []
    await resolveNames(parties?.list ?? [])
  } finally {
    loading.value = false
  }
}

/** 上一个 / 下一个：按项目列表的顺序走 */
const loadNav = async () => {
  try {
    const board = await ProjectApi.getBoard({ tab: 'all', pageNo: 1, pageSize: 200 })
    navList.value = (board.rows ?? []).map((row) => ({
      id: row.opportunityId,
      name: row.name,
      stage: row.stage
    }))
  } catch {
    navList.value = []
  }
}

/** 渠道取主渠道，客户取「最终客户」参与方 */
const resolveNames = async (parties: any[]) => {
  const channelId = opp.value?.primaryChannelPartyId
  const customerParty = parties.find((item) => item.role === 'end_customer')
  const ids = [channelId, customerParty?.partyId].filter(Boolean) as number[]
  const names: Record<number, string> = {}
  await Promise.all(
    ids.map(async (partyId) => {
      try {
        const party = await PartyApi.getParty(partyId)
        names[partyId] = party?.name ?? ''
      } catch {
        names[partyId] = ''
      }
    })
  )
  channelName.value = channelId ? names[channelId] || '未指定渠道' : '未指定渠道'
  customerName.value = customerParty ? names[customerParty.partyId] || '' : ''
}

const reload = () => load()

/**
 * 从别的页面跳进来时可能带了「直接落到某个页签 / 直接弹某个表单」：
 * 旧「商机详情」抽屉支持 open(row, tab, action)，改成整页跳转后用 query 传过来。
 */
const applyJump = async () => {
  const tab = route.query.tab as string | undefined
  const action = route.query.action as 'followup' | 'receipt' | undefined
  if (!tab && !action) return
  await nextTick()
  bodyRef.value?.open({ id: id.value, name: opp.value?.name }, tab, action)
}

onMounted(async () => {
  await load()
  loadNav()
  await applyJump()
})
watch(id, async () => {
  await load()
  await applyJump()
})
</script>

<style scoped lang="scss">
.detail-crumb {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;

  &__nav {
    display: flex;
    gap: 4px;
  }
}

.detail-head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 14px;

  &__main {
    display: flex;
    align-items: baseline;
    gap: 10px;
  }
}

.detail-title {
  font-size: 20px;
}

.detail-sub {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.stage-bars {
  display: flex;
  gap: 8px;
  margin-bottom: 14px;
}

.stage-bar {
  flex: 1;
  min-width: 0;

  &__track {
    height: 6px;
    margin-bottom: 6px;
    background: var(--el-fill-color-dark);
    border-radius: 3px;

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

  &__text {
    font-size: 12px;
    color: var(--el-text-color-regular);

    b {
      color: var(--el-text-color-primary);
    }
  }
}

.money-cards {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.money-card {
  flex: 1 1 130px;
  min-width: 130px;
  padding: 10px 12px;
  background: var(--el-fill-color-lighter);
  border-radius: 8px;

  &.is-warn {
    background: var(--el-color-danger-light-9);
  }

  &__label {
    display: block;
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }

  &__value {
    display: block;
    margin-top: 4px;
    font-size: 17px;
    font-variant-numeric: tabular-nums;

    &.is-success {
      color: var(--el-color-success);
    }
  }

  &__hint {
    display: block;
    margin-top: 2px;
    font-size: 12px;
    color: var(--el-text-color-secondary);

    &.is-success {
      color: var(--el-color-success);
    }

    &.is-danger {
      color: var(--el-color-danger);
    }
  }
}
</style>
