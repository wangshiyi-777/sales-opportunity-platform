import dayjs from 'dayjs'

/**
 * 首页待办「行尾原地办结坞」的公共动作（顺延 / 完成 / 复制催办）。
 *
 * 为什么单独成文件：首页 1800 行已经太挤（AGENTS.md 大文件拆分铁律），
 * 而且移动端 `/m/` 与新抽屉以后要复用同一套「顺延到哪天 / 取消时怎么删」的规则。
 */

/**
 * 顺延口径统一在这里：给定天数和「今天」，算出落到哪天。
 *  - `days`：往后推几天；
 *  - `untilDate`：任务静默接口要的 yyyy-MM-dd；后端换成「第二天 0 点后恢复」。
 */
export const snoozeTarget = (days: number, base = dayjs()) => {
  const target = base.add(days, 'day')
  return {
    days,
    untilDate: target.format('YYYY-MM-DD'),
    label: describeOffset(days, target)
  }
}

const describeOffset = (days: number, target: dayjs.Dayjs) => {
  if (days === 1) return '明天'
  if (days === 2) return '后天'
  if (days === 3) return '3 天后'
  return `${target.format('MM-DD')} 周${'日一二三四五六'[target.day()]}`
}

/** 下周一：今天就是周一也指 7 天后，避免「顺延」点下去等于没动 */
export const nextMondayTarget = (base = dayjs()) => {
  const offset = (8 - base.day()) % 7 || 7
  const target = base.add(offset, 'day')
  return {
    days: offset,
    untilDate: target.format('YYYY-MM-DD'),
    label: `下周一 ${target.format('MM-DD')}`
  }
}

export type SnoozeChoice = ReturnType<typeof snoozeTarget>

export const snoozeChoices = (base = dayjs()): SnoozeChoice[] => [
  snoozeTarget(1, base),
  snoozeTarget(3, base),
  nextMondayTarget(base)
]

/**
 * 催办话术只对「收款」类待办有意义：其余待办（停滞、缺合同）点了也没有合同可催。
 * 与后端 `overdue_receivable` / `invoiced_not_received` 两个 kind 对齐。
 */
export const CHASE_KINDS = new Set(['overdue_receivable', 'invoiced_not_received'])

export const isChaseRisk = (kind?: string | null) => !!kind && CHASE_KINDS.has(kind)

/** 首页 / 独立风险接口两边的行结构不完全一样（空值可为 null），这里取最小公约数 */
export interface RiskRowLike {
  kind?: string | null
  opportunityId?: number | null
  channelPartyId?: number | null
  fingerprint?: string | null
}

/**
 * 一条待办能不能「原地办结」。
 *
 *  - 风险提醒（带指纹）：顺延走静默接口、完成也走静默并记一句结果；
 *  - 没有指纹的行（渠道级占位、外部注入）：整条坞都不出，避免死按钮。
 */
export const canDockRisk = (row: RiskRowLike) => !!row.fingerprint

/** 一行待办的唯一键：同一个商机 + 同一种风险可能有多条，拼上到期日才不会串 */
export const riskRowKey = (row: RiskRowLike) =>
  `${row.kind ?? ''}|${row.opportunityId ?? ''}|${row.channelPartyId ?? ''}|${row.fingerprint ?? ''}`
