import request from '@/config/axios'

/** 项目变更明细信息 */
export interface ChangeItem {
  id?: number
  changeId?: number
  itemNo?: number
  action?: string
  originalScopeId?: number | null
  name?: string
  description?: string | null
  acceptanceCriteria?: string | null
  estimatedDaysDelta?: number | null
  createTime?: string
}

// 项目变更明细 API
export const ChangeItemApi = {
  // 查询项目变更明细分页
  getChangeItemPage: async (params: any) => {
    return await request.get({ url: `/channel/change-item/page`, params })
  },

  // 查询项目变更明细详情
  getChangeItem: async (id: number) => {
    return await request.get({ url: `/channel/change-item/get?id=` + id })
  },

  // 导出项目变更明细 Excel
  exportChangeItem: async (params) => {
    return await request.download({ url: `/channel/change-item/export-excel`, params })
  }
}
