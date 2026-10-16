import request from '@/config/axios'

/** 年终总结 */
export interface YearSummary {
  year: number
  contractCount: number
  contractAmount: number
  receivedAmount: number
  newChannelCount: number
  recoveredDebtAmount: number
  unsignedCount: number
  signedNotReceivedCount: number
  outstandingAmount: number
  reportText: string
}

export const YearSummaryApi = {
  get: async (year: number): Promise<YearSummary> =>
    await request.get({ url: `/channel/year-summary/get`, params: { year } })
}
