import request from '@/config/axios'

export interface DevRepository {
  id: number
  codeupRepositoryId: number
  name: string
  pathWithNamespace?: string | null
  description?: string | null
  webUrl?: string | null
  defaultBranch?: string | null
  visibility?: string | null
  archived?: boolean
  lastActivityAt?: string | null
  remoteDeleted?: boolean
  matchStatus: 'unanalyzed' | 'pending' | 'matched' | 'shelved' | 'ignored' | 'internal'
  projectId?: number | null
  opportunityId?: number | null
  /** none/queued/running/done/failed */
  analysisStatus?: string | null
  /** AI 是否已判定过 */
  aiJudged?: boolean | null
  /** 角色：前端/后端/小程序/管理后台/接口服务/组件库/脚手架 */
  role?: string | null
  /** 列表用：AI 一句话 */
  oneLine?: string | null
  /** 列表用：已挂项目名 */
  projectName?: string | null
  /** 列表用：推荐项目 */
  recommendName?: string | null
  recommendByAi?: boolean | null
  recommendConfidence?: number | string | null
  /** 列表用：同组 */
  groupKey?: string | null
  groupSize?: number | null
  /** AI 判定「都不是」时的理由 */
  aiJudgeReason?: string | null
  /** 列表用：推荐候选类型 / 编号 / 客户 / 依据标签 */
  recommendType?: string | null
  recommendId?: number | null
  recommendCustomer?: string | null
  recommendHits?: string | null
  /** 列表用：最后提交人 */
  lastCommitter?: string | null
  /** 列表用：打分依据明细前两条 */
  recommendBreakdownTop?: { rule: string; points: number; text: string; where: string }[] | null
  /** 列表用：能不能批量确认 */
  autoConfirmable?: boolean | null
  /** 列表用：分析进度「已读/计划读」 */
  analysisProgress?: string | null
  /** 列表用：组内角色 / 组内已挂成员 */
  groupRoles?: string[] | null
  groupAttached?: string[] | null
  /** 本地代码副本 */
  mirrorStatus?: 'none' | 'cloning' | 'ready' | 'failed' | 'too_large' | 'evicted' | 'archived' | null
  mirrorSize?: number | null
  mirrorSyncedAt?: string | null
  mirrorError?: string | null
}

export interface DevSyncResult {
  fetched: number
  created: number
  updated: number
  removed: number
  incremental: boolean
}

export interface DevRepoAnalysis {
  id: number
  status: string
  oneLine?: string | null
  projectType?: string | null
  businessDomain?: string | null
  customerHints?: string | null
  techStack?: string | null
  report?: string | null
  traceJson?: string | null
  scanJson?: string | null
  level?: string | null
  aiRunId?: number | null
  modelId?: number
  error?: string | null
  createTime?: string
}

export interface DevRepoMatch {
  id: number
  candidateType: 'project' | 'opportunity'
  candidateId: number
  candidateName?: string | null
  customer?: string | null
  channel?: string | null
  stage?: string | null
  amount?: number | string | null
  signedDate?: string | null
  attachedRepos?: string | null
  ruleScore?: number | string | null
  aiConfidence?: number | string | null
  reason?: string | null
  aiPicked?: boolean | null
  confirmed?: boolean | null
  /** 依据标签 */
  hits?: string[] | null
  /** 打分依据明细：哪段文字对上的 */
  breakdown?: { rule: string; points: number; text: string; where: string }[] | null
  /** 能不能批量确认 + 原因 */
  autoConfirmable?: boolean | null
  autoConfirmReason?: string | null
  /** AI 看法：picked/rejected */
  aiVerdict?: string | null
}

export interface DevAttachOption {
  candidateType: string
  candidateId: number
  candidateName: string
  aiConfidence?: number | string | null
  ruleScore?: number | string | null
}

export interface DevAttachPreviewRow {
  repositoryId: number
  repositoryName?: string | null
  skip: boolean
  reason?: string
  candidateType?: string
  candidateId?: number
  candidateName?: string | null
  by?: string
  confidence?: number | string | null
  ruleScore?: number | string | null
  options?: DevAttachOption[] | null
  /** 预览里：是否勾选、以及逐行改后的目标 */
  included?: boolean
  picked?: string
}

export interface DevCommit {
  id: number
  sha: string
  branch?: string | null
  authorName?: string | null
  authorEmail?: string | null
  userId?: number | null
  message?: string | null
  committedAt?: string | null
  url?: string | null
}

export interface DevChangeRequest {
  id: number
  crId: number
  title?: string | null
  sourceBranch?: string | null
  targetBranch?: string | null
  state?: string | null
  authorName?: string | null
  headSha?: string | null
  url?: string | null
  updatedAt?: string | null
  /** 最新审查任务 */
  reviewStatus?: string | null
  reviewTaskId?: number | null
  issueCount?: number | null
  blockerCount?: number | null
}

export interface DevAnalysisTrace {
  tree?: Record<string, any>
  keyFiles?: { path: string; reason?: string; chars?: number; status?: string; redacted?: number; error?: string }[]
  commits?: Record<string, any>
  input?: Record<string, any>
  model?: Record<string, any>
  verify?: Record<string, any>
  after?: Record<string, any>
}

export interface DevRepositoryDetail {
  repository: DevRepository
  analysis?: DevRepoAnalysis | null
  suggestions?: DevRepoMatch[] | null
  activity?: Record<string, any> | null
  suggestTrace?: Record<string, any> | null
}

export interface DevCandidate {
  candidateType: string
  candidateId: number
  candidateName?: string | null
  customer?: string | null
  channel?: string | null
  stage?: string | null
  amount?: number | string | null
  signedDate?: string | null
}

export interface DevOpportunityDev {
  repositories: DevRepository[]
  summary: Record<string, any>
  recentCommits: any[]
  issues: any[]
}

/** 代码仓库目录 */
export const DevRepositoryApi = {
  page: async (params: any) =>
    await request.get({ url: '/channel/dev-repository/page', params }),
  counts: async (): Promise<Record<string, number>> =>
    await request.get({ url: '/channel/dev-repository/counts' }),
  // 异步同步：返回运行记录编号，用 DevRunLogApi.get 轮询进度
  sync: async (): Promise<number> => await request.post({ url: '/channel/dev-repository/sync' }),
  detail: async (id: number): Promise<DevRepositoryDetail> =>
    await request.get({ url: '/channel/dev-repository/detail', params: { id } }),
  // 只入队，立即返回；用 analysisStatus 轮询
  analyze: async (id: number): Promise<boolean> =>
    await request.post({ url: '/channel/dev-repository/analyze', params: { id } }),
  analysisStatus: async (
    id: number
  ): Promise<{ status: string; attempts?: number; error?: string | null; progress?: string | null }> =>
    await request.get({ url: '/channel/dev-repository/analysis-status', params: { id } }),
  analyzePending: async (limit = 2): Promise<number> =>
    await request.post({ url: '/channel/dev-repository/analyze-pending', params: { limit } }),
  suggest: async (id: number): Promise<number> =>
    await request.post({ url: '/channel/dev-repository/suggest', params: { id } }),
  confirm: async (id: number, candidateType: string, candidateId: number): Promise<number> =>
    await request.post({
      url: '/channel/dev-repository/confirm',
      params: { id, candidateType, candidateId }
    }),
  mark: async (id: number, status: string, internalProjectId?: number): Promise<boolean> =>
    await request.post({
      url: '/channel/dev-repository/mark',
      params: { id, status, internalProjectId }
    }),
  syncCommits: async (): Promise<{ repositories: number; commits: number; changeRequests: number }> =>
    await request.post({ url: '/channel/dev-repository/sync-commits' }),
  commits: async (id: number, limit = 30): Promise<DevCommit[]> =>
    await request.get({ url: '/channel/dev-repository/commits', params: { id, limit } }),
  changeRequests: async (id: number): Promise<DevChangeRequest[]> =>
    await request.get({ url: '/channel/dev-repository/change-requests', params: { id } }),
  // 同组仓库（含自己）
  group: async (id: number): Promise<DevRepository[]> =>
    await request.get({ url: '/channel/dev-repository/group', params: { id } }),
  // 手动挂（可多个仓库一起挂）
  attach: async (params: {
    repositoryIds: number[]
    candidateType: string
    candidateId: number
  }): Promise<number[]> => await request.post({ url: '/channel/dev-repository/attach', data: params }),
  detach: async (id: number): Promise<boolean> =>
    await request.post({ url: '/channel/dev-repository/detach', params: { id } }),
  // 批量确认预览（不写数据）
  confirmBatchPreview: async (repositoryIds: number[]): Promise<DevAttachPreviewRow[]> =>
    await request.post({ url: '/channel/dev-repository/confirm-batch/preview', data: repositoryIds }),
  confirmTopBatch: async (
    repositoryIds: number[]
  ): Promise<{ confirmed: number; skipped: number }> =>
    await request.post({ url: '/channel/dev-repository/confirm-top-batch', data: repositoryIds }),
  // 浏览：分支 / 目录 / 文件 / 提交 / 差异（实时从 Codeup 读）
  branches: async (id: number, page = 1, search?: string) =>
    await request.get({ url: '/channel/dev-repository/branches', params: { id, page, search } }),
  tree: async (id: number, ref?: string, path?: string) =>
    await request.get({ url: '/channel/dev-repository/tree', params: { id, ref, path } }),
  file: async (id: number, ref: string | undefined, path: string) =>
    await request.get({ url: '/channel/dev-repository/file', params: { id, ref, path } }),
  fileRaw: async (id: number, ref: string | undefined, path: string) =>
    await request.get({ url: '/channel/dev-repository/file-raw', params: { id, ref, path } }),
  commitPage: async (id: number, ref?: string, page = 1, since?: string, until?: string) =>
    await request.get({
      url: '/channel/dev-repository/commit-page',
      params: { id, ref, page, since, until }
    }),
  commitDetail: async (id: number, sha: string) =>
    await request.get({ url: '/channel/dev-repository/commit', params: { id, sha } }),
  commitDiff: async (id: number, sha: string, path: string) =>
    await request.get({ url: '/channel/dev-repository/commit-diff', params: { id, sha, path } }),
  byOpportunity: async (opportunityId: number): Promise<DevRepository[]> =>
    await request.get({ url: '/channel/dev-repository/by-opportunity', params: { opportunityId } }),
  // 商机研发页签：汇总 + 跨仓库最近提交 + 待处理问题
  opportunityDev: async (opportunityId: number): Promise<DevOpportunityDev> =>
    await request.get({ url: '/channel/dev-repository/opportunity-dev', params: { opportunityId } }),
  // 候选搜索：项目 + 赢单商机
  candidateSearch: async (keyword?: string): Promise<DevCandidate[]> =>
    await request.get({ url: '/channel/dev-repository/candidate-search', params: { keyword } }),
  // 挂仓库弹窗顶部：推荐里候选是这个商机或其项目的仓库
  suggestedFor: async (opportunityId: number): Promise<any[]> =>
    await request.get({ url: '/channel/dev-repository/suggested-for', params: { opportunityId } }),
  // 已有的内部项目（设为内部项目时先选）
  internalProjects: async (): Promise<{ id: number; name: string }[]> =>
    await request.get({ url: '/channel/dev-repository/internal-projects' }),
  // 发给模型的完整输入（已打码，需要源码查看权限）
  aiInput: async (aiRunId: number): Promise<{ content?: string | null; agentCode?: string; modelId?: number }> =>
    await request.get({ url: '/channel/dev-repository/ai-input', params: { aiRunId } }),
  // 本地代码副本
  mirrorStatus: async (): Promise<any> =>
    await request.get({ url: '/channel/dev-repository/mirror-status' }),
  mirrorClone: async (id: number): Promise<boolean> =>
    await request.post({ url: '/channel/dev-repository/mirror/clone', params: { id } }),
  // 侦察（纯程序扫硬事实）
  scan: async (id: number): Promise<Record<string, any>> =>
    await request.post({ url: '/channel/dev-repository/scan', params: { id } }),
  // 批量确认（一次提交写一条汇总日志）
  batchConfirm: async (items: any[]): Promise<{ success: number; failed: string[] }> =>
    await request.post({ url: '/channel/dev-repository/batch-confirm', data: { items } }),
  // AI 调用流水 + 熔断
  aiCalls: async (params: any): Promise<any> =>
    await request.get({ url: '/channel/dev-repository/ai-calls', params }),
  aiCurrentModel: async (): Promise<string | null> =>
    await request.get({ url: '/channel/dev-repository/ai-current-model' }),
  resumeBreaker: async (modelId: number): Promise<boolean> =>
    await request.post({ url: '/channel/dev-repository/ai-breaker/resume', params: { modelId } }),
  // 批量回填默认分支（老仓库的空默认分支）
  backfillDefaultBranch: async (): Promise<number> =>
    await request.post({ url: '/channel/dev-repository/backfill-default-branch' }),
  // 批量分析（速览）
  analyzeAll: async (): Promise<number> =>
    await request.post({ url: '/channel/dev-repository/analyze-all' }),
  analyzeAllProgress: async (): Promise<Record<string, number>> =>
    await request.get({ url: '/channel/dev-repository/analyze-all' }),
  // 全量深度分析
  deepAnalyzeAll: async (): Promise<{ queued: number }> =>
    await request.post({ url: '/channel/dev-repository/deep-analyze-all' }),
  deepBackfillProgress: async (): Promise<Record<string, number>> =>
    await request.get({ url: '/channel/dev-repository/deep-analyze-all' }),
  deepQueuePause: async (): Promise<number> =>
    await request.post({ url: '/channel/dev-repository/deep-queue/pause' }),
  deepQueueResume: async (): Promise<number> =>
    await request.post({ url: '/channel/dev-repository/deep-queue/resume' }),
  deepQueueCancel: async (): Promise<number> =>
    await request.post({ url: '/channel/dev-repository/deep-queue/cancel' }),
  // 深度分析
  deepEstimate: async (id: number): Promise<Record<string, any>> =>
    await request.post({ url: '/channel/dev-repository/deep-analyze', params: { id, dryRun: true } }),
  deepAnalyze: async (id: number): Promise<Record<string, any>> =>
    await request.post({ url: '/channel/dev-repository/deep-analyze', params: { id, dryRun: false } }),
  deepReport: async (id: number): Promise<Record<string, any>> =>
    await request.get({ url: '/channel/dev-repository/deep-report', params: { id } }),
  // 深度分析（融光智能体版）
  deepAgentStatus: async (id: number): Promise<Record<string, any>> =>
    await request.get({ url: '/channel/dev-repository/deep-agent-status', params: { id } }),
  deepAgentRuns: async (id: number): Promise<Record<string, any>[]> =>
    await request.get({ url: '/channel/dev-repository/deep-agent-runs', params: { id } }),
  handleConcern: async (concernId: number, status: string, feedback?: string): Promise<boolean> =>
    await request.post({ url: '/channel/dev-repository/concern/handle', params: { concernId, status, feedback } }),
  // 对照合同范围
  scopeCheck: async (projectId: number): Promise<{ items: any[]; summary: Record<string, number> }> =>
    await request.get({ url: '/channel/dev-repository/scope-check', params: { projectId } })
}
