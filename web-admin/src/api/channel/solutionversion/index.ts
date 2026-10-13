import request from '@/config/axios'
import type { ChannelStatusRequest } from '../common'

/** 方案功能清单明细请求 */
export interface SolutionItemRequest {
  requirementId?: number | null
  moduleName: string
  name: string
  description?: string | null
  acceptanceCriteria?: string | null
  estimatedDays?: number | null
  remark?: string | null
}

/** 方案及功能清单版本信息 */
export interface SolutionVersion {
  id?: number
  lockVersion?: number
  opportunityId?: number
  versionNo?: number
  title?: string
  content?: string | null
  status?: string
  sentTime?: string | null
  feedbackDueTime?: string | null
  confirmedBy?: number | null
  confirmedContactId?: number | null
  confirmedTime?: string | null
  confirmationEvidence?: string | null
  attachmentFileIds?: string | null
  createTime?: string
}

/** 方案及功能清单版本草稿请求 */
export interface SolutionDraftRequest {
  id?: number
  lockVersion?: number
  opportunityId: number
  title: string
  content?: string | null
  attachmentFileIds?: string | null
  items: SolutionItemRequest[]
}

// 方案及功能清单版本 API
export const SolutionVersionApi = {
  // 查询方案及功能清单版本分页
  getSolutionVersionPage: async (params: any) => {
    return await request.get({ url: `/channel/solution-version/page`, params })
  },

  // 查询方案及功能清单版本详情
  getSolutionVersion: async (id: number) => {
    return await request.get<SolutionVersion>({ url: `/channel/solution-version/get?id=` + id })
  },

  // 保存方案及功能清单版本草稿
  saveSolutionDraft: async (data: SolutionDraftRequest) => {
    return await request.post({ url: `/channel/solution-version/save-draft`, data })
  },

  // 方案及功能清单版本状态迁移
  changeSolutionStatus: async (data: ChannelStatusRequest) => {
    return await request.post({ url: `/channel/solution-version/change-status`, data })
  },

  // 导出方案及功能清单版本 Excel
  exportSolutionVersion: async (params) => {
    return await request.download({ url: `/channel/solution-version/export-excel`, params })
  }
}
