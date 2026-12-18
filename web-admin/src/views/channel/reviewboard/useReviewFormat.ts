import { computed, type ComputedRef, type Ref } from 'vue'

/** 区间起始（含头不含尾）辅助：把日期格式化为后端约定的「YYYY-MM-DD 00:00:00」 */
export const fmtDate = (date: Date) =>
  `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(
    date.getDate()
  ).padStart(2, '0')} 00:00:00`

/**
 * 复盘周期区间（从 reviewboard/index.vue 机械抽出）：本周 / 本月 / 今年三种口径，含头不含尾。
 */
export const computeRangeOf = (deps: {
  mode: Ref<'week' | 'month' | 'year'>
  now: Date
  month: Ref<string>
  year: Ref<string>
}): ComputedRef<[string, string]> => {
  const { mode, now, month, year } = deps
  return computed<[string, string]>(() => {
    if (mode.value === 'week') {
      const day = now.getDay() === 0 ? 6 : now.getDay() - 1
      const start = new Date(now.getFullYear(), now.getMonth(), now.getDate() - day)
      const end = new Date(start.getFullYear(), start.getMonth(), start.getDate() + 7)
      return [fmtDate(start), fmtDate(end)]
    }
    if (mode.value === 'year') {
      return [`${year.value}-01-01 00:00:00`, `${Number(year.value) + 1}-01-01 00:00:00`]
    }
    const [y, m] = month.value.split('-').map(Number)
    const start = new Date(y, m - 1, 1)
    const end = new Date(y, m, 1)
    return [fmtDate(start), fmtDate(end)]
  })
}
