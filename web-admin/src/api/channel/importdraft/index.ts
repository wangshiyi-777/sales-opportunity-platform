import request from '@/config/axios'

export interface ImportDraft {
  id: number
  file_name: string
  status: 'parsing' | 'ready' | 'applying' | 'applied' | 'cancelled' | 'failed'
  total_rows?: number
  done_rows?: number
  model_id?: number
  batch_id?: number | null
  error?: string | null
}

export interface DraftFlag {
  field?: string
  level?: 'warn' | 'error'
  message?: string
  ruleValue?: unknown
  aiValue?: unknown
}

export interface DraftRow {
  id: number
  sheet?: string
  row_no?: number
  raw_json?: Record<string, string> | null
  rule_json?: Record<string, any> | null
  ai_json?: Record<string, any> | null
  final_json?: Record<string, any> | null
  source?: 'ai' | 'rule' | 'cache'
  flags_json?: DraftFlag[] | null
  status: 'pending' | 'accepted' | 'edited' | 'skipped'
}

/** Excel 导入草稿（AI 逐行理解 → 用户确认 → 提交） */
export const ImportDraftApi = {
  create: async (file: File): Promise<number> => {
    const form = new FormData()
    form.append('file', file)
    return await request.post({
      url: '/channel/import/draft/create',
      data: form,
      headers: { 'Content-Type': 'multipart/form-data' }
    })
  },
  get: async (id: number): Promise<ImportDraft> =>
    await request.get({ url: '/channel/import/draft/get', params: { id } }),
  list: async (): Promise<ImportDraft[]> =>
    await request.get({ url: '/channel/import/draft/list' }),
  rows: async (id: number, filter?: string): Promise<DraftRow[]> =>
    await request.get({ url: '/channel/import/draft/rows', params: { id, filter } }),
  updateRow: async (data: {
    rowId: number
    finalJson: Record<string, any>
    field?: string
    aiValue?: unknown
    finalValue?: unknown
    rawText?: string
  }): Promise<boolean> => await request.put({ url: '/channel/import/draft/row/update', data }),
  updateRowStatus: async (rowIds: number[], status: string): Promise<boolean> =>
    await request.put({ url: '/channel/import/draft/row/status', data: { rowIds, status } }),
  acceptClean: async (id: number): Promise<boolean> =>
    await request.put({ url: '/channel/import/draft/row/accept-clean', params: { id } }),
  submitBlockers: async (id: number): Promise<string[]> =>
    await request.get({ url: '/channel/import/draft/submit-blockers', params: { id } }),
  preview: async (id: number) =>
    await request.post({ url: '/channel/import/draft/preview', params: { id } }),
  supplementAcceptance: async (id: number): Promise<number> =>
    await request.post({ url: '/channel/import/draft/supplement-acceptance', params: { id } }),
  apply: async (id: number) =>
    await request.post({ url: '/channel/import/draft/apply', params: { id } }),
  cancel: async (id: number): Promise<boolean> =>
    await request.post({ url: '/channel/import/draft/cancel', params: { id } })
}
