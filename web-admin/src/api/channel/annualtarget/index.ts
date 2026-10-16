import request from '@/config/axios'

/** 年度目标 */
export interface AnnualTarget {
  id?: number
  year: number
  userId?: number | null
  userName?: string | null
  channelPartyId?: number | null
  channelName?: string | null
  signTarget?: number | string | null
  receiptTarget?: number | string | null
  debtTarget?: number | string | null
}

/** 年度目标进度 */
export interface AnnualTargetProgress extends AnnualTarget {
  signedAmount: number
  receivedAmount: number
  debtRecoveredAmount: number
  signRate?: number | null
  receiptRate?: number | null
  debtRate?: number | null
}

export const AnnualTargetApi = {
  progress: async (year?: number): Promise<AnnualTargetProgress[]> =>
    await request.get({ url: `/channel/annual-target/progress`, params: { year } }),
  list: async (year?: number): Promise<AnnualTarget[]> =>
    await request.get({ url: `/channel/annual-target/list`, params: { year } }),
  create: async (data: AnnualTarget) =>
    await request.post({ url: `/channel/annual-target/create`, data }),
  update: async (data: AnnualTarget) =>
    await request.put({ url: `/channel/annual-target/update`, data }),
  remove: async (id: number) =>
    await request.delete({ url: `/channel/annual-target/delete?id=` + id })
}
