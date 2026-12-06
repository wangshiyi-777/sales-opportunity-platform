import request from '@/config/axios'

/** 最终客户回款 */
export interface EndCustomerPayment {
  id?: number
  opportunityId: number
  opportunityName?: string | null
  payDate: string
  amount: number | string
  source: EndCustomerSource
  remark?: string | null
  fileIds?: string | null
  creator?: string
  createTime?: string
  /** 幂等键：同一次登记重复提交只落一笔（后端按它去重） */
  requestKey?: string
}

export type EndCustomerSource = 'telecom' | 'public' | 'customer'

export const END_CUSTOMER_SOURCES: { value: EndCustomerSource; label: string }[] = [
  { value: 'telecom', label: '电信告知' },
  { value: 'public', label: '公开信息' },
  { value: 'customer', label: '客户告知' }
]

export const endCustomerSourceLabel = (source?: string | null) =>
  END_CUSTOMER_SOURCES.find((item) => item.value === source)?.label ?? source ?? ''

export const EndCustomerPaymentApi = {
  list: async (opportunityId?: number): Promise<EndCustomerPayment[]> =>
    await request.get({ url: `/channel/end-customer-payment/list`, params: { opportunityId } }),
  create: async (data: EndCustomerPayment) =>
    await request.post({ url: `/channel/end-customer-payment/create`, data }),
  remove: async (id: number) =>
    await request.delete({ url: `/channel/end-customer-payment/delete?id=` + id })
}
