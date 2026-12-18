import { afterEach, describe, expect, it, vi } from 'vitest'
import dayjs from 'dayjs'
import {
  amountFormatter,
  copyPlainText,
  formatAmount,
  formatDateTime,
  formatMoneyExact,
  formatWan,
  splitWanParts,
  sumAmounts
} from '../useChannelFormat'

describe('formatAmount（千分位 + 两位小数，空值破折号）', () => {
  it('空值 / 空串返回破折号，NULL 不当 0', () => {
    expect(formatAmount(undefined)).toBe('—')
    expect(formatAmount(null)).toBe('—')
    expect(formatAmount('')).toBe('—')
  })

  it('整数与小数的千分位与两位小数', () => {
    expect(formatAmount(0)).toBe('0.00')
    expect(formatAmount(14000)).toBe('14,000.00')
    expect(formatAmount('1234567.891')).toBe('1,234,567.89')
  })

  it('负数保留负号且千分位正确', () => {
    expect(formatAmount(-1234.5)).toBe('-1,234.50')
  })

  it('非数字原样返回', () => {
    expect(formatAmount('abc')).toBe('abc')
  })

  it('可追加后缀', () => {
    expect(formatAmount(14000, ' 元')).toBe('14,000.00 元')
  })
})

describe('formatWan（看板大数：满万显示万、不足万取整元）', () => {
  it('空值返回自定义占位', () => {
    expect(formatWan(undefined)).toBe('—')
    expect(formatWan(null, '缺')).toBe('缺')
  })

  it('空值返回默认破折号，NULL 绝不当 0', () => {
    expect(formatWan(null)).toBe('—')
  })

  it('0 显示 0 元，不是破折号', () => {
    expect(formatWan(0)).toBe('0\u00A0元')
  })

  it('1.2 万按最多两位小数去尾零', () => {
    expect(formatWan(12000)).toBe('1.2\u00A0万')
  })

  it('不足 1 万显示整数元 + NBSP 单位', () => {
    expect(formatWan(3200)).toBe('3,200\u00A0元')
    expect(formatWan(9999)).toBe('9,999\u00A0元')
  })

  it('9999.6 四舍五入进「万」档', () => {
    expect(formatWan(9999.6)).toBe('1\u00A0万')
  })

  it('满万显示最多两位小数（去掉末尾 0）', () => {
    expect(formatWan(1380500)).toBe('138.05\u00A0万')
    expect(formatWan(10000)).toBe('1\u00A0万')
    // ≥1 万分支不做千分位，直接对 (num/10000).toFixed(2) 去尾零
    expect(formatWan(12500000)).toBe('1250\u00A0万')
  })

  it('负零不显示 -0 元', () => {
    expect(formatWan(-0.4)).toBe('0\u00A0元')
  })

  it('withUnit=false 时不追加单位', () => {
    expect(formatWan(3200, '—', { withUnit: false })).toBe('3,200')
  })
})

describe('splitWanParts（金额三段拆分）', () => {
  it('空值返回占位', () => {
    expect(splitWanParts(null, '缺')).toEqual({ int: '', dec: '', unit: '', empty: '缺' })
  })

  it('满万拆出 int/dec/unit', () => {
    expect(splitWanParts(1380500)).toEqual({ int: '138', dec: '05', unit: '万', empty: '' })
  })

  it('不足万取整元', () => {
    expect(splitWanParts(3200)).toEqual({ int: '3,200', dec: '', unit: '元', empty: '' })
  })
})

describe('sumAmounts（按分累加避免浮点误差）', () => {
  it('0.1 + 0.2 精确等于 0.3', () => {
    expect(sumAmounts([0.1, 0.2])).toBe(0.3)
  })

  it('忽略空值与非有限数', () => {
    expect(sumAmounts([100, null, undefined, '', NaN, '50.5'])).toBe(150.5)
  })
})

describe('formatDateTime（今年不跨年规则 + 空值破折号）', () => {
  it('空值 / 非法值返回破折号', () => {
    expect(formatDateTime(undefined)).toBe('—')
    expect(formatDateTime(null)).toBe('—')
    expect(formatDateTime('not-a-date')).toBe('—')
  })

  it('今年内非今天显示 MM-DD HH:mm', () => {
    const now = dayjs()
    // 取今年中一个明显不是今天的日子（往前推 40 天，跨年后 1 月可能落到去年，需保护）
    let d = now.subtract(40, 'day').hour(10).minute(5)
    if (d.year() !== now.year()) d = now.startOf('year').hour(10).minute(5)
    const expected = d.format('MM-DD HH:mm')
    expect(formatDateTime(d.valueOf())).toBe(expected)
  })

  it('跨年显示带年份 YYYY-MM-DD HH:mm', () => {
    const d = dayjs().subtract(1, 'year').startOf('year').hour(9).minute(30)
    expect(formatDateTime(d.valueOf())).toBe(d.format('YYYY-MM-DD HH:mm'))
  })

  it('时分秒全为 0（只记了日期）不显示 00:00', () => {
    const lastYear = dayjs().subtract(1, 'year').startOf('year')
    expect(formatDateTime(lastYear.valueOf())).toBe(lastYear.format('YYYY-MM-DD'))
    expect(formatDateTime(dayjs().startOf('day').valueOf())).toBe('今天')
  })
})

describe('copyPlainText（安全上下文直写，非安全上下文降级 execCommand）', () => {
  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('安全上下文走 navigator.clipboard.writeText 并返回 true', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined)
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true })
    Object.defineProperty(window, 'isSecureContext', { value: true, configurable: true })
    const ok = await copyPlainText('hello')
    expect(ok).toBe(true)
    expect(writeText).toHaveBeenCalledWith('hello')
  })

  it('clipboard 抛错时降级到 execCommand，成功返回 true', async () => {
    const writeText = vi.fn().mockRejectedValue(new Error('denied'))
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true })
    Object.defineProperty(window, 'isSecureContext', { value: true, configurable: true })
    const exec = vi.fn().mockReturnValue(true)
    ;(document as any).execCommand = exec
    const ok = await copyPlainText('fallback')
    expect(ok).toBe(true)
    expect(exec).toHaveBeenCalledWith('copy')
  })

  it('非安全上下文（HTTP）直接走降级 execCommand', async () => {
    Object.defineProperty(navigator, 'clipboard', { value: undefined, configurable: true })
    Object.defineProperty(window, 'isSecureContext', { value: false, configurable: true })
    const exec = vi.fn().mockReturnValue(true)
    ;(document as any).execCommand = exec
    const ok = await copyPlainText('http-case')
    expect(ok).toBe(true)
    expect(exec).toHaveBeenCalledWith('copy')
  })

  it('降级也失败时返回 false', async () => {
    Object.defineProperty(navigator, 'clipboard', { value: undefined, configurable: true })
    Object.defineProperty(window, 'isSecureContext', { value: false, configurable: true })
    ;(document as any).execCommand = vi.fn().mockReturnValue(false)
    const ok = await copyPlainText('x')
    expect(ok).toBe(false)
  })
})


describe('formatMoneyExact（精确金额带「元」）', () => {
  it('千分位两位小数并追加「元」', () => {
    expect(formatMoneyExact(200000)).toBe('200,000.00 元')
    expect(formatMoneyExact('1234.5')).toBe('1,234.50 元')
  })

  it('空值返回破折号，NULL 不当 0', () => {
    expect(formatMoneyExact(undefined)).toBe('—')
    expect(formatMoneyExact(null)).toBe('—')
    expect(formatMoneyExact('')).toBe('—')
  })

  it('可自定义空值占位', () => {
    expect(formatMoneyExact(null, '未签')).toBe('未签')
  })
})

describe('amountFormatter（el-table 金额列：带「元」、空值「—」）', () => {
  it('输出与 formatMoneyExact 一致，带「元」', () => {
    expect(amountFormatter(null, null, 200000)).toBe('200,000.00 元')
    expect(amountFormatter(null, null, 3636)).toBe('3,636.00 元')
  })

  it('空值返回破折号，NULL 绝不当 0', () => {
    expect(amountFormatter(null, null, null)).toBe('—')
    expect(amountFormatter(null, null, undefined)).toBe('—')
  })
})
