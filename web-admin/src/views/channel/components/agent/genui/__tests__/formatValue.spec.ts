import { describe, expect, it } from 'vitest'
import { resolveUnit, cellText } from '../formatValue'

describe('resolveUnit 模型漏标单位时按标题兜底', () => {
  it('金额类标题按元', () => {
    expect(resolveUnit(undefined, '还欠')).toBe('yuan')
    expect(cellText(resolveUnit(undefined, '合同额'), 440640)).not.toBe('440640')
  })
  it('条数 / 天数 / 日期标题不按元', () => {
    expect(resolveUnit(undefined, '逾期天数')).toBeUndefined()
    expect(resolveUnit(undefined, '开票张数')).toBeUndefined()
    expect(resolveUnit(undefined, '到账日期')).toBeUndefined()
  })
  it('模型明确给了单位就听模型的', () => {
    expect(resolveUnit('count', '金额')).toBe('count')
  })
})
