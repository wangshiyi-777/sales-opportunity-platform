import { computed, type Ref } from 'vue'
import { formatWan } from '../components/useChannelFormat'
import { debtPromiseStatusLabel, type DebtPromise } from '@/api/channel/debtpromise'
import type { DebtOverview, DebtProject } from '@/api/channel/debt'

/**
 * 渠道账派生数据（从 ledger/index.vue 机械抽出）：账龄分布轨、账目流水、往来时间线，以及
 * 承诺 / 催款 / 对账单 / 底线规则的文案。口径零改动，金额一律走 formatWan。
 */
export const useLedgerDerived = (deps: {
  overview: Ref<DebtOverview | undefined>
  retained: Ref<any>
  projects: Ref<DebtProject[]>
  promises: Ref<DebtPromise[]>
  statements: Ref<any[]>
  collectionLogs: Ref<any[]>
  owedOf: (project: DebtProject) => number
}) => {
  const { overview, retained, projects, promises, statements, collectionLogs, owedOf } = deps

  /**
   * 七期 A-07：账龄分布轨（30 天内 / 31-90 天 / 90 天以上）。
   *
   * 数据来源用后端已经算好的 projects[].debtSinceDate（欠款起算日）：
   *   - 起算日为空的项目归到「90 天以上」的最老一档（钱早就该还了，一直没登记起算日，
   *     账龄只会更老不会更新，放最老档对催款最安全，也不会让它凭空消失）；
   *   - 三档权重按「还欠金额」算，同一渠道里相加是 100%。
   * 全部为 0 时三档都取 0，轨道留浅槽，不出现 NaN 宽度。
   */
  const agingSummary = computed(() => {
    const DAY = 24 * 3600 * 1000
    let lt30 = 0
    let mid = 0
    let old = 0
    for (const project of projects.value) {
      const owed = owedOf(project)
      if (owed <= 0) continue
      const since = project.debtSinceDate ? new Date(project.debtSinceDate).getTime() : NaN
      const days = Number.isFinite(since)
        ? Math.max(0, Math.floor((Date.now() - since) / DAY))
        : 999
      if (days <= 30) lt30 += owed
      else if (days <= 90) mid += owed
      else old += owed
    }
    const total = lt30 + mid + old
    const pctOf = (value: number) => (total > 0 ? Math.round((value / total) * 100) : 0)
    const lt30Pct = pctOf(lt30)
    const midPct = pctOf(mid)
    // 尾差给最老一档，三段加起来必定 100%
    const oldPct = total > 0 ? 100 - lt30Pct - midPct : 0
    return {
      lt30: lt30Pct,
      mid: midPct,
      old: oldPct,
      text: total > 0 ? `最久 ${oldPct}% 已超 90 天` : '暂无可分档欠款',
      title: `30 天内 ${formatWan(lt30)} · 31-90 天 ${formatWan(mid)} · 90 天以上 ${formatWan(old)}`
    }
  })

  /** 账目流水：形成欠款 / 还款 / 通道费 / 留存利润 / 核销减免，按时间排，带余额 */
  const ledgerRows = computed(() => {
    const rows: {
      date: string
      type: string
      tone: string
      desc: string
      tag?: string
      amount: number
      balance: number
      noBalance?: boolean
    }[] = []

    for (const project of projects.value) {
      const owed = owedOf(project)
      if (owed > 0 && project.debtSinceDate) {
        rows.push({
          date: project.debtSinceDate,
          type: '形成欠款',
          tone: 'danger',
          desc: project.opportunityName,
          tag: '欠款起算',
          amount: owed,
          balance: 0
        })
      }
    }
    for (const item of overview.value?.repayments ?? []) {
      rows.push({
        date: item.repaidDate,
        type: `还款 · ${item.repayKind === 'offset' ? '项目抵债' : '现金'}`,
        tone: 'success',
        desc: item.remark || item.offsetOpportunityName || '—',
        amount: -Number(item.amount ?? 0),
        balance: 0
      })
    }
    for (const item of overview.value?.fees ?? []) {
      rows.push({
        date: item.occurredDate,
        type: '通道费',
        tone: 'warning',
        desc:
          item.remark ||
          `${item.collectionPartyName ?? ''}${item.rate ? ` 扣 ${(Number(item.rate) * 100).toFixed(1)}%` : ''}`,
        tag: '单独记，不算进欠款',
        amount: Number(item.amount ?? 0),
        balance: 0,
        noBalance: true
      })
    }
    for (const item of retained.value?.entries ?? []) {
      rows.push({
        date: item.occurredDate,
        type: '留存利润',
        tone: 'primary',
        desc: item.purpose || '项目留存自动计入（不抵扣欠款）',
        amount: item.direction === 'out' ? -Number(item.amount ?? 0) : Number(item.amount ?? 0),
        balance: 0,
        noBalance: true
      })
    }
    for (const item of overview.value?.writeoffs ?? []) {
      rows.push({
        date: item.writeoffDate,
        type: '核销减免',
        tone: 'success',
        desc: item.reason,
        amount: -Number(item.amount ?? 0),
        balance: 0
      })
    }

    rows.sort((a, b) => (a.date < b.date ? -1 : a.date > b.date ? 1 : 0))
    let balance = 0
    for (const row of rows) {
      if (!row.noBalance) {
        balance += row.amount
        row.balance = balance
      }
    }
    return rows.reverse()
  })

  /** 往来时间线：还款承诺 / 催款 / 对账单混排，按时间倒序 */
  const timeline = computed(() => {
    const rows: {
      key: string
      date: string
      kindLabel: string
      tagType: 'primary' | 'warning' | 'info'
      main: string
      side: string
      sideTone?: string
    }[] = []
    for (const item of promises.value) {
      rows.push({
        key: `promise-${item.id}`,
        date: item.promisedDate ?? '',
        kindLabel: '承诺',
        tagType: 'primary',
        main: `承诺 ${formatWan(item.amount)}`,
        side: promiseSideText(item),
        sideTone: promiseTone(item)
      })
    }
    for (const item of collectionLogs.value) {
      rows.push({
        key: `log-${item.id}`,
        date: item.logDate ?? '',
        kindLabel: '催款',
        tagType: 'warning',
        main: `${wayLabel(item.way)}${item.contactName ? ' · ' + item.contactName : ''}`,
        side: item.nextAction || resultLabel(item.result)
      })
    }
    for (const item of statements.value) {
      rows.push({
        key: `statement-${item.id}`,
        date: item.asOfDate ?? '',
        kindLabel: '对账单',
        tagType: 'info',
        main: item.totalOwed != null ? `对账单（${formatWan(item.totalOwed)}）` : '对账单',
        side: statementStatusText(item.status)
      })
    }
    return rows.sort((a, b) => (a.date < b.date ? 1 : a.date > b.date ? -1 : 0))
  })

  const wayLabel = (way?: string) =>
    ({ call: '电话', wechat: '微信', visit: '上门', letter: '函件', email: '邮件', other: '其他' })[
      way ?? ''
    ] ??
    way ??
    ''
  const resultLabel = (result?: string) =>
    ({ promised: '答应还', paid: '已还', refused: '不认', no_contact: '联系不上', other: '其他' })[
      result ?? ''
    ] ?? ''
  const statementStatusText = (status?: string) =>
    ({ draft: '草稿', sent: '已发出', confirmed: '对方已确认', disputed: '有异议' })[
      status ?? ''
    ] ??
    status ??
    '—'
  const promiseTone = (item: DebtPromise) => {
    if (item.status === 'fulfilled') return 'is-success'
    if (item.status === 'broken') return 'is-danger'
    return ''
  }
  const promiseSideText = (item: DebtPromise) => {
    if (item.status === 'fulfilled') return `${item.fulfilledDate ?? ''} 已兑现`
    if (item.daysLeft != null)
      return item.daysLeft >= 0 ? `还有 ${item.daysLeft} 天` : `逾期 ${-item.daysLeft} 天`
    // 没有剩余天数（承诺日都填了但算不出、或后端只给了状态）时，别再露出 open / partial 这类英文码
    if (item.displayStatus === 'overdue') return '已逾期'
    return debtPromiseStatusLabel(item.displayStatus ?? item.status)
  }

  return {
    agingSummary,
    ledgerRows,
    timeline,
    wayLabel,
    resultLabel,
    statementStatusText,
    promiseTone,
    promiseSideText
  }
}
