import request from '@/config/axios'

/** 经营看板汇总 */
export interface DashboardRisk {
  kind: string
  /** 渠道级待办（还款承诺、诉讼时效）为空 */
  opportunityId?: number | null
  /** 渠道级待办的渠道 */
  channelPartyId?: number | null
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
  /** 老板问题 1、2：按负责人筛选时为空 */
  wonNotSignedCount?: number | null
  wonNotSignedAmount?: number | null
  signedNotReceivedCount?: number | null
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
