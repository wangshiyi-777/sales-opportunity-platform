import request from '@/config/axios'

export interface HandoverStatus {
  channelName?: string | null
  asOfDate?: string | null
  projectCount?: number
  contractAmount?: number | null
  receivedAmount?: number | null
  unreceivedAmount?: number | null
  costGapAmount?: number | null
  collectionGapAmount?: number | null
  owedAmount?: number | null
  repaidAmount?: number | null
  outstandingAmount?: number | null
  openPromiseCount?: number
}

export interface HandoverDebt {
  opportunityName?: string | null
  costPrice?: number | null
  agreedPrice?: number | null
  contractAmount?: number | null
  costGap?: number | null
  collectionGap?: number | null
  receivedAmount?: number | null
  retainedProfit?: number | null
  missing?: string | null
}

export interface HandoverPromise {
  contactName?: string | null
  amount?: number | null
  fulfilledAmount?: number | null
  outstandingAmount?: number | null
  promisedDate?: string | null
  status?: string | null
}

export interface HandoverContact {
  name?: string | null
  position?: string | null
  phone?: string | null
  email?: string | null
  primary?: boolean | null
  remark?: string | null
}

export interface HandoverLog {
  id: number
  channelName?: string | null
  opportunityName?: string | null
  contactName?: string | null
  logDate?: string | null
  way?: string | null
  result?: string | null
  nextAction?: string | null
  content?: string | null
}

export interface HandoverPackage {
  channelPartyId?: number | null
  channelName?: string | null
  asOfDate?: string | null
  status?: HandoverStatus
  debts: HandoverDebt[]
  promises: HandoverPromise[]
  contacts: HandoverContact[]
  recentLogs: HandoverLog[]
}

export const HandoverApi = {
  getPackage: async (channelPartyId?: number): Promise<HandoverPackage> =>
    await request.get({ url: `/channel/handover/package`, params: { channelPartyId } }),
  exportExcel: async (channelPartyId?: number) =>
    await request.download({ url: `/channel/handover/export-excel`, params: { channelPartyId } })
}
