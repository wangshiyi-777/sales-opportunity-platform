import request from '@/config/axios'
import type { ChannelAmountSummary } from '../common'

/** 移动端待办 */
export interface MobileTask {
  id: number
  opportunityId?: number | null
  opportunityName?: string | null
  kind?: string
  title?: string
  content?: string
  dueTime?: number | null
  status?: string
}

/** 移动端首页 */
export interface MobileHome {
  tasks: MobileTask[]
  followUps: MobileTask[]
  /** 过期待办数（与桌面同一份风险清单，不是另一个口径的金额） */
  overdueCount?: number
  amounts: ChannelAmountSummary
}

/** 移动端项目（一个商机 = 一个项目） */
export interface MobileProject {
  id: number
  code?: string
  name: string
  opportunityName?: string
  status?: string
  ownContractAmount?: number | null
  receivableAmount?: number | null
  receivedAmount?: number | null
  unpaidAmount?: number | null
}

// 移动端 API（后端 /channel/mobile/*，专为手机窄屏准备）
export const MobileApi = {
  home: async (): Promise<MobileHome> => await request.get({ url: '/channel/mobile/home' }),
  projects: async (): Promise<MobileProject[]> => await request.get({ url: '/channel/mobile/projects' }),
  opportunities: async (params?: { keyword?: string; mine?: boolean; limit?: number }) =>
    await request.get({ url: '/channel/mobile/opportunities', params }),
  /** 八期 B-02：PC 左栏主入口轻量计数（工作台待办 / 在跟项目 / 待处理票据） */
  navCounts: async (): Promise<Record<string, number>> =>
    await request.get({ url: '/channel/mobile/nav-counts' })
}
