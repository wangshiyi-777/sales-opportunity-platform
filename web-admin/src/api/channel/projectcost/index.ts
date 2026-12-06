import request from '@/config/axios'

/** 项目实际成本 */
export interface ProjectCost {
  id?: number
  opportunityId: number
  opportunityName?: string | null
  costType: ProjectCostType
  amount?: number | string | null
  manDays?: number | string | null
  unitPrice?: number | string | null
  occurredDate?: string | null
  payee?: string | null
  remark?: string | null
  fileIds?: string | null
  creator?: string
  createTime?: string
  /** 幂等键：同一次登记重复提交只落一笔（后端按它去重） */
  requestKey?: string
}

export type ProjectCostType = 'labor' | 'outsource' | 'purchase' | 'travel' | 'other'

export const PROJECT_COST_TYPES: { value: ProjectCostType; label: string }[] = [
  { value: 'labor', label: '人工' },
  { value: 'outsource', label: '外包' },
  { value: 'purchase', label: '采购' },
  { value: 'travel', label: '差旅' },
  { value: 'other', label: '其他' }
]

export const projectCostTypeLabel = (type?: string | null) =>
  PROJECT_COST_TYPES.find((item) => item.value === type)?.label ?? type ?? ''

/** 项目成本与毛利汇总 */
export interface ProjectCostSummary {
  opportunityId: number
  costAmount: number
  receivedAmount: number
  contractAmount: number
  grossProfit: number
}

export const ProjectCostApi = {
  list: async (opportunityId?: number): Promise<ProjectCost[]> =>
    await request.get({ url: `/channel/project-cost/list`, params: { opportunityId } }),
  create: async (data: ProjectCost) =>
    await request.post({ url: `/channel/project-cost/create`, data }),
  remove: async (id: number) =>
    await request.delete({ url: `/channel/project-cost/delete?id=` + id }),
  summary: async (opportunityId: number): Promise<ProjectCostSummary> =>
    await request.get({ url: `/channel/project-cost/summary`, params: { opportunityId } })
}
