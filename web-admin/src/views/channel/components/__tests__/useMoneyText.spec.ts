import { describe, expect, it } from 'vitest'
import { tidyAmounts } from '../useMoneyText'

describe('tidyAmounts', () => {
  it('给带元的裸金额补千分位与两位小数', () => {
    expect(tidyAmounts('欠款 150100.00 元，另 2203.9元')).toBe('欠款 150,100.00 元，另 2,203.90元')
  })
  it('编号、日期、手机号、无单位数字不动', () => {
    const t = 'OPP2026121712 于 2026-05-07 联系 13812345678，共 12345 条'
    expect(tidyAmounts(t)).toBe(t)
  })
})
