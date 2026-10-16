import request from '@/config/axios'

/** 招投标日历事件（第 48 条） */
export interface BidCalendarEvent {
  date: string
  /** opportunity_sign 预计签约、receivable_due 应收到期、promise_due 承诺到期、contract_signed 合同签署 */
  type: string
  title: string
  refId: number
}

export const BID_CALENDAR_TYPES: { value: string; label: string; color: string }[] = [
  { value: 'opportunity_sign', label: '预计签约', color: '#409eff' },
  { value: 'receivable_due', label: '应收到期', color: '#e6a23c' },
  { value: 'promise_due', label: '承诺到期', color: '#f56c6c' },
  { value: 'contract_signed', label: '合同签署', color: '#67c23a' }
]

export const bidCalendarTypeLabel = (type: string) =>
  BID_CALENDAR_TYPES.find((item) => item.value === type)?.label ?? type

export const BidCalendarApi = {
  events: async (from: string, to: string): Promise<BidCalendarEvent[]> =>
    await request.get({ url: `/channel/bid-calendar`, params: { from, to } })
}
