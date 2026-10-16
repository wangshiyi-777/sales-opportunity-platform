import request from '@/config/axios'

/** 每日一句话简报（第 26 条） */
export interface DailyBrief {
  id?: number
  briefDate: string
  content: string
  createTime?: string
}

export const DailyBriefApi = {
  today: async (): Promise<DailyBrief> => await request.get({ url: `/channel/daily-brief/today` }),
  list: async (limit = 30): Promise<DailyBrief[]> =>
    await request.get({ url: `/channel/daily-brief/list`, params: { limit } })
}
