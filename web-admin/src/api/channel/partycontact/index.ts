import request from '@/config/axios'

/** 主体联系人信息 */
export interface PartyContact {
  id?: number
  partyId?: number
  name?: string
  position?: string | null
  phone?: string | null
  email?: string | null
  isPrimary?: boolean
  remark?: string | null
  createTime?: string
}

// 主体联系人 API
export const PartyContactApi = {
  // 查询主体联系人分页
  getPartyContactPage: async (params: any) => {
    return await request.get({ url: `/channel/party-contact/page`, params })
  },

  // 查询主体联系人详情
  getPartyContact: async (id: number) => {
    return await request.get({ url: `/channel/party-contact/get?id=` + id })
  },

  // 新增主体联系人
  createPartyContact: async (data: PartyContact) => {
    return await request.post({ url: `/channel/party-contact/create`, data })
  },

  // 修改主体联系人
  updatePartyContact: async (data: PartyContact) => {
    return await request.put({ url: `/channel/party-contact/update`, data })
  },

  // 删除主体联系人
  deletePartyContact: async (id: number) => {
    return await request.delete({ url: `/channel/party-contact/delete?id=` + id })
  },

  // 导出主体联系人 Excel
  exportPartyContact: async (params) => {
    return await request.download({ url: `/channel/party-contact/export-excel`, params })
  }
}
