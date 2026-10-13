import request from '@/config/axios'

/** 项目验收记录信息 */
export interface Acceptance {
  id?: number
  lockVersion?: number
  projectId?: number
  name?: string
  kind?: string
  status?: string
  plannedDate?: string | null
  completedTime?: string | null
  confirmedBy?: number | null
  confirmedContactId?: number | null
  result?: string | null
  attachmentFileIds?: string | null
  createTime?: string
}

/** 项目验收记录新增请求 */
export interface AcceptanceSaveRequest {
  id?: number
  projectId?: number
  name?: string
  kind?: string
  status?: string
  plannedDate?: string | null
  completedTime?: string | null
  confirmedBy?: number | null
  confirmedContactId?: number | null
  result?: string | null
  attachmentFileIds?: string | null
}

/** 项目验收结果请求 */
export interface AcceptanceResultRequest {
  id: number
  status: string
  result: string
  confirmedContactId?: number
  attachmentFileIds?: string
  paymentDueDate?: string
}

// 项目验收记录 API
export const AcceptanceApi = {
  // 查询项目验收记录分页
  getAcceptancePage: async (params: any) => {
    return await request.get({ url: `/channel/acceptance/page`, params })
  },

  // 查询项目验收记录详情
  getAcceptance: async (id: number) => {
    return await request.get<Acceptance>({ url: `/channel/acceptance/get?id=` + id })
  },

  // 新增项目验收记录
  createAcceptance: async (data: AcceptanceSaveRequest) => {
    return await request.post({ url: `/channel/acceptance/create`, data })
  },

  // 记录验收结果（通过/不通过）
  confirmAcceptance: async (data: AcceptanceResultRequest) => {
    return await request.post({ url: `/channel/acceptance/confirm`, data })
  },

  // 导出项目验收记录 Excel
  exportAcceptance: async (params) => {
    return await request.download({ url: `/channel/acceptance/export-excel`, params })
  }
}
