import type { ReceivableLedger } from '@/api/channel/receivableledger'
import { formatWan } from '../components/useChannelFormat'

/**
 * E-66：回款台账「催收优先级」。
 *
 * 思路借自 AR 催收打分：不是只看逾期天数，而是同时看「欠多少、拖多久、上次什么时候催的」。
 * 一个 30 天的大额单，比 90 天的小单更该先打——但拖了 90 天还没催过的，同样得排前面。
 *
 * 三档打分（0~100）：
 *   ① 逾期 40 分：0~7 天 10，8~30 天 25，>30 天 40；
 *   ② 金额 40 分：按「逾期额 / 台账里最高逾期额」线性给分（看不到金额时这一档不参与）；
 *   ③ 催过没有 20 分：从没催 20，超过 14 天没催 12，其余 0。
 * 三条理由都要能说人话，悬停时给用户看。
 */
export interface PriorityScore {
  score: number
  level: 'high' | 'medium' | 'low'
  overdueDays: number
  reasons: string[]
}

const daysBetween = (from?: string | null) => {
  if (!from) return 0
  const time = new Date(`${String(from).slice(0, 10)}T00:00:00`).getTime()
  if (Number.isNaN(time)) return 0
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return Math.max(0, Math.floor((today.getTime() - time) / 86400000))
}

/** 这一单催收的「欠多少」：逾期优先，其次开票未收、未开票 */
export const chaseAmount = (row: ReceivableLedger) =>
  Math.max(0, Number(row.overdue ?? 0)) ||
  Math.max(0, Number(row.invoicedUnreceived ?? 0)) ||
  Math.max(0, Number(row.uninvoiced ?? 0))

export const scoreLedger = (
  rows: ReceivableLedger[],
  row: ReceivableLedger,
  options: { showAmount: boolean }
): PriorityScore => {
  const overdueDays = row.stuckDays != null ? Number(row.stuckDays) : daysBetween(row.primarySince)
  const reasons: string[] = []
  let score = 0

  // ① 逾期时长
  if (overdueDays > 30) {
    score += 40
    reasons.push(`逾期 ${overdueDays} 天，已进老账`)
  } else if (overdueDays > 7) {
    score += 25
    reasons.push(`逾期 ${overdueDays} 天`)
  } else if (overdueDays > 0) {
    score += 10
    reasons.push(`刚逾期 ${overdueDays} 天`)
  }

  // ② 金额档（看不到金额时不参与，避免把「没钱」和「钱少」混为一谈）
  if (options.showAmount) {
    const max = rows.reduce((acc, item) => Math.max(acc, chaseAmount(item)), 0)
    const amount = chaseAmount(row)
    if (max > 0 && amount > 0) {
      score += Math.round((amount / max) * 40)
      reasons.push(`这一笔还欠 ${formatWan(amount)}`)
    }
  }

  // ③ 催过没有
  const daysSinceTouch = row.daysSinceLastTouch
  if (daysSinceTouch == null) {
    score += 20
    reasons.push('还没催过')
  } else if (daysSinceTouch > 14) {
    score += 12
    reasons.push(`${daysSinceTouch} 天没催了`)
  }

  return {
    score: Math.min(100, score),
    level: score >= 70 ? 'high' : score >= 40 ? 'medium' : 'low',
    overdueDays,
    reasons: reasons.length ? reasons : ['暂无明显紧迫信号']
  }
}

/** 列表按优先级排序：分高在前，同分按逾期天数 */
export const sortByPriority = (rows: ReceivableLedger[], showAmount: boolean) =>
  rows.slice().sort((a, b) => {
    const left = scoreLedger(rows, a, { showAmount })
    const right = scoreLedger(rows, b, { showAmount })
    if (right.score !== left.score) return right.score - left.score
    return right.overdueDays - left.overdueDays
  })
