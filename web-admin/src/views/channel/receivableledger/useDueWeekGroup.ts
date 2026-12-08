import type { ReceivableLedger } from '@/api/channel/receivableledger'

/**
 * E-55：回款台账「按到期周分组」。
 *
 * 催款是按周排的：这周该收哪些、下下周排了哪些，比一张按金额排序的大表更好用。
 * 分组的锚点是每行「最早该处理的日期」（primarySince > stuckSince），没有日期归「日期未定」。
 * 默认只展开「已逾期」与「本周」，其余折叠——先看眼前，再往下翻。
 */
export interface WeekGroup {
  key: string
  /** 「已逾期（8 笔）」「本周 12/08–12/14」… */
  label: string
  /** 组里每行欠款的合计（元） */
  amount: number
  rows: ReceivableLedger[]
  /** 默认是否展开 */
  openByDefault: boolean
  /** 逾期组用来标红 */
  tone: 'danger' | 'primary' | 'info'
}

const dayKey = (value?: string | null) => {
  if (!value) return null
  const text = String(value).slice(0, 10)
  return /^\d{4}-\d{2}-\d{2}$/.test(text) ? text : null
}

/** 这一行「最早该处理」的日期：先看主催事项，其次卡住起算 */
export const dueAnchor = (row: ReceivableLedger) =>
  dayKey(row.primarySince) ?? dayKey(row.stuckSince)

/** 把某天所在的周一对齐（周一为一周开始） */
const mondayOf = (text: string) => {
  const date = new Date(`${text}T00:00:00`)
  const day = date.getDay() || 7
  date.setDate(date.getDate() - (day - 1))
  return date
}

const fmt = (date: Date) => `${String(date.getMonth() + 1).padStart(2, '0')}/${String(date.getDate()).padStart(2, '0')}`

const amountOf = (row: ReceivableLedger) =>
  Math.round(Math.max(0, Number(row.overdue ?? 0) || Number(row.invoicedUnreceived ?? 0) || Number(row.uninvoiced ?? 0)) * 100) / 100

export const groupByDueWeek = (rows: ReceivableLedger[], today = new Date()): WeekGroup[] => {
  const startOfToday = new Date(today.getFullYear(), today.getMonth(), today.getDate())
  const thisMonday = mondayOf(`${startOfToday.getFullYear()}-${String(startOfToday.getMonth() + 1).padStart(2, '0')}-${String(startOfToday.getDate()).padStart(2, '0')}`)
  const groups = new Map<string, { label: string; rows: ReceivableLedger[]; tone: WeekGroup['tone']; openByDefault: boolean }>()

  for (const row of rows) {
    const anchor = dueAnchor(row)
    let key: string
    let label: string
    let tone: WeekGroup['tone'] = 'info'
    let openByDefault = false
    if (!anchor) {
      key = 'undated'
      label = '日期未定'
    } else if (new Date(`${anchor}T00:00:00`).getTime() < startOfToday.getTime()) {
      key = 'overdue'
      label = '已逾期'
      tone = 'danger'
      openByDefault = true
    } else {
      const monday = mondayOf(anchor)
      const weekOffset = Math.round((monday.getTime() - thisMonday.getTime()) / (7 * 86400000))
      key = `w${anchor.slice(0, 7)}-${fmt(monday)}`
      const sunday = new Date(monday.getTime() + 6 * 86400000)
      label = weekOffset === 0 ? '本周' : weekOffset === 1 ? '下周' : `${fmt(monday)}–${fmt(sunday)}`
      if (weekOffset === 0) {
        tone = 'primary'
        openByDefault = true
      }
    }
    const group = groups.get(key) ?? { label, rows: [], tone, openByDefault }
    group.rows.push(row)
    groups.set(key, group)
  }

  return [...groups.entries()]
    .map(([key, group]) => ({
      key,
      label: `${group.label} ${group.rows.length} 笔`,
      amount: Math.round(group.rows.reduce((acc, row) => acc + amountOf(row), 0) * 100) / 100,
      rows: group.rows,
      openByDefault: group.openByDefault,
      tone: group.tone
    }))
    .sort((a, b) => {
      // 逾期永远第一、日期未定永远最后，其余按周次先后
      if (a.key === 'overdue') return -1
      if (b.key === 'overdue') return 1
      if (a.key === 'undated') return 1
      if (b.key === 'undated') return -1
      return a.key.localeCompare(b.key)
    })
}
