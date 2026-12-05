/**
 * 渠道业务统一格式化工具：金额（千分位 + 两位小数 + 币种）与日期。
 * 页面统一从这里引入，避免每处手写格式化逻辑。
 */
import dayjs from 'dayjs'
import { dateFormatter, dateFormatter2, formatDate } from '@/utils/formatTime'

/** 后端当前仅支持 CNY，保留常量便于统一展示 */
export const CHANNEL_CURRENCY = 'CNY'

/**
 * 金额格式化：千分位 + 固定两位小数。
 * 默认**不追加币种**（页面上不再出现 CNY）；需要时传第二参数作为后缀（如 ' 元'、'缺'）。
 * 空值返回 `—`（规则 3：全站空值统一用破折号），非数字原样返回。
 *
 * 注意：页面展示请优先用 `formatWan`；本函数只留给「发给对方的文字版 / 对账单」等需要精确到分的场合。
 */
export const formatAmount = (value?: number | string | null, suffix: string = ''): string => {
  if (value === undefined || value === null || value === '') {
    return '—'
  }
  const num = typeof value === 'string' ? Number(value) : value
  if (typeof num !== 'number' || Number.isNaN(num)) {
    return String(value)
  }
  const fixed = num.toFixed(2)
  const negative = fixed.startsWith('-')
  const [intPart, decimalPart] = (negative ? fixed.slice(1) : fixed).split('.')
  const withSeparator = intPart.replace(/\B(?=(\d{3})+(?!\d))/g, ',')
  return `${negative ? '-' : ''}${withSeparator}.${decimalPart}${suffix}`
}

/** 精确到分的元：`14,000.00 元`。只用于输入框旁、文字版、对账单。 */
export const formatMoneyExact = (value?: number | string | null, empty = '—'): string => {
  if (value === undefined || value === null || value === '') return empty
  const num = Number(value)
  if (Number.isNaN(num)) return String(value)
  return `${formatAmount(num)} 元`
}

/**
 * 输入框旁「实时换算成万」的提示（25 的表单规范）：
 * 不足 1 万显示「3,200.00 元」，≥1 万显示「1.25 万」。
 * 空值返回 ''（不显示提示），非数字原样返回。
 */
export const formatAmountWan = (value?: number | string | null): string => {
  if (value === undefined || value === null || value === '') return ''
  const num = Number(value)
  if (Number.isNaN(num)) return ''
  return Math.abs(num) < 10000 ? `${num.toFixed(2)} 元` : formatWan(num)
}

/**
 * 看板类大数：≥1 万显示为「138.05 万」（最多两位小数，去掉末尾 0），不足 1 万显示整数元。
 * 精确金额用 formatAmount 放在 title 里。
 * 数字与单位之间用不换行空格（NBSP），避免「11.82 / 万」被折成两行（规则 3）。
 */
export const formatWan = (value?: number | string | null, empty = '—'): string => {
  if (value === undefined || value === null || value === '') return empty
  const num = Number(value)
  if (Number.isNaN(num)) return String(value)
  const abs = Math.abs(num)
  if (abs < 10000) return `${num < 0 ? '-' : ''}${Math.round(abs).toLocaleString('zh-CN')}`
  const wan = (abs / 10000).toFixed(2).replace(/\.?0+$/, '')
  return `${num < 0 ? '-' : ''}${wan}\u00A0万`
}

/**
 * 金额求和：按「分」做整数累加再换算回元，避免 0.1+0.2 这类浮点误差把合计算成 0.01 偏差。
 * 发出去的对账清单必须用这个，不要直接 `reduce((a, b) => a + Number(x), 0)`。
 */
export const sumAmounts = (values: (number | string | null | undefined)[]): number => {
  let cents = 0
  for (const value of values) {
    if (value === undefined || value === null || value === '') continue
    const num = Number(value)
    if (!Number.isFinite(num)) continue
    cents += Math.round(num * 100)
  }
  return cents / 100
}

/**
 * el-table 金额列 formatter 工厂。
 * 表格中已有独立「币种」列，故默认不追加币种后缀，避免列宽被撑爆截断。
 * @param currency 币种，默认空串（不追加）；传 'CNY' 可显式追加
 */
export const amountFormatter = (
  _row: any,
  _column: any,
  cellValue: number | string | null | undefined
): string => formatAmount(cellValue, '')

/**
 * 日期时间格式化（渠道统一口径，规则见《界面优化方案》规则 4）：
 * 今年内 → `11-02 10:20`；跨年 → `2025-11-02`；空值 → `—`。
 * 绝不显示毫秒时间戳、秒、时区。
 */
export const formatDateTime = (value?: string | number | null): string => {
  if (value === undefined || value === null || value === '') return '—'
  const d = dayjs(value)
  if (!d.isValid()) return '—'
  const now = dayjs()
  // 跨年必须带年份：去年 12-28 和今年 12-28 只差一个数字，对账时最容易把去年的当成今年的
  if (d.year() !== now.year()) return d.format('YYYY-MM-DD HH:mm')
  if (d.isSame(now, 'day')) return '今天 ' + d.format('HH:mm')
  return d.format('MM-DD HH:mm')
}

/** el-table 日期时间列 formatter，空值返回 `—` */
export const dateTimeFormatter = (_row: any, _column: any, cellValue: any): string =>
  formatDateTime(cellValue)

export { dateFormatter, dateFormatter2, formatDate }
