import request from '@/config/axios'

/** 年度结账快照 */
export interface YearSnapshot {
  id: number
  year: number
  contractAmount: number
  receivedAmount: number
  outstandingAmount: number
  unpaidAmount: number
  snapshot?: string | null
  /** 冻结时间：后端 LocalDateTime 序列化为 epoch 毫秒（F-24），显示一律走 formatDateTime */
  freezeTime?: number | null
  creator?: string
  createTime?: string
  updateTime?: string
}

export const YearSnapshotApi = {
  freeze: async (year: number): Promise<YearSnapshot> =>
    await request.post({ url: `/channel/year-snapshot/freeze`, params: { year } }),
  get: async (year: number): Promise<YearSnapshot | null> =>
    await request.get({ url: `/channel/year-snapshot/get`, params: { year } }),
  list: async (): Promise<YearSnapshot[]> =>
    await request.get({ url: `/channel/year-snapshot/list` })
}
