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
  /** 本周新签本方合同金额（按签约日归周）；老快照可能缺省，缺省时回退累计合同额 */
  weekSignAmount?: number | null
  outstandingDelta?: number | null
  unreceivedDelta?: number | null
  riskSummary?: string | null
  reportText?: string | null
}

export const KpiApi = {
  weekly: async (): Promise<ChannelWeeklyReport> =>
    await request.get({ url: `/channel/kpi/weekly` }),
  history: async (limit = 12): Promise<ChannelWeeklyReport[]> =>
    await request.get({ url: `/channel/kpi/history`, params: { limit } }),
  /** E-78：复盘「渠道贡献前五」——本月与上月各渠道到账 */
  channelContrib: async (month: string): Promise<ChannelContributionRow[]> =>
    await request.get({ url: `/channel/kpi/channel-contrib`, params: { month } })
}

export interface ChannelContributionRow {
  channelPartyId?: number | null
  channelName?: string | null
  /** 本月到账 */
  amount: number
  /** 上月到账 */
  lastAmount?: number | null
}
