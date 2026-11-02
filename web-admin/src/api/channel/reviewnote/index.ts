import request from '@/config/axios'

/** 复盘笔记：按「人 + 周期」存服务端（原来存浏览器 localStorage） */
export interface ReviewNote {
  id?: number
  /** week 周 / month 月 / year 年 */
  periodType: string
  /** 周期键：2026-11-02（周起始）/ 2026-11 / 2026 */
  periodKey: string
  good?: string
  bad?: string
  next?: string
  updateTime?: string
}

export const ReviewNoteApi = {
  /** 读取当前登录人在该周期的复盘笔记，没有返回 null */
  get: async (periodType: string, periodKey: string) => {
    return await request.get<ReviewNote | null>({
      url: `/channel/review-note/get`,
      params: { periodType, periodKey }
    })
  },

  /** 保存（不存在则新建） */
  save: async (data: ReviewNote) => {
    return await request.post({ url: `/channel/review-note/save`, data })
  }
}
