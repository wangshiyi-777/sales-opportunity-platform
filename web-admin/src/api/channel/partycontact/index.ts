import request from '@/config/axios'
import type { CollectionLog } from '@/api/channel/debt'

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

/** 对接人档案：联系人与价格凭证、还款承诺、催款记录的关联 */
export interface PartyContactProfile {
  id: number
  partyId?: number | null
  partyName?: string | null
  name: string
  position?: string | null
  phone?: string | null
  email?: string | null
  isPrimary?: boolean
  remark?: string | null
  evidenceCount: number
  promiseCount: number
  openPromiseAmount: number
  logCount: number
  lastLogDate?: string | null
  evidences: {
    id: number
    opportunityId?: number | null
    opportunityName?: string | null
    priceType: string
    amount: number
    evidenceType: string
    occurredDate?: string | null
    content?: string | null
  }[]
  promises: {
    id: number
    amount?: number | null
    promisedDate: string
    madeDate: string
    written?: boolean
    status: string
    fulfilledAmount?: number | null
    source?: string | null
  }[]
  logs: CollectionLog[]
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

  // 对接人档案
  getPartyContactProfile: async (id: number): Promise<PartyContactProfile> => {
    return await request.get({ url: `/channel/party-contact/profile?id=` + id })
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
