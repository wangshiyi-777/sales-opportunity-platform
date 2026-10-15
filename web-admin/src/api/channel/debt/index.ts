import request from '@/config/axios'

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
  receivedAmount?: number | null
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
  outstandingAmount: number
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
  remark?: string | null
  creator?: string
  createTime?: number
}

export const DebtApi = {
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
    await request.get({ url: `/channel/debt/collection-channels` })
}
