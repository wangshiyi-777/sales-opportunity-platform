import request from '@/config/axios'
import type { ChannelStatusRequest } from '../common'

/** 分层报价明细请求 */
export interface QuoteItemRequest {
  solutionItemId?: number | null
  name: string
  description?: string | null
  ourCostAmount?: number | string | null
  channelSettlementAmount?: number | string | null
  channelExternalAmount?: number | string | null
}

/** 分层报价版本信息 */
export interface QuoteVersion {
  id?: number
  lockVersion?: number
  opportunityId?: number
  solutionVersionId?: number
  channelPartyId?: number | null
  versionNo?: number
  status?: string
  ourCostAmount?: number | string | null
  channelSettlementAmount?: number | string | null
  channelExternalAmount?: number | string | null
  currency?: string
  validUntil?: string | null
  sentTime?: string | null
  feedbackDueTime?: string | null
  confirmedBy?: number | null
  confirmedContactId?: number | null
  confirmedTime?: string | null
  confirmationEvidence?: string | null
  attachmentFileIds?: string | null
  remark?: string | null
  createTime?: string
}

/** 分层报价版本草稿请求 */
export interface QuoteDraftRequest {
  id?: number
  lockVersion?: number
  opportunityId: number
  solutionVersionId: number
  channelPartyId?: number | null
  validUntil?: string | null
  attachmentFileIds?: string | null
  remark?: string | null
  items: QuoteItemRequest[]
}

// 分层报价版本 API
export const QuoteVersionApi = {
  // 查询分层报价版本分页
  getQuoteVersionPage: async (params: any) => {
    return await request.get({ url: `/channel/quote-version/page`, params })
  },

  // 查询分层报价版本详情
  getQuoteVersion: async (id: number) => {
    return await request.get<QuoteVersion>({ url: `/channel/quote-version/get?id=` + id })
  },

  // 保存分层报价版本草稿
  saveQuoteDraft: async (data: QuoteDraftRequest) => {
    return await request.post({ url: `/channel/quote-version/save-draft`, data })
  },

  // 分层报价版本状态迁移
  changeQuoteStatus: async (data: ChannelStatusRequest) => {
    return await request.post({ url: `/channel/quote-version/change-status`, data })
  },

  // 导出分层报价版本 Excel
  exportQuoteVersion: async (params) => {
    return await request.download({ url: `/channel/quote-version/export-excel`, params })
  }
}
