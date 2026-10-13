import request from '@/config/axios'

/** 经营看板汇总 */
export interface DashboardRisk {
  kind: string
  opportunityId: number
  opportunityName?: string
  ownerUserId?: number
  title: string
  dueTime?: number
}

export interface DashboardChannel {
  channelPartyId: number
  channelName?: string
  ownContractAmount: number
  receivableAmount: number
  receivedAmount: number
}

export interface DashboardSummary {
  opportunityCount: number
  activeOpportunityCount: number
  ownContractAmount: number
  receivableAmount: number
  receivedAmount: number
  overdueAmount: number
  riskCounts: Record<string, number>
  risks: DashboardRisk[]
  channels: DashboardChannel[]
}

export const DashboardApi = {
  // 查询经营看板汇总
  getSummary: async (): Promise<DashboardSummary> => {
    return await request.get({ url: `/channel/dashboard/summary` })
  }
}
