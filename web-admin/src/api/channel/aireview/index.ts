import request from '@/config/axios'

export interface AiReviewTask {
  id: number
  repositoryId: number
  changeRequestId: number
  headSha: string
  status: 'pending' | 'running' | 'completed' | 'failed' | 'skipped'
  summary?: string | null
  blockerCount?: number
  majorCount?: number
  minorCount?: number
  error?: string | null
  diffFiles?: number
  diffLines?: number
  redacted?: number
  createTime?: string
}

export interface AiReviewIssue {
  id: number
  taskId: number
  filePath: string
  lineStart?: number | null
  lineEnd?: number | null
  severity: 'blocker' | 'major' | 'minor' | 'info'
  category: string
  title: string
  detail?: string | null
  suggestion?: string | null
  status: 'open' | 'adopted' | 'dismissed' | 'maybe_fixed' | 'fixed'
  feedback?: string | null
}

/** AI Review：结论只在平台里看，不回写 Codeup */
export const AiReviewApi = {
  create: async (params: {
    repositoryId: number
    changeRequestId?: number
    headSha?: string
    baseSha?: string
  }): Promise<number> => await request.post({ url: '/channel/ai-review/create', params }),
  run: async (taskId: number): Promise<AiReviewTask> =>
    await request.post({ url: '/channel/ai-review/run', params: { taskId } }),
  runPending: async (limit = 2): Promise<number> =>
    await request.post({ url: '/channel/ai-review/run-pending', params: { limit } }),
  tasks: async (repositoryId: number, changeRequestId: number): Promise<AiReviewTask[]> =>
    await request.get({ url: '/channel/ai-review/tasks', params: { repositoryId, changeRequestId } }),
  issues: async (taskId: number): Promise<AiReviewIssue[]> =>
    await request.get({ url: '/channel/ai-review/issues', params: { taskId } }),
  handle: async (issueId: number, status: string, feedback?: string): Promise<boolean> =>
    await request.post({ url: '/channel/ai-review/issue/handle', params: { issueId, status, feedback } })
}
