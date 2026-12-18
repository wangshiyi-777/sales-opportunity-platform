import { describe, expect, it } from 'vitest'
import {
  DIGEST_BUCKETS,
  bucketKeyOfKind,
  buildDigestBuckets,
  digestTotal
} from '../digestBuckets'
import { formatWan } from '../../../components/useChannelFormat'

describe('bucketKeyOfKind（风险类型 → 4 组）', () => {
  it('三种回款类型都归到本周必催回款', () => {
    expect(bucketKeyOfKind('overdue_receivable')).toBe('collect_due')
    expect(bucketKeyOfKind('invoiced_not_received')).toBe('collect_due')
    expect(bucketKeyOfKind('receivable_due_soon')).toBe('collect_due')
  })

  it('里程碑 / 还款承诺 / 待补合同各归本组', () => {
    expect(bucketKeyOfKind('milestone_overdue')).toBe('milestone_overdue')
    expect(bucketKeyOfKind('debt_promise_due')).toBe('debt_promise_due')
    expect(bucketKeyOfKind('own_contract_unsigned')).toBe('own_contract_unsigned')
  })

  it('不在推送范围的类型与空值返回 null', () => {
    expect(bucketKeyOfKind('stale_opportunity')).toBe(null)
    expect(bucketKeyOfKind(undefined)).toBe(null)
    expect(bucketKeyOfKind('')).toBe(null)
  })
})

describe('DIGEST_BUCKETS（固定 4 组顺序）', () => {
  it('顺序与标题固定，不随接口增删', () => {
    expect(DIGEST_BUCKETS.map((b) => b.key)).toEqual([
      'collect_due',
      'milestone_overdue',
      'debt_promise_due',
      'own_contract_unsigned'
    ])
    expect(DIGEST_BUCKETS.map((b) => b.label)).toEqual([
      '本周必催回款',
      '超期里程碑',
      '到期还款承诺',
      '已签上游待补本方合同'
    ])
  })
})

describe('buildDigestBuckets（按 kind 归组 + 金额口径）', () => {
  it('空入参返回 4 组且全部为 0', () => {
    const buckets = buildDigestBuckets(null)
    expect(buckets).toHaveLength(4)
    expect(buckets.every((b) => b.count === 0 && !b.hasAmount)).toBe(true)
    expect(digestTotal(buckets)).toBe(0)
  })

  it('同一分组里混着的回款类型按 kind 拆到 collect_due', () => {
    const buckets = buildDigestBuckets([
      {
        key: 'collect_due',
        items: [
          { taskId: 1, kind: 'overdue_receivable', amount: 12000 },
          { taskId: 2, kind: 'invoiced_not_received', amount: '3000' },
          { taskId: 3, kind: 'receivable_due_soon', amount: null }
        ]
      }
    ])
    const collect = buckets.find((b) => b.key === 'collect_due')!
    expect(collect.count).toBe(3)
    expect(collect.hasAmount).toBe(true)
    expect(collect.amount).toBe(15000)
    expect(collect.amountText).toBe(formatWan(15000))
  })

  it('金额全部为空时 hasAmount=false 且不把未知当 0 展示', () => {
    const buckets = buildDigestBuckets([
      {
        key: 'milestone_overdue',
        items: [
          { taskId: 10, kind: 'milestone_overdue', amount: null },
          { taskId: 11, kind: 'milestone_overdue', amount: '' }
        ]
      }
    ])
    const milestone = buckets.find((b) => b.key === 'milestone_overdue')!
    expect(milestone.count).toBe(2)
    expect(milestone.hasAmount).toBe(false)
    expect(milestone.amountText).toBe('')
  })

  it('kind 缺失时退回接口分组键', () => {
    const buckets = buildDigestBuckets([
      { key: 'debt_promise_due', items: [{ taskId: 20, amount: 5000 }] }
    ])
    const promise = buckets.find((b) => b.key === 'debt_promise_due')!
    expect(promise.count).toBe(1)
    expect(promise.amount).toBe(5000)
  })

  it('同一 taskId 重复下发只数一次', () => {
    const buckets = buildDigestBuckets([
      {
        key: 'collect_due',
        items: [
          { taskId: 30, kind: 'overdue_receivable', amount: 1000 },
          { taskId: 30, kind: 'overdue_receivable', amount: 1000 }
        ]
      }
    ])
    const collect = buckets.find((b) => b.key === 'collect_due')!
    expect(collect.count).toBe(1)
    expect(collect.amount).toBe(1000)
  })

  it('认不出 kind 时退回接口分组键，不丢件', () => {
    const buckets = buildDigestBuckets([
      { key: 'collect_due', items: [{ taskId: 40, kind: 'unknown_kind', amount: 9999 }] }
    ])
    const collect = buckets.find((b) => b.key === 'collect_due')!
    expect(collect.count).toBe(1)
    expect(collect.amount).toBe(9999)
  })

  it('分组键与 kind 都无法归组时丢弃，不污染 4 组', () => {
    const buckets = buildDigestBuckets([
      { key: 'not_a_bucket', items: [{ taskId: 41, kind: 'stale_opportunity', amount: 9999 }] }
    ])
    expect(digestTotal(buckets)).toBe(0)
  })

  it('金额按分累加避免浮点误差', () => {
    const buckets = buildDigestBuckets([
      {
        key: 'collect_due',
        items: [
          { taskId: 50, kind: 'overdue_receivable', amount: 0.1 },
          { taskId: 51, kind: 'overdue_receivable', amount: 0.2 }
        ]
      }
    ])
    const collect = buckets.find((b) => b.key === 'collect_due')!
    expect(collect.amount).toBe(0.3)
  })
})

describe('digestTotal（4 组合计件数）', () => {
  it('把 4 组件数相加', () => {
    const buckets = buildDigestBuckets([
      { key: 'collect_due', items: [{ taskId: 1, kind: 'overdue_receivable' }] },
      { key: 'milestone_overdue', items: [{ taskId: 2, kind: 'milestone_overdue' }] },
      {
        key: 'debt_promise_due',
        items: [
          { taskId: 3, kind: 'debt_promise_due' },
          { taskId: 4, kind: 'debt_promise_due' }
        ]
      }
    ])
    expect(digestTotal(buckets)).toBe(4)
  })
})
