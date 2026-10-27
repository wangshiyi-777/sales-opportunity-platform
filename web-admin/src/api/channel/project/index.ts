import request from '@/config/axios'
import type { ChannelStatusRequest } from '../common'

/** 交付项目信息 */
export interface Project {
  id?: number
  lockVersion?: number
  opportunityId?: number
  ownContractId?: number | null
  baselineSolutionVersionId?: number
  code?: string
  name?: string
  ownerUserId?: number
  status?: string
  plannedStartDate?: string | null
  plannedEndDate?: string | null
  actualStartDate?: string | null
  actualEndDate?: string | null
  remark?: string | null
  createTime?: string
}

// 交付项目 API
export const ProjectApi = {
  // 新建内部项目（不参与经营统计，只用于绑仓库与 AI Review）
  createInternalProject: async (name: string, ownerUserId: number): Promise<number> =>
    await request.post({
      url: '/channel/project/create-internal',
      params: { name, ownerUserId }
    }),

  // 查询交付项目分页
  getProjectPage: async (params: any) => {
    return await request.get({ url: `/channel/project/page`, params })
  },

  // 查询交付项目详情
  getProject: async (id: number) => {
    return await request.get<Project>({ url: `/channel/project/get?id=` + id })
  },

  // 新增交付项目
  createProject: async (data: Project) => {
    return await request.post({ url: `/channel/project/create`, data })
  },

  // 修改交付项目
  updateProject: async (data: Project) => {
    return await request.put({ url: `/channel/project/update`, data })
  },

  // 交付项目状态迁移
  changeProjectStatus: async (data: ChannelStatusRequest) => {
    return await request.post({ url: `/channel/project/change-status`, data })
  },

  // 导出交付项目 Excel
  exportProject: async (params) => {
    return await request.download({ url: `/channel/project/export-excel`, params })
  }
}
