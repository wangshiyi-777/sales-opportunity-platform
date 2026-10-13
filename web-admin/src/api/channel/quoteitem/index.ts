import request from '@/config/axios'

/** 分层报价明细快照信息 */
export interface QuoteItem {
  id?: number
  quoteVersionId?: number
  solutionItemId?: number | null
  itemNo?: number
  name?: string
  description?: string | null
  ourCostAmount?: number | null
  channelSettlementAmount?: number | null
  channelExternalAmount?: number | null
  createTime?: string
}

// 分层报价明细快照 API
export const QuoteItemApi = {
  // 查询分层报价明细快照分页
  getQuoteItemPage: async (params: any) => {
    return await request.get({ url: `/channel/quote-item/page`, params })
  },

  // 查询分层报价明细快照详情
  getQuoteItem: async (id: number) => {
    return await request.get({ url: `/channel/quote-item/get?id=` + id })
  },

  // 导出分层报价明细快照 Excel
  exportQuoteItem: async (params) => {
    return await request.download({ url: `/channel/quote-item/export-excel`, params })
  }
}
