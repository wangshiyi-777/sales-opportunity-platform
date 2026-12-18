import { describe, expect, it } from 'vitest'
import { stuckOf } from '../boardHelpers'

describe('stuckOf 签了没收齐', () => {
  it('收了一部分：写还剩多少没收，不能写「还没收款」', () => {
    const r = stuckOf({ stuckType: 'signed_not_received', contractAmount: 150000, receivedAmount: 116500, stuckDays: 59 } as any)
    expect(r?.text).toMatch(/^还有 3\.35\s万 没收 · 59 天没动$/)
    expect(r?.text).not.toContain('还没收款')
  })
  it('一分没收：签了 N 天还没收款', () => {
    const r = stuckOf({ stuckType: 'signed_not_received', contractAmount: 50000, receivedAmount: 0, stuckDays: 12 } as any)
    expect(r?.text).toBe('签了 12 天还没收款')
  })
})
