import request from '@/config/axios'

/** 时间投入 */
export interface TimeEntry {
  id?: number
  userId?: number | null
  userName?: string | null
  weekStart?: string | null
  hours: number | string
  category: string
  remark?: string | null
}

export interface TimeEntryCategoryHours {
  category: string
  hours: number
}

export interface TimeEntrySummary {
  weekStart: string
  totalHours: number
  receivedAmount: number
  returnPerHour?: number | null
  byCategory: TimeEntryCategoryHours[]
}

export const TIME_ENTRY_CATEGORIES: { value: string; label: string }[] = [
  { value: 'follow_up', label: '跟进' },
  { value: 'bid', label: '投标' },
  { value: 'delivery', label: '交付' },
  { value: 'collection', label: '催款' },
  { value: 'internal', label: '内部' },
  { value: 'other', label: '其他' }
]

export const timeEntryCategoryLabel = (value?: string) =>
  TIME_ENTRY_CATEGORIES.find((item) => item.value === value)?.label ?? value ?? ''

export const TimeEntryApi = {
  list: async (params?: { week?: string; userId?: number }): Promise<TimeEntry[]> =>
    await request.get({ url: `/channel/time-entry/list`, params }),
  create: async (data: TimeEntry) =>
    await request.post({ url: `/channel/time-entry/create`, data }),
  remove: async (id: number) =>
    await request.delete({ url: `/channel/time-entry/delete?id=` + id }),
  summary: async (week?: string): Promise<TimeEntrySummary> =>
    await request.get({ url: `/channel/time-entry/summary`, params: { week } })
}
