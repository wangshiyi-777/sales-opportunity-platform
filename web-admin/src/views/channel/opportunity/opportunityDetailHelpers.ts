/** 研发范围对照的状态文案（与后端 scopeCheck 口径一致） */
export const scopeStatusLabel = (status: string) =>
  ({ implemented: '已实现', partial: '部分', missing: '没看到', extra: '超范围' })[status] ?? status

export const scopeStatusTag = (status: string) =>
  status === 'implemented'
    ? 'success'
    : status === 'partial'
      ? 'warning'
      : status === 'extra'
        ? 'primary'
        : 'info'

export const toDate = (value?: string | number | null): Date | null => {
  if (value === null || value === undefined || value === '') return null
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? null : date
}

/** 只留「月-日」的短日期展示 */
export const md = (value?: string | null) => {
  if (!value) return '—'
  const match = String(value).match(/(\d{4})-(\d{2})-(\d{2})/)
  return match ? `${match[2]}-${match[3]}` : '—'
}
