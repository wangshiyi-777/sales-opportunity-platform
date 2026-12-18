import { DICT_TYPE, getDictLabel } from '@/utils/dict'
import { formatMoneyExact } from '../useChannelFormat'

/** 悬停看精确金额 */
export const exact = (value: any) => formatMoneyExact(value)
export const share = (part: any, whole: any) => {
  const w = Number(whole)
  return w > 0 ? `${Math.max(2, Math.min(100, (Number(part) / w) * 100)).toFixed(1)}%` : '0%'
}
export const isAmount = (key: string) => /Amount$|Budget$/.test(key)
export const formatTime = (value: number) => {
  const date = new Date(value)
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}
export const cell = (key: string, value: any) => {
  if (value === null || value === undefined || value === '') return '—'
  if (isAmount(key)) return formatMoneyExact(value)
  if (key === 'stage') return getDictLabel(DICT_TYPE.CHANNEL_OPPORTUNITY_STAGE, value)
  if (key === 'status') return getDictLabel(DICT_TYPE.CHANNEL_CONTRACT_STATUS, value)
  if (/Time$/.test(key) && typeof value === 'number') return formatTime(value)
  return value
}
