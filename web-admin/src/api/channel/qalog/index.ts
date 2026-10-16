import request from '@/config/axios'

export interface QaLog {
  id?: number
  question: string
  answer?: string | null
  snapshot?: string | null
  asker?: string | null
  askedTime?: string | null
}

export const QaLogApi = {
  list: async (params?: { keyword?: string; limit?: number }): Promise<QaLog[]> =>
    await request.get({ url: `/channel/qa-log/list`, params }),
  create: async (data: QaLog) => await request.post({ url: `/channel/qa-log/create`, data })
}
