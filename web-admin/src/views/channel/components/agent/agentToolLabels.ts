/** 只读工具的中文名与折叠摘要：AgentAnswerSegments / AgentToolFold 共用 */
import type { AgentCard } from '@/api/channel/agent'

export const TOOL_LABELS: Record<string, string> = {
  query_pipeline: '查询业务链路',
  search_opportunities: '搜索商机',
  get_opportunity: '查看商机详情',
  list_receivable_plans: '查询应收计划',
  search_parties: '查询主体',
  business_summary: '汇总经营数据',
  list_my_tasks: '查询待办',
  list_project_progress: '查询项目进展',
  query_receivables: '汇总收款',
  query_debt: '计算电信欠款'
}

/** 把工具名翻成人话；没有映射的原样返回 */
export const toolLabel = (name: string): string => TOOL_LABELS[name] || name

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
