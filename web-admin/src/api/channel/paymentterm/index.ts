import request from '@/config/axios'

/** 付款条款对比分桶 */
export interface PaymentTermBucket {
  /** none/one/two/multi */
  bucket: string
  label: string
  contractCount: number
  planCount: number
  amount: number
  avgCollectionDays?: number | null
  avgPaymentTermDays?: number | null
}

export const PaymentTermApi = {
  analysis: async (): Promise<PaymentTermBucket[]> =>
    await request.get({ url: `/channel/payment-term-analysis` })
}
