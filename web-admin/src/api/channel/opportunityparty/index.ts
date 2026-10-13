import request from '@/config/axios'

/** 商机参与方与角色信息 */
export interface OpportunityParty {
  id?: number
  opportunityId?: number
  partyId?: number
  role?: string
  contactId?: number | null
  remark?: string | null
  createTime?: string
}

// 商机参与方与角色 API
export const OpportunityPartyApi = {
  // 查询商机参与方与角色分页
  getOpportunityPartyPage: async (params: any) => {
    return await request.get({ url: `/channel/opportunity-party/page`, params })
  },

  // 查询商机参与方与角色详情
  getOpportunityParty: async (id: number) => {
    return await request.get({ url: `/channel/opportunity-party/get?id=` + id })
  },

  // 导出商机参与方与角色 Excel
  exportOpportunityParty: async (params) => {
    return await request.download({ url: `/channel/opportunity-party/export-excel`, params })
  }
}
