import request from '@/config/axios'
import type { ChannelIdVersionRequest, ChannelStatusRequest } from '../common'

/** 实际到账流水信息 */
export interface Receipt {
  id?: number
  lockVersion?: number
  opportunityId?: number
  code?: string
  requestKey?: string
  payerPartyId?: number
  amount?: number | string
  currency?: string
  receivedTime?: string | number
  bankReference?: string | null
  status?: string
  confirmedBy?: number | null
  confirmedTime?: string | null
  attachmentFileIds?: string | null
  remark?: string | null
  createTime?: string
}

/** 实际到账流水新增/修改请求 */
export type ReceiptSaveRequest = Receipt

// 实际到账流水 API
export const ReceiptApi = {
  // 查询实际到账流水分页
  getReceiptPage: async (params: any) => {
    return await request.get({ url: `/channel/receipt/page`, params })
  },

  // 查询实际到账流水详情
  getReceipt: async (id: number) => {
    return await request.get<Receipt>({ url: `/channel/receipt/get?id=` + id })
  },

  // 新增实际到账流水
  createReceipt: async (data: ReceiptSaveRequest) => {
    return await request.post({ url: `/channel/receipt/create`, data })
  },

  // 修改实际到账流水
  updateReceipt: async (data: ReceiptSaveRequest) => {
    return await request.put({ url: `/channel/receipt/update`, data })
  },

  // 确认实际到账
  confirmReceipt: async (data: ChannelIdVersionRequest) => {
    return await request.post({ url: `/channel/receipt/confirm`, data })
  },

  // 作废实际到账
  voidReceipt: async (data: ChannelStatusRequest) => {
    return await request.post({ url: `/channel/receipt/void`, data })
  },

  // 导出实际到账流水 Excel
  exportReceipt: async (params) => {
    return await request.download({ url: `/channel/receipt/export-excel`, params })
  }
}
