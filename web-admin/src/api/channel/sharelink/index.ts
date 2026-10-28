import request from '@/config/axios'

export interface ShareLink {
  id: number
  opportunityId: number
  opportunityName?: string | null
  token: string
  url: string
  /** 毫秒时间戳（后端 LocalDateTime 用时间戳序列化） */
  expiresTime?: number | null
  watermark?: string | null
  viewCount: number
  lastViewTime?: string | null
  status: 'active' | 'revoked'
  creator?: string
  createTime?: string | null
}

export interface ShareLinkView {
  opportunityId: number
  opportunityName?: string | null
  opportunityCode?: string | null
  stage?: string | null
  agreedPrice?: number | null
  watermark?: string | null
  viewCount: number
  /** 毫秒时间戳（后端 LocalDateTime 用时间戳序列化） */
  expiresTime?: number | null
}

export const ShareLinkApi = {
  create: async (data: {
    opportunityId: number
    /** 毫秒时间戳（后端 LocalDateTime 用时间戳序列化） */
    expiresTime?: number | null
    watermark?: string
    requestKey?: string
  }): Promise<ShareLink> => await request.post({ url: `/channel/share-link/create`, data }),
  list: async (opportunityId?: number): Promise<ShareLink[]> =>
    await request.get({ url: `/channel/share-link/list`, params: { opportunityId } }),
  revoke: async (id: number) => await request.put({ url: `/channel/share-link/revoke?id=` + id }),
  view: async (token: string): Promise<ShareLinkView> =>
    await request.get({ url: `/channel/share-link/view`, params: { token } })
}
