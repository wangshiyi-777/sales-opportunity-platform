import request from '@/config/axios'

/** 商机协作成员授权信息 */
export interface OpportunityMember {
  id?: number
  opportunityId?: number
  userId?: number
  accessLevel?: string
  grantedBy?: number
  grantedTime?: string
  createTime?: string
}

// 商机协作成员授权 API
export const OpportunityMemberApi = {
  // 查询商机协作成员授权分页
  getOpportunityMemberPage: async (params: any) => {
    return await request.get({ url: `/channel/opportunity-member/page`, params })
  },

  // 查询商机协作成员授权详情
  getOpportunityMember: async (id: number) => {
    return await request.get({ url: `/channel/opportunity-member/get?id=` + id })
  },

  // 导出商机协作成员授权 Excel
  exportOpportunityMember: async (params) => {
    return await request.download({ url: `/channel/opportunity-member/export-excel`, params })
  }
}
