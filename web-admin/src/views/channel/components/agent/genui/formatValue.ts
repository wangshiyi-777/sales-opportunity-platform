import { formatWan } from '../../useChannelFormat'

/** 金额（元）：null / 空一律显示 —，绝不显示 0 */
export const yuanText = (value: unknown): string => {
  if (value === null || value === undefined || value === '') return '—'
  const num = Number(value)
  return Number.isFinite(num) ? formatWan(num, '—') : '—'
}

/** 条数：千分位整数，空值 — */
export const countText = (value: unknown): string => {
  if (value === null || value === undefined || value === '') return '—'
  const num = Number(value)
  return Number.isFinite(num) ? num.toLocaleString('zh-CN') : String(value)
}

/** 普通文本：空值 — */
export const plainText = (value: unknown): string =>
  value === null || value === undefined || value === '' ? '—' : String(value)

/** 按列单位挑格式化口径 */
export const cellText = (unit: string | undefined, value: unknown): string =>
  unit === 'yuan' ? yuanText(value) : unit === 'count' ? countText(value) : plainText(value)

/**
 * 模型漏标 unit 时按标题兜底推断：标题像金额（欠/收/价/额/款/成本/利润/元…）且值是数字，就按元处理。
 * 「一句话问数据」曾把 440640 裸数直接显示出来（e2e-full P1-2）。标题像条数/天数的不算金额。
 */
const AMOUNT_TITLE = /(金额|欠|已收|实收|未收|到账|回款|开票|价|合同额|总额|成本|利润|毛利|应收|应付|元|万)/
const COUNT_TITLE = /(数|天|次|期|笔|个|件|条|率|%|占比|编号|号|日期|时间)$/
export const resolveUnit = (unit: string | undefined, title: string | undefined): string | undefined => {
  if (unit) return unit
  const t = String(title ?? '')
  if (COUNT_TITLE.test(t)) return undefined
  return AMOUNT_TITLE.test(t) ? 'yuan' : undefined
}
