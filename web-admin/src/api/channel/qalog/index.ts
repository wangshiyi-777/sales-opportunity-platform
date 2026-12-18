import request from '@/config/axios'

export interface QaLog {
  id?: number
  question: string
  answer?: string | null
  snapshot?: string | null
  asker?: string | null
  /** 提问时间：后端 LocalDateTime 序列化为 epoch 毫秒（F-24），显示走 formatDateTime */
  askedTime?: number | null
}

export const QaLogApi = {
  list: async (params?: { keyword?: string; limit?: number }): Promise<QaLog[]> =>
    await request.get({ url: `/channel/qa-log/list`, params }),
  create: async (data: QaLog) => await request.post({ url: `/channel/qa-log/create`, data })
}
