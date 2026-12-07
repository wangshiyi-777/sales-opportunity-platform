import request from '@/config/axios'

/** 渠道历史合作体质（选渠道 / 看渠道项目时那一行客观事实） */
export interface PartyCooperationBody {
  channelPartyId?: number | null
  channelName?: string | null
  /** 合作过的单数（有已签本方合同的商机数） */
  dealCount?: number | null
  /** 赢单后平均几天补签本方合同；样本不足或没数据时为空 */
  avgSignDelayDays?: number | null
  /** 开票后平均几天回款；样本不足时为空 */
  avgCollectDays?: number | null
  promiseFulfillRate?: number | null
  /** 只有欠款权限才返回 */
  currentDebt?: number | null
  signSampleCount?: number | null
  collectSampleCount?: number | null
}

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
    await request.get({ url: `/channel/party-profile/list` }),
  /** 渠道历史合作体质：合作几单 / 几天补签 / 几天回款（欠款额仅欠款权限返回） */
  cooperationBody: async (channelPartyId: number): Promise<PartyCooperationBody> =>
    await request.get({
      url: `/channel/party-profile/cooperation-body`,
      params: { channelPartyId }
    })
}