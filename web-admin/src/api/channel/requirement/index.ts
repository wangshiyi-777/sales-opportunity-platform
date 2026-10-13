import request from '@/config/axios'
import type { ChannelStatusRequest } from '../common'

/** 需求与待确认问题信息 */
export interface Requirement {
  id?: number
  lockVersion?: number
  opportunityId?: number
  followUpId?: number | null
  kind?: string
  title?: string
  content?: string | null
  status?: string
  ownerUserId?: number
  confirmedBy?: number | null
  confirmedContactId?: number | null
  confirmedTime?: string | null
  confirmationEvidence?: string | null
  attachmentFileIds?: string | null
  createTime?: string
}

/** 需求与待确认问题新增/修改请求 */
export type RequirementSaveRequest = Requirement

// 需求与待确认问题 API
export const RequirementApi = {
  // 查询需求与待确认问题分页
  getRequirementPage: async (params: any) => {
    return await request.get({ url: `/channel/requirement/page`, params })
  },

  // 查询需求与待确认问题详情
  getRequirement: async (id: number) => {
    return await request.get<Requirement>({ url: `/channel/requirement/get?id=` + id })
  },

  // 新增需求与待确认问题
  createRequirement: async (data: RequirementSaveRequest) => {
    return await request.post({ url: `/channel/requirement/create`, data })
  },

  // 修改需求与待确认问题
  updateRequirement: async (data: RequirementSaveRequest) => {
    return await request.put({ url: `/channel/requirement/update`, data })
  },

  // 删除需求与待确认问题
  deleteRequirement: async (id: number) => {
    return await request.delete({ url: `/channel/requirement/delete?id=` + id })
  },

  // 确认需求与待确认问题
  confirmRequirement: async (data: ChannelStatusRequest) => {
    return await request.post({ url: `/channel/requirement/confirm`, data })
  },

  // 导出需求与待确认问题 Excel
  exportRequirement: async (params) => {
    return await request.download({ url: `/channel/requirement/export-excel`, params })
  }
}
