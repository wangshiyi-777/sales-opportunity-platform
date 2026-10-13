import request from '@/config/axios'

/** 业务时间线与关键状态事件信息 */
export interface Event {
  id?: number
  opportunityId?: number
  targetType?: string
  targetId?: number
  action?: string
  actorUserId?: number
  occurredTime?: number
  beforeState?: string | null
  afterState?: string | null
  summary?: string
  requestKey?: string
  aiRunId?: number | null
  createTime?: number
}

// 业务时间线与关键状态事件 API
export const EventApi = {
  // 查询业务时间线与关键状态事件分页
  getEventPage: async (params: any) => {
    return await request.get({ url: `/channel/event/page`, params })
  },

  // 查询业务时间线与关键状态事件详情
  getEvent: async (id: number) => {
    return await request.get({ url: `/channel/event/get?id=` + id })
  },

  // 导出业务时间线与关键状态事件 Excel
  exportEvent: async (params) => {
    return await request.download({ url: `/channel/event/export-excel`, params })
  }
}
