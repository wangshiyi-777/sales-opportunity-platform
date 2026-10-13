/**
 * 渠道业务统一格式化工具：金额（千分位 + 两位小数 + 币种）与日期。
 * 页面统一从这里引入，避免每处手写格式化逻辑。
 */
import { dateFormatter, dateFormatter2, formatDate } from '@/utils/formatTime'

/** 后端当前仅支持 CNY，保留常量便于统一展示 */
export const CHANNEL_CURRENCY = 'CNY'

/**
 * 金额格式化：千分位 + 固定两位小数 + 币种。
 * 空值返回 `-`，非数字原样返回。
 */
export const formatAmount = (
  value?: number | string | null,
  currency: string = CHANNEL_CURRENCY
): string => {
  if (value === undefined || value === null || value === '') {
    return '-'
  }
  const num = typeof value === 'string' ? Number(value) : value
  if (typeof num !== 'number' || Number.isNaN(num)) {
    return String(value)
  }
  const fixed = num.toFixed(2)
  const negative = fixed.startsWith('-')
  const [intPart, decimalPart] = (negative ? fixed.slice(1) : fixed).split('.')
  const withSeparator = intPart.replace(/\B(?=(\d{3})+(?!\d))/g, ',')
  const suffix = currency ? ` ${currency}` : ''
  return `${negative ? '-' : ''}${withSeparator}.${decimalPart}${suffix}`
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

/** 日期时间格式化：YYYY-MM-DD HH:mm:ss，空值返回 `-` */
export const formatDateTime = (value?: string | null): string => (value ? formatDate(value) : '-')

/** el-table 日期时间列 formatter，空值返回 `-` */
export const dateTimeFormatter = (_row: any, _column: any, cellValue: any): string =>
  cellValue ? formatDate(cellValue) : '-'

export { dateFormatter, dateFormatter2, formatDate }
