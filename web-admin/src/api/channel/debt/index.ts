import request from '@/config/axios'
import type { PartyProfile } from '@/api/channel/partyprofile'
import type { PartyHealth } from '@/api/channel/partyhealth'

/** 单个项目的三价与两项差额（金额为元，未知为 null） */
export interface DebtProject {
  opportunityId: number
  opportunityName: string
  stage: string
  channelPartyId?: number | null
  channelName?: string | null
  costPrice?: number | null
  /** opportunity 商机填写 / quote 确认报价 */
  costPriceSource?: 'opportunity' | 'quote' | null
  agreedPrice?: number | null
  agreedPriceSource?: 'opportunity' | 'quote' | null
  contractAmount?: number | null
  /** 开发成本差额 = 成本价 − 约定价 */
  costGap?: number | null
  /** 实际收款差额 = 约定价 − 合同价 − 签约时扣的通道费 */
  collectionGap?: number | null
  /** 约定价最强的凭证类型，为空表示没有凭证 */
  agreedEvidenceType?: string | null
  agreedEvidenceDate?: string | null
  /** 欠款起算日（合同签约日或手工登记），账龄与诉讼时效按它算；为空表示未知 */
  debtSinceDate?: string | null
  /** 留存利润 */
  retainedProfit?: number | null
  retainedOrigin?: 'excel' | 'derived' | null
  /** 结算方式：bidding 招投标、cloud 云公司、selection 甄选（经季总） */
  settlementMethod?: SettlementMethod | null
  /** 回款通道（如季总） */
  collectionPartyId?: number | null
  collectionPartyName?: string | null
  /** 签约时扣的通道费 */
  contractFeeAmount?: number | null
  /** 回款时扣的通道费 */
  receiptFeeAmount?: number | null
  /** 渠道主联系人电话（本单可见范围内才会给），逾期行可直接一点拨号 */
  contactPhone?: string | null
  receivedAmount?: number | null
  /** 实际成本合计（第 33 条） */
  actualCost?: number | null
  /** 最终客户已付合计（第 46 条） */
  endCustomerPaid?: number | null
  missing?: string | null
  lockVersion?: number
}

export interface DebtSummary {
  /** 按渠道汇总时有值；0 表示未指定渠道 */
  channelPartyId?: number | null
  channelName?: string | null
  projectCount: number
  costGapAmount: number
  costGapCount: number
  collectionGapAmount: number
  collectionGapCount: number
  owedAmount: number
  repaidAmount: number
  /** 其中现金还款 */
  cashRepaidAmount?: number
  /** 其中项目抵债 */
  offsetRepaidAmount?: number
  /** 今年已还合计（只统计当年 repaid_date） */
  repaidThisYearAmount?: number
  /** 今年已还中的现金 */
  cashRepaidThisYearAmount?: number
  /** 今年已还中的项目抵债 */
  offsetRepaidThisYearAmount?: number
  outstandingAmount: number
  /** 其中已到期、承诺过但还没还的部分（已算在 outstandingAmount 里，单独列出避免被「已还」掩盖） */
  overduePromiseAmount?: number
  /** 上述已到期没还的承诺笔数（含没写金额的） */
  overduePromiseCount?: number
  costGapNegativeAmount: number
  collectionGapNegativeAmount: number
  missingCount: number
  /** 缺价格项目的合同额合计 */
  missingContractAmount?: number
  contractAmount: number
  receivedAmount: number
  unreceivedAmount: number
  /** 项目留存利润合计（不抵扣欠款） */
  retainedProjectAmount?: number
  retainedInAmount?: number
  retainedOutAmount?: number
  /** 留存利润余额 = 项目留存 + 补记 − 支出 */
  retainedBalance?: number
  /** 通道费合计（不计欠款） */
  feeAmount?: number
  contractFeeAmount?: number
  receiptFeeAmount?: number
}

export type SettlementMethod = 'bidding' | 'cloud' | 'selection'

export const SETTLEMENT_OPTIONS: { value: SettlementMethod; label: string }[] = [
  { value: 'bidding', label: '招投标' },
  { value: 'cloud', label: '云公司' },
  { value: 'selection', label: '甄选（经季总）' }
]

export const settlementLabel = (value?: string | null) =>
  SETTLEMENT_OPTIONS.find((item) => item.value === value)?.label ?? ''

/** 留存利润手工记录 */
export interface RetainedEntry {
  id: number
  channelPartyId?: number | null
  channelName?: string | null
  opportunityId?: number | null
  opportunityName?: string | null
  /** in 补记、out 支出 */
  direction: 'in' | 'out'
  amount: number
  occurredDate: string
  purpose?: string | null
  source?: string | null
  creator?: string
}

/** 留存利润台账 */
export interface RetainedLedger {
  projectAmount: number
  inAmount: number
  outAmount: number
  balance: number
  projects: {
    opportunityId: number
    opportunityName: string
    channelPartyId?: number | null
    channelName?: string | null
    costPrice?: number | null
    agreedPrice?: number | null
    amount: number
    /** excel 原表、derived 推算 */
    origin: 'excel' | 'derived'
  }[]
  entries: RetainedEntry[]
}

/** 缺价格的项目（含已标记不计欠款的） */
export interface MissingPrice {
  opportunityId: number
  opportunityName: string
  stage: string
  channelPartyId?: number | null
  channelName?: string | null
  lockVersion: number
  costPrice?: number | null
  agreedPrice?: number | null
  quoteCost?: number | null
  quoteAgreed?: number | null
  contractAmount?: number | null
  missingCost: boolean
  missingAgreed: boolean
  contractAbnormal: boolean
  exempt: boolean
  exemptReason?: string | null
}

/** 回款通道费：季总经手回款收取的费用，单独留存，不计欠款 */
export interface CollectionFee {
  id: number
  opportunityId: number
  opportunityName?: string
  collectionPartyId: number
  collectionPartyName?: string
  /** contract 签约时扣、receipt 回款时扣 */
  deductMode: 'contract' | 'receipt'
  rate?: number | null
  baseAmount?: number | null
  amount: number
  occurredDate: string
  source?: string | null
  remark?: string | null
  creator?: string
  createTime?: number
}

/** 回款通道汇总 */
export interface CollectionChannel {
  collectionPartyId: number
  collectionPartyName: string
  projectCount: number
  contractAmount: number
  receivedAmount: number
  contractFeeAmount: number
  receiptFeeAmount: number
  feeAmount: number
  years: { year: number; amount: number }[]
}

export interface DebtRepayment {
  id: number
  channelPartyId?: number | null
  channelPartyName?: string | null
  amount: number
  repaidDate: string
  /** cash 现金、offset 项目抵债 */
  repayKind?: 'cash' | 'offset' | null
  offsetOpportunityId?: number | null
  offsetOpportunityName?: string | null
  remark?: string | null
  creator?: string
  createTime?: number
}

/** 卡住的项目：赢单未签本方合同 / 已签未收完 */
export interface StuckDeal {
  /** unsigned_contract 赢单未签、signed_not_received 已签未收 */
  type: 'unsigned_contract' | 'signed_not_received'
  opportunityId: number
  opportunityName: string
  stage?: string | null
  channelPartyId?: number | null
  channelName?: string | null
  contractAmount?: number | null
  receivedAmount?: number | null
  unpaidAmount?: number | null
  /** 卡住天数 */
  stuckDays: number
  /** 最近真实进展距今天数 */
  daysSinceProgress: number
  sinceDate?: string | null
  ownerName?: string | null
  /** 已签未收对应的本方合同编号，供一键催办 */
  contractId?: number | null
}

/** 欠款账龄分组 */
export interface DebtAgingBucket {
  /** y2026q3 之类；unknown 表示缺欠款产生日 */
  bucket: string
  label: string
  projectCount: number
  amount: number
  projects: DebtProject[]
}

export type CollectionLogWay = 'call' | 'wechat' | 'visit' | 'letter' | 'email' | 'other'
export type CollectionLogResult =
  | 'promised'
  | 'paid'
  | 'rejected'
  | 'no_answer'
  | 'pushed'
  | 'other'

export const COLLECTION_LOG_WAYS: { value: CollectionLogWay; label: string }[] = [
  { value: 'call', label: '电话' },
  { value: 'wechat', label: '微信' },
  { value: 'visit', label: '拜访' },
  { value: 'letter', label: '函件' },
  { value: 'email', label: '邮件' },
  { value: 'other', label: '其他' }
]

export const COLLECTION_LOG_RESULTS: { value: CollectionLogResult; label: string }[] = [
  { value: 'promised', label: '承诺还款' },
  { value: 'paid', label: '已付款' },
  { value: 'rejected', label: '拒绝' },
  { value: 'no_answer', label: '未接/无回应' },
  { value: 'pushed', label: '推诿' },
  { value: 'other', label: '其他' }
]

export const collectionLogWayLabel = (value?: string | null) =>
  COLLECTION_LOG_WAYS.find((item) => item.value === value)?.label ?? ''
export const collectionLogResultLabel = (value?: string | null) =>
  COLLECTION_LOG_RESULTS.find((item) => item.value === value)?.label ?? ''

/** 催款日志 */
export interface CollectionLog {
  id: number
  channelPartyId?: number | null
  channelName?: string | null
  opportunityId?: number | null
  opportunityName?: string | null
  contactId?: number | null
  contactName?: string | null
  logDate: string
  way: CollectionLogWay
  result: CollectionLogResult
  nextAction?: string | null
  nextDate?: string | null
  content?: string | null
  fileIds?: string | null
  creator?: string
  createTime?: number
}

/** 坏账核销（单独统计，不计入还款） */
export interface DebtWriteoff {
  id: number
  channelPartyId?: number | null
  channelName?: string | null
  opportunityId?: number | null
  opportunityName?: string | null
  amount: number
  reason: string
  approveNote?: string | null
  writeoffDate: string
  fileIds?: string | null
  creator?: string
  createTime?: number
}

/** 催款材料包（聚合，不落库） */
export interface CollectionPack {
  channelPartyId?: number | null
  channelName?: string | null
  asOfDate: string
  owedAmount: number
  repaidAmount: number
  outstandingAmount: number
  costGapAmount: number
  collectionGapAmount: number
  projects: DebtProject[]
  aging: DebtAgingBucket[]
  logs: CollectionLog[]
  repayments: DebtRepayment[]
  talkingPoints: string[]
  textVersion: string
}

/** 接单影响预估结果 */
export interface DebtSimulate {
  costGap?: number | null
  collectionGap?: number | null
  projectGap: number
  currentDebt: number
  afterDebt: number
  avgPriceCutRate?: number | null
  avgCollectionDays?: number | null
  suggestedContractAmount?: number | null
  warnings: string[]
}

/** 回款预测 */
export interface DebtForecast {
  months: number
  buckets: {
    month: string
    planAmount: number
    promiseAmount: number
    totalAmount: number
    weightedAmount: number
  }[]
  planTotal: number
  promiseTotal: number
  weightedTotal: number
  /** 本月之前就已到期、仍未收清的应收笔数（已算进最近一个月的计划回款） */
  overduePlanCount?: number | null
  /** 承诺日已过、仍未兑现的承诺笔数（已算进最近一个月的承诺回款） */
  overduePromiseCount?: number | null
  topRisks: {
    source: string
    opportunityId?: number | null
    opportunityName?: string | null
    channelName?: string | null
    amount: number
    dueDate?: string | null
    reason: string
  }[]
}

/** 电信欠款页一次取齐的全部数据（服务端只算一遍项目欠款明细） */
export interface DebtOverview {
  total: DebtSummary
  summary: DebtSummary
  channels: DebtSummary[]
  projects: DebtProject[]
  repayments: DebtRepayment[]
  collectionChannels: CollectionChannel[]
  fees: CollectionFee[]
  stuckDeals: StuckDeal[]
  aging: DebtAgingBucket[]
  collectionLogs: CollectionLog[]
  writeoffs: DebtWriteoff[]
  forecast: DebtForecast
  profile?: PartyProfile | null
  health?: PartyHealth | null
}

export const DebtApi = {
  overview: async (channelPartyId?: number): Promise<DebtOverview> =>
    await request.get({ url: `/channel/debt/overview`, params: { channelPartyId } }),
  summary: async (channelPartyId?: number): Promise<DebtSummary> =>
    await request.get({ url: `/channel/debt/summary`, params: { channelPartyId } }),
  byChannel: async (): Promise<DebtSummary[]> =>
    await request.get({ url: `/channel/debt/by-channel` }),
  projects: async (channelPartyId?: number): Promise<DebtProject[]> =>
    await request.get({ url: `/channel/debt/projects`, params: { channelPartyId } }),
  repayments: async (): Promise<DebtRepayment[]> =>
    await request.get({ url: `/channel/debt/repayment/list` }),
  createRepayment: async (data: {
    amount: number | string
    repaidDate?: string
    remark?: string
    channelPartyId?: number
    repayKind?: 'cash' | 'offset'
    offsetOpportunityId?: number
    requestKey?: string
  }) => await request.post({ url: `/channel/debt/repayment/create`, data }),
  deleteRepayment: async (id: number) =>
    await request.delete({ url: `/channel/debt/repayment/delete?id=` + id }),
  fees: async (params?: {
    opportunityId?: number
    collectionPartyId?: number
  }): Promise<CollectionFee[]> => await request.get({ url: `/channel/debt/fee/list`, params }),
  createFee: async (data: {
    opportunityId: number
    collectionPartyId?: number
    deductMode: 'contract' | 'receipt'
    rate?: number | string | null
    baseAmount?: number | string | null
    amount?: number | string | null
    occurredDate?: string
    source?: string
    remark?: string
    requestKey?: string
  }) => await request.post({ url: `/channel/debt/fee/create`, data }),
  deleteFee: async (id: number) =>
    await request.delete({ url: `/channel/debt/fee/delete?id=` + id }),
  missingPrices: async (channelPartyId?: number): Promise<MissingPrice[]> =>
    await request.get({ url: `/channel/debt/missing-prices`, params: { channelPartyId } }),
  updatePricesBatch: async (
    items: {
      id: number
      lockVersion: number
      costPrice: number | null
      agreedPrice: number | null
    }[]
  ): Promise<{ opportunityId: number; success: boolean; error?: string }[]> =>
    await request.put({ url: `/channel/debt/prices-batch`, data: { items } }),
  setExempt: async (data: { opportunityId: number; exempt: boolean; reason?: string }) =>
    await request.put({ url: `/channel/debt/exempt`, data }),
  retained: async (channelPartyId?: number): Promise<RetainedLedger> =>
    await request.get({ url: `/channel/debt/retained`, params: { channelPartyId } }),
  createRetained: async (data: {
    direction: 'in' | 'out'
    channelPartyId?: number
    opportunityId?: number
    amount: number
    purpose?: string
    occurredDate?: string
    source?: string
    requestKey?: string
  }) => await request.post({ url: `/channel/debt/retained/create`, data }),
  deleteRetained: async (id: number) =>
    await request.delete({ url: `/channel/debt/retained/delete?id=` + id }),
  collectionChannels: async (): Promise<CollectionChannel[]> =>
    await request.get({ url: `/channel/debt/collection-channels` }),
  // ============================== 阶段六：收款闭环 ==============================
  stuckDeals: async (channelPartyId?: number): Promise<StuckDeal[]> =>
    await request.get({ url: `/channel/debt/stuck-deals`, params: { channelPartyId } }),
  aging: async (channelPartyId?: number): Promise<DebtAgingBucket[]> =>
    await request.get({ url: `/channel/debt/aging`, params: { channelPartyId } }),
  collectionLogs: async (params?: {
    channelPartyId?: number
    opportunityId?: number
    limit?: number
  }): Promise<CollectionLog[]> =>
    await request.get({ url: `/channel/debt/collection-log/list`, params }),
  createCollectionLog: async (data: {
    channelPartyId?: number
    opportunityId?: number
    contactId?: number
    logDate: string
    way: CollectionLogWay
    result: CollectionLogResult
    nextAction?: string
    nextDate?: string
    content?: string
    fileIds?: string
    requestKey?: string
  }) => await request.post({ url: `/channel/debt/collection-log/create`, data }),
  deleteCollectionLog: async (id: number) =>
    await request.delete({ url: `/channel/debt/collection-log/delete?id=` + id }),
  writeoffs: async (): Promise<DebtWriteoff[]> =>
    await request.get({ url: `/channel/debt/writeoff/list` }),
  createWriteoff: async (data: {
    channelPartyId?: number
    opportunityId?: number
    amount: number | string
    reason: string
    approveNote?: string
    writeoffDate?: string
    fileIds?: string
    requestKey?: string
  }) => await request.post({ url: `/channel/debt/writeoff/create`, data }),
  deleteWriteoff: async (id: number) =>
    await request.delete({ url: `/channel/debt/writeoff/delete?id=` + id }),
  collectionPack: async (channelPartyId?: number): Promise<CollectionPack> =>
    await request.get({ url: `/channel/debt/collection-pack`, params: { channelPartyId } }),
  simulate: async (data: {
    channelPartyId?: number
    opportunityId?: number
    costPrice?: number | null
    agreedPrice?: number | null
    expectedContractAmount?: number | null
  }): Promise<DebtSimulate> => await request.post({ url: `/channel/debt/simulate`, data }),
  forecast: async (params?: { months?: number; channelPartyId?: number }): Promise<DebtForecast> =>
    await request.get({ url: `/channel/debt/forecast`, params })
}
