/**
 * 我的今日待办摘要 → 固定 4 组（本周必催回款 / 超期里程碑 / 到期还款承诺 / 已签上游待补本方合同）。
 *
 * 后端 /channel/push/my-digest 已按这 4 组下发；这里再做一层「按风险类型归组」，
 * 保证某个分组被拆散或顺序变化时，前端仍稳定落到同样的 4 格，并给出可点的筛选类型。
 */
import { formatWan, sumAmounts } from '../../components/useChannelFormat'
import type { DigestGroup, DigestItem } from '@/api/channel/push'

/** 4 组固定顺序的键 */
export type DigestBucketKey =
  | 'collect_due'
  | 'milestone_overdue'
  | 'debt_promise_due'
  | 'own_contract_unsigned'

export interface DigestBucketDef {
  key: DigestBucketKey
  /** 人话标题 */
  label: string
  /** 点进去看待办时用的风险类型（待办页 activeKind 口径） */
  kind: string
}

/** 固定 4 组：顺序即页面顺序，绝不随接口增删 */
export const DIGEST_BUCKETS: DigestBucketDef[] = [
  { key: 'collect_due', label: '本周必催回款', kind: 'overdue_receivable' },
  { key: 'milestone_overdue', label: '超期里程碑', kind: 'milestone_overdue' },
  { key: 'debt_promise_due', label: '到期还款承诺', kind: 'debt_promise_due' },
  { key: 'own_contract_unsigned', label: '已签上游待补本方合同', kind: 'own_contract_unsigned' }
]

const BUCKET_KEYS = new Set<string>(DIGEST_BUCKETS.map((item) => item.key))

/** 风险类型 → 分组键；不在推送范围内的类型返回 null */
const KIND_TO_BUCKET: Record<string, DigestBucketKey> = {
  overdue_receivable: 'collect_due',
  invoiced_not_received: 'collect_due',
  receivable_due_soon: 'collect_due',
  milestone_overdue: 'milestone_overdue',
  debt_promise_due: 'debt_promise_due',
  own_contract_unsigned: 'own_contract_unsigned'
}

export const bucketKeyOfKind = (kind?: string | null): DigestBucketKey | null =>
  kind ? (KIND_TO_BUCKET[kind] ?? null) : null

/** 一组算好的数量与金额 */
export interface DigestBucket {
  key: DigestBucketKey
  label: string
  kind: string
  /** 这一组有几件事 */
  count: number
  /** 金额合计（元）；没有金额时为 0 */
  amount: number
  /** 是否真带金额（金额接口只有站内下发，纯交付关系会没有） */
  hasAmount: boolean
  /** 金额文案，走 formatWan；无金额为空串 */
  amountText: string
}

/**
 * 把接口返回的分组摊平成固定 4 组。
 *
 * 归组优先看每条待办自己的 kind（同一分组里可能混着 3 种回款类型），
 * 认不出 kind 再退回接口给的分组键，两者都没有就丢弃（不属于推送范围）。
 * 金额按「分」累加，避免浮点误差；金额全为空时不显示金额，绝不把未知当 0。
 */
export const buildDigestBuckets = (groups?: DigestGroup[] | null): DigestBucket[] => {
  const counts = new Map<DigestBucketKey, number>()
  const amounts = new Map<DigestBucketKey, (number | string | null | undefined)[]>()
  const seen = new Set<string>()

  for (const group of groups ?? []) {
    const fallback = BUCKET_KEYS.has(String(group.key))
      ? (group.key as DigestBucketKey)
      : null
    for (const item of (group.items ?? []) as DigestItem[]) {
      const key = bucketKeyOfKind(item.kind) ?? fallback
      if (!key) continue
      // 同一件事不要因为接口重复下发被数两遍
      const uniq =
        item.taskId != null
          ? String(item.taskId)
          : [key, item.opportunityName ?? '', item.dueDate ?? '', item.kind ?? ''].join(':')
      if (seen.has(uniq)) continue
      seen.add(uniq)
      counts.set(key, (counts.get(key) ?? 0) + 1)
      const list = amounts.get(key) ?? []
      list.push(item.amount)
      amounts.set(key, list)
    }
  }

  return DIGEST_BUCKETS.map((def) => {
    const count = counts.get(def.key) ?? 0
    const values = amounts.get(def.key) ?? []
    const hasAmount = values.some((value) => value !== null && value !== undefined && value !== '')
    const amount = hasAmount ? sumAmounts(values) : 0
    return {
      key: def.key,
      label: def.label,
      kind: def.kind,
      count,
      amount,
      hasAmount,
      amountText: hasAmount && amount > 0 ? formatWan(amount) : ''
    }
  })
}

/** 4 组合计件数（摘要条右侧「共 N 件」） */
export const digestTotal = (buckets: DigestBucket[]): number =>
  buckets.reduce((total, bucket) => total + bucket.count, 0)
