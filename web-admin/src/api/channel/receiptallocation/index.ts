import request from '@/config/axios'

/** 到账与应收计划核销信息 */
export interface ReceiptAllocation {
  id?: number
  receiptId?: number
  receivablePlanId?: number
  amount?: number | string
  status?: string
  allocatedBy?: number
  allocatedTime?: string
  reversedBy?: number | null
  reversedTime?: string | null
  reversalReason?: string | null
  requestKey?: string
  createTime?: string
}

/** 核销请求 */
export interface ReceiptAllocationSaveRequest {
  receiptId: number
  receivablePlanId: number
  amount: number | string
  status?: string
  allocatedBy?: number
  allocatedTime?: string
  requestKey: string
}

/** 冲销请求 */
export interface ReceiptAllocationReverseRequest {
  id: number
  reason: string
}

// 到账与应收计划核销 API
export const ReceiptAllocationApi = {
  // 查询到账与应收计划核销分页
  getReceiptAllocationPage: async (params: any) => {
    return await request.get({ url: `/channel/receipt-allocation/page`, params })
  },

  // 查询到账与应收计划核销详情
  getReceiptAllocation: async (id: number) => {
    return await request.get<ReceiptAllocation>({ url: `/channel/receipt-allocation/get?id=` + id })
  },

  // 到账与应收计划核销
  allocateReceiptAllocation: async (data: ReceiptAllocationSaveRequest) => {
    return await request.post({ url: `/channel/receipt-allocation/allocate`, data })
  },

  // 到账与应收计划冲销
  reverseReceiptAllocation: async (data: ReceiptAllocationReverseRequest) => {
    return await request.post({ url: `/channel/receipt-allocation/reverse`, data })
  },

  // 导出到账与应收计划核销 Excel
  exportReceiptAllocation: async (params) => {
    return await request.download({ url: `/channel/receipt-allocation/export-excel`, params })
  }
}
