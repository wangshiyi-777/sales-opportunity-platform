import request from '@/config/axios'
import type { ChannelStatusRequest } from '../common'

/** 本方合同应收计划信息 */
export interface ReceivablePlan {
  invoicedAmount?: number
  allocatedAmount?: number
  deductedAmount?: number
  planKind?: string
  warrantyDays?: number
  id?: number
  lockVersion?: number
  contractId?: number
  installmentNo?: number
  name?: string
  payerPartyId?: number | null
  amount?: number | string
  currency?: string
  triggerType?: string
  acceptanceId?: number | null
  triggerDescription?: string | null
  dueDate?: string | null
  /** 账期天数：签约/验收触发时到期日 = 触发日 + 账期天数 */
  paymentTermDays?: number
  status?: string
  ownerUserId?: number
  adjustmentId?: number | null
  remark?: string | null
  createTime?: string
}

/** 本方合同应收计划新增/修改请求 */
export type ReceivablePlanSaveRequest = ReceivablePlan

// 本方合同应收计划 API
export const ReceivablePlanApi = {
  // 查询本方合同应收计划分页
  getReceivablePlanPage: async (params: any) => {
    return await request.get({ url: `/channel/receivable-plan/page`, params })
  },

  // 查询本方合同应收计划详情
  getReceivablePlan: async (id: number) => {
    return await request.get<ReceivablePlan>({ url: `/channel/receivable-plan/get?id=` + id })
  },

  // 新增本方合同应收计划
  createReceivablePlan: async (data: ReceivablePlanSaveRequest) => {
    return await request.post({ url: `/channel/receivable-plan/create`, data })
  },

  // 录合同时按分期模板一次生成多期应收（同一事务，各期之和必须等于合同有效额）
  applyTemplate: async (data: {
    contractId: number
    rows: { installmentNo: number; name: string; amount: string; triggerType: string; triggerDescription?: string }[]
  }): Promise<number> => {
    return await request.post({ url: '/channel/receivable-plan/apply-template', data })
  },

  // 修改本方合同应收计划
  updateReceivablePlan: async (data: ReceivablePlanSaveRequest) => {
    return await request.put({ url: `/channel/receivable-plan/update`, data })
  },

  // 取消本方合同应收计划
  cancelReceivablePlan: async (data: ChannelStatusRequest) => {
    return await request.post({ url: `/channel/receivable-plan/cancel`, data })
  },

  // 导出本方合同应收计划 Excel
  exportReceivablePlan: async (params) => {
    return await request.download({ url: `/channel/receivable-plan/export-excel`, params })
  }
}
