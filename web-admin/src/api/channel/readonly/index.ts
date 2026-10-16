import request from '@/config/axios'

export interface ReadonlySummary {
  unsignedCount: number
  signedNotReceivedCount: number
  contractAmount: number
  receivedAmount: number
  unreceivedAmount: number
  outstandingAmount: number
  owedAmount: number
  repaidAmount: number
  projectCount: number
  asOfDate: string
}

export const ReadonlyApi = {
  summary: async (): Promise<ReadonlySummary> =>
    await request.get({ url: `/channel/readonly-view/summary` })
}
