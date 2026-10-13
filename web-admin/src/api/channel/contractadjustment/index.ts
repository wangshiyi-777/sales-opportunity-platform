import request from '@/config/axios'
import type { ChannelStatusRequest } from '../common'

/** 合同金额调整确认记录信息 */
export interface ContractAdjustment {
  id?: number
  lockVersion?: number
  contractId?: number
  changeId?: number | null
  code?: string
  amountDelta?: number | string
  reason?: string
  status?: string
  confirmedBy?: number | null
  confirmedContactId?: number | null
  confirmedTime?: string | null
  confirmationEvidence?: string | null
  attachmentFileIds?: string | null
  createTime?: string
}

/** 合同金额调整确认记录草稿请求 */
export type ContractAdjustmentSaveRequest = ContractAdjustment

// 合同金额调整确认记录 API
export const ContractAdjustmentApi = {
  // 查询合同金额调整确认记录分页
  getContractAdjustmentPage: async (params: any) => {
    return await request.get({ url: `/channel/contract-adjustment/page`, params })
  },

  // 查询合同金额调整确认记录详情
  getContractAdjustment: async (id: number) => {
    return await request.get<ContractAdjustment>({
      url: `/channel/contract-adjustment/get?id=` + id
    })
  },

  // 保存合同金额调整确认记录草稿
  saveContractAdjustmentDraft: async (data: ContractAdjustmentSaveRequest) => {
    return await request.post({ url: `/channel/contract-adjustment/save-draft`, data })
  },

  // 确认合同金额调整
  confirmContractAdjustment: async (data: ChannelStatusRequest) => {
    return await request.post({ url: `/channel/contract-adjustment/confirm`, data })
  },

  // 导出合同金额调整确认记录 Excel
  exportContractAdjustment: async (params) => {
    return await request.download({ url: `/channel/contract-adjustment/export-excel`, params })
  }
}
