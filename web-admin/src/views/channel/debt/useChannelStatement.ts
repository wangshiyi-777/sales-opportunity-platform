import type { DebtProject } from '@/api/channel/debt'
import { buildChannelStatement, type ChannelStatementLine } from './useDebtStatement'

/**
 * 渠道对应关系：本项目欠款属于哪个渠道。
 * 后端给的是「结算渠道 / 主渠道」，没指定渠道的归「未指定渠道」。
 */
export const channelKeyOf = (row: DebtProject) => row.channelPartyId ?? 0

/** 本项目还欠多少（两项差额中为正的部分相加，与账龄、催款材料包同一口径） */
export const outstandingOf = (row: DebtProject) => {
  const cost = Number(row.costGap ?? 0) > 0 ? Number(row.costGap) : 0
  const collection = Number(row.collectionGap ?? 0) > 0 ? Number(row.collectionGap) : 0
  return Math.round((cost + collection) * 100) / 100
}

/**
 * 给某个渠道拼「可粘贴的对账核对单」。
 * 只取这个渠道下真的还欠着的项目，按欠款从大到小，渠道负责人一眼看到大头。
 */
export const statementForChannel = (
  rows: DebtProject[],
  channelPartyId: number,
  channelName: string,
  promises: Record<string, string>
) => {
  const lines: ChannelStatementLine[] = rows
    .filter((row) => channelKeyOf(row) === channelPartyId)
    .map((row) => ({
      name: row.opportunityName,
      agreedPrice: row.agreedPrice,
      contractAmount: row.contractAmount,
      receivedAmount: row.receivedAmount ?? null,
      outstanding: outstandingOf(row),
      lastPromise: promises[promiseKey(channelPartyId, row.opportunityName)] ?? null
    }))
    .filter((line) => line.outstanding > 0)
    .sort((a, b) => b.outstanding - a.outstanding)
  return buildChannelStatement({ channelName, lines })
}

/**
 * 上次承诺：还款承诺是渠道级的（没有商机字段），按「这个渠道 + 对应项目名」取最近一条，
 * 没有就不写，别用「无」占位。
 */
export const buildPromiseMap = (
  items: { channelPartyId?: number | null; opportunityName?: string | null; promisedDate?: string | null; amount?: number | null; status?: string | null }[]
) => {
  const map: Record<string, string> = {}
  for (const item of items) {
    if (!item.promisedDate) continue
    const key = `${item.channelPartyId ?? 0}|${item.opportunityName ?? ''}`
    const date = String(item.promisedDate).slice(0, 10)
    const amount = item.amount == null ? '' : ` ${Number(item.amount).toLocaleString('zh-CN')} 元`
    const tone = item.status === 'fulfilled' ? '已兑现' : item.status === 'open' ? '待还' : ''
    // 同一项目多条承诺时保留最近一条（列表按承诺日倒序，先到的先写）
    if (!map[key]) map[key] = `${date}${amount}${tone ? `（${tone}）` : ''}`
  }
  return map
}

export const promiseKey = (channelPartyId: number, opportunityName: string) => `${channelPartyId}|${opportunityName}`
