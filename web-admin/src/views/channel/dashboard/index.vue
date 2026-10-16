<template>
  <div class="channel-dashboard" v-loading="loading">
    <div class="dash-head">
      <span class="dash-head__title">经营看板</span>
      <div class="dash-head__actions">
        <UserSelect
          v-model="ownerUserId"
          placeholder="全部负责人"
          class="!w-180px"
          @update:model-value="getData"
        />
        <el-button @click="getData"> <Icon icon="ep:refresh" class="mr-5px" /> 刷新 </el-button>
        <el-button
          type="primary"
          :loading="aiLoading"
          v-hasPermi="['channel:assistant:query']"
          @click="loadSummary"
        >
          <Icon icon="ep:magic-stick" class="mr-5px" /> 生成经营摘要
        </el-button>
      </div>
    </div>
    <el-alert
      v-if="aiSummary"
      :closable="true"
      type="success"
      :title="aiSummary"
      class="mb-12px"
      @close="aiSummary = ''"
    />

    <!-- 关键指标 -->
    <div class="metrics">
      <div
        v-for="card in cards"
        :key="card.label"
        class="metric"
        :class="[card.tone, { 'is-link': card.link }]"
        @click="card.link && router.push({ name: card.link })"
      >
        <div class="metric__label">{{ card.label }}</div>
        <div class="metric__value">{{ card.value }}</div>
        <div v-if="card.hint" class="metric__hint">{{ card.hint }}</div>
      </div>
    </div>

    <!-- 报告：今天简报 / 本周周报 / 月度复盘 / 年终总结与结账 / 回看某天，原来是 6 个菜单页 -->
    <el-card v-if="checkPermi(['channel:debt:query'])" shadow="never" class="mt-12px">
      <template #header>
        <div class="flex flex-wrap items-center justify-between gap-8px">
          <el-radio-group v-model="reportMode" size="small">
            <el-radio-button value="day">今天</el-radio-button>
            <el-radio-button value="week">本周</el-radio-button>
            <el-radio-button value="month">月度</el-radio-button>
            <el-radio-button value="year">年度</el-radio-button>
            <el-radio-button value="at">回看某天</el-radio-button>
          </el-radio-group>
          <span
            v-if="reportMode === 'week' && weekly"
            class="text-13px text-[var(--el-text-color-secondary)]"
            >{{ weekly.statWeek }} 起</span
          >
          <el-button v-if="reportMode !== 'at'" link type="primary" @click="copyReport"
            >复制文字版</el-button
          >
        </div>
      </template>
      <ReportBody v-if="reportMode !== 'week'" ref="reportRef" :mode="reportMode" />
      <el-empty v-else-if="!weekly" description="本周周报还没生成" :image-size="50" />
      <div v-else class="weekly">
        <div class="weekly__item">
          <span>电信签了、未跟我们签</span>
          <b>{{ weekly.unsignedCount }} 个</b>
        </div>
        <div class="weekly__item">
          <span>签了还没收款</span>
          <b>{{ weekly.signedNotReceivedCount }} 个</b>
        </div>
        <div class="weekly__item">
          <span>未收</span>
          <b>{{ formatAmount(weekly.unreceivedAmount, '') }}</b>
          <em v-if="weekly.unreceivedDelta" :class="deltaClass(weekly.unreceivedDelta)">
            {{ deltaText(weekly.unreceivedDelta) }}
          </em>
        </div>
        <div class="weekly__item">
          <span>电信欠我们</span>
          <b>{{ formatAmount(weekly.outstandingAmount, '') }}</b>
          <em v-if="weekly.outstandingDelta" :class="deltaClass(weekly.outstandingDelta)">
            {{ deltaText(weekly.outstandingDelta) }}
          </em>
        </div>
        <div class="weekly__item">
          <span>本周回款 / 还款</span>
          <b
            >{{ formatAmount(weekly.weekReceiptAmount, '') }} /
            {{ formatAmount(weekly.weekRepaymentAmount, '') }}</b
          >
        </div>
        <div class="weekly__item">
          <span>本周新签本方合同</span>
          <b>{{ weekly.weekNewContractCount }} 份</b>
        </div>
      </div>
      <div v-if="reportMode === 'week' && weekly" class="weekly__risk">{{
        weekly.riskSummary
      }}</div>
    </el-card>

    <!-- 年度目标（风险项目已并入下面的「风险提醒」，每条显示风险分） -->
    <FocusCard />

    <!-- 阶段漏斗 -->
    <el-card shadow="never" class="mt-12px">
      <template #header>
        <div class="flex items-center justify-between">
          <span>商机阶段</span>
          <span class="text-13px text-[var(--el-text-color-secondary)]">
            活跃 {{ summary?.activeOpportunityCount ?? 0 }} / 共
            {{ summary?.opportunityCount ?? 0 }}
          </span>
        </div>
      </template>
      <div class="funnel">
        <div v-for="stage in stages" :key="stage.stage" class="funnel__row">
          <span class="funnel__label">
            <dict-tag :type="DICT_TYPE.CHANNEL_OPPORTUNITY_STAGE" :value="stage.stage" />
          </span>
          <div class="funnel__track">
            <div
              class="funnel__bar"
              :class="`is-${stage.stage}`"
              :style="{ width: barWidth(stage.count) }"
            ></div>
          </div>
          <span class="funnel__count">{{ stage.count }}</span>
          <span class="funnel__amount">预算 {{ formatAmount(stage.budgetAmount, '') }}</span>
        </div>
      </div>
    </el-card>

    <el-row :gutter="12" class="mt-12px">
      <!-- 风险提醒 -->
      <el-col :xs="24" :lg="13">
        <el-card shadow="never">
          <template #header>
            <div class="flex items-center justify-between">
              <span>风险提醒</span>
              <span class="text-13px text-[var(--el-text-color-secondary)]">
                共 {{ risks.length }} 条
              </span>
            </div>
          </template>
          <div class="risk-chips">
            <el-tag
              v-for="item in riskChips"
              :key="item.kind"
              :type="activeKind === item.kind ? item.tagType : 'info'"
              :effect="activeKind === item.kind ? 'dark' : 'plain'"
              class="cursor-pointer"
              @click="activeKind = activeKind === item.kind ? '' : item.kind"
            >
              {{ item.label }} {{ item.count }}
            </el-tag>
          </div>
          <el-table
            :data="filteredRisks"
            :stripe="true"
            size="small"
            :max-height="380"
            class="mt-10px"
            @row-click="openOpportunity"
          >
            <template #empty>
              <el-empty :image-size="70" description="暂无风险" />
            </template>
            <el-table-column label="类型" width="120" align="center">
              <template #default="scope">
                <dict-tag :type="DICT_TYPE.CHANNEL_REMINDER_RULE_KIND" :value="scope.row.kind" />
              </template>
            </el-table-column>
            <el-table-column label="事项" min-width="200" show-overflow-tooltip>
              <template #default="scope">
                <div class="risk-title">{{ scope.row.title }}</div>
                <div class="risk-sub">
                  {{ scope.row.opportunityName }}
                  <!-- 项目风险分：与欠款页同一份欠款数，按停留天数、欠款、承诺兑现、渠道画像打分 -->
                  <el-tag
                    v-if="scope.row.opportunityId && riskScores[scope.row.opportunityId]"
                    size="small"
                    effect="plain"
                    :type="projectRiskLevel(riskScores[scope.row.opportunityId].level).type"
                    class="ml-4px"
                    :title="riskScores[scope.row.opportunityId].reason"
                    >风险
                    {{ Math.round(Number(riskScores[scope.row.opportunityId].score)) }}</el-tag
                  >
                </div>
              </template>
            </el-table-column>
            <el-table-column label="负责人" width="100" align="left">
              <template #default="scope">{{ userName(scope.row.ownerUserId) || '-' }}</template>
            </el-table-column>
            <el-table-column label="到期" width="110" align="center">
              <template #default="scope">
                <span
                  :class="{ 'text-[var(--el-color-danger)]': overdueDays(scope.row.dueTime) > 0 }"
                >
                  {{ dueText(scope.row.dueTime) }}
                </span>
              </template>
            </el-table-column>
            <!-- 看到就能处理：按提醒类型直接做对应的事，做完风险解除，待办自动关闭 -->
            <el-table-column label="" width="92" align="center">
              <template #default="scope">
                <el-button
                  v-if="riskAction(scope.row)"
                  link
                  type="primary"
                  size="small"
                  @click.stop="handleRisk(scope.row)"
                >
                  {{ riskAction(scope.row)!.label }}
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-col>

      <!-- 按渠道汇总 -->
      <el-col :xs="24" :lg="11">
        <el-card shadow="never">
          <template #header>
            <div class="flex items-center justify-between">
              <span>按渠道汇总</span>
              <span class="text-12px text-[var(--el-text-color-secondary)]">
                合同额均为已签署有效金额（含已确认调整）
              </span>
            </div>
          </template>
          <el-table
            :data="channels"
            :stripe="true"
            size="small"
            :max-height="430"
            show-summary
            :summary-method="channelSummary"
          >
            <template #empty>
              <el-empty :image-size="70" description="暂无渠道数据" />
            </template>
            <el-table-column label="渠道" min-width="130" show-overflow-tooltip>
              <template #default="scope">{{ scope.row.channelName || '-' }}</template>
            </el-table-column>
            <el-table-column
              label="渠道合同额"
              min-width="110"
              align="right"
              :formatter="amountFormatter"
              prop="upstreamContractAmount"
            />
            <el-table-column
              label="本方合同额"
              min-width="110"
              align="right"
              :formatter="amountFormatter"
              prop="ownContractAmount"
            />
            <el-table-column
              label="已收"
              min-width="100"
              align="right"
              :formatter="amountFormatter"
              prop="receivedAmount"
            />
            <el-table-column
              label="未收"
              min-width="100"
              align="right"
              :formatter="amountFormatter"
              prop="unpaidAmount"
            />
          </el-table>
        </el-card>
      </el-col>
    </el-row>

    <OpportunityDetailDrawer ref="detailRef" @changed="getData" />
    <CollectionLogDialog ref="collectionRef" @success="getData" />
  </div>
</template>

<script setup lang="ts">
import { CHANNEL_DATA_CHANGED } from '../components/agent/useAgentContext'
import { DICT_TYPE } from '@/utils/dict'
import { formatAmount, amountFormatter } from '../components/useChannelFormat'
import { DashboardApi, DashboardSummary, DashboardRisk } from '@/api/channel/dashboard'
import { AssistantApi } from '@/api/channel/assistant'
import { useChannelNames } from '../components/useChannelNames'
import OpportunityDetailDrawer from '../opportunity/OpportunityDetailDrawer.vue'
import ReportBody from './ReportBody.vue'
import FocusCard from './FocusCard.vue'
import CollectionLogDialog from '../debt/CollectionLogDialog.vue'
import { ProjectRisk, ProjectRiskApi, projectRiskLevel } from '@/api/channel/projectrisk'
import UserSelect from '../components/UserSelect.vue'
import { DebtApi, DebtSummary } from '@/api/channel/debt'
import { KpiApi, ChannelWeeklyReport } from '@/api/channel/kpi'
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
  { kind: 'payable_due', label: '应付可付款', tagType: 'success' }
]

interface MetricCard {
  label: string
  value: string
  hint: string
  tone: string
  /** 点击跳转的路由名 */
  link?: string
}
const router = useRouter()
const debt = ref<DebtSummary>()
const weekly = ref<ChannelWeeklyReport>()
const deltaClass = (value?: number | null) => (Number(value) > 0 ? 'is-up' : 'is-down')
const deltaText = (value?: number | null) =>
  (Number(value) > 0 ? '↑ ' : '↓ ') + formatAmount(Math.abs(Number(value ?? 0)), '')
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
const cards = computed<MetricCard[]>(() => {
  const data = summary.value
  const debtCard = debt.value
    ? [
        {
          label: '电信还欠',
          value: formatAmount(debt.value.outstandingAmount, ''),
          hint: `开发成本差额 ${formatAmount(debt.value.costGapAmount, '')} · 实际收款差额 ${formatAmount(
            debt.value.collectionGapAmount,
            ''
          )} · 已还 ${formatAmount(debt.value.repaidAmount, '')}`,
          tone: Number(debt.value.outstandingAmount) > 0 ? 'is-danger' : '',
          link: 'ChannelDebt'
        }
      ]
    : []
  // 前四张就是老板的四个问题，顺序与周报一致；数字来自同一套算法
  const bossCards: MetricCard[] =
    data?.wonNotSignedCount == null
      ? []
      : [
          {
            label: '电信签了、未跟我们签',
            value: `${data.wonNotSignedCount} 个`,
            hint: `约定价合计 ${formatAmount(data.wonNotSignedAmount, '0')}`,
            tone: data.wonNotSignedCount > 0 ? 'is-warning' : '',
            link: 'ChannelDebt'
          },
          {
            label: '签了还没收完款',
            value: `${data.signedNotReceivedCount ?? 0} 个`,
            hint: '看「卡了多久」',
            tone: Number(data.signedNotReceivedCount) > 0 ? 'is-warning' : '',
            link: 'ChannelDebt'
          }
        ]
  return [
    ...bossCards,
    {
      label: '未收',
      value: formatAmount(data?.unpaidAmount, ''),
      hint: `本方合同 ${formatAmount(data?.ownContractAmount, '')} − 已收 ${formatAmount(data?.receivedAmount, '')}`,
      tone: 'is-primary'
    },
    ...debtCard,
    {
      label: '渠道/客户合同额',
      value: formatAmount(data?.upstreamContractAmount, ''),
      hint: '已签上游合同',
      tone: ''
    },
    {
      label: '本方合同额',
      value: formatAmount(data?.ownContractAmount, ''),
      hint: data?.pendingOwnContractCount
        ? `另有 ${data.pendingOwnContractCount} 份待签`
        : '已签本方合同',
      tone: ''
    },
    {
      label: '已收合计',
      value: formatAmount(data?.receivedAmount, ''),
      hint: '已核销到账',
      tone: 'is-success'
    },
    {
      label: '应收合计',
      value: formatAmount(data?.receivableAmount, ''),
      hint:
        Number(data?.unplannedAmount) > 0
          ? `未排计划 ${formatAmount(data?.unplannedAmount, '')}`
          : '',
      tone: ''
    },
    {
      label: '已开票',
      value: formatAmount(data?.invoicedAmount, ''),
      hint:
        Number(data?.uninvoicedAmount) > 0
          ? `未开票 ${formatAmount(data?.uninvoicedAmount, '')}`
          : '',
      tone: ''
    },
    {
      label: '开票未收',
      value: formatAmount(data?.invoicedUnreceivedAmount, ''),
      hint: '',
      tone: Number(data?.invoicedUnreceivedAmount) > 0 ? 'is-warning' : ''
    },
    {
      label: '逾期未收',
      value: formatAmount(data?.overdueAmount, ''),
      hint: '',
      tone: Number(data?.overdueAmount) > 0 ? 'is-danger' : ''
    }
  ]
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
  return days > 0 ? `已超 ${days} 天` : days === 0 ? '今天' : `${-days} 天后`
}

const sumBy = (
  key: 'upstreamContractAmount' | 'ownContractAmount' | 'receivedAmount' | 'unpaidAmount'
) => channels.value.reduce((sum, row) => sum + Math.round(Number(row[key] ?? 0) * 100), 0) / 100
const channelSummary = () => [
  '合计',
  formatAmount(sumBy('upstreamContractAmount'), ''),
  formatAmount(sumBy('ownContractAmount'), ''),
  formatAmount(sumBy('receivedAmount'), ''),
  formatAmount(sumBy('unpaidAmount'), '')
]

const risks = computed<DashboardRisk[]>(() => summary.value?.risks ?? [])
const channels = computed(() => summary.value?.channels ?? [])
const filteredRisks = computed(() =>
  activeKind.value ? risks.value.filter((item) => item.kind === activeKind.value) : risks.value
)
const riskChips = computed(() =>
  RISK_META.map((meta) => ({ ...meta, count: summary.value?.riskCounts?.[meta.kind] ?? 0 }))
)

const detailRef = ref()
/** 每类提醒对应的处理动作；做完后风险解除，扫描时待办自动关闭 */
const RISK_ACTIONS: Record<
  string,
  { label: string; tab?: string; action?: 'followup' | 'receipt'; collection?: boolean }
> = {
  stale_opportunity: { label: '记跟进', tab: 'followup', action: 'followup' },
  solution_feedback: { label: '看方案', tab: 'solution' },
  quote_feedback: { label: '看报价', tab: 'quote' },
  own_contract_unsigned: { label: '去签合同', tab: 'contract' },
  overdue_receivable: { label: '登记到账', tab: 'receipt', action: 'receipt' },
  invoiced_not_received: { label: '登记到账', tab: 'receipt', action: 'receipt' },
  signed_not_invoiced: { label: '去开票', tab: 'invoice' },
  unconfirmed_change: { label: '确认变更', tab: 'change' },
  annual_fee: { label: '看合同', tab: 'contract' },
  payable_due: { label: '看应付', tab: 'receipt' },
  // 渠道级：记一笔催款（也会刷新诉讼时效起算日）
  debt_promise_due: { label: '记催款', collection: true },
  debt_limitation: { label: '记催款', collection: true }
}
const riskAction = (row: DashboardRisk) => {
  const action = RISK_ACTIONS[row.kind]
  if (!action) return undefined
  if (action.collection) return checkPermi(['channel:debt:create']) ? action : undefined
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
  // 渠道级待办（还款承诺、诉讼时效）没有商机，去欠款页处理
  if (!row.opportunityId) {
    router.push({
      name: 'ChannelDebt',
      query: row.channelPartyId ? { channel: String(row.channelPartyId) } : undefined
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
.channel-dashboard {
  padding: 12px;
}

.dash-head {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.dash-head__title {
  font-size: 16px;
  font-weight: 600;
}

.dash-head__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
}

.metrics {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(170px, 1fr));
  gap: 12px;
}

.metric {
  padding: 14px 16px;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-left: 3px solid var(--el-border-color);
  border-radius: 8px;
}

.metric.is-link {
  cursor: pointer;
}

.metric.is-link:hover {
  border-color: var(--el-color-primary-light-5);
}

.metric.is-primary {
  border-left-color: var(--el-color-primary);
}

.metric.is-success {
  border-left-color: var(--el-color-success);
}

.metric.is-warning {
  border-left-color: var(--el-color-warning);
}

.metric.is-danger {
  border-left-color: var(--el-color-danger);
}

.metric.is-danger .metric__value {
  color: var(--el-color-danger);
}

.metric__label {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.metric__value {
  margin-top: 6px;
  font-size: 22px;
  font-weight: 600;
  color: var(--el-text-color-primary);
  font-variant-numeric: tabular-nums;
}

.metric__hint {
  margin-top: 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.funnel__row {
  display: grid;
  grid-template-columns: 96px 1fr 48px 150px;
  gap: 10px;
  align-items: center;
  padding: 4px 0;
}

.funnel__track {
  height: 10px;
  overflow: hidden;
  background: var(--el-fill-color-light);
  border-radius: 5px;
}

.funnel__bar {
  height: 100%;
  background: var(--el-color-primary-light-3);
  border-radius: 5px;
  transition: width 0.3s;
}

.funnel__bar.is-won {
  background: var(--el-color-success-light-3);
}

.funnel__bar.is-lost {
  background: var(--el-color-info-light-5);
}

.funnel__count {
  font-weight: 600;
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.funnel__amount {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.risk-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.risk-title {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.risk-sub {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

:deep(.el-table__row) {
  cursor: pointer;
}

@media (width <= 768px) {
  .funnel__row {
    grid-template-columns: 80px 1fr 36px;
  }

  .funnel__amount {
    display: none;
  }
}

.weekly {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px 20px;
}

.weekly__item {
  display: flex;
  align-items: baseline;
  gap: 8px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.weekly__item b {
  font-size: 15px;
  color: var(--el-text-color-primary);
  font-variant-numeric: tabular-nums;
}

.weekly__item em {
  font-style: normal;
  font-size: 12px;
}

.weekly__item .is-up {
  color: var(--el-color-danger);
}

.weekly__item .is-down {
  color: var(--el-color-success);
}

.weekly__risk {
  margin-top: 10px;
  padding: 8px 12px;
  border-radius: 8px;
  background: var(--el-color-warning-light-9);
  font-size: 13px;
  color: var(--el-color-warning-dark-2);
}

@media (max-width: 768px) {
  .weekly {
    grid-template-columns: 1fr 1fr;
  }
}
</style>
