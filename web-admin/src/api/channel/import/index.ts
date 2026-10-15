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
  apply: (file: File) => upload('/channel/import/excel/apply', file)
}
