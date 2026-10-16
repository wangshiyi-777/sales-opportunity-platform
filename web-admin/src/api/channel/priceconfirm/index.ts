import request from '@/config/axios'

export const PriceConfirmApi = {
  letter: async (opportunityId: number): Promise<string> =>
    await request.get({ url: `/channel/price-confirm/letter`, params: { opportunityId } }),
  confirm: async (data: {
    opportunityId: number
    confirmer: string
    evidenceType?: 'document' | 'chat'
    letter?: string
    amount?: number | null
    requestKey?: string
  }) => await request.post({ url: `/channel/price-confirm/confirm`, data })
}
