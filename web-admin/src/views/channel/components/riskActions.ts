/** 每类提醒对应的处理动作；做完后风险解除，扫描时待办自动关闭。看板与待办页共用。 */
export const RISK_ACTIONS: Record<
  string,
  { label: string; tab?: string; action?: 'followup' | 'receipt'; collection?: boolean }
> = {
  stale_opportunity: { label: '记跟进', tab: 'followup', action: 'followup' },
  solution_feedback: { label: '看方案', tab: 'solution' },
  quote_feedback: { label: '看报价', tab: 'quote' },
  own_contract_unsigned: { label: '去签合同', tab: 'contract' },
  overdue_receivable: { label: '登记到账', tab: 'receipt', action: 'receipt' },
  invoiced_not_received: { label: '登记到账', tab: 'receipt', action: 'receipt' },
  signed_not_invoiced: { label: '去开票', tab: 'invoice' },
  unconfirmed_change: { label: '确认变更', tab: 'change' },
  annual_fee: { label: '看合同', tab: 'contract' },
  payable_due: { label: '看应付', tab: 'receipt' },
  debt_promise_due: { label: '记催款', collection: true },
  debt_limitation: { label: '记催款', collection: true },
  // 研发闭环新增三类
  accepted_not_invoiced: { label: '去开票', tab: 'invoice' },
  dev_stale: { label: '看研发', tab: 'dev' },
  review_blocker: { label: '看问题', tab: 'dev' },
  // 里程碑：从风险点直接更新进度（完成后触发挂着的应收）
  milestone_due: { label: '更新进度', tab: 'deliver' },
  milestone_overdue: { label: '更新进度', tab: 'deliver' }
}

/** 提醒类型中文名（看板与待办页共用） */
export const RISK_META: Record<string, { label: string; tagType: string }> = {
  stale_opportunity: { label: '跟进超期', tagType: 'info' },
  solution_feedback: { label: '方案无反馈', tagType: 'info' },
  quote_feedback: { label: '报价无反馈', tagType: 'info' },
  own_contract_unsigned: { label: '本方合同未签', tagType: 'warning' },
  overdue_receivable: { label: '应收逾期', tagType: 'danger' },
  invoiced_not_received: { label: '开票未收', tagType: 'danger' },
  signed_not_invoiced: { label: '签了未开票', tagType: 'warning' },
  unconfirmed_change: { label: '变更未确认', tagType: 'info' },
  annual_fee: { label: '年费续签', tagType: 'warning' },
  payable_due: { label: '应付可付款', tagType: 'info' },
  debt_promise_due: { label: '还款承诺到期', tagType: 'warning' },
  debt_limitation: { label: '诉讼时效', tagType: 'danger' },
  // 研发闭环新增三类
  accepted_not_invoiced: { label: '验收了未开票', tagType: 'warning' },
  dev_stale: { label: '开发停滞', tagType: 'warning' },
  review_blocker: { label: '严重问题未处理', tagType: 'danger' },
  // 里程碑提醒
  milestone_due: { label: '里程碑快到期', tagType: 'warning' },
  milestone_overdue: { label: '里程碑超期', tagType: 'danger' }
}
