import request from '@/config/axios'

/** 里程碑模板的一个步骤 */
export interface MilestoneStep {
  name: string
  /** 默认天数，空着就不自动排日期 */
  days?: number | null
}

/** 里程碑模板 */
export interface MilestoneTemplate {
  id?: number
  name?: string
  /** 步骤数组，最后一步为终验 */
  steps?: MilestoneStep[] | string
  isDefault?: boolean
  remark?: string
  createTime?: string
}

export interface MilestoneTemplateSaveRequest {
  id?: number
  name: string
  steps: MilestoneStep[] | string
  isDefault?: boolean
  remark?: string
}

// 里程碑模板 API
export const MilestoneTemplateApi = {
  getList: async (): Promise<MilestoneTemplate[]> => {
    return await request.get({ url: `/channel/milestone-template/list` })
  },

  get: async (id: number) => {
    return await request.get<MilestoneTemplate>({ url: `/channel/milestone-template/get?id=` + id })
  },

  create: async (data: MilestoneTemplateSaveRequest) => {
    return await request.post({ url: `/channel/milestone-template/create`, data })
  },

  update: async (data: MilestoneTemplateSaveRequest) => {
    return await request.post({ url: `/channel/milestone-template/update`, data })
  },

  delete: async (id: number) => {
    return await request.delete({ url: `/channel/milestone-template/delete?id=` + id })
  },

  setDefault: async (id: number) => {
    return await request.post({ url: `/channel/milestone-template/set-default?id=` + id })
  }
}
