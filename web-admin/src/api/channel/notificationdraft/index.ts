import request from '@/config/axios'

/** 待人工确认的外部消息信息 */
export interface NotificationDraft {
  id?: number
  lockVersion?: number
  opportunityId?: number
  taskId?: number | null
  channel?: string
  recipientContactId?: number
  recipientSnapshot?: string
  content?: string
  status?: string
  approvedBy?: number | null
  approvedTime?: string | null
  approvedContentHash?: string | null
  sentTime?: string | null
  providerMessageId?: string | null
  requestKey?: string
  errorSummary?: string | null
  createTime?: string
}

// 待人工确认的外部消息 API
export const NotificationDraftApi = {
  // 查询待人工确认的外部消息分页
  getNotificationDraftPage: async (params: any) => {
    return await request.get({ url: `/channel/notification-draft/page`, params })
  },

  // 查询待人工确认的外部消息详情
  getNotificationDraft: async (id: number) => {
    return await request.get({ url: `/channel/notification-draft/get?id=` + id })
  },

  // 创建外部消息草稿
  createNotificationDraft: async (data) => {
    return await request.post({ url: `/channel/notification-draft/create`, data })
  },

  // 修改外部消息草稿
  updateNotificationDraft: async (data) => {
    return await request.put({ url: `/channel/notification-draft/update`, data })
  },

  // 状态迁移：草稿→已批准→已发送；草稿/已批准→已取消
  changeNotificationDraftStatus: async (data) => {
    return await request.post({ url: `/channel/notification-draft/change-status`, data })
  },

  // 导出待人工确认的外部消息 Excel
  exportNotificationDraft: async (params) => {
    return await request.download({ url: `/channel/notification-draft/export-excel`, params })
  }
}
