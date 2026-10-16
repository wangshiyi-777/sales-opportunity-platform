import request from '@/config/axios'

/** 诉讼时效参考 */
export interface DebtLimitation {
  channelPartyId?: number | null
  channelName?: string | null
  owedAmount: number
  startDate?: string | null
  dueDate?: string | null
  remainingMonths?: number | null
  urgent?: boolean | null
  debtSince?: string | null
  statementConfirmed?: string | null
  writtenPromise?: string | null
  lastClaim?: string | null
  lastRepayment?: string | null
}

export const DebtLimitationApi = {
  summary: async (): Promise<DebtLimitation[]> =>
    await request.get({ url: `/channel/debt-limitation/summary` })
}
