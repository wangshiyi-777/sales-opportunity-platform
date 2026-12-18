/** 只读工具的中文名与折叠摘要：AgentAnswerSegments / AgentToolFold 共用 */
import type { AgentCard } from '@/api/channel/agent'

export const TOOL_LABELS: Record<string, string> = {
  // 与后端 agent/tool/*Tool.java 的中文名对齐；漏掉的工具会把英文工具名直接露给用户
  query_pipeline: '查询业务链路',
  search_opportunities: '搜索商机',
  search_projects: '查找商机与项目',
  get_opportunity: '查看商机详情',
  list_receivable_plans: '查询应收计划',
  search_parties: '查询主体',
  business_summary: '汇总经营数据',
  list_my_tasks: '查询待办',
  list_project_progress: '查询项目进展',
  project_dev_progress: '查询研发进展',
  query_receivables: '汇总收款',
  query_debt: '计算电信欠款',
  query_missing_prices: '查缺价格的项目',
  solution_items: '读方案功能清单',
  deep_report: '读深度报告',
  create_opportunity: '新增商机',
  add_follow_up: '记录跟进',
  change_opportunity_stage: '变更商机阶段',
  complete_task: '完成待办',
  create_requirement: '登记需求/问题',
  create_debt_statement: '生成对账单',
  record_price_evidence: '登记价格凭证',
  register_collection_fee: '登记回款通道费',
  register_debt_repayment: '登记电信还款',
  register_invoice: '登记待开票',
  register_receipt: '登记到账',
  register_retained_profit: '登记留存利润',
  update_opportunity_prices: '修改成本价/约定价'
}

/** 把工具名翻成人话；没有映射的原样返回 */
export const toolLabel = (name: string): string => TOOL_LABELS[name] || '处理中'

/** 折叠时那一行右侧的条数摘要（拿不到条数就不显示） */
export const toolSummary = (card?: AgentCard): string => {
  if (!card) return ''
  switch (card.type) {
    case 'pipeline':
      return card.data?.count ? `${card.data.count} 项` : ''
    case 'opportunities':
      return Array.isArray(card.data) && card.data.length ? `${card.data.length} 条` : ''
    case 'opportunity':
      return card.data?.name ? String(card.data.name) : ''
    case 'summary':
      return '经营汇总'
    case 'debt':
      return card.data?.summary ? '欠款汇总' : ''
    case 'missing':
      return Array.isArray(card.data?.items) ? `${card.data.items.length} 个缺价项目` : ''
    case 'result':
      return '已完成'
    default:
      return ''
  }
}
