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
  /** 实际收款差额 = 约定价 − 合同价 */
  collectionGap?: number | null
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
  contractAmount: number
  receivedAmount: number
  unreceivedAmount: number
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
    await request.delete({ url: `/channel/debt/repayment/delete?id=` + id })
}
