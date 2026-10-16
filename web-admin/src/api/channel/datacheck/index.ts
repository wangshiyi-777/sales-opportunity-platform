import request from '@/config/axios'

export interface DataCheckItem {
  key: string
  label: string
  count: number
  /** ok 达标、warn 需补录 */
  level: 'ok' | 'warn' | string
  hint?: string | null
}

export interface DataCheckSummary {
  asOfDate?: string | null
  opportunityCount: number
  contractCount: number
  receiptCount: number
  promiseCount: number
  collectionLogCount: number
  checks: DataCheckItem[]
}

export const DataCheckApi = {
  summary: async (): Promise<DataCheckSummary> =>
    await request.get({ url: `/channel/data-check/summary` })
}
