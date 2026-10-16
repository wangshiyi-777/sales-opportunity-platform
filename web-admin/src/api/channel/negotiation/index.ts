import request from '@/config/axios'

/** 谈判陪练开场 */
export interface NegotiationStart {
  channelPartyId?: number | null
  channelName?: string | null
  persona: string
  openingLine: string
  tips: string[]
  avgPriceCut?: number | null
  currentDebt?: number | null
  promiseFulfillRate?: number | null
  avgCollectionDays?: number | null
}

/** 谈判陪练策略提示 */
export interface NegotiationReply {
  strategy: string
  hint: string
  tips: string[]
}

export const NegotiationApi = {
  start: async (channelPartyId: number): Promise<NegotiationStart> =>
    await request.post({ url: `/channel/negotiation-roleplay/start`, params: { channelPartyId } }),
  reply: async (data: { channelPartyId?: number; message: string }): Promise<NegotiationReply> =>
    await request.post({ url: `/channel/negotiation-roleplay/reply`, data })
}
