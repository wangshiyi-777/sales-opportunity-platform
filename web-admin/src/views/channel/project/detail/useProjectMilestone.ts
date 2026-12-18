import type { Acceptance } from '@/api/channel/acceptance'
import type { ReceivablePlan } from '@/api/channel/receivableplan'
import { computed, type Ref } from 'vue'

/**
 * 里程碑面板的纯展示逻辑（从 ProjectMilestonePanel.vue 机械抽出，口径零改动）：
 * 超期天数、下一个未完成节点、状态文案/样式、依赖提示、挂的收款期次与占比。
 */
export const useProjectMilestone = (
  acceptances: Ref<Acceptance[]>,
  plans: Ref<ReceivablePlan[]>,
  contractAmount: Ref<number>
) => {
  /** YYYY-MM-DD / datetime → MM-DD */
  const md = (value?: string | null) => {
    if (!value) return '—'
    const match = String(value).match(/(\d{4})-(\d{2})-(\d{2})/)
    return match ? `${match[2]}-${match[3]}` : '—'
  }

  /** 里程碑超期天数：计划日期早于今天且还没完成 */
  const milestoneOverdue = (milestone?: Acceptance) => {
    if (!milestone?.plannedDate || milestone.status === 'passed') return 0
    const pad = (n: number) => String(n).padStart(2, '0')
    const now = new Date()
    const today = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
    if (milestone.plannedDate >= today) return 0
    return Math.round((Date.parse(today) - Date.parse(milestone.plannedDate)) / 86400000)
  }

  /** E-42：下一个未完成节点（进行中优先，其次第一个未开始） */
  const nextMilestone = computed(
    () =>
      acceptances.value.find((item) => item.status === 'in_progress') ??
      acceptances.value.find((item) => item.status === 'not_started')
  )
  /** E-42：所有已超期且未完成的节点 */
  const overdueMilestones = computed(() => acceptances.value.filter((item) => milestoneOverdue(item) > 0))

  const milestoneDoneCount = computed(
    () => acceptances.value.filter((item) => item.status === 'passed').length
  )

  const milestoneStatusText = (milestone: Acceptance) => {
    if (milestone.status === 'passed') return `已完成 · ${md(milestone.completedTime)}`
    if (milestone.status === 'in_progress') {
      const overdue = milestoneOverdue(milestone)
      return overdue > 0 ? `进行中 · 超期 ${overdue} 天` : '进行中'
    }
    if (milestone.status === 'failed') return '未通过'
    return '未开始'
  }
  const milestoneStatusClass = (milestone: Acceptance) => {
    if (milestone.status === 'passed') return 'is-done'
    if (milestone.status === 'in_progress') return 'is-doing'
    return 'is-muted'
  }
  /** 进行中的那一行高亮，和样稿一致 */
  const milestoneRowClass = ({ row }: { row: Acceptance }) =>
    row.status === 'in_progress' ? 'milestone-row--active' : ''

  /**
   * E-83：前一条里程碑还没通过时，后一条实际上开不了工。
   * 这里只做提示，不改状态——交付上允许并行的事项不会被误拦。
   */
  const pendingPredecessor = (milestone: Acceptance) => {
    const index = acceptances.value.findIndex((item) => item.id === milestone.id)
    if (index <= 0) return false
    const prev = acceptances.value[index - 1]
    return prev?.status !== 'passed'
  }

  /** E-83：已通过的里程碑条数（表头用） */
  const passedCount = computed(() => acceptances.value.filter((item) => item.status === 'passed').length)

  /** 前一条的名字（提示里说清楚在等谁） */
  const predecessorName = (milestone: Acceptance) => {
    const index = acceptances.value.findIndex((item) => item.id === milestone.id)
    return index > 0 ? acceptances.value[index - 1]?.name ?? '' : ''
  }

  /** 挂在某个里程碑上的收款节点（只算里程碑触发、未取消的） */
  const linkedPlans = (acceptanceId?: number) =>
    plans.value.filter((plan) => plan.triggerType === 'milestone' && plan.acceptanceId === acceptanceId)

  /** 某期占比 = 本期金额 / 本方合同额 */
  const planPercent = (plan: ReceivablePlan) => {
    const amount = Number(plan.amount ?? 0)
    if (!contractAmount.value || !amount) return 0
    return Math.round((amount / contractAmount.value) * 100)
  }

  /** 挂的收款列：完成后 N 天到期 */
  const planTermText = (plan: ReceivablePlan) =>
    plan.paymentTermDays ? `完成后 ${plan.paymentTermDays} 天到期` : '完成后到期'

  return {
    md,
    milestoneOverdue,
    nextMilestone,
    overdueMilestones,
    milestoneDoneCount,
    milestoneStatusText,
    milestoneStatusClass,
    milestoneRowClass,
    pendingPredecessor,
    passedCount,
    predecessorName,
    linkedPlans,
    planPercent,
    planTermText
  }
}
