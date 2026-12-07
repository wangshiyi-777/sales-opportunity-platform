import dayjs from 'dayjs'

/**
 * 看板「下一步 / 计划跟进」单元格的行内直改。
 *
 * 交互约定（对齐 Linear / Attio 的 inline edit）：
 *  - 悬停才浮出铅笔，静止时不抢眼睛；点一下原地变成紧凑输入框 + 日期胶囊，不弹抽屉；
 *  - Enter 保存，Esc 取消，失焦保存；保存中锁住 Enter 防连点；
 *  - 日期胶囊「明天 / 3 天后 / 下周一 / 自选」只本地算，不来回打接口；
 *  - 真正写库走 ProjectApi.quickFollow，后端会顺手留一条跟进痕。
 */
/** 从今天起挪 n 天（按日历日算，不碰时分秒，避免跨时区差一天） */
const shiftDays = (base: Date, days: number) =>
  new Date(base.getFullYear(), base.getMonth(), base.getDate() + days)

/** 下周一：今天就是周一也指 7 天后，避免点下去等于没动 */
export const nextMonday = (base = new Date()) => {
  const offset = (8 - base.getDay()) % 7 || 7
  return shiftDays(base, offset)
}

/** 本地日期 → yyyy-MM-dd（toISOString 会转成 UTC，东八区早上会少一天） */
export const toDateKey = (date: Date) => dayjs(date).format('YYYY-MM-DD')

export interface DatePill {
  key: string
  label: string
  /** yyyy-MM-dd；「自选日期」不带值 */
  value?: string
}

export const datePills = (base = new Date()): DatePill[] => {
  const monday = nextMonday(base)
  return [
    { key: 'tomorrow', label: '明天', value: toDateKey(shiftDays(base, 1)) },
    { key: 'three-days', label: '3 天后', value: toDateKey(shiftDays(base, 3)) },
    { key: 'next-monday', label: `下周一 ${dayjs(monday).format('MM-DD')}`, value: toDateKey(monday) },
    { key: 'custom', label: '自选日期' }
  ]
}

/** 计划跟进日的人类说法：今/明/后天，其余 月-日 */
export const describePlanDate = (value?: string | null) => {
  if (!value) return ''
  const date = dayjs(value)
  if (!date.isValid()) return ''
  const diff = date.startOf('day').diff(dayjs().startOf('day'), 'day')
  if (diff === 0) return '今天'
  if (diff === 1) return '明天'
  if (diff === 2) return '后天'
  if (diff < 0) return `${date.format('MM-DD')} · 已过 ${-diff} 天`
  return date.format('MM-DD')
}

/** 把直改结果补进当前行，避免整表重拉造成闪动与滚动条跳位 */
export const applyQuickFollowPatch = <
  T extends { opportunityId: number; nextAction?: string | null; nextFollowUpTime?: number | null }
>(
  rows: T[],
  opportunityId: number,
  patch: { nextAction: string | null; nextFollowUpDate: string | null }
) => {
  const index = rows.findIndex((row) => row.opportunityId === opportunityId)
  if (index < 0) return rows
  const time = patch.nextFollowUpDate
    ? dayjs(`${patch.nextFollowUpDate}T09:00:00`).valueOf()
    : null
  rows[index] = {
    ...rows[index],
    nextAction: patch.nextAction,
    nextFollowUpTime: time,
    lastFollowUpTime: Date.now()
  }
  return rows
}
