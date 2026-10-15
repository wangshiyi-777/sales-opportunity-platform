import request from '@/config/axios'

/** 单个项目的三价与两项差额（金额为元，未知为 null） */
export interface DebtProject {
  opportunityId: number
  opportunityName: string
  stage: string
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
  summary: async (): Promise<DebtSummary> => await request.get({ url: `/channel/debt/summary` }),
  projects: async (): Promise<DebtProject[]> =>
    await request.get({ url: `/channel/debt/projects` }),
  repayments: async (): Promise<DebtRepayment[]> =>
    await request.get({ url: `/channel/debt/repayment/list` }),
  createRepayment: async (data: {
    amount: number | string
    repaidDate?: string
    remark?: string
    requestKey?: string
  }) => await request.post({ url: `/channel/debt/repayment/create`, data }),
  deleteRepayment: async (id: number) =>
    await request.delete({ url: `/channel/debt/repayment/delete?id=` + id })
}
