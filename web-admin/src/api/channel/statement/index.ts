import request from '@/config/axios'

/** 对账单快照（生成时冻结） */
export interface StatementSnapshot {
  statementNo: string
  ourName: string
  channelPartyId?: number | null
  channelName: string
  asOfDate: string
  generatedTime: string
  projects: {
    opportunityId: number
    name: string
    costPrice?: number | null
    agreedPrice?: number | null
    contractAmount?: number | null
    costGap: number
    collectionGap: number
    subtotal: number
    evidence?: string | null
  }[]
  negatives: {
    name: string
    agreedPrice?: number | null
    contractAmount?: number | null
    amount: number
  }[]
  retained: {
    projectAmount: number
    inAmount: number
    outAmount: number
    balance: number
    projects: { name: string; amount: number; origin: string }[]
    entries: { date: string; direction: 'in' | 'out'; amount: number; purpose?: string | null }[]
  }
  repayments: { date: string; amount: number; remark?: string | null }[]
  totals: {
    costGap: number
    collectionGap: number
    owed: number
    repaid: number
    outstanding: number
  }
  notes: string[]
}

export interface Statement {
  id: number
  statementNo: string
  channelPartyId?: number | null
  channelName: string
  asOfDate: string
  totalOwed: number
  /** draft 草稿、sent 已发出、confirmed 对方确认、disputed 有异议、void 作废 */
  status: 'draft' | 'sent' | 'confirmed' | 'disputed' | 'void'
  sentTime?: number | null
  confirmedDate?: string | null
  confirmBy?: string | null
  confirmFileIds?: string | null
  disputeNote?: string | null
  creator?: string
  createTime?: number
  snapshot?: StatementSnapshot
}

export const STATEMENT_STATUS: Record<
  string,
  { label: string; type: 'info' | 'primary' | 'success' | 'warning' | 'danger' }
> = {
  draft: { label: '草稿', type: 'info' },
  sent: { label: '已发出', type: 'primary' },
  confirmed: { label: '对方确认', type: 'success' },
  disputed: { label: '有异议', type: 'warning' },
  void: { label: '作废', type: 'info' }
}

export const StatementApi = {
  preview: async (data: {
    channelPartyId?: number
    asOfDate?: string
    ourName?: string
  }): Promise<StatementSnapshot> =>
    await request.post({ url: `/channel/debt/statement/preview`, data }),
  create: async (data: {
    channelPartyId?: number
    asOfDate?: string
    ourName?: string
    requestKey?: string
  }): Promise<number> => await request.post({ url: `/channel/debt/statement/create`, data }),
  list: async (channelPartyId?: number): Promise<Statement[]> =>
    await request.get({ url: `/channel/debt/statement/list`, params: { channelPartyId } }),
  get: async (id: number): Promise<Statement> =>
    await request.get({ url: `/channel/debt/statement/get`, params: { id } }),
  status: async (data: {
    id: number
    status: 'sent' | 'confirmed' | 'disputed' | 'void'
    confirmBy?: string
    confirmedDate?: string
    fileIds?: string
    note?: string
  }) => await request.put({ url: `/channel/debt/statement/status`, data })
}
