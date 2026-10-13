import request from '@/config/axios'

/** 上游合同与本方合同对应关系信息 */
export interface ContractRelation {
  id?: number
  upstreamContractId?: number
  ownContractId?: number
  remark?: string | null
  createTime?: string
}

// 上游合同与本方合同对应关系 API
export const ContractRelationApi = {
  // 查询上游合同与本方合同对应关系分页
  getContractRelationPage: async (params: any) => {
    return await request.get({ url: `/channel/contract-relation/page`, params })
  },

  // 查询上游合同与本方合同对应关系详情
  getContractRelation: async (id: number) => {
    return await request.get({ url: `/channel/contract-relation/get?id=` + id })
  },

  // 导出上游合同与本方合同对应关系 Excel
  exportContractRelation: async (params) => {
    return await request.download({ url: `/channel/contract-relation/export-excel`, params })
  }
}
