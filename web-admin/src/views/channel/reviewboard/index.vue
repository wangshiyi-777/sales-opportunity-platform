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
      <el-button
        v-if="mode !== 'year'"
        plain
        class="ml-auto"
        @click="copyReview"
      >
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

    <!-- 五张卡 -->
    <div class="rv-cards" v-loading="loading">
      <!-- E-17：点数字下钻，列出组成这笔钱的每一笔 -->
      <div class="rv-card is-drill" title="点开看这笔钱由哪些合同组成" @click="openDrill('signed')">
        <span class="rv-card__label">签约</span>
        <b class="rv-card__value">{{ formatWan(cards.signed) }}</b>
        <span v-if="cards.signedDelta" class="rv-card__delta" :class="cards.signedDeltaTone">
          {{ cards.signedDelta }}
        </span>
      </div>
      <div class="rv-card is-drill" title="点开看这笔钱由哪些到账组成" @click="openDrill('received')">
        <span class="rv-card__label">回款</span>
        <b class="rv-card__value is-success">{{ formatWan(cards.received) }}</b>
        <span v-if="cards.receivedDelta" class="rv-card__delta" :class="cards.receivedDeltaTone">
          {{ cards.receivedDelta }}
        </span>
      </div>
      <!-- 四期：电信还款 / 欠款是老板私账口径，只给有渠道账权限的人看 -->
      <div v-if="canLedger" class="rv-card">
        <span class="rv-card__label">电信还款</span>
        <b class="rv-card__value">{{ formatWan(cards.repayment) }}</b>
        <span class="rv-card__hint">欠款 {{ cards.debtText }}</span>
      </div>
      <div class="rv-card">
        <span class="rv-card__label">{{ mode === 'week' ? '本周新签 / 丢单' : '新增 / 丢单' }}</span>
        <b class="rv-card__value">{{ cards.newCount }} / {{ cards.lostCount }}</b>
        <span v-if="cards.lostHint" class="rv-card__hint is-danger">丢：{{ cards.lostHint }}</span>
        <span v-else class="rv-card__hint">按建单时间统计</span>
      </div>
      <div class="rv-card">
        <span class="rv-card__label">年度目标进度</span>
        <b class="rv-card__value">{{ cards.targetText }}</b>
        <span v-if="cards.targetHint" class="rv-card__hint" :class="cards.targetTone">
          {{ cards.targetHint }}
        </span>
      </div>
    </div>

    <!-- E-78：渠道贡献前五（只有欠款权限且能看渠道名时才出） -->
    <ReviewChannelContrib
      v-if="canSecret && channelContrib.length"
      :data="channelContrib"
      :month-label="month + ' 的'"
    />

    <!-- E-65：上周 vs 本周（口径与周报同源） -->
    <div v-if="mode === 'week' && weekCompare" class="wk-cmp">
      <span class="wk-cmp__title">上周 vs 本周</span>
      <span v-if="!weekCompare.lastWeek" class="wk-cmp__muted">上周还没有周报，暂无对比</span>
      <template v-else>
        <span v-for="item in weekCompare.items" :key="item.key" class="wk-cmp__item">
          <span class="wk-cmp__label">{{ item.label }}</span>
          <b class="wk-cmp__value">{{ formatWan(item.cur) }}</b>
          <span
            v-if="item.pct != null"
            class="wk-cmp__pct"
            :class="item.pct >= 0 ? 'is-up' : 'is-down'"
            :title="`上周 ${formatWan(item.prev)}`"
          >{{ item.pct >= 0 ? '+' : '−' }}{{ Math.abs(item.pct) }}%</span>
          <span v-else class="wk-cmp__pct is-muted">上周 0</span>
        </span>
        <span class="wk-cmp__last">{{ weekCompare.lastWeek }}</span>
      </template>
    </div>

    <!-- E-45：目标 vs 实际节奏条（按年度目标；未设目标时整块不出现） -->
    <ReviewPaceStrip :rows="paceRows" />

    <div class="rv-main">
      <div class="rv-main__left">
        <!-- 按渠道 -->
        <section class="card">
          <div class="card-head">
            <b>按渠道</b>
            <span class="card-head__hint">{{ canLedger ? '累计口径：本方合同 / 已收 / 渠道还款 / 还欠' : '累计口径：本方合同 / 已收' }}</span>
          </div>
          <el-table :data="channelRows" class="ch-table" size="small">
            <el-table-column label="渠道" min-width="140">
              <template #default="{ row }">
                <span class="chan-link" :class="{ 'is-plain': !canLedger }" @click="openLedger(row.channelPartyId)">
                  {{ row.channelName || '未指定渠道' }}
                </span>
              </template>
            </el-table-column>
            <el-table-column label="签约" align="right" width="110">
              <template #default="{ row }">
                <span class="drill-num" @click="openChannelDrill(row)">{{ formatWan(row.contractAmount) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="回款" align="right" width="110">
              <template #default="{ row }">
                <span class="drill-num" @click="openChannelDrill(row)">{{ formatWan(row.receivedAmount) }}</span>
              </template>
            </el-table-column>
            <el-table-column v-if="canLedger" label="电信还款" align="right" width="110">
              <template #default="{ row }">{{ formatWan(row.repaidAmount) }}</template>
            </el-table-column>
            <el-table-column v-if="canLedger" label="月底还欠" align="right" width="110">
              <template #default="{ row }">
                <span :class="{ 'is-danger': Number(row.outstandingAmount) > 0 }">
                  {{ formatWan(row.outstandingAmount) }}
                </span>
              </template>
            </el-table-column>
            <template #empty>
              <el-empty description="还没有渠道数据" :image-size="70" />
            </template>
          </el-table>
        </section>

        <!-- 这个月发生了什么 -->
        <section class="card">
          <div class="card-head">
            <b>{{ mode === 'week' ? '这周' : mode === 'year' ? '今年' : '这个月' }}发生了什么（系统整理）</b>
          </div>
          <div v-for="group in whatGroups" :key="group.key" class="what">
            <div class="what__head">
              <span class="what__key">{{ group.label }}</span>
              <span class="what__sum">{{ group.summary }}</span>
            </div>
            <div v-if="group.items.length === 0" class="what__empty">—</div>
            <template v-else>
              <div v-for="(item, index) in visibleItems(group)" :key="index" class="what__item">
                <span class="what__name">{{ item.name }}</span>
                <span class="what__side">{{ item.side }}</span>
              </div>
              <el-button
                v-if="group.items.length > MAX_WHAT_ITEMS"
                link
                type="primary"
                size="small"
                class="what__more"
                @click="toggleGroup(group.key)"
              >
                {{ expanded[group.key] ? '收起' : `展开全部 ${group.items.length} 条` }}
              </el-button>
            </template>
          </div>
        </section>
      </div>

      <aside class="rv-main__right">
        <!-- 你的复盘 -->
        <section class="card">
          <div class="card-head">
            <b>你的复盘</b>
            <span class="card-head__hint">{{ mode === 'year' ? '今年' : mode === 'week' ? '本周' : month }}</span>
          </div>
          <div class="note">
            <span class="note__label">做得好的</span>
            <el-input v-model="notes.good" type="textarea" :rows="2" placeholder="写一两句" />
          </div>
          <div class="note">
            <span class="note__label">问题</span>
            <el-input v-model="notes.bad" type="textarea" :rows="2" placeholder="写一两句" />
          </div>
          <div class="note">
            <span class="note__label">下个月要做的</span>
            <el-input
              v-model="notes.next"
              type="textarea"
              :rows="3"
              placeholder="每行一件"
            />
          </div>
          <el-button type="primary" class="w-full" :loading="savingNotes" @click="saveNotes">保存</el-button>
        </section>

        <!-- 今年：年度目标 + 年度结账 -->
        <section v-if="mode === 'year'" class="card">
          <div class="card-head"><b>年度目标</b></div>
          <div v-if="annualRows.length === 0" class="muted-line">
            还没设目标，去「年度目标」设一下。
          </div>
          <div v-for="row in annualRows" :key="row.userId ?? row.channelPartyId ?? 0" class="line">
            <span class="line__main">{{ row.userName || row.channelName || '全公司' }}</span>
            <span class="line__side">
              签 {{ formatWan(row.signedAmount) }} / 收 {{ formatWan(row.receivedAmount) }}
            </span>
          </div>
          <el-button
            link
            type="primary"
            size="small"
            class="mt-6px"
            @click="router.push({ path: '/channel/review-detail', query: { tab: 'annual-target' } })"
          >
            设置年度目标
          </el-button>
        </section>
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
import { ReviewNoteApi } from '@/api/channel/reviewnote'
import { useChannelNames } from '../components/useChannelNames'
import { useChannelPerm } from '../components/useChannelPerm'
import { checkPermi } from '@/utils/permission'
import ReviewDrillDrawer from './ReviewDrillDrawer.vue'
import ReviewPaceStrip from './ReviewPaceStrip.vue'
import { drillChannel, drillWeek, weekRange } from './useDrillDown'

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
const { opportunityName } = useChannelNames()

const mode = ref<'week' | 'month' | 'year'>('month')
const now = new Date()
const month = ref(`${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`)
const year = ref(String(now.getFullYear()))

const loading = ref(false)
const monthly = ref<MonthlyReview>()
const prev = ref<MonthlyReview>()
/** E-78：各渠道本月 / 上月到账（取不到渠道名或金额时为空，不画 0） */
const channelContrib = ref<{ channelPartyId?: number | null; channelName?: string | null; amount: number; lastAmount?: number | null }[]>([])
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

const notes = reactive({ good: '', bad: '', next: '' })
const savingNotes = ref(false)

/** 复盘笔记的周期：周用当周起始日、月用 YYYY-MM、年用 YYYY（与后端 channel_review_note 对应） */
const periodType = computed(() => mode.value)
const periodKey = computed(() => {
  if (mode.value === 'week') return rangeOf.value[0].slice(0, 10)
  if (mode.value === 'year') return year.value
  return month.value
})

const loadNotes = async () => {
  try {
    const data = await ReviewNoteApi.get(periodType.value, periodKey.value)
    notes.good = data?.good ?? ''
    notes.bad = data?.bad ?? ''
    notes.next = data?.next ?? ''
  } catch {
    notes.good = ''
    notes.bad = ''
    notes.next = ''
  }
}
const saveNotes = async () => {
  savingNotes.value = true
  try {
    await ReviewNoteApi.save({ periodType: periodType.value, periodKey: periodKey.value, ...notes })
    message.success('已保存')
  } finally {
    savingNotes.value = false
  }
}

/** 区间起止（含头不含尾） */
const rangeOf = computed<[string, string]>(() => {
  if (mode.value === 'week') {
    const day = now.getDay() === 0 ? 6 : now.getDay() - 1
    const start = new Date(now.getFullYear(), now.getMonth(), now.getDate() - day)
    const end = new Date(start.getFullYear(), start.getMonth(), start.getDate() + 7)
    return [fmtDate(start), fmtDate(end)]
  }
  if (mode.value === 'year') {
    return [`${year.value}-01-01`, `${Number(year.value) + 1}-01-01`]
  }
  const [y, m] = month.value.split('-').map(Number)
  const start = new Date(y, m - 1, 1)
  const end = new Date(y, m, 1)
  return [fmtDate(start), fmtDate(end)]
})

function fmtDate(date: Date) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(
    date.getDate()
  ).padStart(2, '0')} 00:00:00`
}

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
  const pct = (cur: number, prevValue: number | undefined) => {
    if (prevValue == null || prevValue === 0) return null
    return Math.round(((cur - prevValue) / prevValue) * 100)
  }
  const items = [
    { key: 'signed', label: '签约', cur: Number(current.contractAmount ?? 0), prev: last ? Number(last.contractAmount ?? 0) : undefined },
    { key: 'receipt', label: '到账', cur: Number(current.weekReceiptAmount ?? 0), prev: last ? Number(last.weekReceiptAmount ?? 0) : undefined },
    { key: 'repay', label: last ? '电信还款' : '电信还款', cur: Number(current.weekRepaymentAmount ?? 0), prev: last ? Number(last.weekRepaymentAmount ?? 0) : undefined }
  ]
  return {
    lastWeek: last?.statWeek ?? '',
    items: items.map((item) => ({ ...item, pct: pct(item.cur, item.prev) }))
  }
})

/** 五张卡的数字 */
const cards = computed(() => {
  const isWeek = mode.value === 'week'
  const signed = isWeek ? Number(weekly.value?.contractAmount ?? 0) : Number(monthly.value?.signedAmount ?? 0)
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
      text: `比上月 ${diff >= 0 ? '+' : '−'}${formatWan(Math.abs(diff))}`,
      tone: diff >= 0 ? 'is-good' : 'is-bad'
    }
  }
  const signedDelta = isWeek ? { text: '', tone: '' } : delta(signed, Number(prev.value?.signedAmount ?? 0))
  const receivedDelta = isWeek
    ? { text: '', tone: '' }
    : delta(received, Number(prev.value?.receivedAmount ?? 0))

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

/** 每类最多先列 5 条，超出折叠，点「展开」看全部 */
const MAX_WHAT_ITEMS = 5
const expanded = reactive<Record<string, boolean>>({
  signed: false,
  received: false,
  lost: false,
  stuck: false
})
const visibleItems = (group: { key: string; items: WhatItem[] }) =>
  expanded[group.key] ? group.items : group.items.slice(0, MAX_WHAT_ITEMS)
const toggleGroup = (key: string) => {
  expanded[key] = !expanded[key]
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
        signedCount === 0 ? '这个区间没有新签' : `${signedCount} 份，共 ${formatWan(cards.value.signed)}`,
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
/** 点「签约 / 回款」卡：把周报区间里的合同 / 到账列出来 */
const openDrill = (kind: 'signed' | 'received') => {
  const range = weekRange(weekly.value)
  const [start, end] = mode.value === 'week' ? [range.start, range.end] : rangeOf.value
  drillRef.value?.open(
    drillWeek({
      kind,
      contracts: signedContracts.value,
      receipts: receipts.value,
      start: String(start).slice(0, 10),
      end: String(end).slice(0, 10)
    })
  )
}

/**
 * 点渠道表某行的金额：列出这个渠道在这段时间的签约与到账。
 * 到账行没带渠道时，用商机在「签约合同」里反查渠道（复盘本来就是按渠道表算的）。
 */
const channelOfOpportunity = (opportunityId?: number | null) => {
  if (!opportunityId) return null
  return signedContracts.value.find((row) => row.opportunityId === opportunityId)?.settlementChannelPartyId ?? null
}
const openChannelDrill = (row: {
  channelPartyId?: number | null
  channelName?: string
  contractAmount?: number
  receivedAmount?: number
}) => {
  const result = drillChannel({
    channelPartyId: row.channelPartyId,
    contracts: signedContracts.value,
    receipts: receipts.value,
    month: mode.value === 'week' ? rangeOf.value[0].slice(0, 7) : month.value,
    channelOfOpportunity
  })
  drillRef.value?.open({ ...result, title: `${row.channelName || '未指定渠道'}：签约与回款` })
}

/** 下钻里再点一笔：进项目详情 */
const openDrillTarget = (target: { type: 'opportunity' | 'receipt' | 'contract'; id: number }) => {
  if (target.type === 'opportunity') {
    router.push({ path: '/channel/project/detail', query: { id: target.id } })
  }
}

const openLedger = (channelPartyId?: number | null) => {
  if (!canLedger.value) return
  router.push({ path: '/channel/ledger', query: channelPartyId ? { channel: String(channelPartyId) } : {} })
}

const copyReview = async () => {
  const lines = [
    `【复盘 ${mode.value === 'week' ? '本周' : month.value}】`,
    `签约 ${formatWan(cards.value.signed)}；回款 ${formatWan(cards.value.received)}` +
      (canLedger.value ? `；电信还款 ${formatWan(cards.value.repayment)}` : ''),
    ...(canLedger.value ? [`欠款 ${cards.value.debtText}`] : []),
    ...whatGroups.value.map((group) => {
      const names = group.items.length
        ? `（${group.items.map((item) => item.name).join('、')}）`
        : ''
      return `${group.label}：${group.summary}${names}`
    })
  ]
  if (notes.good || notes.bad || notes.next) {
    lines.push(`做得好：${notes.good}`, `问题：${notes.bad}`, `下个月：${notes.next}`)
  }
  try {
    await navigator.clipboard.writeText(lines.join('\n'))
    message.success('已复制')
  } catch {
    message.warning('复制失败，请手动选择')
  }
}

const load = async () => {
  loading.value = true
  await loadNotes()
  await loadChannelContrib()
  try {
    const [start, end] = rangeOf.value
    const [m, p, w, annual, byChannel, stuck, contracts, receiptList, created, lost] =
      await Promise.all([
        mode.value === 'week' ? Promise.resolve(undefined) : MonthlyReviewApi.get(month.value).catch(() => undefined),
        mode.value === 'month' ? MonthlyReviewApi.get(prevMonth.value).catch(() => undefined) : Promise.resolve(undefined),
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
        OpportunityApi.getOpportunityPage({ pageNo: 1, pageSize: 100, createTime: [start, end] }).catch(() => ({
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

<style scoped lang="scss">
.rv-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-bottom: 14px;
}

.rv-title {
  font-size: 18px;
}

.rv-head__hint {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.rv-cards {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 0;
  margin-bottom: 14px;
}

@media (max-width: 1100px) {
  .rv-cards {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

.rv-card.is-drill {
  cursor: pointer;

  &:hover .rv-card__value {
    color: var(--el-color-primary);
  }
}

.drill-num {
  cursor: pointer;
  border-bottom: 1px dashed transparent;

  &:hover {
    color: var(--el-color-primary);
    border-bottom-color: var(--el-color-primary-light-5);
  }
}

/* 五张卡：Apple 指标 chip —— 0.5px 描边、无投影无渐变，数值走等宽字体 */
.rv-card {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
  padding: 12px 14px;
  background: var(--el-fill-color-lighter);
  border: 0.5px solid transparent;
  border-radius: 8px;

  &__label {
    display: block;
    overflow: hidden;
    font-size: 12px;
    color: var(--el-text-color-secondary);
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &__value {
    display: block;
    font-size: 20px;
    font-weight: 500;
    line-height: 1.25;
    color: var(--ap-ink-1, var(--el-text-color-primary));
    font-variant-numeric: tabular-nums;
    white-space: nowrap;

    &.is-success {
      color: var(--ap-emerald, var(--el-color-success));
    }
  }

  /* 涨跌走丝绒胶囊，不用裸色字 */
  &__delta,
  &__hint {
    display: inline-flex;
    gap: 4px;
    align-items: center;
    align-self: flex-start;
    max-width: 100%;
    padding: 0 7px;
    margin-top: 2px;
    overflow: hidden;
    font-size: 11px;
    line-height: 18px;
    color: var(--el-text-color-secondary);
    text-overflow: ellipsis;
    white-space: nowrap;
    background: transparent;
    border: 0.5px solid var(--el-border-color-lighter);
    border-radius: 999px;
  }

  &__delta.is-good,
  &__hint.is-good {
    color: var(--ap-emerald, var(--el-color-success));
    background: var(--ap-emerald-bg, var(--el-color-success-light-9));
    border-color: var(--ap-emerald-bd, var(--el-color-success-light-7));
  }

  &__delta.is-bad,
  &__hint.is-bad {
    color: var(--ap-ruby, var(--el-color-danger));
    background: var(--ap-ruby-bg, var(--el-color-danger-light-9));
    border-color: var(--ap-ruby-bd, var(--el-color-danger-light-7));
  }
}

/* apple 模式：卡底提到白盒/曜石盒，0.5px 细切线，可下钻的只换悬停底色 */
/* apple 模式：五卡并成一条指标带——卡间 0.5px 半截竖切线，两端留 14px 内缩，不再五块各自描边 */
html[data-ui-edition='apple'] .rv-cards {
  gap: 0;
}

html[data-ui-edition='apple'] .rv-card {
  background: transparent;
  border: 0;
  border-radius: 0;
  padding: 4px 18px;
}

html[data-ui-edition='apple'] .rv-card:first-child {
  padding-left: 2px;
}

html[data-ui-edition='apple'] .rv-card + .rv-card {
  border-left: 0.5px solid var(--ap-line-soft);
}

html[data-ui-edition='apple'] .rv-card.is-drill:hover {
  background: var(--ap-bg-hover);
}

/* 老版：还原原来那块浅灰直角卡 */
html[data-ui-edition='classic'] .rv-card {
  gap: 0;
  padding: 12px;
  background: var(--el-fill-color-lighter);
  border-color: transparent;
}

html[data-ui-edition='classic'] .rv-card .rv-card__delta,
html[data-ui-edition='classic'] .rv-card .rv-card__hint {
  display: block;
  padding: 0;
  margin-top: 4px;
  font-size: 12px;
  background: transparent;
  border: 0;
  border-radius: 0;
}

.rv-main {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 300px;
  gap: 12px;
  align-items: stretch;
}

.rv-main__left,
.rv-main__right {
  display: flex;
  flex-direction: column;
}

/* 两栏等高：末张卡撑满剩余高度，页面下半不留空 */
.rv-main__left > .card:last-child,
.rv-main__right > .card:last-child {
  flex: 1;
  margin-bottom: 0;
}

@media (max-width: 1100px) {
  .rv-main {
    grid-template-columns: 1fr;
  }
}

.card {
  padding: 12px;
  margin-bottom: 12px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
}

.card-head {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 8px;

  &__hint {
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }
}

.chan-link {
  color: var(--el-color-primary);
  cursor: pointer;
}

.chan-link.is-plain {
  color: var(--el-text-color-primary);
  cursor: default;
}

.what {
  padding: 7px 0;

  & + & {
    border-top: 1px dashed var(--el-border-color-lighter);
  }

  &__head {
    display: flex;
    gap: 10px;
    font-size: 13px;
    line-height: 1.6;
  }

  &__key {
    flex-shrink: 0;
    width: 42px;
    color: var(--el-text-color-secondary);
  }

  &__sum {
    flex: 1;
  }

  &__empty {
    padding-left: 52px;
    font-size: 13px;
    color: var(--el-text-color-secondary);
  }

  &__item {
    display: flex;
    gap: 10px;
    justify-content: space-between;
    padding: 2px 0 2px 52px;
    font-size: 13px;
    line-height: 1.6;
  }

  &__name {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &__side {
    flex-shrink: 0;
    font-variant-numeric: tabular-nums;
    color: var(--el-text-color-regular);
  }

  &__more {
    margin-left: 52px;
  }
}

.note {
  margin-bottom: 10px;

  &__label {
    display: block;
    margin-bottom: 4px;
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }

  &__tip {
    margin-top: 8px;
    font-size: 12px;
    line-height: 1.5;
    color: var(--el-text-color-secondary);
  }
}

.line {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
  padding: 4px 0;
  font-size: 13px;

  &__side {
    flex-shrink: 0;
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }
}

.muted-line {
  padding: 6px 0;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.is-danger {
  color: var(--el-color-danger);
}

/* E-65：上周 vs 本周 */
.wk-cmp {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 14px;
  margin-bottom: 12px;
  padding: 8px 12px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: var(--el-bg-color);
}

.wk-cmp__title {
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.wk-cmp__item {
  display: inline-flex;
  align-items: baseline;
  gap: 6px;
}

.wk-cmp__value {
  font-size: 13px;
  color: var(--el-text-color-primary);
  font-variant-numeric: tabular-nums;
}

.wk-cmp__pct {
  padding: 0 5px;
  line-height: 17px;
  border-radius: 3px;
  font-variant-numeric: tabular-nums;

  &.is-up {
    color: var(--el-color-success);
    background: var(--el-color-success-light-9);
  }

  &.is-down {
    color: var(--el-color-danger);
    background: var(--el-color-danger-light-9);
  }

  &.is-muted {
    color: var(--el-text-color-placeholder);
  }
}

.wk-cmp__last {
  margin-left: auto;
  color: var(--el-text-color-placeholder);
}
</style>
