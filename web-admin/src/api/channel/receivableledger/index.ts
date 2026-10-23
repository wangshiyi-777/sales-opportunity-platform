import request from '@/config/axios'

/** 回款台账一行（一份已签本方合同） */
export interface ReceivableLedger {
  contractId: number
  opportunityId?: number | null
  opportunityName?: string | null
  channelPartyId?: number | null
  channelName?: string | null
  contractAmount?: number | string | null
  invoiced?: number | string | null
  received?: number | string | null
  uninvoiced?: number | string | null
  invoicedUnreceived?: number | string | null
  overdue?: number | string | null
  /** signed_not_invoiced / invoiced_not_received / overdue / settled */
  stuckWhere?: string | null
  stuckDays?: number | null
  /** invoice / receipt / allocation */
  nextAction?: string | null
}

export interface ReceivableLedgerSummary {
  contractAmount?: number | string | null
  received?: number | string | null
  invoicedUnreceived?: number | string | null
  overdue?: number | string | null
  counts?: Record<string, number>
}

export interface ReceivableLedgerUnallocated {
  receiptId: number
  opportunityId?: number | null
  opportunityName?: string | null
  amount?: number | string | null
  unallocated?: number | string | null
  receivedTime?: string | null
}

export interface ReceivableLedgerInvoiceNo {
  invoiceId: number
  opportunityId?: number | null
  opportunityName?: string | null
  amount?: number | string | null
  issuedDate?: string | null
  lockVersion?: number | null
}

/** 回款台账 */
export const ReceivableLedgerApi = {
  list: async (params: {
    pageNo: number
    pageSize: number
    focus?: string
    channelPartyId?: number
    keyword?: string
  }) => await request.get({ url: '/channel/receivable-ledger/list', params }),
  summary: async (): Promise<ReceivableLedgerSummary> =>
    await request.get({ url: '/channel/receivable-ledger/summary' }),
  unallocated: async (channelPartyId?: number): Promise<ReceivableLedgerUnallocated[]> =>
    await request.get({
      url: '/channel/receivable-ledger/unallocated',
      params: { channelPartyId }
    }),
  invoiceNoMissing: async (channelPartyId?: number): Promise<ReceivableLedgerInvoiceNo[]> =>
    await request.get({
      url: '/channel/receivable-ledger/invoice-no-missing',
      params: { channelPartyId }
    })
}
