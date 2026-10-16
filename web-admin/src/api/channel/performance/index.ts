import request from '@/config/axios'

/** 提成规则 */
export interface CommissionRule {
  id?: number
  userId?: number | null
  userName?: string | null
  rate: number | string
  base: 'receipt' | 'contract'
  remark?: string | null
}

/** 个人业绩 */
export interface PerformanceSummary {
  userId: number
  userName?: string | null
  receiptAmount: number
  contractAmount: number
  rate?: number | null
  base?: 'receipt' | 'contract' | null
  commissionBase?: number | null
  commissionAmount?: number | null
}

export const CommissionBaseLabel: Record<string, string> = {
  receipt: '回款额',
  contract: '合同额'
}

export const PerformanceApi = {
  summary: async (params?: { userId?: number; year?: number }): Promise<PerformanceSummary[]> =>
    await request.get({ url: `/channel/performance/summary`, params })
}

export const CommissionRuleApi = {
  list: async (): Promise<CommissionRule[]> =>
    await request.get({ url: `/channel/commission-rule/list` }),
  create: async (data: CommissionRule) =>
    await request.post({ url: `/channel/commission-rule/create`, data }),
  update: async (data: CommissionRule) =>
    await request.put({ url: `/channel/commission-rule/update`, data }),
  remove: async (id: number) =>
    await request.delete({ url: `/channel/commission-rule/delete?id=` + id })
}
