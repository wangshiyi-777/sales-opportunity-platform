import request from '@/config/axios'

/** 商机跟进记录信息 */
export interface FollowUp {
  id?: number
  opportunityId?: number
  authorUserId?: number
  occurredTime?: number
  method?: string
  contactId?: number | null
  content?: string
  nextAction?: string | null
  nextFollowUpTime?: number | null
  taskId?: number | null
  attachmentFileIds?: string | null
  createTime?: string
}

export type FollowUpSaveRequest = Omit<FollowUp, 'authorUserId' | 'createTime'>

// 商机跟进记录 API
export const FollowUpApi = {
  /** E-61：把这条跟进的下一步生成待办（幂等） */
  toTask: async (id: number): Promise<number | null> =>
    await request.post({ url: `/channel/follow-up/to-task`, params: { id } }),
  // 查询商机跟进记录分页
  getFollowUpPage: async (params: any) => {
    return await request.get({ url: `/channel/follow-up/page`, params })
  },

  // 查询商机跟进记录详情
  getFollowUp: async (id: number) => {
    return await request.get<FollowUp>({ url: `/channel/follow-up/get?id=` + id })
  },

  createFollowUp: async (data: FollowUpSaveRequest) => {
    return await request.post({ url: `/channel/follow-up/create`, data })
  },

  updateFollowUp: async (data: FollowUpSaveRequest) => {
    return await request.put({ url: `/channel/follow-up/update`, data })
  },

  deleteFollowUp: async (id: number) => {
    return await request.delete({ url: `/channel/follow-up/delete?id=` + id })
  },

  // 导出商机跟进记录 Excel
  exportFollowUp: async (params) => {
    return await request.download({ url: `/channel/follow-up/export-excel`, params })
  }
}
