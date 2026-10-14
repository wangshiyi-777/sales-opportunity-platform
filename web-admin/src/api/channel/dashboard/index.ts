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
  /** 为空表示未指定渠道（直客） */
  channelPartyId?: number | null
  channelName?: string
  upstreamContractAmount: number
  ownContractAmount: number
  receivableAmount: number
  receivedAmount: number
  unpaidAmount: number
}

export interface DashboardStage {
  stage: string
  count: number
  budgetAmount: number
}

export interface DashboardSummary {
  opportunityCount: number
  activeOpportunityCount: number
  upstreamContractAmount: number
  ownContractAmount: number
  pendingOwnContractCount: number
  pendingOwnContractAmount: number
  receivableAmount: number
  receivedAmount: number
  unpaidAmount: number
  overdueAmount: number
  unplannedAmount: number
  invoicedAmount: number
  uninvoicedAmount: number
  invoicedUnreceivedAmount: number
  stages: DashboardStage[]
  riskCounts: Record<string, number>
  risks: DashboardRisk[]
  channels: DashboardChannel[]
}

export const DashboardApi = {
  // 查询经营看板汇总
  getSummary: async (params?: { ownerUserId?: number }): Promise<DashboardSummary> => {
    return await request.get({ url: `/channel/dashboard/summary`, params })
  }
}
