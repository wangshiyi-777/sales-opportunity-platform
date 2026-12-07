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
  /** 风险对象类型（如 acceptance 里程碑）与编号，供「更新进度」精确定位 */
  targetType?: string | null
  targetId?: number | null
  /** 收款类待办对应的本方合同编号，供「一键催办」直接带出 */
  contractId?: number | null
  /** 收款类待办的金额（元）：逾期=该期还差多少，开票未收=发票净额，验收未开票=待开票额 */
  amount?: number | string | null
  /** 这单上次有人动（跟进/改状态/收付款）是几天前；越久没动越该先打这个电话 */
  daysSinceProgress?: number | null
  /** 最近一次跟进的方式（如「上次电话」）；没跟进过为空 */
  lastTouchSummary?: string | null
  /** 静默指纹：行尾「顺延 / 完成」原样回传给 /channel/task/snooze */
  fingerprint?: string | null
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
  /** 四期：被折叠的「60 天以上静态缺漏」条数 */
  staleRiskCount?: number
  /** 被权限挡掉的待办条数：说清「不是没有，是没权限看」，只给数量不给名字与金额 */
  hidden?: { channelTaskCount?: number | null; receivableTaskCount?: number | null }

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
  /** 交付中：按验收付款、项目还没验收的应收金额 */
  deliveringAmount?: number
  /** 研发：交付中的定开项目数 */
  deliveringProjectCount?: number
  /** 研发：本周提交数 */
  weekCommitCount?: number
  /** 研发：未处理的 blocker 问题数 */
  openBlockerCount?: number
  unplannedAmount: number
  invoicedAmount: number
  uninvoicedAmount: number
  invoicedUnreceivedAmount: number
  stages: DashboardStage[]
  riskCounts: Record<string, number>
  risks: DashboardRisk[]
  channels: DashboardChannel[]
}

/** E-23：近 7 天变化（新签约 / 新到账 / 新逾期 / 新丢单） */
export interface DashboardChangeBrief {
  from?: string
  to?: string
  items: {
    kind: string
    label: string
    count: number
    amount?: number | null
    route?: string
    rows: { opportunityId?: number | null; title?: string; sub?: string; amount?: number | null; date?: string }[]
  }[]
}

export const DashboardApi = {
  // 查询经营看板汇总
  getSummary: async (params?: { ownerUserId?: number }): Promise<DashboardSummary> => {
    return await request.get({ url: `/channel/dashboard/summary`, params })
  },
  getChanges: async (): Promise<DashboardChangeBrief> =>
    await request.get({ url: `/channel/dashboard/changes` })
}
