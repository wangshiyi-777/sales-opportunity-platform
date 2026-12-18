import { formatWan } from '../components/useChannelFormat'
import type { ProjectBoardRow } from '@/api/channel/project'

export const TABS = [
  { key: 'all', label: '全部' },
  { key: 'talking', label: '在谈新单' },
  { key: 'pending_contract', label: '已定待补合同' },
  { key: 'signed', label: '已签待交付' },
  { key: 'delivering', label: '交付中' },
  { key: 'collecting', label: '待收款' },
  { key: 'settled', label: '已结清' },
  { key: 'lost', label: '丢单' }
]

export const SEGMENTS = [
  { key: 'talk', label: '谈' },
  { key: 'sign', label: '签' },
  { key: 'deliver', label: '交付' },
  { key: 'collect', label: '收' }
]

export const PROJECT_STATUS_LABELS: Record<string, string> = {
  planned: '计划中',
  delivering: '交付中',
  accepting: '验收中',
  accepted: '已验收',
  closed: '已完结',
  cancelled: '已取消'
}

export const stageRingProgress = (row: ProjectBoardRow) => {
  switch (row.tab) {
    case 'talking':
      return 25
    case 'pending_contract':
      return 50
    case 'signed':
    case 'delivering':
    case 'collecting':
      return 75
    case 'settled':
      return 100
    default:
      return 0
  }
}

export const stageRingName = (row: ProjectBoardRow) => {
  const value = stageRingProgress(row)
  if (value >= 100) return 'ring-100'
  if (value >= 75) return 'ring-75'
  if (value >= 50) return 'ring-50'
  return 'ring-25'
}

export const stagePillTone = (row: ProjectBoardRow) => {
  if (row.tab === 'lost') return 'is-ruby'
  if (row.tab === 'settled') return 'is-emerald'
  if (row.tab === 'pending_contract') return 'is-amber'
  if (Number(row.milestoneOverdueDays) > 0) return 'is-ruby'
  return 'is-cobalt'
}

/**
 * 阶段文字：把「在哪一步」说清楚。
 *
 * 九期 Phase 3 硬门禁 rawEnglishStages=0：表格里绝不允许出现 lead / proposal / negotiation
 * 这类英文阶段原值。后端字典缺项时会回落成原值，这里统一兜底成中文；
 * 字典里有中文标签时优先用字典标签（与后端 dictLabels 同口径）。
 */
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

export const stageText = (row: ProjectBoardRow, canPresales: boolean) => {
  switch (row.tab) {
    case 'talking':
      // 三期：无售前权的人不该看到「电信已签」这类渠道商务信息
      if (!canPresales) return `在谈 · ${row.stageLabel ?? ''}`
      return row.stage === 'won' ? '电信已签，本方未签' : `在谈 · ${row.stageLabel ?? ''}`
    case 'pending_contract':
      return '上游已定 · 待补合同'
    case 'signed':
      return '已签待交付'
    case 'delivering': {
      // 主阶段已经是「交付中」，子状态同词时不再重复拼一次
      const sub = PROJECT_STATUS_LABELS[row.projectStatus ?? ''] ?? '推进中'
      return sub === '交付中' ? '交付中' : `交付中 · ${sub}`
    }
    case 'collecting':
      return '待收款'
    case 'settled':
      return '已结清'
    default:
      return '丢单'
  }
}

/** 还没签本方合同时，钱一栏显示「预计 · 客户预算」；两个都没有就不显示 */
export const estimateOf = (row: ProjectBoardRow) => {
  const expected = row.agreedPrice ?? row.expectedContractAmount
  if (expected == null && row.customerBudget == null) {
    return undefined
  }
  return { expected, budget: row.customerBudget }
}

/** 卡在哪：逾期 > 未签 > 未收 > 研发停滞 > 风险原因 > 缺价格 */
export const stuckOf = (row: ProjectBoardRow): { text: string; tone: string } | undefined => {
  if (Number(row.overdueAmount) > 0) {
    return { text: `逾期 ${formatWan(row.overdueAmount)}`, tone: 'danger' }
  }
  if (row.stuckType === 'unsigned_contract') {
    return {
      text: row.stuckDays ? `本方合同 ${row.stuckDays} 天没签` : '本方合同没签',
      tone: 'warning'
    }
  }
  if (row.stuckType === 'signed_not_received') {
    // 这里说的是「客户合同款还没收齐」，要用 合同额 - 已收 算；owedAmount 是渠道欠我们的差价，口径不同。
    // 旧写法拿 owedAmount 判断，已收了一部分的单也被写成「签了 59 天还没收款」（e2e-full v4 新 P1-3）
    const contract = Number(row.contractAmount ?? 0)
    const received = Number(row.receivedAmount ?? 0)
    const unpaid = contract - received
    const days = row.stuckDays ? ` · ${row.stuckDays} 天没动` : ''
    if (received > 0 && unpaid > 0) {
      return { text: `还有 ${formatWan(unpaid)} 没收${days}`, tone: 'warning' }
    }
    return {
      text: row.stuckDays ? `签了 ${row.stuckDays} 天还没收款` : '签了还没收款',
      tone: 'warning'
    }
  }
  if ((row.devStaleDays ?? 0) >= 14) {
    return { text: `研发 ${row.devStaleDays} 天没提交`, tone: 'warning' }
  }
  if (row.riskReason && row.riskReason !== '暂无明显风险信号') {
    return { text: row.riskReason, tone: row.riskLevel === 'high' ? 'danger' : 'warning' }
  }
  if (row.missing) {
    return { text: `缺 ${row.missing}`, tone: 'muted' }
  }
  return undefined
}

/** 下一步日期：近处显示「今天 / 明天」，其余显示月-日 */
export const formatFollowDate = (time?: number | null) => {
  if (!time) return ''
  const date = new Date(time)
  const today = new Date()
  const pad = (n: number) => String(n).padStart(2, '0')
  const sameDay = (a: Date, b: Date) =>
    a.getFullYear() === b.getFullYear() && a.getMonth() === b.getMonth() && a.getDate() === b.getDate()
  if (sameDay(date, today)) return '今天'
  const tomorrow = new Date(today.getTime() + 24 * 3600 * 1000)
  if (sameDay(date, tomorrow)) return '明天'
  return `${pad(date.getMonth() + 1)}.${pad(date.getDate())}`
}

/** 已收那半格的语气：收齐绿、逾期红、其余正常色 */
export const receivedTone = (row: ProjectBoardRow) => {
  if (Number(row.overdueAmount) > 0) return 'is-danger'
  if (Number(row.receivedAmount) >= Number(row.contractAmount) && Number(row.contractAmount) > 0) {
    return 'is-ok'
  }
  return ''
}
