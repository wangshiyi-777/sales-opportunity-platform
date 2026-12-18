import dayjs from 'dayjs'
import type { ReceivableLedger } from '@/api/channel/receivableledger'

/** 导出用完整时间（YYYY-MM-DD HH:mm），对账要精确到分钟；页面仍用日期短格式 */
export const formatExportTime = (value?: number | string | null) => {
  if (value === undefined || value === null || value === '') return ''
  const d = dayjs(value)
  return d.isValid() ? d.format('YYYY-MM-DD HH:mm') : ''
}

/** 到账距今天数：财务判断哪笔压得最久 */
export const daysAgo = (value?: number | string | null) => {
  if (value === undefined || value === null || value === '') return null
  // F-24：后端刚时间可能是 epoch 毫秒，也可能是日期串，两种都要认，别把毫秒当字符串解析成 Invalid Date
  const t = dayjs(value).valueOf()
  if (Number.isNaN(t)) return null
  return Math.max(0, Math.floor((Date.now() - t) / 86400000))
}

/**
 * 七期 A-08：资金微轨百分比（已收 / 合同额、已开票 / 合同额）。
 * 分母为空或 0 时给 0，绝不当 0 算出一条满轨。
 */
export const rateOf = (part?: number | string | null, whole?: number | string | null) => {
  const p = Number(part ?? 0)
  const w = Number(whole ?? 0)
  if (!w || !Number.isFinite(p) || !Number.isFinite(w)) return 0
  return Math.max(0, Math.min(100, Math.round((p / w) * 100)))
}

export const percent = (value?: number | string | null, base?: number | string | null) => {
  const total = Number(base ?? 0)
  return total > 0 ? Math.min(100, Math.round((Number(value ?? 0) / total) * 100)) : 0
}

export const stuckLabel = (where?: string | null) =>
  (
    ({
      signed_not_invoiced: '签了未开票',
      invoiced_not_received: '开票未收',
      overdue: '逾期',
      due_soon: '快到期',
      settled: '已收齐'
    }) as Record<string, string>
  )[where ?? ''] ?? '—'

export const stuckTagType = (where?: string | null) =>
  where === 'overdue'
    ? 'danger'
    : where === 'invoiced_not_received'
      ? 'warning'
      : where === 'signed_not_invoiced'
        ? 'primary'
        : 'success'

export const TOUCH_KEY = 'channel-ledger-touched-v1'
export const readTouched = (): Record<string, string> => {
  try {
    return JSON.parse(localStorage.getItem(TOUCH_KEY) ?? '{}') || {}
  } catch {
    return {}
  }
}
export const isoWeekKey = (date: Date) => {
  const d = new Date(Date.UTC(date.getFullYear(), date.getMonth(), date.getDate()))
  const dayNum = d.getUTCDay() || 7
  d.setUTCDate(d.getUTCDate() + 4 - dayNum)
  const yearStart = new Date(Date.UTC(d.getUTCFullYear(), 0, 1))
  const week = Math.ceil(((d.getTime() - yearStart.getTime()) / 86400000 + 1) / 7)
  return `${d.getUTCFullYear()}-W${week}`
}
export const touchedThisWeek = (contractId?: number | null) =>
  !!contractId && readTouched()[String(contractId)] === isoWeekKey(new Date())

/** P-07：点指标带 = 切到对应筛选（再点一次回到全部） */
export const FOCUS = [
  { value: 'all', label: '全部未收齐' },
  { value: 'signed_not_invoiced', label: '签了未开票' },
  { value: 'invoiced_not_received', label: '开票未收' },
  { value: 'overdue', label: '逾期' },
  { value: 'unallocated', label: '到账未核销' },
  { value: 'invoice_no_missing', label: '发票号待补' }
]

/** 可复制的筛选清单：标题、取数口径、金额列（含默认「全部未收齐」，否则导出按钮可点但静默无反应） */
export const COPY_FOCUS: Record<string, { title: string; amount: (row: ReceivableLedger) => number }> = {
  all: {
    title: '全部未收齐',
    amount: (row) => Number(row.contractAmount ?? 0) - Number(row.received ?? 0)
  },
  overdue: { title: '逾期未收', amount: (row) => Number(row.overdue ?? 0) },
  invoiced_not_received: { title: '开票未收', amount: (row) => Number(row.invoicedUnreceived ?? 0) },
  signed_not_invoiced: { title: '签了未开票', amount: (row) => Number(row.uninvoiced ?? 0) }
}

/** 导出与复制的单次上限：超过时必须提示，避免静默截断让人以为导全了 */
export const EXPORT_LIMIT = 1000
/** 与后端 LEDGER_RECORD_LIMIT 对齐：记录型列表的单次上限 */
export const RECORD_LIMIT = 500
export const COPY_LIMIT = 200
