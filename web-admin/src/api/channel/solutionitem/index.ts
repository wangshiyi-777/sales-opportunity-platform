import request from '@/config/axios'

/** 版本化功能清单明细信息 */
export interface SolutionItem {
  id?: number
  solutionVersionId?: number
  requirementId?: number | null
  itemNo?: number
  moduleName?: string
  name?: string
  description?: string | null
  acceptanceCriteria?: string | null
  estimatedDays?: number | null
  remark?: string | null
  createTime?: string
}

// 版本化功能清单明细 API
export const SolutionItemApi = {
  // 查询版本化功能清单明细分页
  getSolutionItemPage: async (params: any) => {
    return await request.get({ url: `/channel/solution-item/page`, params })
  },

  // 查询版本化功能清单明细详情
  getSolutionItem: async (id: number) => {
    return await request.get({ url: `/channel/solution-item/get?id=` + id })
  },

  // 导出版本化功能清单明细 Excel
  exportSolutionItem: async (params) => {
    return await request.download({ url: `/channel/solution-item/export-excel`, params })
  }
}
