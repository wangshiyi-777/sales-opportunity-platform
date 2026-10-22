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
  /** 校验提示，如疑似同名 */
  issues?: ImportIssue[]
}

export interface ImportIssue {
  level: 'error' | 'warn' | 'info'
  /** similar_name 疑似同名 */
  code: string
  message: string
  alias?: string
  candidate?: string
}

/** 上次导入有、这次表里没有的项目 */
export interface MissingProject {
  opportunityId: number
  name: string
  stage: string
  canMarkLost: boolean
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
  /** fee_points 扣点、annual_fee 年费、payment_terms 付款条款、debt_hint 欠款说法、debt_promise 还款说法 */
  type: 'fee_points' | 'annual_fee' | 'payment_terms' | 'debt_hint' | 'debt_promise'
  text: string
  date?: string | null
  value?: number | null
  /** 线索编号（真正导入后才有） */
  id?: number
  /** pending 待确认、adopted 已采纳、ignored 已忽略 */
  status?: 'pending' | 'adopted' | 'ignored'
  /** 采纳后会做什么 */
  suggestion?: string
  adoptable?: boolean
  blocker?: string
}

export const TIMELINE_KINDS: {
  value: string
  label: string
  type: 'success' | 'primary' | 'warning' | 'info' | 'danger'
}[] = [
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
  debt_hint: '欠款说法',
  debt_promise: '还款说法'
}

/** 备注待确认线索（商机详情、采纳弹窗） */
export interface ImportClue {
  id: number
  opportunityId: number
  opportunityName?: string
  type: 'fee_points' | 'annual_fee' | 'payment_terms' | 'debt_hint' | 'debt_promise'
  text: string
  date?: string | null
  status: 'pending' | 'adopted' | 'ignored'
  result?: string | null
  suggestion?: string
  adoptable?: boolean
  blocker?: string
  amount?: number | null
  targetDate?: string | null
  rate?: number | null
}

export interface ClueAdoptPayload {
  id: number
  amount?: number | null
  targetDate?: string | null
  rate?: number | null
}

/** 备注待确认线索：列表、采纳、忽略、恢复 */
export const ClueApi = {
  list: async (params: { opportunityId?: number; status?: string }): Promise<ImportClue[]> =>
    await request.get({ url: '/channel/import/clue/list', params }),
  adopt: async (data: ClueAdoptPayload): Promise<string> =>
    await request.post({ url: '/channel/import/clue/adopt', data }),
  ignore: async (id: number): Promise<boolean> =>
    await request.post({ url: '/channel/import/clue/ignore', params: { id } }),
  reopen: async (id: number): Promise<boolean> =>
    await request.post({ url: '/channel/import/clue/reopen', params: { id } })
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
  /** 导入批次编号（真正导入后才有） */
  batchId?: number
  /** 同一份文件之前导入过的时间 */
  duplicateOf?: string | null
  /** 各类变化计数 */
  stats?: Record<string, number>
  debtBefore?: DebtSnapshot | null
  debtAfter?: DebtSnapshot | null
  missingProjects?: MissingProject[]
}

/** 欠款快照（导入前/后） */
export interface DebtSnapshot {
  outstanding: number
  owed: number
  contract?: number
  received?: number
  byChannel: { channelPartyId?: number | null; channelName: string; outstanding: number }[]
}

export interface ImportBatch {
  id: number
  fileName: string
  /** applied 已应用、reverted 已撤回、partial 部分撤回 */
  status: 'applied' | 'reverted' | 'partial'
  rowCount: number
  changeCount: number
  stats?: Record<string, number>
  debtBefore?: DebtSnapshot | null
  debtAfter?: DebtSnapshot | null
  appliedTime: number | string
  revertedTime?: number | string | null
  creator?: string
  revertible: boolean
  changes?: {
    seq: number
    opportunityId?: number | null
    opportunityName?: string | null
    changeType: string
    message: string
    reverted: boolean
  }[]
}

export interface RevertCheck {
  allowed: boolean
  reason?: string
  opportunityCount: number
  changeCount: number
  conflicts: { opportunityId: number; opportunityName: string; laterChanges: string[] }[]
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
  batches: async (): Promise<ImportBatch[]> =>
    await request.get({ url: '/channel/import/excel/batch/list' }),
  batch: async (id: number): Promise<ImportBatch> =>
    await request.get({ url: '/channel/import/excel/batch/get', params: { id } }),
  revertCheck: async (id: number): Promise<RevertCheck> =>
    await request.get({ url: '/channel/import/excel/batch/revert-check', params: { id } }),
  revert: async (
    id: number,
    skipConflicts: boolean
  ): Promise<{
    status: string
    reverted: number
    skipped: number
    failed: number
    errors: string[]
  }> =>
    await request.post({
      url: '/channel/import/excel/batch/revert',
      params: { id, skipConflicts }
    }),
  /** 确认两个名称是同一个客户/渠道 */
  alias: async (alias: string, canonicalName: string) =>
    await request.post({ url: '/channel/import/excel/alias', params: { alias, canonicalName } }),
  /** 表里已没有的项目标记丢单 */
  markLost: async (ids: number[], reason?: string): Promise<number> =>
    await request.post({ url: '/channel/import/excel/mark-lost', params: { reason }, data: ids }),
  /** 修正备注解析（类型或日期），下次导入同一条按修正处理 */
  remarkFix: async (data: { importKey: string; textHash: string; kind?: string; date?: string }) =>
    await request.post({ url: '/channel/import/excel/remark-fix', data })
}
