import request from '@/config/axios'

/** 合作底线规则 */
export interface PartyRule {
  id?: number
  channelPartyId?: number | null
  channelName?: string | null
  ruleType: PartyRuleType
  ruleLabel?: string
  threshold: number | string
  enabled?: boolean
  remark?: string | null
}

export type PartyRuleType =
  | 'agreed_cost_floor'
  | 'contract_agreed_floor'
  | 'party_debt_cap'
  | 'project_gap_cap'

export const PARTY_RULE_TYPES: {
  value: PartyRuleType
  label: string
  /** ratio 比率为小数，amount 金额为元 */
  unit: 'ratio' | 'amount'
  hint: string
}[] = [
  {
    value: 'agreed_cost_floor',
    label: '约定价/成本价下限',
    unit: 'ratio',
    hint: '如 0.8 表示约定价不低于成本价的 80%'
  },
  {
    value: 'contract_agreed_floor',
    label: '合同价/约定价下限',
    unit: 'ratio',
    hint: '如 0.94 表示合同价不低于约定价的 94%'
  },
  {
    value: 'party_debt_cap',
    label: '单渠道欠款上限',
    unit: 'amount',
    hint: '接单后该渠道欠款超过此金额时提示（元）'
  },
  {
    value: 'project_gap_cap',
    label: '单项目差额上限',
    unit: 'amount',
    hint: '单项目差额超过此金额时提示（元）'
  }
]

export const partyRuleLabel = (type?: string) =>
  PARTY_RULE_TYPES.find((item) => item.value === type)?.label ?? type ?? ''

export const PartyRuleApi = {
  list: async (channelPartyId?: number): Promise<PartyRule[]> =>
    await request.get({ url: `/channel/party-rule/list`, params: { channelPartyId } }),
  create: async (data: PartyRule) =>
    await request.post({ url: `/channel/party-rule/create`, data }),
  update: async (data: PartyRule) => await request.put({ url: `/channel/party-rule/update`, data }),
  remove: async (id: number) => await request.delete({ url: `/channel/party-rule/delete?id=` + id })
}
