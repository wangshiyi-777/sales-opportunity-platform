import { ref, type Ref } from 'vue'
import {
  OpportunityApi,
  type Opportunity,
  type OpportunityInsight
} from '@/api/channel/opportunity'

/**
 * 商机列表的「洞察」（欠款 / 卡了几天 / 风险 / 线索）：列表加载后批量补齐，失败留空不影响列表。
 * 从 opportunity/index.vue 机械抽出；列表引用由外部传入，口径与展示辅助函数保持一致。
 */
export const useOpportunityInsight = (list: Ref<Opportunity[]>) => {
  /** 洞察（欠款/卡了几天/风险/线索）：列表加载后批量补齐，失败留空不影响列表 */
  const insightMap = ref<Record<number, OpportunityInsight>>({})
  const loadInsight = async (rows: Opportunity[]) => {
    const ids = rows.map((row) => row.id).filter((id): id is number => !!id)
    if (!ids.length) {
      insightMap.value = {}
      return
    }
    try {
      const data = await OpportunityApi.getInsight(ids)
      insightMap.value = Object.fromEntries((data || []).map((item) => [item.opportunityId, item]))
    } catch {
      insightMap.value = {}
    }
  }

  const insightOf = (id?: number) => (id ? insightMap.value[id] : undefined)
  const owedOf = (id?: number) => Number(insightOf(id)?.owedAmount ?? 0)
  const clueCountOf = (id?: number) => Number(insightOf(id)?.pendingClues ?? 0)
  const stuckLabel = (type?: string | null) =>
    type === 'unsigned_contract' ? '赢单未签' : type === 'signed_not_received' ? '签了没收完' : ''
  const stuckTone = (days?: number | null) => {
    const value = Number(days ?? 0)
    return value >= 60 ? 'opp-danger' : value >= 30 ? 'opp-warning' : ''
  }
  const riskLabel = (level?: string | null) =>
    level === 'high' ? '高' : level === 'medium' ? '中' : level === 'low' ? '低' : ''
  const riskTagType = (level?: string | null) =>
    level === 'high' ? 'danger' : level === 'medium' ? 'warning' : 'info'

  /** 列表变化时由父组件触发（与业务链路状态共用同一个 watch） */
  const refreshInsight = () => loadInsight(list.value)

  return {
    insightMap,
    loadInsight,
    refreshInsight,
    insightOf,
    owedOf,
    clueCountOf,
    stuckLabel,
    stuckTone,
    riskLabel,
    riskTagType
  }
}
