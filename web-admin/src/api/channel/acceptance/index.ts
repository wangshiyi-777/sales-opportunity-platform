import request from '@/config/axios'

/** 项目验收记录信息（也是交付里程碑） */
export interface Acceptance {
  linkedToReceivable?: boolean
  id?: number
  lockVersion?: number
  projectId?: number
  name?: string
  kind?: string
  status?: string
  /** 同项目内排序，越小越靠前 */
  sortNo?: number
  plannedDate?: string | null
  /** 相对本方合同签订日的累计天数（按签约日排计划日期用） */
  offsetDays?: number | null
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
  sortNo?: number
  plannedDate?: string | null
  offsetDays?: number | null
  completedTime?: string | null
  confirmedBy?: number | null
  confirmedContactId?: number | null
  result?: string | null
  attachmentFileIds?: string | null
}

/** 里程碑改名 / 改计划日期 / 改排序 */
export interface MilestoneUpdateRequest {
  id: number
  name?: string
  plannedDate?: string | null
  sortNo?: number
}

/** 里程碑完成请求 */
export interface MilestoneCompleteRequest {
  id: number
  /** 完成日期，默认今天 */
  completedDate?: string | null
  result?: string | null
  confirmedContactId?: number | null
  attachmentFileIds?: string | null
  /** 本次完成触发的应收，可直接指定到期日；不传 = 完成日 + 账期天数 */
  paymentDueDate?: string | null
}

/** 项目验收结果请求（旧接口，保留兼容） */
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

  // 某个项目的里程碑（按 sortNo 排序）
  listByProject: async (projectId: number): Promise<Acceptance[]> => {
    return await request.get({ url: `/channel/acceptance/list?projectId=` + projectId })
  },

  // 某份本方合同对应项目的里程碑（应收计划「挂到哪个里程碑」用）
  listByContract: async (contractId: number): Promise<Acceptance[]> => {
    return await request.get({ url: `/channel/acceptance/list-by-contract?contractId=` + contractId })
  },

  // 查询项目验收记录详情
  getAcceptance: async (id: number) => {
    return await request.get<Acceptance>({ url: `/channel/acceptance/get?id=` + id })
  },

  // 新增里程碑 / 验收记录
  createAcceptance: async (data: AcceptanceSaveRequest) => {
    return await request.post({ url: `/channel/acceptance/create`, data })
  },

  // 改名 / 改计划日期 / 改排序
  updateMilestone: async (data: MilestoneUpdateRequest) => {
    return await request.post({ url: `/channel/acceptance/update`, data })
  },

  // 拖动排序（整组新顺序）
  reorder: async (projectId: number, ids: number[]) => {
    return await request.post({ url: `/channel/acceptance/reorder`, data: { projectId, ids } })
  },

  // 开始
  start: async (id: number) => {
    return await request.post({ url: `/channel/acceptance/start`, data: { id } })
  },

  // 完成（可传完成日期 / 验收单 / 截图）
  complete: async (data: MilestoneCompleteRequest) => {
    return await request.post({ url: `/channel/acceptance/complete`, data })
  },

  // 退回（终验没通过时记原因，回到进行中；已完成的退回会清掉它触发的应收到期日）
  reopen: async (id: number, reason?: string) => {
    return await request.post({ url: `/channel/acceptance/reopen`, data: { id, reason } })
  },

  // 删除里程碑（挂着有效应收时会被拒绝）
  deleteMilestone: async (id: number) => {
    return await request.delete({ url: `/channel/acceptance/delete?id=` + id })
  },

  // 按本方合同签约日排里程碑计划日期
  schedule: async (projectId: number) => {
    return await request.post({ url: `/channel/acceptance/schedule`, data: { projectId } })
  },

  // 记录验收结果（通过/不通过）——旧接口，保留兼容
  confirmAcceptance: async (data: AcceptanceResultRequest) => {
    return await request.post({ url: `/channel/acceptance/confirm`, data })
  },

  // 导出项目验收记录 Excel
  exportAcceptance: async (params) => {
    return await request.download({ url: `/channel/acceptance/export-excel`, params })
  }
}
