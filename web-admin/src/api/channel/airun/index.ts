import request from '@/config/axios'

/** AI业务运行与人工采纳信息 */
export interface AiRun {
  id?: number
  opportunityId?: number
  actorUserId?: number
  agentCode?: string
  modelId?: number
  promptVersion?: string
  inputReferences?: string
  outputContent?: string | null
  outputReferences?: string | null
  status?: string
  adoptionStatus?: string
  adoptedBy?: number | null
  adoptedTime?: string | null
  adoptionResult?: string | null
  startedTime?: string
  endedTime?: string | null
  errorSummary?: string | null
  createTime?: string
  inputTokens?: number
  outputTokens?: number
  durationMs?: number
}

/** AI 调用概览（数字来自真实模型调用流水，含熔断状态） */
export interface AiRunSummary {
  todayCount?: number
  todayTokens?: number
  todayFailed?: number
  weekAvgTokens?: number
  breakers?: AiCallBreaker[]
}

/** 处于熔断的模型 */
export interface AiCallBreaker {
  modelId?: number
  modelName?: string
  state?: string
  failKind?: string
  reason?: string
  startedTime?: string
}

/** 一次模型调用流水 */
export interface AiCallLog {
  id?: number
  caller?: string
  refType?: string
  refId?: number
  refName?: string
  modelId?: number
  modelName?: string
  status?: string
  failKind?: string
  httpStatus?: number
  errorMessage?: string
  attempt?: number
  inputTokens?: number
  outputTokens?: number
  tokensEstimated?: boolean
  durationMs?: number
  startedTime?: string
  createTime?: string
}

// AI业务运行与人工采纳 API
export const AiRunApi = {
  // 查询AI业务运行与人工采纳分页
  getAiRunPage: async (params: any) => {
    return await request.get({ url: `/channel/ai-run/page`, params })
  },

  /** 调用概览：今日调用 / 今日 token / 今日失败 / 近 7 天日均 / 熔断模型 */
  summary: async (): Promise<AiRunSummary> => {
    return await request.get({ url: `/channel/ai-run/summary` })
  },

  /** 模型调用流水分页（每次模型调用都记，不管成败） */
  getCallLogPage: async (params: any): Promise<{ list: AiCallLog[]; total: number }> => {
    return await request.get({ url: `/channel/ai-run/call-page`, params })
  },

  // 查询AI业务运行与人工采纳详情
  getAiRun: async (id: number) => {
    return await request.get({ url: `/channel/ai-run/get?id=` + id })
  },

  // 导出AI业务运行与人工采纳 Excel
  exportAiRun: async (params) => {
    return await request.download({ url: `/channel/ai-run/export-excel`, params })
  },

  /** 一次融光运行的步骤：AI 是怎么分析的（读了哪个文件的哪几行） */
  agentRunSteps: async (runId: string): Promise<AgentRunDetail> => {
    return await request.get({ url: `/channel/ai-run/agent-run/steps`, params: { runId } })
  }
}

/** 一次融光运行的步骤明细 */
export interface AgentRunStep {
  sequence: number
  type: string
  toolName?: string | null
  payload?: string | null
}

export interface AgentRunDetail {
  runId: string
  status: string
  agentName?: string | null
  error?: string | null
  steps: AgentRunStep[]
}
