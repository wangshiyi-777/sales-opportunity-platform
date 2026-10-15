import request from '@/config/axios'

export interface ExcelImportRow {
  sheet: string
  rowNo: number
  name: string
  /** create 新建 / update 更新 / unchanged 无变化 / skip 跳过 / fail 失败 */
  action: 'create' | 'update' | 'unchanged' | 'skip' | 'fail'
  opportunityId?: number
  changes: string[]
  warnings: string[]
  error?: string
  importKey?: string
  /** 开票/到账日期在备注中找不到、记为导入当天的笔数 */
  unknownDates?: number
  timeline?: TimelineItem[]
  clues?: ClueItem[]
}

/** 备注时间线中的一条 */
export interface TimelineItem {
  date: string
  dateText: string
  /** receipt 收款、invoice 开票、sign 签约、won 中标、bid 投标、quote 报价、other 其他、ignore 忽略 */
  kind: string
  text: string
  amount?: number | null
  doubtful: boolean
  doubtReason?: string | null
  fixed?: boolean
  /** 本次导入用到了它的日期 */
  usedFor?: string | null
  textHash: string
}

/** 备注中的待确认线索 */
export interface ClueItem {
  /** fee_points 扣点、annual_fee 年费、payment_terms 付款条款、debt_hint 欠款说法 */
  type: 'fee_points' | 'annual_fee' | 'payment_terms' | 'debt_hint'
  text: string
  date?: string | null
  value?: number | null
}

export const TIMELINE_KINDS: { value: string; label: string; type: 'success' | 'primary' | 'warning' | 'info' | 'danger' }[] = [
  { value: 'receipt', label: '收款', type: 'success' },
  { value: 'invoice', label: '开票', type: 'primary' },
  { value: 'sign', label: '签约', type: 'warning' },
  { value: 'won', label: '中标', type: 'warning' },
  { value: 'bid', label: '投标', type: 'info' },
  { value: 'quote', label: '报价', type: 'info' },
  { value: 'other', label: '其他', type: 'info' },
  { value: 'no_progress', label: '无进展', type: 'info' },
  { value: 'ignore', label: '忽略', type: 'info' }
]

export const CLUE_LABEL: Record<string, string> = {
  fee_points: '扣点（通道费）',
  annual_fee: '年费',
  payment_terms: '付款条款',
  debt_hint: '欠款说法'
}

export interface ExcelImportResult {
  preview: boolean
  total: number
  created: number
  updated: number
  unchanged: number
  skipped: number
  failed: number
  skippedSheets: string[]
  rows: ExcelImportRow[]
  doubtfulCount?: number
  clueCount?: number
  unknownDateCount?: number
}

const upload = async (url: string, file: File): Promise<ExcelImportResult> => {
  const data = new FormData()
  data.append('file', file)
  const res: any = await request.upload({ url, data, timeout: 600000 })
  return res?.data ?? res
}

/** Excel 项目进展导入：先预览（不写数据），确认后执行 */
export const ExcelImportApi = {
  preview: (file: File) => upload('/channel/import/excel/preview', file),
  apply: (file: File) => upload('/channel/import/excel/apply', file),
  /** 修正备注解析（类型或日期），下次导入同一条按修正处理 */
  remarkFix: async (data: { importKey: string; textHash: string; kind?: string; date?: string }) =>
    await request.post({ url: '/channel/import/excel/remark-fix', data })
}
