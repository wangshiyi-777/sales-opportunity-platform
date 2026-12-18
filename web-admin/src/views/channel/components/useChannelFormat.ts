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
export interface FormatWanOptions {
  /**
   * 不足 1 万时是否追加「元」（默认 true）。
   * 与移动端 money() 有差异：移动端 <0.005 显示「0 元」、≥1 万用最多两位小数且不走 NBSP；
   * 这里不足 1 万一律取整到「元」，满万固定最多两位小数并用 NBSP 防折行。
   * 只有把多个金额拼进同一句话时传 false，让单位只出现一次。
   */
  withUnit?: boolean
}

export const formatWan = (
  value?: number | string | null,
  empty = '—',
  options: FormatWanOptions = {}
): string => {
  if (value === undefined || value === null || value === '') return empty
  const num = Number(value)
  if (Number.isNaN(num)) return String(value)
  // 先按「千分位取整」判断单位：9999.6 四舍五入就是 10000，应显示「1 万」而不是「10,000 元」
  const roundedYuan = Math.round(Math.abs(num))
  const { withUnit = true } = options
  if (roundedYuan < 10000) {
    // -0.4 取整后是 -0，不能显示「-0 元」
    const magnitude = roundedYuan === 0 ? 0 : roundedYuan
    const sign = num < 0 && magnitude !== 0 ? '-' : ''
    const body = `${sign}${magnitude.toLocaleString('zh-CN')}`
    return withUnit ? `${body}\u00A0元` : body
  }
  const wan = (Math.abs(num) / 10000).toFixed(2).replace(/\.?0+$/, '')
  return `${num < 0 ? '-' : ''}${wan}\u00A0万`
}

/**
 * 九期 Phase 0：金额拆成「整数 / 小数 / 单位」三段，供 SplitAmount 做双色阶展示。
 *
 * - ≥1 万：返回 int='138'、dec='05'、unit='万'（最多两位小数，去掉末尾 0）；
 * - <1 万：返回整数元（int='3,200'、dec=''、unit='元'）；
 * - 空值返回 empty（默认 `—`），非数字原样塞进 int、dec/unit 留空。
 *
 * 只做拆分，不改 formatWan / formatAmount 的任何签名与口径。
 */
export interface WanParts {
  /** 整数段（含千分位与负号） */
  int: string
  /** 小数段（不含小数点；整数金额为空串） */
  dec: string
  /** 单位段（'万' / '元'，空值或非数字为空串） */
  unit: string
  /** 空值占位（非空值时为空串） */
  empty: string
}

export const splitWanParts = (
  value?: number | string | null,
  empty = '—'
): WanParts => {
  if (value === undefined || value === null || value === '') {
    return { int: '', dec: '', unit: '', empty }
  }
  const num = Number(value)
  if (Number.isNaN(num)) {
    return { int: String(value), dec: '', unit: '', empty: '' }
  }
  const abs = Math.abs(num)
  // 9999.6 取整是 10000，应进「万」档，和 formatWan 保持一致
  const roundedYuan = Math.round(abs)
  if (roundedYuan < 10000) {
    const magnitude = roundedYuan === 0 ? 0 : roundedYuan
    const sign = num < 0 && magnitude !== 0 ? '-' : ''
    return { int: `${sign}${magnitude.toLocaleString('zh-CN')}`, dec: '', unit: '元', empty: '' }
  }
  const sign = num < 0 ? '-' : ''
  const [intPart, decPart = ''] = (abs / 10000).toFixed(2).split('.')
  return {
    int: `${sign}${intPart}`,
    dec: decPart.replace(/0+$/, ''),
    unit: '万',
    empty: ''
  }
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
 * el-table 金额列 formatter：精确金额一律带「元」，与详情/文字版口径一致。
 * 空值返回 `—`（NULL 绝不当 0），非数字原样返回。
 */
export const amountFormatter = (
  _row: any,
  _column: any,
  cellValue: number | string | null | undefined
): string => formatMoneyExact(cellValue)

/**
 * 复制纯文本到剪贴板：优先走 `navigator.clipboard`，
 * HTTP 非安全上下文（如 http://110.40.203.68:13712）或接口抛错时，
 * 降级为隐藏 `<textarea>` + `document.execCommand('copy')`。
 * 返回是否复制成功，调用方在 `false` 时才提示「请手动选择文字复制」。
 */
export const copyPlainText = async (text: string): Promise<boolean> => {
  try {
    if (navigator.clipboard && window.isSecureContext) {
      await navigator.clipboard.writeText(text)
      return true
    }
  } catch {
    // 走下面的降级方案
  }
  try {
    const area = document.createElement('textarea')
    area.value = text
    area.setAttribute('readonly', '')
    area.style.position = 'fixed'
    area.style.top = '-9999px'
    area.style.left = '-9999px'
    area.style.opacity = '0'
    document.body.appendChild(area)
    area.select()
    const ok = document.execCommand('copy')
    document.body.removeChild(area)
    return ok
  } catch {
    return false
  }
}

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
  // 只记了日期（导入数据时分秒都是 0）：不显示无意义的「00:00」（e2e-full P1-19）
  if (d.hour() === 0 && d.minute() === 0 && d.second() === 0) {
    if (d.year() !== now.year()) return d.format('YYYY-MM-DD')
    return d.isSame(now, 'day') ? '今天' : d.format('MM-DD')
  }
  // 跨年必须带年份：去年 12-28 和今年 12-28 只差一个数字，对账时最容易把去年的当成今年的
  if (d.year() !== now.year()) return d.format('YYYY-MM-DD HH:mm')
  if (d.isSame(now, 'day')) return '今天 ' + d.format('HH:mm')
  return d.format('MM-DD HH:mm')
}

/** el-table 日期时间列 formatter，空值返回 `—` */
export const dateTimeFormatter = (_row: any, _column: any, cellValue: any): string =>
  formatDateTime(cellValue)

export { dateFormatter, dateFormatter2, formatDate }
