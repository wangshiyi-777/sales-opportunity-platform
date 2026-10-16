import request from '@/config/axios'

/** 月度复盘（第 41 条） */
export interface MonthlyReview {
  month: string
  signedCount: number
  signedAmount: number
  receivedAmount: number
  repaymentAmount: number
  debtCurrent: number
  debtChange?: number | null
  risks: string[]
  content: string
  saved: boolean
  createTime?: string
}

export const MonthlyReviewApi = {
  get: async (month: string): Promise<MonthlyReview> =>
    await request.get({ url: `/channel/monthly-review/get`, params: { month } }),
  generate: async (month: string): Promise<MonthlyReview> =>
    await request.post({ url: `/channel/monthly-review/generate`, params: { month } })
}
