import request from '@/config/axios'

/** 渠道画像 */
export interface PartyProfile {
  channelPartyId?: number | null
  channelName?: string | null
  statDate: string
  months: number
  projectCount: number
  contractAmount: number
  /** 平均压价幅度 =（成本价−合同价）÷成本价 */
  avgPriceCut?: number | null
  avgCollectionDays?: number | null
  currentDebt: number
  promiseFulfillRate?: number | null
  /** 兑现率的样本量（已到期或已结案的承诺笔数） */
  promiseSampleCount?: number | null
  lastRepaymentDate?: string | null
}

export const PartyProfileApi = {
  get: async (channelPartyId: number): Promise<PartyProfile> =>
    await request.get({ url: `/channel/party-profile/get`, params: { channelPartyId } }),
  list: async (): Promise<PartyProfile[]> =>
    await request.get({ url: `/channel/party-profile/list` })
}
