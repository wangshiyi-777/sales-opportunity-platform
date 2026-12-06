import request from '@/config/axios'

/** 诉讼时效参考 */
export interface DebtLimitation {
  channelPartyId?: number | null
  channelName?: string | null
  owedAmount: number
  startDate?: string | null
  dueDate?: string | null
  remainingMonths?: number | null
  /** 剩余天数；为负表示已经过了到期参考日 */
  remainingDays?: number | null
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
