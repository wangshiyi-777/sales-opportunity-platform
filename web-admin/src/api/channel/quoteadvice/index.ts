import request from '@/config/axios'

/** 报价建议 */
export interface QuoteAdvice {
  opportunityId: number
  opportunityName?: string | null
  channelPartyId?: number | null
  channelName?: string | null
  costPrice?: number | null
  agreedPrice?: number | null
  /** 同渠道历史平均压价幅度 */
  avgCutRate?: number | null
  /** 建议报价 */
  suggestedPrice?: number | null
  suggestedLow?: number | null
  suggestedHigh?: number | null
  sampleCount?: number
  notes?: string | null
}

export const QuoteAdviceApi = {
  opportunity: async (opportunityId: number): Promise<QuoteAdvice> =>
    await request.get({ url: `/channel/quote-advice/opportunity`, params: { opportunityId } })
}
