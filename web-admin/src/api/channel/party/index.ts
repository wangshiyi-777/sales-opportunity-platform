import request from '@/config/axios'

/** 参与主体（个人或组织）信息 */
export interface Party {
  taxNo?: string
  bankName?: string
  bankAccount?: string
  billingAddressPhone?: string
  id?: number
  code?: string
  name?: string
  kind?: string
  registrationNo?: string | null
  /** 上级渠道主体（欠款按上级汇总） */
  parentId?: number | null
  ownerUserId?: number
  status?: number
  remark?: string | null
  createTime?: string
}

// 参与主体（个人或组织） API
export const PartyApi = {
  // 查询参与主体（个人或组织）分页
  getPartyPage: async (params: any) => {
    return await request.get({ url: `/channel/party/page`, params })
  },

  // 查询参与主体（个人或组织）详情
  getParty: async (id: number) => {
    return await request.get({ url: `/channel/party/get?id=` + id })
  },

  // 新增参与主体（个人或组织）
  createParty: async (data: Party) => {
    return await request.post({ url: `/channel/party/create`, data })
  },

  // 修改参与主体（个人或组织）
  updateParty: async (data: Party) => {
    return await request.put({ url: `/channel/party/update`, data })
  },

  // 删除参与主体（个人或组织）
  deleteParty: async (id: number) => {
    return await request.delete({ url: `/channel/party/delete?id=` + id })
  },

  // 导出参与主体（个人或组织） Excel
  exportParty: async (params) => {
    return await request.download({ url: `/channel/party/export-excel`, params })
  }
}
