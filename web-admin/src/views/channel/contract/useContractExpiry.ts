import type { Contract } from '@/api/channel/contract'

/**
 * 已签的合同过了约定到期日就是逾期：几天没续、没终止，等于裸奔（按年合同同样是 signed）。
 * 草稿 / 待签 / 已终止不提醒（还没生效或已经收口），没填到期日也不提醒。
 */
export const expiredDays = (row: Contract): number => {
  if (!row.endDate || String(row.status ?? '') !== 'signed') return 0
  const due = new Date(`${String(row.endDate).slice(0, 10)}T00:00:00`)
  if (Number.isNaN(due.getTime())) return 0
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  const days = Math.floor((today.getTime() - due.getTime()) / 86_400_000)
  return days > 0 ? days : 0
}

/** 已签合同的到期日还剩几天：只在 60 天内（含今天）给提示，再远不打扰；已过期交给 expiredDays */
export const dueSoonDays = (row: Contract): number | null => {
  if (!row.endDate || String(row.status ?? '') !== 'signed') return null
  const due = new Date(`${String(row.endDate).slice(0, 10)}T00:00:00`)
  if (Number.isNaN(due.getTime())) return null
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  const days = Math.round((due.getTime() - today.getTime()) / 86_400_000)
  return days >= 0 && days <= 60 ? days : null
}
