import request from '@/config/axios'

/** 按日期回看的重建快照 */
export interface StateAt {
  date: string
  stageCounts: Record<string, number>
  totalCount: number
  contractAmount: number
  note?: string | null
}

export const StateAtApi = {
  get: async (date: string): Promise<StateAt> =>
    await request.get({ url: `/channel/state-at`, params: { date } })
}
