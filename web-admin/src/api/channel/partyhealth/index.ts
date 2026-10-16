import request from '@/config/axios'

/** 渠道健康度 */
export interface PartyHealth {
  channelPartyId?: number | null
  channelName?: string | null
  statDate: string
  score: number
  level: 'excellent' | 'good' | 'fair' | 'warning'
  warn?: boolean
  trend?: number | null
  prevScore?: number | null
  prevStatDate?: string | null
  avgPriceCut?: number | null
  currentDebt?: number | null
  promiseFulfillRate?: number | null
  avgCollectionDays?: number | null
  contractAmount?: number | null
  detail?: string | null
}

export const PARTY_HEALTH_LEVELS: {
  value: PartyHealth['level']
  label: string
  type: 'success' | 'primary' | 'warning' | 'danger'
}[] = [
  { value: 'excellent', label: '优秀', type: 'success' },
  { value: 'good', label: '良好', type: 'primary' },
  { value: 'fair', label: '一般', type: 'warning' },
  { value: 'warning', label: '预警', type: 'danger' }
]

export const partyHealthLevel = (level?: string) =>
  PARTY_HEALTH_LEVELS.find((item) => item.value === level) ?? {
    value: 'warning',
    label: level ?? '-',
    type: 'danger' as const
  }

export const PartyHealthApi = {
  get: async (channelPartyId: number): Promise<PartyHealth> =>
    await request.get({ url: `/channel/party-health/get`, params: { channelPartyId } }),
  list: async (): Promise<PartyHealth[]> => await request.get({ url: `/channel/party-health/list` })
}
