import request from '@/config/axios'
import type { ChannelStatusRequest } from '../common'

/** 上游与本方合同信息 */
export interface Contract {
  defaultTaxRate?: number
  defaultInvoiceType?: 'normal' | 'special'
  warrantyRatio?: number
  warrantyMonths?: number
  id?: number
  lockVersion?: number
  opportunityId?: number
  code?: string
  externalNo?: string | null
  name?: string
  kind?: string
  quoteVersionId?: number | null
  settlementChannelPartyId?: number | null
  ownerUserId?: number
  status?: string
  amount?: number | string | null
  currency?: string
  signDueDate?: string | null
  signedDate?: string | null
  effectiveDate?: string | null
  endDate?: string | null
  /** 按年（年费/续签）合同：到期前提醒续签和开票 */
  annual?: boolean
  annualAmount?: number | string | null
  attachmentFileIds?: string | null
  remark?: string | null
  createTime?: string
}

/** 上游与本方合同新增/修改请求 */
export type ContractSaveRequest = Contract

/** 关联合同参与主体请求 */
export interface ContractPartyLinkRequest {
  lockVersion: number
  contractId: number
  partyId: number
  role: string
  contactId?: number
}

/** 关联上游与本方合同请求 */
export interface ContractRelationLinkRequest {
  upstreamContractId: number
  ownContractId: number
  remark?: string
}

// 上游与本方合同 API
export const ContractApi = {
  /** 设为/取消按年合同；不改金额，已签合同也可补标 */
  updateAnnual: async (params: {
    id: number
    annual: boolean
    annualAmount?: number | null
    endDate?: string | null
  }) => await request.put({ url: `/channel/contract/annual`, params }),
  // 查询上游与本方合同分页
  getContractPage: async (params: any) => {
    return await request.get({ url: `/channel/contract/page`, params })
  },

  // 查询上游与本方合同详情
  getContract: async (id: number) => {
    return await request.get<Contract>({ url: `/channel/contract/get?id=` + id })
  },

  // 新增上游与本方合同
  createContract: async (data: ContractSaveRequest) => {
    return await request.post({ url: `/channel/contract/create`, data })
  },

  // 修改上游与本方合同
  updateContract: async (data: ContractSaveRequest) => {
    return await request.put({ url: `/channel/contract/update`, data })
  },

  // 删除上游与本方合同
  deleteContract: async (id: number) => {
    return await request.delete({ url: `/channel/contract/delete?id=` + id })
  },

  // 合同状态迁移
  changeContractStatus: async (data: ChannelStatusRequest) => {
    return await request.post({ url: `/channel/contract/change-status`, data })
  },

  // 关联合同参与主体
  linkContractParty: async (data: ContractPartyLinkRequest) => {
    return await request.post({ url: `/channel/contract/link-party`, data })
  },

  // 关联上游与本方合同关系
  linkContractRelation: async (data: ContractRelationLinkRequest) => {
    return await request.post({ url: `/channel/contract/link-relation`, data })
  },

  // 导出上游与本方合同 Excel
  exportContract: async (params) => {
    return await request.download({ url: `/channel/contract/export-excel`, params })
  }
}
