import request from '@/config/axios'

/** 老板周报 */
export interface ChannelWeeklyReport {
  statWeek: string
  contractAmount: number
  receivedAmount: number
  unreceivedAmount: number
  outstandingAmount: number
  unsignedCount: number
  signedNotReceivedCount: number
  weekReceiptAmount: number
  weekRepaymentAmount: number
  weekNewContractCount: number
  outstandingDelta?: number | null
  unreceivedDelta?: number | null
  riskSummary?: string | null
  reportText?: string | null
}

export const KpiApi = {
  weekly: async (): Promise<ChannelWeeklyReport> =>
    await request.get({ url: `/channel/kpi/weekly` }),
  history: async (limit = 12): Promise<ChannelWeeklyReport[]> =>
    await request.get({ url: `/channel/kpi/history`, params: { limit } })
}
