import request from '@/config/axios'

/** 客户预算节奏：某月的签约与最终客户付款 */
export interface BudgetRhythmBucket {
  /** 月份 1-12 */
  month: number
  signCount: number
  signAmount: number
  paymentCount: number
  paymentAmount: number
}

export const BudgetRhythmApi = {
  rhythm: async (params?: {
    partyId?: number
    customerName?: string
  }): Promise<BudgetRhythmBucket[]> => await request.get({ url: `/channel/budget-rhythm`, params })
}
