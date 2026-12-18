import request from '@/config/axios'
import type { ChannelStatusRequest } from '../common'

/** 内部跟进与催办待办信息 */
export interface Task {
  id?: number
  lockVersion?: number
  opportunityId?: number
  /** 渠道级待办（还款承诺、诉讼时效）使用 */
  channelPartyId?: number | null
  ownerUserId?: number
  ruleId?: number | null
  dedupKey?: string
  kind?: string
  targetType?: string
  targetId?: number
  title?: string
  content?: string | null
  dueTime?: string | null
  status?: string
  completedBy?: number | null
  completedTime?: string | null
  result?: string | null
  createTime?: string
}

/** 风险提醒信息 */
export interface ChannelRisk {
  ruleId?: number
  opportunityId?: number
  channelPartyId?: number
  targetId?: number
  ownerUserId?: number
  targetType?: string
  kind?: string
  title?: string
  /** 到期时间：后端 LocalDateTime 序列化为 epoch 毫秒（或 yyyy-MM-dd），显示一律走 formatDateTime/remainDays */
  dueTime?: number | string | null
  dedupKey?: string
  /** 静默指纹，由后端生成，原样回传 */
  fingerprint?: string
  /** 这单上次有人动是几天前；晾满两周才在待办里提示 */
  daysSinceProgress?: number | null
  /** 最近一次跟进的方式（如「上次电话」） */
  lastTouchSummary?: string | null
  /** 收款类风险：这一期还没收的钱（服务端算好，前端不自己减） */
  amount?: number | string | null
}

// 内部跟进与催办待办 API
export const TaskApi = {
  // 查询内部跟进与催办待办分页
  getTaskPage: async (params: any) => {
    return await request.get({ url: `/channel/task/page`, params })
  },

  // 查询内部跟进与催办待办详情
  getTask: async (id: number) => {
    return await request.get<Task>({ url: `/channel/task/get?id=` + id })
  },

  // 查询风险提醒列表
  getTaskRisks: async () => {
    return await request.get({ url: `/channel/task/risks` })
  },

  // 稍后提醒 / 不再提醒这件事
  snooze: async (data: {
    kind?: string
    opportunityId?: number
    channelPartyId?: number
    fingerprint: string
    untilDate?: string | null
  }) => {
    return await request.post({ url: `/channel/task/snooze`, data })
  },

  // 看已静默的
  snoozeList: async () => {
    return await request.get({ url: `/channel/task/snooze/list` })
  },

  // 恢复（取消静默）
  snoozeDelete: async (id: number) => {
    return await request.delete({ url: `/channel/task/snooze/delete`, params: { id } })
  },

  // 触发风险扫描，返回新建待办数量
  scanTask: async () => {
    return await request.post<number>({ url: `/channel/task/scan` })
  },

  // 待办状态变更
  changeTaskStatus: async (data: ChannelStatusRequest) => {
    return await request.post({ url: `/channel/task/change-status`, data })
  },

  // 导出内部跟进与催办待办 Excel
  exportTask: async (params) => {
    return await request.download({ url: `/channel/task/export-excel`, params })
  }
}
