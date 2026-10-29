<template>
  <div class="dash" v-loading="loading">
    <header class="dash-head">
      <div>
        <h1 class="dash-head__title">经营看板</h1>
        <div class="dash-head__date">{{ todayText }}</div>
      </div>
      <div class="dash-head__actions">
        <UserSelect
          v-model="ownerUserId"
          placeholder="全部负责人"
          class="!w-160px"
          @update:model-value="getData"
        />
        <el-button :icon="Refresh" circle title="刷新" @click="getData" />
        <el-button
          type="primary"
          plain
          :loading="aiLoading"
          v-hasPermi="['channel:assistant:query']"
          @click="loadSummary"
        >
          生成经营摘要
        </el-button>
      </div>
    </header>

    <div v-if="aiSummary" class="dash-ai">
      <p>{{ aiSummary }}</p>
      <el-button link size="small" @click="aiSummary = ''">收起</el-button>
    </div>

    <!-- 老板四问：一块面板，电信还欠最醒目 -->
    <section class="ask">
      <div
        v-for="item in asks"
        :key="item.key"
        class="ask__item"
        :class="[`is-${item.key}`, { 'is-link': item.link }]"
        :title="item.exact"
        @click="
          item.link &&
          router.push({ name: item.link, query: item.linkTab ? { tab: item.linkTab } : undefined })
        "
      >
        <div class="ask__label">{{ item.label }}</div>
        <div class="ask__value">
          {{ item.value }}<small v-if="item.unit">{{ item.unit }}</small>
        </div>
        <div v-if="item.delta" class="ask__delta" :class="item.deltaGood ? 'is-good' : 'is-bad'">
          {{ item.delta }}
        </div>
        <div class="ask__hint">{{ item.hint }}</div>
      </div>
    </section>

    <!-- 研发小卡片：交付中项目数、本周提交数、未处理的严重问题 -->
    <section v-if="summary?.deliveringProjectCount || summary?.weekCommitCount || summary?.openBlockerCount" class="dev-card">
      <div class="dev-card__item" @click="router.push({ name: 'ChannelDevRepository' })">
        <span>交付中项目</span><b>{{ summary?.deliveringProjectCount ?? 0 }}</b>
      </div>
      <div
        class="dev-card__item is-link"
        :title="`看研发日志`"
        @click="router.push({ name: 'ChannelDevLog', query: { tab: 'dev-run-log' } })"
      >
        <span>本周提交</span><b>{{ summary?.weekCommitCount ?? 0 }}</b>
      </div>
      <div
        class="dev-card__item is-link"
        :class="{ 'is-bad': Number(summary?.openBlockerCount ?? 0) > 0 }"
        :title="`去代码仓库看未处理的审查问题`"
        @click="router.push({ name: 'ChannelDevRepository' })"
      >
        <span>未处理严重问题</span><b>{{ summary?.openBlockerCount ?? 0 }}</b>
      </div>
    </section>

    <!-- 合同的钱走到了哪一步 -->
    <section v-if="flow.total > 0" class="flow">
      <div class="flow__head">
        <span class="flow__title">本方合同 {{ formatWan(flow.total) }}，钱走到了哪一步</span>
        <span class="flow__ctx"
          >渠道/客户合同 {{ formatWan(summary?.upstreamContractAmount) }}</span
        >
      </div>
      <div class="flow__bar">
        <div
          v-for="part in flow.parts"
          :key="part.key"
          class="flow__seg"
          :class="`is-${part.key}`"
          :style="{ flexGrow: part.value }"
          :title="`${part.label} ${formatAmount(part.value, '元')}`"
        ></div>
      </div>
      <div class="flow__legend">
        <span v-for="part in flow.parts" :key="part.key" class="flow__key">
          <i :class="`is-${part.key}`"></i>{{ part.label }}
          <b>{{ formatWan(part.value) }}</b>
          <em>{{ pct(part.value, flow.total) }}</em>
        </span>
        <span v-if="Number(summary?.overdueAmount) > 0" class="flow__note is-bad">
          其中逾期 {{ formatWan(summary?.overdueAmount) }}
        </span>
        <span v-if="Number(summary?.unplannedAmount) > 0" class="flow__note">
          未排应收计划 {{ formatWan(summary?.unplannedAmount) }}
        </span>
      </div>
    </section>

    <div class="dash-main">
      <!-- 待处理：看到就能处理 -->
      <section class="panel todo">
        <div class="panel__head">
          <h2
            >待处理 <span class="panel__count">{{ risks.length }}</span></h2
          >
          <div class="todo__tabs">
            <button
              type="button"
              class="todo__tab"
              :class="{ 'is-active': !activeKind }"
              @click="activeKind = ''"
            >
              全部
            </button>
            <button
              v-for="item in riskChips"
              :key="item.kind"
              type="button"
              class="todo__tab"
              :class="{ 'is-active': activeKind === item.kind }"
              @click="activeKind = activeKind === item.kind ? '' : item.kind"
            >
              {{ item.label }} {{ item.count }}
            </button>
          </div>
        </div>
        <div v-if="!filteredRisks.length" class="panel__empty">没有要处理的事，安心推进。</div>
        <ul v-else class="todo__list">
          <li
            v-for="(row, index) in filteredRisks"
            :key="index"
            class="todo__row"
            @click="openOpportunity(row)"
          >
            <span class="todo__due" :class="dueTone(row.dueTime)">{{ dueText(row.dueTime) }}</span>
            <div class="todo__main">
              <div class="todo__title">{{ row.title }}</div>
              <div class="todo__sub">
                <span>{{ row.opportunityName || '渠道事项' }}</span>
                <span v-if="userName(row.ownerUserId)">{{ userName(row.ownerUserId) }}</span>
                <span
                  v-if="row.opportunityId && riskScores[row.opportunityId]"
                  class="todo__score"
                  :class="`is-${riskScores[row.opportunityId].level}`"
                  :title="riskScores[row.opportunityId].reason"
                  >风险 {{ Math.round(Number(riskScores[row.opportunityId].score)) }}</span
                >
              </div>
            </div>
            <el-button
              v-if="riskAction(row)"
              size="small"
              class="todo__act"
              @click.stop="handleRisk(row)"
            >
              {{ riskAction(row)!.label }}
            </el-button>
          </li>
        </ul>
      </section>

      <aside class="dash-side">
        <!-- 报告：今天 / 本周 / 月度 / 年度 / 回看某天 -->
        <section v-if="checkPermi(['channel:debt:query'])" class="panel report-card">
          <div class="panel__head">
            <h2>报告</h2>
            <el-button
              v-if="reportMode !== 'at'"
              link
              type="primary"
              size="small"
              @click="copyReport"
              >复制文字</el-button
            >
          </div>
          <div class="seg">
            <button
              v-for="m in REPORT_MODES"
              :key="m.value"
              type="button"
              class="seg__btn"
              :class="{ 'is-active': reportMode === m.value }"
              @click="reportMode = m.value"
            >
              {{ m.label }}
            </button>
          </div>
          <ReportBody v-if="reportMode !== 'week'" ref="reportRef" :mode="reportMode" />
          <div v-else-if="!weekly" class="panel__empty">本周周报还没生成</div>
          <div v-else class="week">
            <div class="week__nums">
              <div>
                <span>本周回款</span><b>{{ formatWan(weekly.weekReceiptAmount) }}</b>
              </div>
              <div>
                <span>电信还款</span><b>{{ formatWan(weekly.weekRepaymentAmount) }}</b>
              </div>
              <div>
                <span>新签合同</span><b>{{ weekly.weekNewContractCount }} 份</b>
              </div>
            </div>
            <p v-if="weekly.riskSummary" class="week__risk">{{ weekly.riskSummary }}</p>
            <div class="week__since">统计自 {{ weekly.statWeek }}</div>
          </div>
        </section>

        <!-- 年度目标 -->
        <FocusCard />
      </aside>
    </div>

    <div class="dash-bottom">
      <!-- 按渠道 -->
      <section class="panel">
        <div class="panel__head">
          <h2>按渠道</h2>
          <span class="panel__note">已签本方合同（含已确认调整）</span>
        </div>
        <div v-if="!channels.length" class="panel__empty">暂无渠道数据</div>
        <div
          v-for="row in channels"
          :key="row.channelPartyId ?? 0"
          class="chan is-link"
          :title="`看 ${row.channelName || '直客'} 的欠款`"
          @click="
            router.push({
              name: 'ChannelMoney',
              query: {
                tab: 'debt',
                ...(row.channelPartyId ? { channel: String(row.channelPartyId) } : {})
              }
            })
          "
        >
          <div class="chan__name">{{ row.channelName || '直客' }}</div>
          <div class="chan__bar" :title="`已收 ${formatAmount(row.receivedAmount, '元')}`">
            <div
              class="chan__fill"
              :style="{ width: pct(row.receivedAmount, row.ownContractAmount, true) }"
            ></div>
          </div>
          <div class="chan__nums">
            <b>{{ formatWan(row.ownContractAmount) }}</b>
            <span>未收 {{ formatWan(row.unpaidAmount) }}</span>
          </div>
        </div>
      </section>

      <!-- 商机阶段 -->
      <section class="panel">
        <div class="panel__head">
          <h2>商机阶段</h2>
          <span class="panel__note"
            >活跃 {{ summary?.activeOpportunityCount ?? 0 }} / 共
            {{ summary?.opportunityCount ?? 0 }}</span
          >
        </div>
        <div
          v-for="stage in stages"
          :key="stage.stage"
          class="stage is-link"
          :class="`is-${stage.stage}`"
          :title="`看 ${STAGE_LABELS[stage.stage] || stage.stage} 阶段的商机`"
          @click="router.push({ name: 'ChannelDeal', query: { stage: stage.stage } })"
        >
          <span class="stage__name">{{ STAGE_LABELS[stage.stage] || stage.stage }}</span>
          <div class="stage__track">
            <div class="stage__fill" :style="{ width: barWidth(stage.count) }"></div>
          </div>
          <span class="stage__count">{{ stage.count }}</span>
          <span class="stage__budget">{{ formatWan(stage.budgetAmount) }}</span>
        </div>
      </section>
    </div>

    <OpportunityDetailDrawer ref="detailRef" @changed="getData" />
    <CollectionLogDialog ref="collectionRef" @success="getData" />
  </div>
</template>

<script setup lang="ts">
import { CHANNEL_DATA_CHANGED } from '../components/agent/useAgentContext'
import { Refresh } from '@element-plus/icons-vue'
import { formatAmount, formatWan } from '../components/useChannelFormat'
import { DashboardApi, DashboardSummary, DashboardRisk } from '@/api/channel/dashboard'
import { AssistantApi } from '@/api/channel/assistant'
import { useChannelNames } from '../components/useChannelNames'
import OpportunityDetailDrawer from '../opportunity/OpportunityDetailDrawer.vue'
import ReportBody from './ReportBody.vue'
import FocusCard from './FocusCard.vue'
import CollectionLogDialog from '../debt/CollectionLogDialog.vue'
import { ProjectRisk, ProjectRiskApi } from '@/api/channel/projectrisk'
import UserSelect from '../components/UserSelect.vue'
import { DebtApi, DebtSummary } from '@/api/channel/debt'
import { KpiApi, ChannelWeeklyReport } from '@/api/channel/kpi'
import { RISK_ACTIONS } from '../components/riskActions'
import { checkPermi } from '@/utils/permission'

defineOptions({ name: 'ChannelDashboard' })

const { userName, loadUsers } = useChannelNames()

const loading = ref(true)
const ownerUserId = ref<number>()
const summary = ref<DashboardSummary>()
const activeKind = ref('')

const RISK_META: {
  kind: string
  label: string
  tagType: 'primary' | 'warning' | 'danger' | 'success' | 'info'
}[] = [
  { kind: 'stale_opportunity', label: '商机停滞', tagType: 'warning' },
  { kind: 'solution_feedback', label: '方案无反馈', tagType: 'warning' },
  { kind: 'quote_feedback', label: '报价无反馈', tagType: 'warning' },
  { kind: 'own_contract_unsigned', label: '本方合同未签', tagType: 'danger' },
  { kind: 'overdue_receivable', label: '逾期回款', tagType: 'danger' },
  { kind: 'unconfirmed_change', label: '变更未确认', tagType: 'primary' },
  { kind: 'signed_not_invoiced', label: '签了未开票', tagType: 'warning' },
  { kind: 'invoiced_not_received', label: '开了未回款', tagType: 'danger' },
  { kind: 'annual_fee', label: '年费与续签', tagType: 'primary' },
  { kind: 'debt_promise_due', label: '还款承诺到期', tagType: 'danger' },
  { kind: 'debt_limitation', label: '诉讼时效', tagType: 'danger' },
  { kind: 'payable_due', label: '应付可付款', tagType: 'success' },
  { kind: 'accepted_not_invoiced', label: '验收了未开票', tagType: 'warning' },
  { kind: 'dev_stale', label: '开发停滞', tagType: 'warning' },
  { kind: 'review_blocker', label: '严重问题未处理', tagType: 'danger' }
]

const router = useRouter()
const debt = ref<DebtSummary>()
const weekly = ref<ChannelWeeklyReport>()
const reportMode = ref<'day' | 'week' | 'month' | 'year' | 'at'>('week')
const reportRef = ref()
const copyReport = async () => {
  const text = reportMode.value === 'week' ? weekly.value?.reportText : reportRef.value?.text()
  if (!text) return
  try {
    await navigator.clipboard.writeText(text)
    useMessage().success('已复制，可直接粘贴到微信')
  } catch {
    useMessage().warning('复制失败，请手动选择文字复制')
  }
}

const REPORT_MODES: { value: 'day' | 'week' | 'month' | 'year' | 'at'; label: string }[] = [
  { value: 'day', label: '今天' },
  { value: 'week', label: '本周' },
  { value: 'month', label: '月度' },
  { value: 'year', label: '年度' },
  { value: 'at', label: '回看某天' }
]
const STAGE_LABELS: Record<string, string> = {
  new: '新建',
  discovery: '需求了解',
  proposal: '方案',
  quotation: '报价',
  negotiation: '谈判',
  won: '赢单',
  lost: '丢单'
}
const WEEK = ['日', '一', '二', '三', '四', '五', '六']
const todayText = computed(() => {
  const d = new Date()
  return `${d.getFullYear()} 年 ${d.getMonth() + 1} 月 ${d.getDate()} 日 星期${WEEK[d.getDay()]}`
})

/** 把「138.05 万」拆成数字和单位，单位用小字 */
const splitWan = (value?: number | string | null) => {
  const text = formatWan(value)
  return text.endsWith(' 万')
    ? { value: text.slice(0, -2), unit: '万' }
    : { value: text, unit: '元' }
}
/** 本周变化：钱少了是好事（欠款、未收） */
const weekDelta = (value?: number | null) =>
  value ? `本周${Number(value) > 0 ? '多了' : '少了'} ${formatWan(Math.abs(Number(value)))}` : ''
const pct = (part?: number | null, whole?: number | null, css = false) => {
  const w = Number(whole)
  const ratio = w > 0 ? Math.max(0, Math.min(1, Number(part ?? 0) / w)) : 0
  return css ? `${(ratio * 100).toFixed(1)}%` : `${Math.round(ratio * 100)}%`
}

interface AskItem {
  key: string
  label: string
  value: string
  unit?: string
  hint: string
  exact?: string
  delta?: string
  deltaGood?: boolean
  link?: string
  /** 跳到合并页时带的页签（例如「电信欠款」在「回款与欠款」这一页里） */
  linkTab?: string
}
/** 老板四问：电信还欠、未收、签了未签、签了没收完（数字同周报一个来源） */
const asks = computed<AskItem[]>(() => {
  const data = summary.value
  const list: AskItem[] = []
  if (debt.value) {
    const v = splitWan(debt.value.outstandingAmount)
    list.push({
      key: 'debt',
      label: '电信还欠我们',
      ...v,
      exact: formatAmount(debt.value.outstandingAmount, '元'),
      hint: `开发成本差额 ${formatWan(debt.value.costGapAmount)}，收款差额 ${formatWan(
        debt.value.collectionGapAmount
      )}，已还 ${formatWan(debt.value.repaidAmount)}`,
      delta: weekDelta(weekly.value?.outstandingDelta),
      deltaGood: Number(weekly.value?.outstandingDelta) < 0,
      link: 'ChannelMoney',
      linkTab: 'debt'
    })
  }
  const unpaid = splitWan(data?.unpaidAmount)
  list.push({
    key: 'unpaid',
    label: '合同未收款',
    ...unpaid,
    exact: formatAmount(data?.unpaidAmount, '元'),
    hint: `本方合同 ${formatWan(data?.ownContractAmount)}，已收 ${formatWan(data?.receivedAmount)}`,
    delta: weekDelta(weekly.value?.unreceivedDelta),
    deltaGood: Number(weekly.value?.unreceivedDelta) < 0
  })
  if (data?.wonNotSignedCount != null) {
    list.push({
      key: 'unsigned',
      label: '电信签了、还没跟我们签',
      value: String(data.wonNotSignedCount),
      unit: '个',
      hint: `约定价合计 ${formatWan(data.wonNotSignedAmount)}`,
      link: 'ChannelMoney',
      linkTab: 'debt'
    })
  }
  list.push({
    key: 'uncollected',
    label: '签了还没收完款',
    value: String(data?.signedNotReceivedCount ?? 0),
    unit: '个',
    hint: '到欠款页看卡了多久',
    link: 'ChannelMoney',
    linkTab: 'debt'
  })
  return list
})

/** 本方合同的钱分成：已收 / 开票未收 / 还没开票 */
const flow = computed(() => {
  const data = summary.value
  const total = Number(data?.ownContractAmount ?? 0)
  const received = Math.max(0, Number(data?.receivedAmount ?? 0))
  const invoicedUnreceived = Math.max(0, Number(data?.invoicedUnreceivedAmount ?? 0))
  const uninvoiced = Math.max(0, total - received - invoicedUnreceived)
  // 签约与开票之间的「交付中」：按验收付款、项目还没验收的应收
  const delivering = Math.max(0, Number(data?.deliveringAmount ?? 0))
  return {
    total,
    parts: [
      { key: 'received', label: '已收', value: received },
      { key: 'delivering', label: '交付中（待验收）', value: Math.min(delivering, uninvoiced) },
      { key: 'invoiced', label: '开票未收', value: invoicedUnreceived },
      { key: 'uninvoiced', label: '还没开票', value: uninvoiced }
    ].filter((part) => part.value > 0)
  }
})

const stages = computed(() => summary.value?.stages ?? [])
const maxStageCount = computed(() => Math.max(1, ...stages.value.map((stage) => stage.count)))
const barWidth = (count: number) =>
  `${Math.max(count ? 4 : 0, (count / maxStageCount.value) * 100)}%`

const DAY = 24 * 3600 * 1000
const overdueDays = (due?: number | string) => {
  if (!due) return 0
  return Math.floor((Date.now() - new Date(due).getTime()) / DAY)
}
const dueText = (due?: number | string) => {
  if (!due) return '-'
  const days = overdueDays(due)
  return days > 0 ? `超 ${days} 天` : days === 0 ? '今天' : `${-days} 天后`
}

const dueTone = (due?: number | string) => {
  const days = overdueDays(due)
  return days > 0 ? 'is-late' : days >= -2 ? 'is-soon' : ''
}

const risks = computed<DashboardRisk[]>(() => summary.value?.risks ?? [])
const channels = computed(() => summary.value?.channels ?? [])
/** 按到期先后：已逾期的在最前 */
const filteredRisks = computed(() =>
  (activeKind.value ? risks.value.filter((item) => item.kind === activeKind.value) : risks.value)
    .slice()
    .sort((a, b) => new Date(a.dueTime ?? 0).getTime() - new Date(b.dueTime ?? 0).getTime())
)
/** 只列出眼下有事项的类型 */
const riskChips = computed(() =>
  RISK_META.map((meta) => ({ ...meta, count: summary.value?.riskCounts?.[meta.kind] ?? 0 })).filter(
    (item) => item.count > 0
  )
)

const detailRef = ref()
const riskAction = (row: DashboardRisk) => {
  const action = RISK_ACTIONS[row.kind]
  if (!action) return undefined
  if (action.collection) return checkPermi(['channel:debt:create']) ? action : undefined
  // 研发类提醒：内部项目没有商机也允许点（去代码仓库页）
  if (action.tab === 'dev') return action
  return row.opportunityId ? action : undefined
}
const collectionRef = ref()
const handleRisk = (row: DashboardRisk) => {
  const action = riskAction(row)
  if (!action) return
  if (action.collection) {
    collectionRef.value?.open({ channelPartyId: row.channelPartyId ?? undefined })
    return
  }
  detailRef.value?.open(
    { id: row.opportunityId, name: row.opportunityName },
    action.tab,
    action.action
  )
}

/** 项目风险分（取前 50），挂在风险提醒的事项下面，不再单独一张列表 */
const riskScores = ref<Record<number, ProjectRisk>>({})
const loadRiskScores = async () => {
  if (!checkPermi(['channel:debt:query'])) return
  const list = await ProjectRiskApi.list(50).catch((): ProjectRisk[] => [])
  riskScores.value = Object.fromEntries(
    list.filter((item) => item.level !== 'low').map((item) => [item.opportunityId, item])
  )
}

const openOpportunity = (row: DashboardRisk) => {
  // 渠道级待办（还款承诺、诉讼时效）没有商机，去「回款与欠款」的电信欠款页签处理
  if (!row.opportunityId) {
    router.push({
      name: 'ChannelMoney',
      query: { tab: 'debt', ...(row.channelPartyId ? { channel: String(row.channelPartyId) } : {}) }
    })
    return
  }
  detailRef.value?.open({ id: row.opportunityId, name: row.opportunityName })
}

const getData = async () => {
  loading.value = true
  try {
    const canDebt = checkPermi(['channel:debt:query'])
    const [dash, d, w] = await Promise.all([
      DashboardApi.getSummary({ ownerUserId: ownerUserId.value }),
      canDebt ? DebtApi.summary().catch(() => undefined) : Promise.resolve(undefined),
      canDebt ? KpiApi.weekly().catch(() => undefined) : Promise.resolve(undefined),
      loadRiskScores()
    ])
    summary.value = dash
    debt.value = d
    weekly.value = w
  } finally {
    loading.value = false
  }
}

const aiLoading = ref(false)
const aiSummary = ref('')
const loadSummary = async () => {
  aiLoading.value = true
  try {
    const result = await AssistantApi.businessSummary()
    aiSummary.value = result.content
  } finally {
    aiLoading.value = false
  }
}

onMounted(() => {
  loadUsers()
  getData()
})

/** 业务助手写入数据后自动刷新 */
const refreshOnChange = () => getData()
onMounted(() => window.addEventListener(CHANNEL_DATA_CHANGED, refreshOnChange))
onUnmounted(() => window.removeEventListener(CHANNEL_DATA_CHANGED, refreshOnChange))
</script>

<style scoped>
/* 色板：欠款深红、已收墨绿、开票未收琥珀、未开票浅灰；其余用主题色，暗色模式随主题 */
.dash {
  --dash-debt: #b42318;
  --dash-paid: #2f7d59;
  --dash-billed: #c98a1b;
  --dash-unbilled: #dfe3ea;
  --dash-line: var(--el-border-color-lighter);
  --dash-ink: var(--el-text-color-primary);
  --dash-muted: var(--el-text-color-secondary);
  --dash-panel: var(--el-bg-color);

  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 4px 4px 24px;
  color: var(--dash-ink);
  font-variant-numeric: tabular-nums;
}

:global(html.dark) .dash {
  --dash-debt: #f97066;
  --dash-paid: #47b881;
  --dash-unbilled: #3a3f4b;
}

.dash-head {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: flex-end;
  justify-content: space-between;
}

.dash-head__title {
  margin: 0;
  font-size: 20px;
  font-weight: 600;
  line-height: 1.3;
}

.dash-head__date {
  margin-top: 2px;
  font-size: 13px;
  color: var(--dash-muted);
}

.dash-head__actions {
  display: flex;
  gap: 8px;
  align-items: center;
}

.dash-ai {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  padding: 12px 16px;
  background: var(--el-color-primary-light-9);
  border-radius: 8px;
}

.dash-ai p {
  flex: 1;
  margin: 0;
  font-size: 14px;
  line-height: 1.7;
}

/* 老板四问 */
.ask {
  display: grid;
  grid-template-columns: 1.35fr 1fr 1fr 1fr;
  background: var(--dash-panel);
  border: 1px solid var(--dash-line);
  border-radius: 10px;
}

.ask__item {
  min-width: 0;
  padding: 18px 22px 16px;
}

.ask__item + .ask__item {
  border-left: 1px solid var(--dash-line);
}

.ask__item.is-link {
  cursor: pointer;
}

/* 04 的规则：每个数字都能点进对应列表，鼠标移上去要能看出来 */
.chan.is-link,
.stage.is-link,
.dev-card__item.is-link {
  cursor: pointer;
}
.chan.is-link:hover,
.stage.is-link:hover {
  background: var(--el-fill-color-light);
}
.chan.is-link:hover .chan__name,
.stage.is-link:hover .stage__name {
  color: var(--el-color-primary);
}

.ask__item.is-link:hover .ask__label {
  color: var(--el-color-primary);
}

.ask__label {
  font-size: 13px;
  color: var(--dash-muted);
}

.ask__value {
  margin-top: 6px;
  font-size: 28px;
  font-weight: 600;
  line-height: 1.15;
  letter-spacing: -0.01em;
}

.ask__value small {
  margin-left: 3px;
  font-size: 14px;
  font-weight: 500;
  color: var(--dash-muted);
}

.ask__item.is-debt .ask__value {
  font-size: 36px;
  color: var(--dash-debt);
}

.ask__hint {
  margin-top: 8px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--dash-muted);
}

.ask__delta {
  margin-top: 6px;
  font-size: 12px;
  font-weight: 500;
}

.ask__delta + .ask__hint {
  margin-top: 2px;
}

.is-good {
  color: var(--dash-paid);
}

.is-bad {
  color: var(--dash-debt);
}

/* 钱走到哪一步 */
.flow {
  padding: 16px 22px;
  background: var(--dash-panel);
  border: 1px solid var(--dash-line);
  border-radius: 10px;
}

.flow__head {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: baseline;
  justify-content: space-between;
}

.flow__title {
  font-size: 14px;
  font-weight: 600;
}

.flow__ctx {
  font-size: 12px;
  color: var(--dash-muted);
}

.flow__bar {
  display: flex;
  gap: 2px;
  height: 14px;
  margin: 12px 0 10px;
  overflow: hidden;
  border-radius: 4px;
}

.flow__seg {
  min-width: 4px;
  flex-basis: 0;
}

.is-received {
  background: var(--dash-paid);
}

.is-invoiced {
  background: var(--dash-billed);
}

.is-uninvoiced {
  background: var(--dash-unbilled);
}

.flow__legend {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 22px;
  font-size: 13px;
  color: var(--dash-muted);
}

.flow__key {
  display: inline-flex;
  gap: 6px;
  align-items: baseline;
}

.flow__key i {
  display: inline-block;
  width: 8px;
  height: 8px;
  border-radius: 2px;
}

.flow__key b {
  font-weight: 600;
  color: var(--dash-ink);
}

.flow__key em {
  font-style: normal;
  font-size: 12px;
}

.flow__note {
  font-size: 12px;
}

.flow__note.is-bad {
  font-weight: 500;
}

/* 主区：待处理 + 侧栏 */
.dash-main {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 360px;
  gap: 16px;
  align-items: start;
}

.dash-side {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.dash-bottom {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}

.panel {
  padding: 16px 20px;
  background: var(--dash-panel);
  border: 1px solid var(--dash-line);
  border-radius: 10px;
}

.panel__head {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.panel__head h2 {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
}

.panel__count {
  margin-left: 4px;
  font-weight: 500;
  color: var(--dash-muted);
}

.panel__note {
  font-size: 12px;
  color: var(--dash-muted);
}

.panel__empty {
  padding: 20px 0;
  font-size: 13px;
  color: var(--dash-muted);
  text-align: center;
}

/* 待处理 */
.todo__tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.todo__tab,
.seg__btn {
  padding: 3px 10px;
  font: inherit;
  font-size: 12px;
  line-height: 20px;
  color: var(--dash-muted);
  cursor: pointer;
  background: transparent;
  border: 1px solid transparent;
  border-radius: 6px;
}

.todo__tab:hover,
.seg__btn:hover {
  color: var(--dash-ink);
  background: var(--el-fill-color-light);
}

.todo__tab.is-active,
.seg__btn.is-active {
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
}

.todo__tab:focus-visible,
.seg__btn:focus-visible {
  outline: 2px solid var(--el-color-primary);
  outline-offset: 1px;
}

.todo__list {
  margin: 0;
  padding: 0;
  list-style: none;
}

.todo__row {
  display: grid;
  grid-template-columns: 64px minmax(0, 1fr) auto;
  gap: 12px;
  align-items: center;
  padding: 10px 6px;
  cursor: pointer;
  border-radius: 6px;
}

.todo__row + .todo__row {
  border-top: 1px solid var(--dash-line);
}

.todo__row:hover {
  background: var(--el-fill-color-lighter);
}

.todo__due {
  font-size: 12px;
  color: var(--dash-muted);
  white-space: nowrap;
}

.todo__due.is-late {
  font-weight: 600;
  color: var(--dash-debt);
}

.todo__due.is-soon {
  color: var(--dash-billed);
}

.todo__title {
  overflow: hidden;
  font-size: 14px;
  line-height: 1.5;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.todo__sub {
  display: flex;
  flex-wrap: wrap;
  gap: 2px 12px;
  margin-top: 2px;
  font-size: 12px;
  color: var(--dash-muted);
}

.todo__score {
  font-weight: 500;
}

.todo__score.is-high {
  color: var(--dash-debt);
}

.todo__score.is-medium {
  color: var(--dash-billed);
}

/* 报告 */
.seg {
  display: flex;
  flex-wrap: wrap;
  gap: 2px;
  margin-bottom: 12px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--dash-line);
}

.week__nums {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
}

.week__nums div {
  display: flex;
  flex-direction: column;
  gap: 2px;
  font-size: 12px;
  color: var(--dash-muted);
}

.week__nums b {
  font-size: 17px;
  font-weight: 600;
  color: var(--dash-ink);
}

.week__risk {
  margin: 12px 0 0;
  font-size: 13px;
  line-height: 1.7;
}

.week__since {
  margin-top: 8px;
  font-size: 12px;
  color: var(--dash-muted);
}

/* 按渠道 */
.chan {
  display: grid;
  grid-template-columns: 96px minmax(0, 1fr) 150px;
  gap: 12px;
  align-items: center;
  padding: 7px 0;
  font-size: 13px;
}

.chan__name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.chan__bar {
  height: 8px;
  overflow: hidden;
  background: var(--dash-unbilled);
  border-radius: 4px;
}

.chan__fill {
  height: 100%;
  background: var(--dash-paid);
}

.chan__nums {
  display: flex;
  gap: 10px;
  justify-content: flex-end;
  white-space: nowrap;
}

.chan__nums span {
  font-size: 12px;
  color: var(--dash-muted);
}

/* 商机阶段 */
.stage {
  display: grid;
  grid-template-columns: 64px minmax(0, 1fr) 32px 76px;
  gap: 12px;
  align-items: center;
  padding: 5px 0;
  font-size: 13px;
}

.stage__track {
  height: 8px;
  overflow: hidden;
  background: var(--el-fill-color-light);
  border-radius: 4px;
}

.stage__fill {
  height: 100%;
  background: var(--el-color-primary-light-3);
  border-radius: 4px;
}

.stage.is-won .stage__fill {
  background: var(--dash-paid);
}

.stage.is-lost .stage__fill {
  background: var(--el-color-info-light-5);
}

.stage__count {
  font-weight: 600;
  text-align: right;
}

.stage__budget {
  font-size: 12px;
  color: var(--dash-muted);
  text-align: right;
}

@media (width <= 1200px) {
  .dash-main {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (width <= 900px) {
  .ask {
    grid-template-columns: 1fr 1fr;
  }

  .ask__item:nth-child(3) {
    border-left: 0;
  }

  .ask__item:nth-child(n + 3) {
    border-top: 1px solid var(--dash-line);
  }

  .dash-bottom {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (width <= 560px) {
  .ask {
    grid-template-columns: minmax(0, 1fr);
  }

  .ask__item + .ask__item {
    border-top: 1px solid var(--dash-line);
    border-left: 0;
  }

  .todo__row {
    grid-template-columns: minmax(0, 1fr) auto;
  }

  .todo__due {
    grid-column: 1 / -1;
  }

  .chan {
    grid-template-columns: 72px minmax(0, 1fr) 110px;
  }
}
</style>
