import request from '@/config/axios'
import type { ChannelStatusRequest } from '../common'

/** 开票记录（按应收计划，可部分开票） */
export interface Invoice {
  id?: number
  lockVersion?: number
  opportunityId?: number
  contractId?: number
  receivablePlanId?: number
  redOfInvoiceId?: number
  allocations?: InvoiceAllocation[]
  code?: string
  requestKey?: string
  invoiceNo?: string | null
  invoiceType?: string
  buyerPartyId?: number
  amount?: number | string
  taxRate?: number | string | null
  currency?: string
  issuedDate?: string | null
  status?: string
  voidReason?: string | null
  ownerUserId?: number | null
  attachmentFileIds?: string | null
  remark?: string | null
  createTime?: number | string
}

export interface InvoiceAllocation {
  receivablePlanId: number
  amount: number | string
}

export interface InvoiceRedOffsetRequest {
  invoiceId: number
  invoiceNo: string
  issuedDate: string
  amount: number | string
  reason: string
  requestKey: string
  allocations?: InvoiceAllocation[]
}

export interface InvoiceIssueRequest {
  id: number
  lockVersion: number
  invoiceNo: string
  issuedDate: string
  attachmentFileIds?: string
}

export const InvoiceApi = {
  allocations: async (id: number): Promise<InvoiceAllocation[]> =>
    await request.get({ url: '/channel/invoice/allocations', params: { id } }),
  redOffset: async (data: InvoiceRedOffsetRequest) =>
    await request.post({ url: '/channel/invoice/red-offset', data }),
  getInvoicePage: async (params: any) => {
    return await request.get({ url: `/channel/invoice/page`, params })
  },
  getInvoice: async (id: number) => {
    return await request.get<Invoice>({ url: `/channel/invoice/get?id=` + id })
  },
  /** 新增或修改待开票草稿 */
  saveDraft: async (data: Invoice) => {
    return await request.post({ url: `/channel/invoice/save-draft`, data })
  },
  /** 登记已开票：发票号码 + 开票日期 */
  issue: async (data: InvoiceIssueRequest) => {
    return await request.post({ url: `/channel/invoice/issue`, data })
  },
  /** 作废/红冲（需原因） */
  voidInvoice: async (data: ChannelStatusRequest) => {
    return await request.post({ url: `/channel/invoice/void`, data })
  },
  // 补录发票号（导入补登的发票）
  updateInvoiceNo: async (id: number, lockVersion: number, invoiceNo: string) => {
    return await request.put({
      url: `/channel/invoice/update-no`,
      params: { id, lockVersion, invoiceNo }
    })
  }
}
