import { computed, type Ref } from 'vue'
import type { Acceptance } from '@/api/channel/acceptance'
import type {
  Opportunity,
  OpportunityAmountSummary,
  OpportunityChainStatus
} from '@/api/channel/opportunity'
import { formatWan } from '../components/useChannelFormat'

/** 九期 Phase 3 硬门禁 rawEnglishStages=0：字典里查不到标签时绝不能把英文原值漏到页面上，这里统一兜底成中文。 */
export const STAGE_FALLBACK_LABELS: Record<string, string> = {
  new: '新线索',
  lead: '新线索',
  discovery: '接触中',
  requirement: '需求确认',
  proposal: '方案中',
  quotation: '报价中',
  negotiation: '谈判中',
  won: '已赢单',
  lost: '丢单'
}

export const PROJECT_STATUS_LABELS: Record<string, string> = {
  planned: '计划中',
  delivering: '交付中',
  accepting: '验收中',
  accepted: '已验收',
  closed: '已完结',
  cancelled: '已取消'
}

/**
 * 项目详情「谈 · 签 · 交付 · 收」阶段条（从 project/detail.vue 机械抽出，口径零改动）：
 * 里程碑超期天数、当前里程碑、交付小字、四步状态与按能力过滤后的可见阶段。
 */
export const useProjectStages = (deps: {
  opp: Ref<Opportunity | undefined>
  chain: Ref<OpportunityChainStatus | undefined>
  chainFailed: Ref<boolean>
  amounts: Ref<OpportunityAmountSummary | undefined>
  projectStatus: Ref<string | undefined>
  milestones: Ref<Acceptance[]>
  pendingContractCount: Ref<number>
  stageLabelText: Ref<string>
  canPresales: Ref<boolean>
  canContract: Ref<boolean>
}) => {
  const {
    opp,
    chain,
    chainFailed,
    amounts,
    projectStatus,
    milestones,
    pendingContractCount,
    stageLabelText,
    canPresales,
    canContract
  } = deps

  /** 当前里程碑：进行中的优先，没有就第一个未开始 */
  const currentMilestone = computed(
    () =>
      milestones.value.find((item) => item.status === 'in_progress') ??
      milestones.value.find((item) => item.status === 'not_started')
  )

  /** 里程碑超期天数：计划日期早于今天且还没完成 */
  const milestoneOverdueDays = (milestone?: Acceptance) => {
    if (!milestone?.plannedDate || milestone.status === 'passed') return 0
    const pad = (n: number) => String(n).padStart(2, '0')
    const now = new Date()
    const today = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
    if (milestone.plannedDate >= today) return 0
    return Math.round((Date.parse(today) - Date.parse(milestone.plannedDate)) / 86400000)
  }

  /** 交付阶段小字：有里程碑就说里程碑（超期带天数），否则沿用项目状态中文 */
  const deliverText = computed(() => {
    const milestone = currentMilestone.value
    if (milestone?.name) {
      const overdue = milestoneOverdueDays(milestone)
      return overdue > 0 ? `${milestone.name}（超期 ${overdue} 天）` : milestone.name
    }
    return projectStatus.value ? (PROJECT_STATUS_LABELS[projectStatus.value] ?? '推进中') : '未开始'
  })

  const stages = computed(() => {
    const stage = opp.value?.stage
    const signed = Number(chain.value?.signedContractCount ?? 0) > 0
    const pending = pendingContractCount.value > 0
    const contract = Number(chain.value?.contractAmount ?? 0)
    const received = Number(chain.value?.receivedAmount ?? 0)
    const overdue = Number(amounts.value?.overdueAmount ?? 0)

    const talkState = signed || stage === 'won' ? 'done' : stage === 'lost' ? 'todo' : 'doing'
    const signState = signed ? 'done' : pending ? 'doing' : stage === 'won' ? 'stuck' : 'todo'
    const deliverState = !projectStatus.value
      ? 'todo'
      : ['accepted', 'closed'].includes(projectStatus.value)
        ? 'done'
        : projectStatus.value === 'planned'
          ? 'doing'
          : 'doing'
    const collectState =
      contract > 0 && received + Number(amounts.value?.deductedAmount ?? 0) >= contract
        ? 'done'
        : overdue > 0
          ? 'stuck'
          : received > 0
            ? 'doing'
            : 'todo'

    return [
      { key: 'talk', label: '谈', state: talkState, text: stageLabelText.value },
      {
        key: 'sign',
        label: '签',
        state: signState,
        text: chainFailed.value
          ? '— 加载失败'
          : signed
            ? `本方合同已签 ${chain.value?.signedContractCount} 份`
            : pending
              ? '待签'
              : '本方合同未签'
      },
      {
        key: 'deliver',
        label: '交付',
        state: deliverState,
        text: deliverText.value
      },
      {
        key: 'collect',
        label: '收',
        state: collectState,
        text:
          (received > 0 ? `已收 ${formatWan(received)}` : '未收') +
          (overdue > 0 ? `，逾期 ${formatWan(overdue)}` : '')
      }
    ]
  })

  const visibleStages = computed(() =>
    stages.value.filter((step) => {
      if (step.key === 'talk') return canPresales.value
      if (step.key === 'sign' || step.key === 'collect') return canContract.value
      return true
    })
  )

  return { currentMilestone, milestoneOverdueDays, deliverText, stages, visibleStages }
}
