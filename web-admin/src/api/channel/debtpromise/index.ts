import request from '@/config/axios'

/** 还款承诺 */
export interface DebtPromise {
  id?: number
  channelPartyId?: number | null
  channelName?: string | null
  contactName?: string | null
  amount?: number | null
  promisedDate: string
  madeDate?: string | null
  written?: boolean
  source?: string | null
  fileIds?: string | null
  status?: DebtPromiseStatus
  displayStatus?: string
  fulfilledAmount?: number | null
  fulfilledDate?: string | null
  daysLeft?: number
  creator?: string
}

export type DebtPromiseStatus = 'open' | 'partial' | 'fulfilled' | 'broken' | 'cancelled'

export const DEBT_PROMISE_STATUSES: { value: DebtPromiseStatus; label: string }[] = [
  { value: 'open', label: '待兑现' },
  { value: 'partial', label: '部分兑现' },
  { value: 'fulfilled', label: '已兑现' },
  { value: 'broken', label: '未兑现' },
  { value: 'cancelled', label: '取消' }
]

export const debtPromiseStatusLabel = (value?: string | null) =>
  DEBT_PROMISE_STATUSES.find((item) => item.value === value)?.label ?? value ?? ''

/** 渠道承诺兑现情况 */
export interface DebtPromiseStats {
  channelPartyId?: number | null
  channelName?: string | null
  dueCount: number
  onTimeCount: number
  lateCount: number
  brokenCount: number
  onTimeRate?: number | null
  averageDelayDays?: number | null
  openCount: number
  openAmount: number
}

/** 到期提醒 */
export interface DebtPromiseReminder {
  id: number
  channelPartyId?: number | null
  channelName?: string | null
  contactName?: string | null
  amount?: number | null
  promisedDate: string
  daysLeft: number
  remindKind: 'due_soon' | 'due_today' | 'overdue'
  written?: boolean
  source?: string | null
}

export const DebtPromiseApi = {
  list: async (params?: { channelPartyId?: number; status?: string }): Promise<DebtPromise[]> =>
    await request.get({ url: `/channel/debt-promise/list`, params }),
  create: async (data: DebtPromise) =>
    await request.post({ url: `/channel/debt-promise/create`, data }),
  update: async (data: DebtPromise) =>
    await request.put({ url: `/channel/debt-promise/update`, data }),
  remove: async (id: number) =>
    await request.delete({ url: `/channel/debt-promise/delete?id=` + id }),
  stats: async (channelPartyId?: number): Promise<DebtPromiseStats[]> =>
    await request.get({ url: `/channel/debt-promise/stats`, params: { channelPartyId } }),
  dueReminders: async (channelPartyId?: number): Promise<DebtPromiseReminder[]> =>
    await request.get({ url: `/channel/debt-promise/due-reminders`, params: { channelPartyId } })
}
