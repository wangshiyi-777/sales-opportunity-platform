import request from '@/config/axios'

/** 渠道业务通用请求体：状态操作 */
export interface ChannelStatusRequest {
  settleMode?: 'contract_adjust' | 'agreed_price_delta' | 'free_gift'
  settledAmount?: number
  shiftSchedule?: boolean
  id: number
  lockVersion: number
  status: string
  reason?: string
  confirmationEvidence?: string
  confirmedContactId?: number
  signedDate?: string
  attachmentFileIds?: string
  feedbackDueTime?: string
}

/** 渠道业务通用请求体：编号 + 并发版本 */
export interface ChannelIdVersionRequest {
  id: number
  lockVersion: number
}

/** 可解析名称的业务对象类型 */
export type ChannelNameType =
  | 'party'
  | 'opportunity'
  | 'contract'
  | 'project'
  | 'solution'
  | 'quote'
  | 'acceptance'
  | 'change'
  | 'receipt'
  | 'receivable-plan'

/** 金额口径汇总（看板/商机概览/移动端统一口径，后端计算） */
export interface ChannelAmountSummary {
  upstreamContractAmount: number
  ownContractAmount: number
  pendingOwnContractCount: number
  pendingOwnContractAmount: number
  receivableAmount: number
  receivedAmount: number
  deductedAmount?: number

  unpaidAmount: number
  overdueAmount: number
  unplannedAmount: number
  invoicedAmount: number
  uninvoicedAmount: number
  invoicedUnreceivedAmount: number
}

export const ChannelCommonApi = {
  /** 按编号批量获取名称（受数据权限约束），单次最多 200 个 */
  getNames: async (type: ChannelNameType, ids: number[]): Promise<Record<string, string>> => {
    return await request.get({ url: `/channel/common/names`, params: { type, ids: ids.join(',') } })
  }
}
