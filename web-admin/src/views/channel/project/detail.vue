<template>
  <ContentWrap v-loading="loading">
    <!-- 面包屑 -->
    <div class="detail-crumb">
      <el-breadcrumb separator="/">
        <el-breadcrumb-item :to="{ path: '/channel/project' }">项目</el-breadcrumb-item>
        <el-breadcrumb-item>{{ opp?.name ?? '项目详情' }}</el-breadcrumb-item>
      </el-breadcrumb>
      <ProjectDetailNav
        :position="navPosition"
        :prev-name="navList[navIndex - 1]?.name"
        :next-name="navList[navIndex + 1]?.name"
        :has-prev="hasPrev"
        :has-next="hasNext"
        @prev="goPrev"
        @next="goNext"
      />
    </div>

    <!-- 标题：项目名 + 渠道 · 客户 -->
    <div class="detail-head">
      <div class="detail-head__main">
        <b class="detail-title">{{ opp?.name }}</b>
        <span v-if="canPresales" class="detail-sub">
          {{ channelName }}<template v-if="customerName"> · {{ customerName }}</template>
        </span>
        <!-- E-10：渠道历史合作体质，谈单报价那一刻心里有底 -->
        <ChannelCooperationBody
          v-if="canPresales && channelPartyId"
          :channel-id="channelPartyId"
        />
      </div>
      <!-- P-06：常用动作上移到标题行（内嵌详情的重复按钮行已隐藏），加一枚显性的「拖入拆卡」虚线胶囊 -->
      <div class="detail-head__ops">
        <el-tag v-if="stageLabel && canPresales" size="small" type="info">{{ stageLabel }}</el-tag>
        <el-button size="small" type="primary" v-hasPermi="['channel:follow-up:create']" @click="openFollowUp">
          <Icon icon="ep:edit-pen" class="mr-4px" /> 记跟进
        </el-button>
        <el-button size="small" v-hasPermi="['channel:receipt:create']" @click="openReceipt">
          <Icon icon="ep:money" class="mr-4px" /> 登记到账
        </el-button>
        <el-dropdown v-if="canSecret" trigger="click" @command="onHeadAction">
          <el-button size="small">更多<Icon icon="ep:arrow-down" class="ml-4px" /></el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="price">价格与凭证</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
        <button
          v-if="canDropInbox"
          type="button"
          class="detail-drop"
          title="点此处选文件，或把合同 / 水单直接拖进页面"
          @click="pickFiles"
        >
          <Icon icon="ep:upload-filled" :size="13" /> 拖入或点选合同 / 水单拆卡
        </button>
        <input ref="fileInputRef" type="file" multiple class="detail-drop__input" @change="onFilePicked" />
      </div>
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

    <!-- 钱：白底细边框一条指标带，格间 1px 竖线分隔；缺约定价 / 成本价时给一枚淡蓝虚线「+ 补齐」 -->
    <div v-if="canPresales || canContract || canSecret" class="money-strip">
      <div v-if="canPresales" class="money-strip__cell">
        <span class="money-strip__label">客户预算</span>
        <b class="money-strip__value">{{ formatWan(amounts?.customerBudget) }}</b>
      </div>
      <div v-if="canSecret" class="money-strip__cell">
        <span class="money-strip__label">约定价</span>
        <MoneyQuickFix
          v-if="opp && opp.agreedPrice == null"
          label="约定价"
          :current="opp.agreedPrice"
          :saving="priceSaving"
          compact
          @save="(value) => savePrice('agreedPrice', value)"
        />
        <b v-else class="money-strip__value">{{ formatWan(opp?.agreedPrice) }}</b>
        <span v-if="evidenceCount > 0" class="money-strip__hint is-success">有凭证</span>
      </div>
      <div v-if="canSecret" class="money-strip__cell">
        <span class="money-strip__label">成本价</span>
        <MoneyQuickFix
          v-if="opp && opp.costPrice == null"
          label="成本价"
          :current="opp.costPrice"
          :saving="priceSaving"
          compact
          @save="(value) => savePrice('costPrice', value)"
        />
        <b v-else class="money-strip__value">{{ formatWan(opp?.costPrice) }}</b>
      </div>
      <div v-if="canContract" class="money-strip__cell">
        <span class="money-strip__label">本方合同</span>
        <b class="money-strip__value">{{ formatWan(amounts?.ownContractAmount) }}</b>
        <span v-if="pendingContractCount > 0" class="money-strip__hint">待签 {{ pendingContractCount }} 份</span>
      </div>
      <div v-if="canContract" class="money-strip__cell">
        <span class="money-strip__label">已开票</span>
        <b class="money-strip__value">{{ formatWan(amounts?.invoicedAmount) }}</b>
      </div>
      <div v-if="canContract" class="money-strip__cell">
        <span class="money-strip__label">已收</span>
        <b class="money-strip__value is-success">{{ formatWan(amounts?.receivedAmount) }}</b>
      </div>
      <div v-if="canContract" class="money-strip__cell" :class="{ 'is-warn': Number(amounts?.unpaidAmount) > 0 }">
        <span class="money-strip__label">还欠</span>
        <b class="money-strip__value">{{ formatWan(amounts?.unpaidAmount) }}</b>
        <span v-if="Number(amounts?.overdueAmount) > 0" class="money-strip__hint is-danger">
          逾期 {{ formatWan(amounts?.overdueAmount) }}
        </span>
      </div>
      <div v-if="canContract && Number(amounts?.deductedAmount) > 0" class="money-strip__cell">
        <span class="money-strip__label">已批扣减</span>
        <b class="money-strip__value">{{ formatWan(amounts?.deductedAmount) }}</b>
      </div>
    </div>

    <!--
      E-41：钱对不齐时一句话说清——开票比合同多出来的、已收比开票多出来的、逾期占比过高，
      直接在金额带下面点明「差在哪一类钱」，比让人自己拿计算器比三列数字可信。
    -->
    <div v-if="moneyBalance" class="money-balance" :class="`is-${moneyBalance.tone}`">
      <span class="money-balance__label">{{ moneyBalance.label }}</span>
      <span class="money-balance__text">{{ moneyBalance.text }}</span>
    </div>

    <!-- E-21：金额体检——把这一单钱上的毛病排一排，点一下直接去处理 -->
    <ProjectMoneyAnomalyStrip
      v-if="canContract || canSecret"
      :input="anomalyInput"
      @action="onAnomalyAction"
    />

    <!-- 一页到底：谈 / 签 / 收 / 记录 直接复用商机详情（inline 形态，不弹抽屉） -->
    <!-- 四期：三块常驻面板（拿单卡 / 损益 / 成员产出）已移入详情页签内，不再压在这里 -->
    <OpportunityDetailDrawer
      ref="bodyRef"
      inline
      compact
      :inline-id="id"
      :nav-list="navList"
      @changed="reload"
      @close="closeBody"
    />

    <!-- E-07：整页拖入文件自动拆卡。松手先上传，再交给收件 API 拆成待确认卡片 -->
    <ProjectDropOverlay :active="dragging" :count="fileCount" :max-files="maxFiles" />
  </ContentWrap>
</template>

<script setup lang="ts">
import { checkPermi } from '@/utils/permission'
import { useChannelPerm } from '../components/useChannelPerm'
import { useAgentContext } from '../components/agent/useAgentContext'
import { ElMessage } from 'element-plus'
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
import ProjectDropOverlay from './ProjectDropOverlay.vue'
import ProjectMoneyAnomalyStrip from './ProjectMoneyAnomalyStrip.vue'
import ChannelCooperationBody from '../components/ChannelCooperationBody.vue'
import ProjectDetailNav from './ProjectDetailNav.vue'
import MoneyQuickFix from './MoneyQuickFix.vue'
import { useGlobalDropzone } from './useGlobalDropzone'
import { uploadChannelFile, serializeFileIds, parseFileIds } from '../components/useChannelFiles'
import { InboxApi } from '@/api/channel/inbox'

/**
 * 项目详情：从线索到收完钱一页到底。
 *
 * 顶上把「谈 / 签 / 交付 / 收」四步的状态和六项关键金额摊开，下面直接复用商机详情的内容
 * （inline 形态，不弹抽屉），所以商机、合同、交付、应收的明细都在同一页里。
 */
defineOptions({ name: 'ChannelProjectDetail' })

const { openAgent, setActiveRecord } = useAgentContext()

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
/** 主渠道编号：用来查「合作几单 / 几天补签 / 几天回款」 */
const channelPartyId = ref<number>()
const customerName = ref('')
const evidenceCount = ref(0)
const navList = ref<Opportunity[]>([])
/** 本项目的里程碑（交付阶段条显示当前里程碑与超期） */
const milestones = ref<Acceptance[]>([])

const navIndex = computed(() => navList.value.findIndex((item) => item.id === id.value))
const hasPrev = computed(() => navIndex.value > 0)
const hasNext = computed(() => navIndex.value >= 0 && navIndex.value < navList.value.length - 1)

/** 第 i / N 单：只在看板带过来的列表上下文里显示 */
const navPosition = computed(() =>
  navList.value.length > 1 && navIndex.value >= 0
    ? { index: navIndex.value, total: navList.value.length }
    : null
)

// ---------------------------------------------------------------- E-18 顶栏快切 + 金额就地补

/** Alt + ← / → 切上下单：在输入框里不响应，避免和选择文字冲突 */
const onDetailKeydown = (event: KeyboardEvent) => {
  if (!event.altKey || (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight')) return
  const target = event.target as HTMLElement | null
  if (target && ['INPUT', 'TEXTAREA'].includes(target.tagName)) return
  event.preventDefault()
  if (event.key === 'ArrowLeft') goPrev()
  else goNext()
}

/** 就地补底价：只提交这两格，不把整张商机表单回传（避免旧值覆盖别处刚改的字段） */
const priceSaving = ref(false)
const savePrice = async (field: 'agreedPrice' | 'costPrice', value: number) => {
  const current = opp.value
  if (!current?.id || current.lockVersion == null) {
    ElMessage.warning('商机还没加载好，请稍后再试')
    return
  }
  priceSaving.value = true
  try {
    await OpportunityApi.updatePrices({
      id: current.id,
      lockVersion: current.lockVersion,
      costPrice: field === 'costPrice' ? value : Number(current.costPrice ?? 0) || null,
      agreedPrice: field === 'agreedPrice' ? value : Number(current.agreedPrice ?? 0) || null
    })
    ElMessage.success(`已补${field === 'costPrice' ? '成本价' : '约定价'}`)
    await load()
  } catch {
    ElMessage.error('没保存上，可能是别处刚改过这一单，刷新后再试')
  } finally {
    priceSaving.value = false
  }
}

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
  channelPartyId.value = channelId ?? undefined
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

// ---------------------------------------------------------------- E-07 整页拖入拆卡

const canDropInbox = computed(() => checkPermi(['channel:inbox:create']))

/**
 * 拖进来之后：逐个上传 → 拼成 fileIds → 调收件 submit。
 * 后端会按内容拆出「跟进 / 交付修改 / 查账 / 开票」四类卡片，写账本仍要人工点「确认入库」。
 * 拆完自动打开助手抽屉的待确认列表，让用户当场核对；这里不替他点确认。
 */
const handleDroppedFiles = async (files: File[]) => {
  const loadingRef = ElMessage({
    message: `正在读取 ${files.length} 个文件…`,
    type: 'info',
    duration: 0,
    showClose: false
  })
  try {
    const ids: number[] = []
    const failed: string[] = []
    for (const file of files) {
      try {
        const item = await uploadChannelFile(file)
        if (item) ids.push(item.id)
        else failed.push(file.name)
      } catch {
        failed.push(file.name)
      }
    }
    if (!ids.length) {
      ElMessage.error('文件都没能上传，可能是格式或网络问题')
      return
    }
    const result = await InboxApi.submit({
      fileIds: serializeFileIds([...parseFileIds(null), ...ids].slice(0, maxFiles)),
      rawText: `来自项目「${opp.value?.name ?? ''}」拖入的 ${files.length} 个文件`,
      sourceChannel: 'web'
    })
    const cardCount = result?.cards?.length ?? 0
    if (result?.degraded && cardCount <= 1) {
      ElMessage.warning('没认出具体事项，已按原文收下，可在待确认里手工核对')
    } else {
      ElMessage.success(`拆出 ${cardCount} 件事，请在待确认卡片里核对后入库`)
    }
    if (failed.length) {
      ElMessage.warning(`有 ${failed.length} 个文件没上传成功：${failed.join('、')}`)
    }
    // 打开助手，用户当场确认；不自动入库是铁律
    openAgent('我刚把文件拖进了这个项目，帮我把拆出来的事项列出来')
  } catch {
    ElMessage.error('读取文件失败，稍后再试')
  } finally {
    loadingRef.close()
  }
}

/** 拆完卡片后助手抽屉会盖在商机详情上，关掉抽屉时回到项目详情本身 */
// ---------------------------------------------------------------- E-41 钱对不齐说明

/**
 * 三列钱（合同 / 已开票 / 已收）之间最常见的三种对不齐：
 *  ① 已开票 > 合同：多开的票要么退，要么补合同；
 *  ② 已收 > 已开票：有到账没开票（先收后票），报税与对账时要有说明；
 *  ③ 逾期占比 > 30%：这单回款结构偏坏，催收优先级要提上来。
 * 都正常时不出这一行（不占版面）。
 */
const moneyBalance = computed(() => {
  const contract = Number(amounts.value?.ownContractAmount ?? 0)
  const invoiced = Number(amounts.value?.invoicedAmount ?? 0)
  const received = Number(amounts.value?.receivedAmount ?? 0)
  const overdue = Number(amounts.value?.overdueAmount ?? 0)
  if (contract <= 0) return null
  if (invoiced > contract + 0.01) {
    return {
      tone: 'warn',
      label: '开票超合同',
      text: `已开票比合同多 ${formatWan(invoiced - contract)}：要么红冲，要么补合同金额`
    }
  }
  if (received > invoiced + 0.01) {
    return {
      tone: 'info',
      label: '先收后票',
      text: `已收比已开票多 ${formatWan(received - invoiced)}：有到账还没开发票，报税前记得补票`
    }
  }
  if (overdue > 0 && overdue / contract > 0.3) {
    return {
      tone: 'danger',
      label: '逾期偏重',
      text: `逾期 ${formatWan(overdue)}，占合同 ${Math.round((overdue / contract) * 100)}%：优先级提上来`
    }
  }
  return null
})

// ---------------------------------------------------------------- E-21 金额体检

/**
 * 体检输入：只用详情页已经拉到的金额与商机字段，不另打接口。
 * 没有合同查看能力的人 ownContractAmount 等字段本来就不会给，胶囊自动不出现。
 */
const anomalyInput = computed(() => ({
  ownContractAmount: amounts.value?.ownContractAmount == null ? null : Number(amounts.value.ownContractAmount),
  receivedAmount: amounts.value?.receivedAmount == null ? null : Number(amounts.value.receivedAmount),
  unpaidAmount: amounts.value?.unpaidAmount == null ? null : Number(amounts.value.unpaidAmount),
  overdueAmount: amounts.value?.overdueAmount == null ? null : Number(amounts.value.overdueAmount),
  unplannedAmount: amounts.value?.unplannedAmount == null ? null : Number(amounts.value.unplannedAmount),
  invoicedUnreceivedAmount:
    amounts.value?.invoicedUnreceivedAmount == null ? null : Number(amounts.value.invoicedUnreceivedAmount),
  invoicedAmount: amounts.value?.invoicedAmount == null ? null : Number(amounts.value.invoicedAmount),
  agreedPrice: opp.value?.agreedPrice == null ? null : Number(opp.value.agreedPrice),
  costPrice: opp.value?.costPrice == null ? null : Number(opp.value.costPrice),
  hasSignedContract: Number(amounts.value?.ownContractAmount ?? 0) > 0
}))

/** 点体检胶囊：财务类去回款台账对应筛选，价格类就地补 */
const onAnomalyAction = (action: 'ledger-overdue' | 'ledger-invoiced' | 'collect' | 'fix-agreed' | 'fix-cost' | 'plan-receivable') => {
  if (action === 'ledger-overdue') {
    router.push({ path: '/channel/finance', query: { tab: 'receivable-ledger', focus: 'overdue' } })
  } else if (action === 'ledger-invoiced') {
    router.push({ path: '/channel/finance', query: { tab: 'receivable-ledger', focus: 'invoiced_not_received' } })
  } else if (action === 'plan-receivable' || action === 'collect') {
    // 打开商机详情的「收」分组（内嵌详情自己的 open 会按 tab 落到收/合同）
    bodyRef.value?.open?.({ id: id.value, name: opp.value?.name }, 'receivable')
  } else if (action === 'fix-agreed' || action === 'fix-cost') {
    // 价格类：与商机详情里「补齐」同一个入口（价格与凭证抽屉），保存后回来自动刷新
    bodyRef.value?.openPriceEvidence?.()
  }
}

// ---------------------------------------------------------------- P-06 抬头动作

const fileInputRef = ref<HTMLInputElement>()

/** 记跟进 / 登记到账：转给内嵌的商机详情（它持有表单与校验） */
const openFollowUp = () => bodyRef.value?.openFollowUp?.()
const openReceipt = () => bodyRef.value?.openReceipt?.()
/** 更多 → 价格与凭证 */
const onHeadAction = (command: string) => {
  if (command === 'price') bodyRef.value?.openPriceEvidence?.()
}

/** 显性拆卡入口：点选文件走与拖拽完全同一条链路（上传 → 收件拆卡 → 打开待确认） */
const pickFiles = () => fileInputRef.value?.click()
const onFilePicked = async (event: Event) => {
  const input = event.target as HTMLInputElement
  const files = Array.from(input.files ?? []).slice(0, maxFiles)
  input.value = ''
  if (files.length) await handleDroppedFiles(files)
}

const closeBody = () => {
  bodyRef.value?.close?.()
}

const {
  dragging,
  fileCount,
  maxFiles,
  onDragEnter,
  onDragOver,
  onDragLeave,
  onDrop
} = useGlobalDropzone({
  enabled: () => canDropInbox.value && !!id.value,
  maxFiles: 5,
  onDrop: handleDroppedFiles
})

onMounted(() => {
  window.addEventListener('keydown', onDetailKeydown)
})
onBeforeUnmount(() => {
  window.removeEventListener('keydown', onDetailKeydown)
  // E-33：离开这一单就清掉「当前页」，命令台不再给出这一单的上下文动作
  setActiveRecord(null)
})

// E-33：告诉命令台「现在在看哪一单」
watch(
  () => opp.value?.id,
  (value) => setActiveRecord(value ? { id: value, name: opp.value?.name } : null)
)

onMounted(async () => {
  await load()
  loadNav()
  await applyJump()
  // 只有有收件权限的人才挂整页拖拽；其他人拖文件仍走浏览器默认（下载/打开）
  if (canDropInbox.value) {
    window.addEventListener('dragenter', onDragEnter)
    window.addEventListener('dragover', onDragOver)
    window.addEventListener('dragleave', onDragLeave)
    window.addEventListener('drop', onDrop)
  }
})

onBeforeUnmount(() => {
  window.removeEventListener('dragenter', onDragEnter)
  window.removeEventListener('dragover', onDragOver)
  window.removeEventListener('dragleave', onDragLeave)
  window.removeEventListener('drop', onDrop)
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

/* 四步阶段：细轨收成 3.5px 圆角微轨，颜色走语义（蓝进行中 / 绿完成 / 红卡住） */
.stage-bars {
  display: flex;
  gap: 10px;
  margin-bottom: 12px;
}

.stage-bar {
  flex: 1;
  min-width: 0;

  &__track {
    height: 3.5px;
    margin-bottom: 7px;
    overflow: hidden;
    background: var(--ap-bg-well, var(--el-fill-color-dark));
    border-radius: 2px;

    &.is-done {
      background: var(--ap-emerald, var(--el-color-success));
    }

    &.is-doing {
      background: var(--ap-cobalt, var(--el-color-primary));
    }

    &.is-stuck {
      background: var(--ap-ruby, var(--el-color-danger));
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

/*
 * 七期 A-06：金额横梁 —— 无外盒，格与格之间只用 0.5px 半截竖切线分隔（上下各缩 10px），
 * 「还欠」格左缘一道 2px 语义色竖条点明风险；数字一律 SF Pro 等宽右对齐感。
 */
.money-strip {
  display: flex;
  flex-wrap: wrap;
  margin: 0 0 10px;
  overflow: visible;
  background: transparent;
  border: 0;
  border-radius: 0;
}

.money-strip__cell {
  position: relative;
  display: flex;
  flex: 1 1 118px;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
  padding: 6px 14px 8px;

  &:first-child {
    padding-left: 2px;
  }

  & + &::before {
    position: absolute;
    top: 6px;
    bottom: 4px;
    left: 0;
    width: 0.5px;
    content: '';
    background: var(--ap-line, var(--el-border-color-lighter));
  }

  &.is-warn::after {
    position: absolute;
    top: 7px;
    bottom: 5px;
    left: 1px;
    width: 2px;
    content: '';
    background: var(--ap-ruby, var(--el-color-danger));
    border-radius: 2px;
  }

  &.is-warn .money-strip__value {
    color: var(--ap-ruby, var(--el-color-danger));
  }
}

.money-strip__label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.money-strip__value {
  overflow: hidden;
  font-family: var(--ap-font-num, inherit);
  font-size: 17px;
  font-weight: 500;
  color: var(--el-text-color-primary);
  font-variant-numeric: tabular-nums;
  text-overflow: ellipsis;
  white-space: nowrap;

  &.is-success {
    color: var(--ap-emerald, var(--el-color-success));
  }
}

.money-strip__hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  &.is-success {
    color: var(--el-color-success);
  }

  &.is-danger {
    color: var(--el-color-danger);
  }
}

/* 标题行右侧操作区 + 显性的「拖入/点选拆卡」虚线胶囊 */
.detail-head__ops {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.detail-drop {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  height: 28px;
  padding: 0 10px;
  font-size: 12px;
  color: var(--el-color-primary);
  background: transparent;
  border: 1px dashed var(--el-color-primary-light-5);
  border-radius: 14px;
  cursor: pointer;

  &:hover {
    background: var(--el-color-primary-light-9);
  }
}

.detail-drop__input {
  display: none;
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

/* E-41：钱对不齐说明 */
.money-balance {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin: -6px 0 10px;
  padding: 6px 10px;
  font-size: 12px;
  border-radius: 6px;
  background: var(--el-fill-color-lighter);

  &.is-warn {
    background: var(--el-color-warning-light-9);
  }

  &.is-danger {
    background: var(--el-color-danger-light-9);
  }
}

.money-balance__label {
  flex: none;
  font-weight: 600;
}

.is-warn .money-balance__label {
  color: var(--el-color-warning-dark-2);
}

.is-danger .money-balance__label {
  color: var(--el-color-danger);
}

.is-info .money-balance__label {
  color: var(--el-color-primary);
}

.money-balance__text {
  color: var(--el-text-color-regular);
}
</style>
