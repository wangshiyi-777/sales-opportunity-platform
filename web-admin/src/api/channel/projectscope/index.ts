import request from '@/config/axios'

/** 已确认交付范围快照信息 */
export interface ProjectScope {
  id?: number
  projectId?: number
  sourceType?: string
  sourceItemId?: number
  name?: string
  description?: string | null
  acceptanceCriteria?: string | null
  status?: string
  confirmedBy?: number
  confirmedTime?: string
  createTime?: string
}

// 已确认交付范围快照 API
export const ProjectScopeApi = {
  // 查询已确认交付范围快照分页
  getProjectScopePage: async (params: any) => {
    return await request.get({ url: `/channel/project-scope/page`, params })
  },

  // 查询已确认交付范围快照详情
  getProjectScope: async (id: number) => {
    return await request.get({ url: `/channel/project-scope/get?id=` + id })
  },

  // 导出已确认交付范围快照 Excel
  exportProjectScope: async (params) => {
    return await request.download({ url: `/channel/project-scope/export-excel`, params })
  }
}
