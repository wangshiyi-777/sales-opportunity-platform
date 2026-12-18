import request from '@/config/axios'

export interface DevRunLog {
  id: number
  type: 'catalog_sync' | 'commit_sync' | 'analysis' | 'suggest' | 'review' | 'attach'
  triggerType: 'manual' | 'job' | 'auto'
  operator: number
  parentId?: number | null
  repositoryId?: number | null
  status: 'running' | 'success' | 'partial' | 'failed' | 'skipped' | 'deferred'
  progressDone?: number
  progressTotal?: number
  summary?: string | null
  error?: string | null
  inputTokens?: number
  outputTokens?: number
  startedTime?: string
  endedTime?: string | null
  durationMs?: number
  /** 列表用：仓库名、操作人昵称、子记录数 */
  repositoryName?: string | null
  operatorName?: string | null
  childCount?: number | null
  /** 研发日志：谁、做了什么、对谁、内容、结果 */
  category?: 'operation' | 'task' | string
  action?: string | null
  targetsJson?: string | null
  contentJson?: string | null
  changesJson?: string | null
  errorHint?: string | null
  triggerRunId?: number | null
  /** 列表用：展开后才拉取的子记录（R3-09：不再每行预取） */
  children?: DevRunLog[]
}

export interface DevStatusBar {
  lastSync?: Record<string, any> | null
  queued?: number
  analyzing?: number
  analyzedToday?: number
  analysisFailed?: number
  reviewPending?: number
  reviewedToday?: number
  tokensUsed?: number
  tokensBudget?: number
  tokensWeekAvg?: number
  runningSync?: { runId: number; done: number; total: number } | null
  queueEta?: string | null
  unanalyzed?: number
  shelvedIgnored?: number
  internalCount?: number
  confidentCount?: number
  deepPending?: number
  todaySummary?: Record<string, { total: number; success: number; failed: number }>
}

/** 研发运行记录 */
export const DevRunLogApi = {
  page: async (params: any) =>
    await request.get({ url: '/channel/dev-repository/run-log/page', params }),
  get: async (id: number) =>
    await request.get({ url: '/channel/dev-repository/run-log/get', params: { id } }),
  statusBar: async (): Promise<DevStatusBar> =>
    await request.get({ url: '/channel/dev-repository/status-bar' })
}
