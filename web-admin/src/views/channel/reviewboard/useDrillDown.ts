import type { Receipt } from '@/api/channel/receipt'
import type { Contract } from '@/api/channel/contract'
import type { ChannelWeeklyReport } from '@/api/channel/kpi'

/**
 * 复盘下钻：点任一汇总数字，列出「组成这个数的每一笔」。
 *
 * 数据全部来自复盘页已经拉过的列表（合同 / 到账 / 已计入的明细），
 * 不另开接口：复盘页打开时这些数据本来就在手上，只为下钻再打一次接口没有意义。
 */
export interface DrillItem {
  id: string
  title: string
  /** 谁 / 哪个渠道 */
  side: string
  /** 金额（元） */
  amount: number
  /** 日期文本（yyyy-MM-dd） */
  date?: string
  /** 点它跳到哪（有就渲染成可点的行） */
  target?: { type: 'opportunity' | 'receipt' | 'contract'; id: number }
  /** 补充说明（如「逾期 12 天」「待确认」） */
  note?: string
}

export interface DrillResult {
  title: string
  /** 汇总口径一句话 */
  hint?: string
  items: DrillItem[]
}

const round2 = (value: number) => Math.round(value * 100) / 100
const sumOf = (items: DrillItem[]) => round2(items.reduce((acc, item) => acc + (Number(item.amount) || 0), 0))

/**
 * 本周复盘下钻：周报里已经按「渠道 × 口径」给好数，这里拆回具体合同 / 到账。
 *
 * @param kind signed 签约 / received 回款
 * @param weekly 周报（只用到 statWeek 与渠道口径的键）
 * @param contracts 本周相关合同（已签的有效合同）
 * @param receipts 本周相关到账
 * @param period 本周起止（yyyy-MM-dd），用于过滤
 */
export const drillWeek = (options: {
  kind: 'signed' | 'received'
  contracts: Contract[]
  receipts: Receipt[]
  start: string
  end: string
}): DrillResult => {
  const { kind, contracts, receipts, start, end } = options
  const inPeriod = (date?: string | null) => {
    if (!date) return false
    const day = String(date).slice(0, 10)
    return day >= start && day <= end
  }
  if (kind === 'signed') {
    const items = contracts
      .filter((row) => row.kind === 'own' && row.status === 'signed' && inPeriod(row.signedDate))
      .map<DrillItem>((row) => ({
        id: `c-${row.id}`,
        title: row.name ?? row.code ?? '未命名合同',
        side: '签约',
        amount: Number(row.amount ?? 0),
        date: String(row.signedDate).slice(0, 10),
        target: row.opportunityId ? { type: 'opportunity', id: row.opportunityId } : undefined
      }))
    return { title: '本周签约明细', hint: '已签的本方合同（按签署日落在本周）', items }
  }
  const items = receipts
    .filter((row) => row.status === 'confirmed' && inPeriod(String(row.receivedTime ?? '')))
    .map<DrillItem>((row) => ({
      id: `r-${row.id}`,
      title: row.code ?? '到账',
      side: '',
      amount: Number(row.amount ?? 0),
      date: String(row.receivedTime).slice(0, 10),
      target: row.opportunityId ? { type: 'opportunity', id: row.opportunityId } : undefined
    }))
  return { title: '本周回款明细', hint: '已确认的到账（按到账时间落在本周）', items }
}

/** 从周报里取本周区间（statWeek = 2026-W49），算不出就退回「今天往前 7 天」 */
export const weekRange = (weekly?: ChannelWeeklyReport | null) => {
  const today = new Date()
  const fallback = {
    start: new Date(today.getTime() - 6 * 86400000).toISOString().slice(0, 10),
    end: today.toISOString().slice(0, 10)
  }
  const match = /^(\d{4})-W(\d{1,2})$/.exec(String(weekly?.statWeek ?? ''))
  if (!match) return fallback
  const year = Number(match[1])
  const week = Number(match[2])
  // ISO 周：第 1 周的周一是 1 月 4 日所在周的周一
  const jan4 = new Date(Date.UTC(year, 0, 4))
  const jan4Day = jan4.getUTCDay() || 7
  const monday = new Date(jan4.getTime() - (jan4Day - 1) * 86400000 + (week - 1) * 7 * 86400000)
  const sunday = new Date(monday.getTime() + 6 * 86400000)
  return { start: monday.toISOString().slice(0, 10), end: sunday.toISOString().slice(0, 10) }
}

/** 按渠道下钻：这个渠道本月/本周签了哪些合同、收了哪几笔 */
export const drillChannel = (options: {
  channelPartyId?: number | null
  /** 到账行上没带渠道时的映射：商机 → 渠道（复盘页用渠道表已经算好的） */
  channelOfOpportunity?: (opportunityId?: number | null) => number | null | undefined
  contracts: Contract[]
  receipts: Receipt[]
  month: string
}): DrillResult => {
  const { channelPartyId, contracts, receipts, month } = options
  const sameChannel = (key?: number | null) => (channelPartyId ?? 0) === (key ?? 0)
  const inMonth = (date?: string | null) => String(date ?? '').slice(0, 7) === month
  const contractItems = contracts
    .filter((row) => row.kind === 'own' && row.status === 'signed' && sameChannel(row.settlementChannelPartyId))
    .filter((row) => inMonth(row.signedDate))
    .map<DrillItem>((row) => ({
      id: `c-${row.id}`,
      title: row.name ?? row.code ?? '未命名合同',
      side: '签约',
      amount: Number(row.amount ?? 0),
      date: String(row.signedDate).slice(0, 10),
      target: row.opportunityId ? { type: 'opportunity', id: row.opportunityId } : undefined
    }))
  const receiptItems = receipts
    .filter((row) => row.status === 'confirmed' && inMonth(String(row.receivedTime ?? '')))
    .filter((row) => sameChannel(options.channelOfOpportunity?.(row.opportunityId)))
    .map<DrillItem>((row) => ({
      id: `r-${row.id}`,
      title: row.code ?? '到账',
      side: '回款',
      amount: Number(row.amount ?? 0),
      date: String(row.receivedTime).slice(0, 10),
      target: row.opportunityId ? { type: 'opportunity', id: row.opportunityId } : undefined
    }))
  return {
    title: '这个渠道的签约与回款',
    hint: `${month} 已签合同与已确认到账`,
    items: [...contractItems, ...receiptItems].sort((a, b) => String(b.date ?? '').localeCompare(String(a.date ?? '')))
  }
}

export const drillTotal = (items: DrillItem[]) => sumOf(items)
