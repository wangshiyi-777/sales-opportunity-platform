import request from '@/config/axios'

/** 渠道与客户一行 */
export interface PartyOverview {
  partyId: number
  name: string
  form?: string | null
  aliasCount?: number
  projectCount?: number
  wonCount?: number
  lostCount?: number
  contractAmount?: number | string | null
  received?: number | string | null
  owed?: number | string | null
  promiseFulfillRate?: number | string | null
  /** 兑现率的样本量（已到期或已结案的承诺笔数）；为 0 或空时比率没有意义 */
  promiseSampleCount?: number | null
  lastContactDate?: string | null
  /** E-54：最近一次已签本方合同的签署日（「最近一次成交」） */
  lastWonDate?: string | null
  mainContactName?: string | null
  mainContactPhone?: string | null
}

export interface PartyAlias {
  id: number
  alias: string
  canonicalName?: string | null
}

export interface PartyOpportunity {
  opportunityId: number
  name: string
  stage?: string | null
  contractAmount?: number | string | null
  owed?: number | string | null
}

/** 渠道与客户（渠道/客户/回款通道/全部）+ 别名 + 参与的商机 */
export const PartyOverviewApi = {
  overview: async (type?: string): Promise<PartyOverview[]> =>
    await request.get({ url: '/channel/party/overview', params: { type } }),
  opportunities: async (partyId: number): Promise<PartyOpportunity[]> =>
    await request.get({ url: '/channel/party/opportunities', params: { partyId } }),
  aliasList: async (partyId: number): Promise<PartyAlias[]> =>
    await request.get({ url: '/channel/party/alias/list', params: { partyId } }),
  aliasDelete: async (id: number): Promise<boolean> =>
    await request.delete({ url: '/channel/party/alias/delete', params: { id } })
}
