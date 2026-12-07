import request from '@/config/axios'
import type { ReceivablePlan } from '@/api/channel/receivableplan'

/**
 * 「请查到账」指令的自动配对：按拿到的金额，在合同各期里找出最该核销的那一期。
 *
 * 只在本地按已知数据算（各期金额、已开票、已核销、到期日），不打新接口：
 * 财务点开指令时已经在看这一单，多打一次接口只会让面板慢一拍。
 */
export interface MatchPlan {
  plan: ReceivablePlan
  /** 未被收清的部分（元） */
  outstanding: number
  /** 与报称金额的差额（元）：正数=还差，负数=多报 */
  diff: number
  /** 匹配理由：exact 金额完全吻合 / near 差额在 1 元内（手续费） / due 到期最近 / none */
  reason: 'exact' | 'near' | 'due' | 'none'
  /** 给卡片右上角的短标 */
  label: string
  tone: 'success' | 'warning' | 'primary' | 'info'
}

const cents = (value: unknown) => Math.round(Number(value ?? 0) * 100)

/** 这一期还欠多少：金额 − 已核销 − 已批扣减 */
export const outstandingOf = (row: ReceivablePlan) => {
  const amount = cents(row.amount)
  const received = cents(row.allocatedAmount) + cents(row.deductedAmount)
  return Math.max(0, amount - received)
}

const dueTime = (row: ReceivablePlan) => {
  if (!row.dueDate) return Number.POSITIVE_INFINITY
  const time = new Date(`${String(row.dueDate).slice(0, 10)}T00:00:00`).getTime()
  return Number.isNaN(time) ? Number.POSITIVE_INFINITY : time
}

/**
 * 从合同的有效期次里挑出「这笔钱最可能对应哪一期」：
 *  1) 未收部分与报称金额完全相等的，取到期最早的那期（多期都吻合时先收老的）；
 *  2) 差额 ≤ 1 元的（常见是银行手续费 5/10/20 元被扣）；
 *  3) 否则取已到期、未收清里到期最早的一期，标「按到期匹配」；
 *  4) 都没有就返回 null，前端不给高亮，改让人自己点。
 */
export const matchReceiptPlan = (plans: ReceivablePlan[], requestedAmount: number): MatchPlan | null => {
  const active = plans
    .filter((row) => row.status === 'active')
    .map((plan) => ({ plan, outstanding: outstandingOf(plan) }))
    .filter((row) => row.outstanding > 0)
    .sort((a, b) => dueTime(a.plan) - dueTime(b.plan) || (a.plan.installmentNo ?? 0) - (b.plan.installmentNo ?? 0))
  if (!active.length) return null
  const target = cents(requestedAmount)

  const exact = active.find((row) => row.outstanding === target)
  if (exact) {
    return {
      plan: exact.plan,
      outstanding: exact.outstanding / 100,
      diff: 0,
      reason: 'exact',
      label: '金额完全吻合',
      tone: 'success'
    }
  }
  const near = active.find((row) => Math.abs(row.outstanding - target) <= 100)
  if (near) {
    return {
      plan: near.plan,
      outstanding: near.outstanding / 100,
      diff: (near.outstanding - target) / 100,
      reason: 'near',
      label: `差 ${((near.outstanding - target) / 100).toFixed(2)} 元`,
      tone: 'warning'
    }
  }
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  const due = active.find((row) => dueTime(row.plan) <= today.getTime()) ?? active[0]
  return {
    plan: due.plan,
    outstanding: due.outstanding / 100,
    diff: (due.outstanding - target) / 100,
    reason: 'due',
    label: `按到期匹配 · 还差 ${(due.outstanding / 100).toFixed(2)}`,
    tone: 'primary'
  }
}

/**
 * 导航角标：财务容器页左侧各子页的「待处理」条数。
 * 没有处理权限的账号不拉接口，直接 0，避免普通账号每次打开财务页都多打两个请求。
 */
export const NavigationBadgeApi = {
  /** 待开票 / 待查账指令数 */
  pendingInstructions: async (): Promise<{ invoice: number; receipt: number }> => {
    const list = await request.get<unknown[]>({ url: '/channel/finance-instruction/pending' })
    const rows = (list ?? []) as { instruction_type?: string }[]
    return {
      invoice: rows.filter((row) => row.instruction_type === 'issue_invoice').length,
      receipt: rows.filter((row) => row.instruction_type === 'check_receipt').length
    }
  }
}
