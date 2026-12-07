import { formatWan } from '../components/useChannelFormat'
import { isChaseRisk } from './useRiskRowActions'
import type { DashboardRisk } from '@/api/channel/dashboard'

/**
 * 批量催办清单：把选中的收款类待办按渠道归组，拼成一段能直接粘进微信督办群的文字。
 *
 * 规则（与单条催办同一套口径）：
 *  - 只纳入「有合同号 + 本角色能催」的收款类待办，其余条目不算进去也不静默；
 *  - 金额按「分」累加，避免浮点尾差；
 *  - 按渠道归组，每组先给小计，再列项目名与金额、逾期天数；
 *  - 零 Emoji、不用花哨符号，渠道名/金额都来自首页已按权限脱敏过的行。
 */
export interface ChaseGroupInput {
  risk: DashboardRisk
  /** 后端催办话术里抽出的「还差多少」金额；拿不到就用行上的 amount */
  amount: number
}

const toCents = (value: number) => Math.round(value * 100)
const fromCents = (cents: number) => cents / 100

export const buildBatchChaseText = (
  rows: ChaseGroupInput[],
  options: { channelNameOf: (id?: number | null) => string; today?: Date } = {
    channelNameOf: () => ''
  }
) => {
  const usable = rows.filter((item) => Number.isFinite(item.amount) && item.amount > 0)
  if (!usable.length) return ''

  const groups = new Map<string, { name: string; items: ChaseGroupInput[]; cents: number }>()
  for (const item of usable) {
    const key = String(item.risk.channelPartyId ?? 'direct')
    const name = options.channelNameOf(item.risk.channelPartyId) || '直客 / 未指定渠道'
    const group = groups.get(key) ?? { name, items: [], cents: 0 }
    group.items.push(item)
    group.cents += toCents(item.amount)
    groups.set(key, group)
  }

  const today = options.today ?? new Date()
  const dateText = `${today.getMonth() + 1} 月 ${today.getDate()} 日`
  const lines: string[] = [`${dateText} 回款跟进（${usable.length} 笔）`, '']
  let totalCents = 0
  for (const group of groups.values()) {
    totalCents += group.cents
    lines.push(`【${group.name}】合计 ${formatWan(fromCents(group.cents))}`)
    for (const item of group.items) {
      const parts = [`· ${item.risk.opportunityName ?? item.risk.title}`]
      parts.push(formatWan(item.amount))
      const days = overdueDaysOf(item.risk.dueTime)
      if (days > 0) {
        parts.push(`已逾期 ${days} 天`)
      } else if (days === 0) {
        parts.push('今天到期')
      }
      lines.push(parts.join(' · '))
    }
    lines.push('')
  }
  lines.push(`合计 ${formatWan(fromCents(totalCents))}`)
  lines.push('请确认付款计划并回复预计到账日期，谢谢。')
  return lines.join('\n')
}

/** 到期日距今几天：正数=已逾期，0=今天，负数=未到期 */
export const overdueDaysOf = (due?: number | string | null) => {
  if (due == null || due === '') return Number.NaN
  const time = typeof due === 'number' ? due : new Date(due).getTime()
  if (Number.isNaN(time)) return Number.NaN
  const today = new Date()
  const startOfToday = new Date(today.getFullYear(), today.getMonth(), today.getDate()).getTime()
  const d = new Date(time)
  const startOfDue = new Date(d.getFullYear(), d.getMonth(), d.getDate()).getTime()
  return Math.round((startOfToday - startOfDue) / 86400000)
}

/** 这批里真正能「合并催」的条数：收款类 + 带合同号 + 有台账权限 */
export const chaseableRisks = (rows: DashboardRisk[], canChase: boolean) =>
  canChase ? rows.filter((row) => !!row.contractId && isChaseRisk(row.kind)) : []

/** 选中行涉及金额（元），按分累加 */
export const sumRiskCents = (rows: DashboardRisk[]) =>
  fromCents(rows.reduce((acc, row) => acc + toCents(Number(row.amount ?? 0)), 0))
