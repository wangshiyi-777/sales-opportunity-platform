import request from '@/config/axios'

/** 合同参与主体信息 */
export interface ContractParty {
  id?: number
  contractId?: number
  partyId?: number
  role?: string
  nameSnapshot?: string
  contactId?: number | null
  createTime?: string
}

// 合同参与主体 API
export const ContractPartyApi = {
  // 查询合同参与主体分页
  getContractPartyPage: async (params: any) => {
    return await request.get({ url: `/channel/contract-party/page`, params })
  },

  // 查询合同参与主体详情
  getContractParty: async (id: number) => {
    return await request.get({ url: `/channel/contract-party/get?id=` + id })
  },

  // 导出合同参与主体 Excel
  exportContractParty: async (params) => {
    return await request.download({ url: `/channel/contract-party/export-excel`, params })
  }
}
