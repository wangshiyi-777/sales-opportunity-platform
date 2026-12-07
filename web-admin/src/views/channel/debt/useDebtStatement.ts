import type { DebtAgingBucket } from '@/api/channel/debt'

/**
 * 账龄三段：30 天内 / 31–90 天 / 90 天以上。
 *
 * 后端 aging 是按「欠款起算日所在季度」分桶的（给诉讼时效看），
 * 这里把它换算成渠道对账时最常问的三段：还在正常账期 / 该催了 / 该施压了。
 * 换算是近似的（用季度起算日到今天的天数），所以横条只用来「扫一眼哪段厚」，
 * 精确天数仍以每行展开明细里的欠款起算日为准。
 */
export interface AgingBucket {
  key: 'lt30' | 'b30_90' | 'gt90' | 'unknown'
  label: string
  amount: number
  days: number
  tone: 'success' | 'warning' | 'danger' | 'info'
}

const QUARTER_START_MONTH = [1, 4, 7, 10]

const bucketStart = (bucket: string): Date | null => {
  const match = /^y(\d{4})q([1-4])$/.exec(bucket)
  if (!match) return null
  const year = Number(match[1])
  const quarter = Number(match[2])
  return new Date(year, QUARTER_START_MONTH[quarter - 1] - 1, 1)
}

const daysSince = (date: Date | null) => {
  if (!date) return Number.NaN
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return Math.max(0, Math.round((today.getTime() - date.getTime()) / 86400000))
}

/** 把后端的季度桶折成三段（按「季度起算到现在」估天数；未知单列） */
export const agingSegments = (buckets: DebtAgingBucket[]): AgingBucket[] => {
  const result: AgingBucket[] = [
    { key: 'lt30', label: '30 天内', amount: 0, days: 0, tone: 'success' },
    { key: 'b30_90', label: '31–90 天', amount: 0, days: 0, tone: 'warning' },
    { key: 'gt90', label: '90 天以上', amount: 0, days: 0, tone: 'danger' },
    { key: 'unknown', label: '起算日不明', amount: 0, days: 0, tone: 'info' }
  ]
  for (const bucket of buckets) {
    const amount = Number(bucket.amount ?? 0)
    if (!amount) continue
    const start = bucketStart(bucket.bucket)
    const days = daysSince(start)
    if (!start) {
      result[3].amount = round2(result[3].amount + amount)
    } else if (days <= 30) {
      result[0].amount = round2(result[0].amount + amount)
    } else if (days <= 90) {
      result[1].amount = round2(result[1].amount + amount)
    } else {
      result[2].amount = round2(result[2].amount + amount)
    }
  }
  return result
}

/** 按分累加，避免 0.01 尾差被对账的人挑出来 */
const round2 = (value: number) => Math.round(value * 100) / 100

export const totalOf = (buckets: AgingBucket[]) => round2(buckets.reduce((acc, item) => acc + item.amount, 0))

/**
 * 生成可粘贴给渠道负责人的纯文本对账清单：
 *  渠道名 / 日期 / 逐项目：项目名、约定价、本方合同、已收、差额、上次承诺
 * 最后给合计与一句请求（确认金额并告知到账计划）。全部用全角冒号、无表格符号，贴进微信不乱。
 */
export interface ChannelStatementLine {
  name: string
  agreedPrice?: number | null
  contractAmount?: number | null
  receivedAmount?: number | null
  outstanding: number
  lastPromise?: string | null
}

export const buildChannelStatement = (options: {
  channelName: string
  lines: ChannelStatementLine[]
  disabled?: boolean
}) => {
  const { channelName, lines } = options
  const total = round2(lines.reduce((acc, row) => acc + (Number(row.outstanding) || 0), 0))
  const today = new Date()
  const dateText = `${today.getFullYear()} 年 ${today.getMonth() + 1} 月 ${today.getDate()} 日`
  const money = (value?: number | null) =>
    value == null ? '未填' : `${Number(value).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })} 元`

  const body = lines.map((row, index) => {
    const parts = [`${index + 1}. ${row.name}`]
    parts.push(`约定价 ${money(row.agreedPrice)}`)
    parts.push(`本方合同 ${money(row.contractAmount)}`)
    parts.push(`已收 ${money(row.receivedAmount)}`)
    parts.push(`还欠 ${money(row.outstanding)}`)
    if (row.lastPromise) parts.push(`上次承诺 ${row.lastPromise}`)
    return parts.join('，')
  })

  return [
    `${channelName} 对账核对单（${dateText}）`,
    '',
    ...body,
    '',
    `合计还欠 ${money(total)}（共 ${lines.length} 个项目）`,
    '请核对以上金额，并回复预计到账日期；有出入的地方请直接圈出来。'
  ].join('\n')
}
