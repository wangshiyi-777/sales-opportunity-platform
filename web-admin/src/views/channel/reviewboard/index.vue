<template>
  <ContentWrap>
    <!-- 头：一份报告切周 / 月 / 年 -->
    <div class="rv-head">
      <b class="rv-title">复盘</b>
      <el-radio-group v-model="mode" @change="load">
        <el-radio-button value="week">本周</el-radio-button>
        <el-radio-button value="month">本月</el-radio-button>
        <el-radio-button value="year">今年</el-radio-button>
      </el-radio-group>
      <el-date-picker
        v-if="mode === 'month'"
        v-model="month"
        type="month"
        value-format="YYYY-MM"
        :clearable="false"
        class="!w-140px"
        @change="load"
      />
      <el-date-picker
        v-else-if="mode === 'year'"
        v-model="year"
        type="year"
        value-format="YYYY"
        :clearable="false"
        class="!w-120px"
        @change="load"
      />
      <span v-else class="rv-head__hint">{{ weekly?.statWeek ?? '' }} 周</span>
      <el-button v-if="mode !== 'year'" plain class="ml-auto" @click="copyReview">
        <Icon icon="ep:document-copy" class="mr-5px" /> 复制复盘文字
      </el-button>
      <el-button
        v-else
        plain
        class="ml-auto"
        @click="router.push({ path: '/channel/review-detail', query: { tab: 'year-summary' } })"
      >
        年终总结 / 年度结账
      </el-button>
    </div>

    <ReviewKpiCards
      :is-liquid="isLiquid"
      :loading="loading"
      :mode="mode"
      :can-ledger="canLedger"
      :cards="cards"
      @drill="openDrill"
    />

    <!-- E-78：渠道贡献前五（只有欠款权限且能看渠道名时才出） -->
    <ReviewChannelContrib
      v-if="canSecret && channelContrib.length"
      :data="channelContrib"
      :month-label="month + ' 的'"
    />

    <!--
      九期 Phase 3：台账资金 3 段构成条（已回款 / 待收 / 逾期未收），全部在本方合同额内切分。
      已回款/合同额取「按渠道」表累计；逾期未收取应收计划真实逾期（/receivable-ledger/plan-stats，
      权限 channel:receivable-plan:query），不是渠道还款承诺。逾期段只对有回款台账权限的人显示。
      仅新版（liquid）渲染，classic 老版零污染。
    -->
    <div v-if="isLiquid && fundMix.contract > 0" class="rb-fund-mix-host cd" data-glass="card">
      <ReviewFundMixStrip
        :contract-amount="fundMix.contract"
        :received-amount="fundMix.received"
        :overdue-amount="fundMix.overdue"
        :show-overdue="canReceivable"
      />
    </div>

    <!-- E-65：上周 vs 本周（口径与周报同源） -->
    <ReviewWeekCompare v-if="mode === 'week' && weekCompare" :week-compare="weekCompare" />

    <!-- E-45：目标 vs 实际节奏条（按年度目标；未设目标时整块不出现） -->
    <ReviewPaceStrip :rows="paceRows" />

    <div class="rv-main">
      <div class="rv-main__left">
        <!-- 按渠道 -->
        <ReviewChannelTable
          :is-liquid="isLiquid"
          :can-ledger="canLedger"
          :channel-rows="channelRows"
          @open-ledger="openLedger"
          @open-channel-drill="openChannelDrill"
        />

        <!-- 这个月发生了什么（液态玻璃托底，classic 零改动） -->
        <ReviewWhatHappened
          :is-liquid="isLiquid"
          :title="mode === 'week' ? '这周' : mode === 'year' ? '今年' : '这个月'"
          :what-groups="whatGroups"
        />
      </div>

      <aside class="rv-main__right">
        <!-- 你的复盘 -->
        <ReviewNoteCard
          ref="noteCardRef"
          :key="periodType + periodKey"
          :is-liquid="isLiquid"
          :hint="mode === 'year' ? '今年' : mode === 'week' ? '本周' : month"
          :period-type="periodType"
          :period-key="periodKey"
        />

        <!-- 今年：年度目标 + 年度结账 -->
        <ReviewAnnualPanel v-if="mode === 'year'" :annual-rows="annualRows" />
      </aside>
    </div>

    <ReviewDrillDrawer ref="drillRef" @open="openDrillTarget" />
  </ContentWrap>
</template>

<script setup lang="ts">
import { formatWan, sumAmounts } from '../components/useChannelFormat'
import { MonthlyReviewApi, MonthlyReview } from '@/api/channel/monthlyreview'
import { KpiApi, ChannelWeeklyReport } from '@/api/channel/kpi'
import ReviewChannelContrib from './ReviewChannelContrib.vue'
import { AnnualTargetApi, AnnualTargetProgress } from '@/api/channel/annualtarget'
import { DebtApi, DebtSummary, StuckDeal } from '@/api/channel/debt'
import { ContractApi, Contract } from '@/api/channel/contract'
import { ReceiptApi, Receipt } from '@/api/channel/receipt'
import { OpportunityApi, Opportunity } from '@/api/channel/opportunity'
import { ReceivableLedgerApi, type ReceivableLedgerPlanStats } from '@/api/channel/receivableledger'
import { useChannelNames } from '../components/useChannelNames'
import { useChannelPerm } from '../components/useChannelPerm'
import { checkPermi } from '@/utils/permission'
import ReviewDrillDrawer from './ReviewDrillDrawer.vue'
import ReviewPaceStrip from './ReviewPaceStrip.vue'
import ReviewFundMixStrip from './ReviewFundMixStrip.vue'
import ReviewNoteCard from './ReviewNoteCard.vue'
import ReviewKpiCards from './ReviewKpiCards.vue'
import ReviewWeekCompare from './ReviewWeekCompare.vue'
import ReviewChannelTable from './ReviewChannelTable.vue'
import ReviewWhatHappened from './ReviewWhatHappened.vue'
import ReviewAnnualPanel from './ReviewAnnualPanel.vue'
import { useReviewDrill } from './useReviewDrill'
import { computeRangeOf } from './useReviewFormat'
import { useReviewCopy } from './useReviewCopy'
import { useUiEdition } from '@/hooks/web/useUiEdition'

/**
 * 复盘：一份报告切周 / 月 / 年。
 *
 * 顶上五张卡（签约 / 回款 / 电信还款 / 新增·丢单 / 年度目标进度）、
 * 按渠道一张表、这个月发生了什么（系统整理）、右边是你自己的复盘。
 * 数字口径与首页、渠道账一致：本月走月度复盘接口，本周走周报，今年走年度目标进度。
 */
defineOptions({ name: 'ChannelReviewBoard' })

const router = useRouter()
const message = useMessage()
// 四期：电信还款 / 欠款属渠道账（老板私账），没有渠道账权限的人整块不显示
const { canSecret } = useChannelPerm()
const canLedger = computed(
  // AGENTS.md：库里不存在 channel:ledger:query，私账口径统一用 channel:debt:query
  () => canSecret.value || checkPermi(['channel:debt:query'])
)
// 应收计划逾期（资金分布条「逾期未收」段）：看回款台账权限，不是私账，不要用 canLedger
const canReceivable = computed(() => checkPermi(['channel:receivable-plan:query']))
/** 应收计划真实逾期（来自回款台账 plan-stats，与台账同口径） */
const planStats = ref<ReceivableLedgerPlanStats>()
const loadPlanStats = async () => {
  if (!canReceivable.value) {
    planStats.value = undefined
    return
  }
  planStats.value = await ReceivableLedgerApi.planStats().catch(() => undefined)
}
const { opportunityName } = useChannelNames()

/** 九期 Phase 3：新版才渲染 3 段资金构成条（classic 老版零污染） */
const { isLiquid } = useUiEdition()

const mode = ref<'week' | 'month' | 'year'>('month')
const now = new Date()
const month = ref(`${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`)
const year = ref(String(now.getFullYear()))

const loading = ref(false)
const monthly = ref<MonthlyReview>()
const prev = ref<MonthlyReview>()
/** E-78：各渠道本月 / 上月到账（取不到渠道名或金额时为空，不画 0） */
const channelContrib = ref<
  {
    channelPartyId?: number | null
    channelName?: string | null
    amount: number
    lastAmount?: number | null
  }[]
>([])
const loadChannelContrib = async () => {
  if (!checkPermi(['channel:debt:query'])) {
    channelContrib.value = []
    return
  }
  channelContrib.value = (await KpiApi.channelContrib(month.value).catch(() => [])) ?? []
}

/** E-65：最近几周周报（用来算「上周 vs 本周」） */
const weeklyHistory = ref<ChannelWeeklyReport[]>([])
const weekly = ref<ChannelWeeklyReport>()
const annualRows = ref<AnnualTargetProgress[]>([])
const channelRows = ref<DebtSummary[]>([])
const stuckDeals = ref<StuckDeal[]>([])
const signedContracts = ref<Contract[]>([])
const receipts = ref<Receipt[]>([])
const newOpportunities = ref<Opportunity[]>([])
const lostOpportunities = ref<Opportunity[]>([])

const periodType = computed(() => mode.value)
const periodKey = computed(() => {
  if (mode.value === 'week') return rangeOf.value[0].slice(0, 10)
  if (mode.value === 'year') return year.value
  return month.value
})

/** 区间起止（含头不含尾）：本周 / 本月 / 今年，抽到 useReviewFormat */
const rangeOf = computeRangeOf({ mode, now, month, year })

/** null 安全的数字读取：空值返回 null（不是 0），用于区分「没有数据」与「真的是 0」 */
const numOrNull = (value?: number | string | null): number | null =>
  value === undefined || value === null || value === '' ? null : Number(value)

const prevMonth = computed(() => {
  const [y, m] = month.value.split('-').map(Number)
  const d = new Date(y, m - 2, 1)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`
})

/**
 * E-65：「上周 vs 本周」一行。
 * 口径与周报同源（签约合同额 / 本周到账 / 本周还款），用同名字段比，不做二次汇总，
 * 涨用主色、跌用危险色；上周没有数据时写「上周无数据」，不拿 0 当基准算百分比。
 */
const weekCompare = computed(() => {
  const current = weekly.value
  if (!current) return null
  const last = weeklyHistory.value.find((row) => row.statWeek !== current.statWeek)
  /**
   * 四种情况分开（与 /m/ weekCompareStrip 完全对齐）：
   * - 本周本身没数据（cur 为 null）→「—」，不拿上周算假涨跌；
   * - 上周无数据（prev 为 null）→「上周无数据」；
   * - 上周为 0：本周 >0 →「上周 0」（不算 +∞%）；本周 =0 →「持平」；
   * - 上周 > 0 且本周非空 → 正常百分比。
   * mode：'pct' 走百分比、'zero'「上周 0」、'flat'「持平」、'dash'「—」、'nodata'「上周无数据」。
   */
  const state = (cur: number | null, prevValue: number | null) => {
    if (cur == null) return { pct: null as number | null, mode: 'dash' as const }
    if (prevValue == null) return { pct: null as number | null, mode: 'nodata' as const }
    if (prevValue === 0) {
      return { pct: null as number | null, mode: cur > 0 ? ('zero' as const) : ('flat' as const) }
    }
    return { pct: Math.round(((cur - prevValue) / prevValue) * 100), mode: 'pct' as const }
  }
  const items = [
    {
      key: 'signed',
      label: '签约',
      cur: numOrNull(current.weekSignAmount),
      prev: last ? numOrNull(last.weekSignAmount) : null
    },
    {
      key: 'receipt',
      label: '到账',
      cur: numOrNull(current.weekReceiptAmount),
      prev: last ? numOrNull(last.weekReceiptAmount) : null
    },
    {
      key: 'repay',
      label: '电信还款',
      cur: numOrNull(current.weekRepaymentAmount),
      prev: last ? numOrNull(last.weekRepaymentAmount) : null
    }
  ]
  return {
    lastWeek: last?.statWeek ?? '',
    items: items.map((item) => ({ ...item, ...state(item.cur, item.prev) }))
  }
})

/** 五张卡的数字 */
const cards = computed(() => {
  const isWeek = mode.value === 'week'
  // 周模式「签约」用本周新签金额 weekSignAmount（按签约日归周），不再拿累计合同额冒充；null 时显示 —
  const signed = isWeek
    ? numOrNull(weekly.value?.weekSignAmount)
    : Number(monthly.value?.signedAmount ?? 0)
  const received = isWeek
    ? Number(weekly.value?.weekReceiptAmount ?? 0)
    : Number(monthly.value?.receivedAmount ?? 0)
  const repayment = isWeek
    ? Number(weekly.value?.weekRepaymentAmount ?? 0)
    : Number(monthly.value?.repaymentAmount ?? 0)

  const delta = (cur: number, last: number | undefined) => {
    if (last == null) return { text: '', tone: '' }
    const diff = cur - last
    return {
      text: `${isWeek ? '比上周' : '比上月'} ${diff >= 0 ? '+' : '−'}${formatWan(Math.abs(diff))}`,
      tone: diff >= 0 ? 'is-good' : 'is-bad'
    }
  }
  // F-27：上月没有数据时不要把 null 当 0 算，否则会凭空冒出一句「+全部金额」的假环比
  const signedPrev = prev.value?.signedAmount
  const receivedPrev = prev.value?.receivedAmount
  const signedDelta =
    isWeek || signed == null
      ? { text: '', tone: '' }
      : delta(signed, signedPrev == null ? undefined : Number(signedPrev))
  const receivedDelta = isWeek
    ? { text: '', tone: '' }
    : delta(received, receivedPrev == null ? undefined : Number(receivedPrev))

  const debtNow = Number(monthly.value?.debtCurrent ?? 0)
  const debtChange = monthly.value?.debtChange
  const debtText =
    debtChange == null
      ? formatWan(debtNow)
      : `${formatWan(debtNow - Number(debtChange))} → ${formatWan(debtNow)}`

  const target = targetProgress.value
  return {
    signed,
    received,
    repayment,
    signedDelta: signedDelta.text,
    signedDeltaTone: signedDelta.tone,
    receivedDelta: receivedDelta.text,
    receivedDeltaTone: receivedDelta.tone,
    debtText,
    newCount: newOpportunities.value.length,
    lostCount: lostOpportunities.value.length,
    lostHint: lostOpportunities.value
      .slice(0, 2)
      .map((item) => item.name)
      .join('、'),
    targetText: target.text,
    targetHint: target.hint,
    targetTone: target.tone
  }
})

/**
 * E-45：节奏条的两行输入（签约 / 收款），全部来自年度目标进度（按分累加，不浮点）。
 * 目标为 0 的项在组件里自动跳过。
 */
const paceRows = computed(() => {
  const rows = annualRows.value
  if (!rows.length) return []
  return [
    {
      key: 'sign',
      label: '签约',
      actual: sumAmounts(rows.map((row) => row.signedAmount)),
      target: sumAmounts(rows.map((row) => row.signTarget))
    },
    {
      key: 'receipt',
      label: '收款',
      actual: sumAmounts(rows.map((row) => row.receivedAmount)),
      target: sumAmounts(rows.map((row) => row.receiptTarget))
    }
  ]
})

/**
 * 九期 Phase 3：台账资金 3 段构成条的输入（口径与「按渠道」表同源，按分累加）。
 * 缺价格 / 没数据的行不按 0 硬算，只用后端给的真实合计。
 */
const fundMix = computed(() => ({
  contract: sumAmounts(channelRows.value.map((row) => row.contractAmount)),
  received: sumAmounts(channelRows.value.map((row) => row.receivedAmount)),
  // F-28/P1：逾期未收取应收计划的真实逾期（回款台账 plan-stats），不是渠道还款承诺逾期
  overdue: Number(planStats.value?.overdueAmount ?? 0)
}))

/** 年度目标进度：签约 / 收款完成率 + 收款落后时间进度多少点 */
const targetProgress = computed(() => {
  const rows = annualRows.value
  if (rows.length === 0) {
    return { text: '未设目标', hint: '去「年度目标」设一下', tone: '' }
  }
  // 按分累加再比较：浮点尾差会让「刚好达标」算成差一点（与全站合计同一工具）
  const signTarget = sumAmounts(rows.map((row) => row.signTarget))
  const signed = sumAmounts(rows.map((row) => row.signedAmount))
  const receiptTarget = sumAmounts(rows.map((row) => row.receiptTarget))
  const received = sumAmounts(rows.map((row) => row.receivedAmount))
  const signRate = signTarget > 0 ? signed / signTarget : 0
  const receiptRate = receiptTarget > 0 ? received / receiptTarget : 0

  const start = new Date(now.getFullYear(), 0, 1)
  const elapsed = (now.getTime() - start.getTime()) / (365 * 24 * 3600 * 1000)
  const lag = Math.round((elapsed - receiptRate) * 100)
  return {
    text: `签 ${Math.round(signRate * 100)}% · 收 ${Math.round(receiptRate * 100)}%`,
    hint: lag > 0 ? `回款落后时间进度 ${lag} 个点` : `回款超时间进度 ${-lag} 个点`,
    tone: lag > 0 ? 'is-bad' : 'is-good'
  }
})

/** 「这个月发生了什么」每条：名字 + 右侧金额/提示 */
interface WhatItem {
  name: string
  side: string
}

/** 这个月发生了什么：签下 / 收到 / 丢单 / 卡住（汇总数字与卡片同源，列表逐条列名字与金额） */
const whatGroups = computed(() => {
  // 份数与金额用卡片口径（有效合同额），避免与卡片对不上；列表只贡献名字与逐条金额
  const signedCount =
    mode.value === 'week'
      ? signedContracts.value.length
      : (monthly.value?.signedCount ?? signedContracts.value.length)
  const signedItems: WhatItem[] = signedContracts.value.map((item) => ({
    name: item.name || '未命名合同',
    side: formatWan(item.amount)
  }))
  const receivedItems: WhatItem[] = receipts.value.map((item) => ({
    name: opportunityName(item.opportunityId) || '未指定商机',
    side: formatWan(item.amount)
  }))
  const lostItems: WhatItem[] = lostOpportunities.value.map((item) => ({
    name: item.name || '未命名商机',
    side: '丢单'
  }))
  const stuckItems: WhatItem[] = stuckDeals.value.map((item) => ({
    name: item.opportunityName || '未命名商机',
    side: item.stuckDays ? `卡 ${item.stuckDays} 天` : ''
  }))

  return [
    {
      key: 'signed',
      label: '签下',
      summary:
        signedCount === 0
          ? '这个区间没有新签'
          : `${signedCount} 份，共 ${formatWan(cards.value.signed)}`,
      items: signedItems
    },
    {
      key: 'received',
      label: '收到',
      summary:
        receipts.value.length === 0
          ? '这个区间没有到账'
          : `${receipts.value.length} 笔，共 ${formatWan(cards.value.received)}`,
      items: receivedItems
    },
    {
      key: 'lost',
      label: '丢单',
      summary:
        lostOpportunities.value.length === 0 ? '没有丢单' : `${lostOpportunities.value.length} 个`,
      items: lostItems
    },
    {
      key: 'stuck',
      label: '卡住',
      summary: stuckDeals.value.length === 0 ? '没有卡住的' : `${stuckDeals.value.length} 个`,
      items: stuckItems
    }
  ]
})

/**
 * 点渠道名跳到渠道账。
 *
 * 四期：商务主管能看「复盘」但没有渠道账数据权限（channel:debt:query），
 * 原来固定跳 /channel/ledger 会被后端拦下。没有权限时不跳转，渠道名按普通文本展示。
 */
// ---------------------------------------------------------------- E-17 下钻

const drillRef = ref()
const noteCardRef = ref<{ load: () => void; notes: { good: string; bad: string; next: string } }>()
const { openDrill, openChannelDrill, openDrillTarget, openLedger } = useReviewDrill({
  router,
  canLedger,
  mode,
  month,
  weekly,
  rangeOf,
  signedContracts,
  receipts,
  drillRef
})

const { copyReview } = useReviewCopy({
  message,
  mode,
  month,
  canLedger,
  cards,
  whatGroups,
  noteCardRef
})

const load = async () => {
  loading.value = true
  noteCardRef.value?.load()
  await loadChannelContrib()
  await loadPlanStats()
  try {
    const [start, end] = rangeOf.value
    const [m, p, w, annual, byChannel, stuck, contracts, receiptList, created, lost] =
      await Promise.all([
        mode.value === 'week'
          ? Promise.resolve(undefined)
          : MonthlyReviewApi.get(month.value).catch(() => undefined),
        mode.value === 'month'
          ? MonthlyReviewApi.get(prevMonth.value).catch(() => undefined)
          : Promise.resolve(undefined),
        KpiApi.weekly().catch(() => undefined),
        AnnualTargetApi.progress(Number(year.value)).catch(() => []),
        DebtApi.byChannel().catch(() => []),
        DebtApi.stuckDeals().catch(() => []),
        // 复盘口径：签约按「签约日期」、到账按「到账时间」归月（不按导入时间），
        // 且只算本方合同 / 已确认到账，与卡片（ChannelBossMetricsService）保持一致。
        ContractApi.getContractPage({
          pageNo: 1,
          pageSize: 100,
          kind: 'own',
          signedTime: [start, end]
        }).catch(() => ({ list: [] })),
        ReceiptApi.getReceiptPage({
          pageNo: 1,
          pageSize: 100,
          status: 'confirmed',
          receivedTime: [start, end]
        }).catch(() => ({ list: [] })),
        OpportunityApi.getOpportunityPage({
          pageNo: 1,
          pageSize: 100,
          createTime: [start, end]
        }).catch(() => ({
          list: []
        })),
        OpportunityApi.getOpportunityPage({
          pageNo: 1,
          pageSize: 100,
          stage: 'lost',
          createTime: [start, end]
        }).catch(() => ({ list: [] }))
      ])
    monthly.value = m
    prev.value = p
    weekly.value = w
    // E-65：本周 vs 上周（周报历史里 statWeek 不同的上一条）
    weeklyHistory.value = await KpiApi.history(4).catch(() => [])
    annualRows.value = annual ?? []
    channelRows.value = byChannel ?? []
    stuckDeals.value = stuck ?? []
    signedContracts.value = contracts?.list ?? []
    receipts.value = receiptList?.list ?? []
    newOpportunities.value = created?.list ?? []
    lostOpportunities.value = lost?.list ?? []
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<style scoped lang="scss" src="./index.scss"></style>
