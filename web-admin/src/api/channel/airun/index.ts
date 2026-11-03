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

/** AI 调用概览 */
export interface AiRunSummary {
  todayCount?: number
  todayTokens?: number
  todayFailed?: number
  weekAvgTokens?: number
}

// AI业务运行与人工采纳 API
export const AiRunApi = {
  // 查询AI业务运行与人工采纳分页
  getAiRunPage: async (params: any) => {
    return await request.get({ url: `/channel/ai-run/page`, params })
  },

  /** 调用概览：今日调用 / 今日 token / 今日失败 / 近 7 天日均 */
  summary: async (): Promise<AiRunSummary> => {
    return await request.get({ url: `/channel/ai-run/summary` })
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
