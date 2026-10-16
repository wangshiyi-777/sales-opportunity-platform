import request from '@/config/axios'

/**
 * 中标公告（第 47 条）。
 * 说明：服务器默认不允许访问外网，未实现自动检索，仅支持手工登记。
 */
export interface BidNotice {
  id: number
  opportunityId?: number | null
  opportunityName?: string | null
  title: string
  url?: string | null
  source?: string | null
  foundDate: string
  remark?: string | null
  creator?: string
  createTime?: string
}

export const BidNoticeApi = {
  list: async (): Promise<BidNotice[]> => await request.get({ url: `/channel/bid-notice/list` }),
  create: async (data: {
    opportunityId?: number
    title: string
    url?: string
    source?: string
    foundDate?: string
    remark?: string
  }) => await request.post({ url: `/channel/bid-notice/create`, data })
}
