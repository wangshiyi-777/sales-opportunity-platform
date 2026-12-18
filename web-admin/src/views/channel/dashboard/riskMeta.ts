import type { DashboardRisk } from '@/api/channel/dashboard'

/** 工作台待办提醒类型的展示元数据（标签 + 标签色） */
export const RISK_META: {
  kind: string
  label: string
  tagType: 'primary' | 'warning' | 'danger' | 'success' | 'info'
}[] = [
  { kind: 'planned_follow_up', label: '计划跟进', tagType: 'primary' },
  { kind: 'unplanned_receivable', label: '待排应收', tagType: 'warning' },
  { kind: 'receivable_due_soon', label: '应收临期', tagType: 'warning' },
  { kind: 'contract_promise_due', label: '承诺打款到期', tagType: 'warning' },
  { kind: 'deduction_pending_approval', label: '平账待审批', tagType: 'primary' },
  { kind: 'stale_opportunity', label: '商机停滞', tagType: 'warning' },
  { kind: 'solution_feedback', label: '方案无反馈', tagType: 'warning' },
  { kind: 'quote_feedback', label: '报价无反馈', tagType: 'warning' },
  { kind: 'own_contract_unsigned', label: '本方合同未签', tagType: 'danger' },
  { kind: 'overdue_receivable', label: '逾期回款', tagType: 'danger' },
  { kind: 'unconfirmed_change', label: '变更未确认', tagType: 'primary' },
  { kind: 'signed_not_invoiced', label: '签了未开票', tagType: 'warning' },
  { kind: 'invoiced_not_received', label: '开了未回款', tagType: 'danger' },
  { kind: 'annual_fee', label: '年费与续签', tagType: 'primary' },
  { kind: 'debt_promise_due', label: '还款承诺到期', tagType: 'danger' },
  { kind: 'debt_limitation', label: '诉讼时效', tagType: 'danger' },
  { kind: 'payable_due', label: '应付可付款', tagType: 'primary' },
  { kind: 'accepted_not_invoiced', label: '验收了未开票', tagType: 'warning' },
  { kind: 'dev_stale', label: '开发停滞', tagType: 'warning' },
  { kind: 'review_blocker', label: '严重问题未处理', tagType: 'danger' },
  { kind: 'milestone_due', label: '里程碑快到期', tagType: 'warning' },
  { kind: 'milestone_overdue', label: '里程碑超期', tagType: 'danger' }
]

export const STAGNANT_KIND = 'stagnant_opportunity'

/** 待办类型 → 视角归属：切视角时「今天要做的」只留本视角的活 */
export type RiskLens = 'all' | 'sales' | 'delivery' | 'finance'

const KIND_LENS: Record<string, RiskLens> = {
  planned_follow_up: 'sales',
  stale_opportunity: 'sales',
  solution_feedback: 'sales',
  quote_feedback: 'sales',
  own_contract_unsigned: 'sales',
  annual_fee: 'sales',
  unconfirmed_change: 'delivery',
  dev_stale: 'delivery',
  review_blocker: 'delivery',
  milestone_due: 'delivery',
  milestone_overdue: 'delivery',
  unplanned_receivable: 'finance',
  receivable_due_soon: 'finance',
  contract_promise_due: 'finance',
  deduction_pending_approval: 'finance',
  overdue_receivable: 'finance',
  signed_not_invoiced: 'finance',
  invoiced_not_received: 'finance',
  debt_promise_due: 'finance',
  debt_limitation: 'finance',
  payable_due: 'finance',
  accepted_not_invoiced: 'finance'
}

/** 认不出的类型归到「全部」，任何视角下都不藏起来 */
export const lensOfKind = (kind: string): RiskLens => KIND_LENS[kind] ?? 'all'

export const riskMeta = (kind: string) => RISK_META.find((meta) => meta.kind === kind)

export const priorityOf = (kind: string) => {
  if (kind === STAGNANT_KIND) return 99
  if (/recv|invoice|contract|repay|debt|receipt|milestone|accept/.test(kind)) return 0
  return 10
}

export const rowTitle = (row: DashboardRisk) => {
  if (row.opportunityName) return row.opportunityName
  return row.title.replace(/^[^：:]{2,12}[：:]/, '') || row.title
}

const DAY = 24 * 3600 * 1000
export const overdueDays = (due?: number | string) => {
  if (!due) return 0
  return Math.floor((Date.now() - new Date(due).getTime()) / DAY)
}
export const dueText = (due?: number | string) => {
  if (!due) return '-'
  const days = overdueDays(due)
  return days > 0 ? `超 ${days} 天` : days === 0 ? '今天' : `${-days} 天后`
}
export const dueTone = (due?: number | string) => {
  const days = overdueDays(due)
  return days > 0 ? 'is-late' : days >= -2 ? 'is-soon' : ''
}
