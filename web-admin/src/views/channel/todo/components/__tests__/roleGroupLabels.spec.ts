import { describe, expect, it, vi } from 'vitest'

// 只验证角色码映射表，不加载 axios / router 运行时（单测环境无 i18n 全局）
vi.mock('@/config/axios', () => ({ default: {} }))

import { ROLE_GROUP_LABELS } from '@/api/channel/push'

describe('ROLE_GROUP_LABELS（7 个标准角色码 → 中文名）', () => {
  const STANDARD_ROLES = [
    'channel_boss',
    'channel_sales_mgr',
    'channel_sales',
    'channel_pm',
    'channel_impl',
    'channel_dev',
    'channel_finance'
  ]

  it('7 个标准角色码都有非空中文名', () => {
    for (const code of STANDARD_ROLES) {
      const label = ROLE_GROUP_LABELS[code]
      expect(label, code).toBeTruthy()
      expect(typeof label).toBe('string')
      expect(label.trim().length).toBeGreaterThan(0)
    }
  })

  it('不额外臆造角色码', () => {
    expect(Object.keys(ROLE_GROUP_LABELS).sort()).toEqual([...STANDARD_ROLES].sort())
  })
})
