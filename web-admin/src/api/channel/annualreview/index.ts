import request from '@/config/axios'

/** 年度合作复盘报告 */
export interface AnnualReview {
  year: number
  channelPartyId?: number | null
  channelName?: string | null
  projectCount: number
  contractAmount: number
  receivedAmount: number
  outstandingAmount: number
  avgPriceCut?: number | null
  promiseFulfillRate?: number | null
  promiseFulfilled: number
  promiseTotal: number
  ruleBreachCount: number
  reportText: string
}

export const AnnualReviewApi = {
  report: async (params: { year: number; channelPartyId?: number }): Promise<AnnualReview> =>
    await request.get({ url: `/channel/annual-review/report`, params })
}
