import request from '@/config/axios'

/** 渠道业务助手结果 */
export interface AssistantResult {
  runId: number
  agentCode: string
  content: string
  highlights: string[]
  generatedTime: number
  /** 内容来源：ai / rules */
  source?: string
  /** 走规则兜底时的原因 */
  fallbackReason?: string
}

export const AssistantApi = {
  // 生成商机跟进/催办建议（只读）
  followUpAdvice: async (opportunityId: number): Promise<AssistantResult> => {
    return await request.post({
      url: `/channel/assistant/follow-up-advice?opportunityId=` + opportunityId
    })
  },

  // 生成经营摘要（只读）
  businessSummary: async (): Promise<AssistantResult> => {
    return await request.post({ url: `/channel/assistant/business-summary` })
  },

  // 沟通纪要助手：从沟通记录提取需求/待确认/下一步（只读）
  meetingMinutes: async (data: {
    opportunityId: number
    text: string
  }): Promise<MeetingMinutesResult> => {
    return await request.post({ url: `/channel/assistant/meeting-minutes`, data })
  },

  // 采纳沟通纪要，生成需求/问题草稿
  adoptRequirements: async (data: {
    runId: number
    opportunityId: number
    items: { kind: string; title: string; content: string }[]
  }): Promise<number[]> => {
    return await request.post({ url: `/channel/assistant/adopt-requirements`, data })
  },

  // 方案助手：基于已确认需求生成方案草稿（只读）
  solutionDraft: async (opportunityId: number): Promise<SolutionDraftResult> => {
    return await request.post({
      url: `/channel/assistant/solution-draft?opportunityId=` + opportunityId
    })
  },

  // 采纳方案草稿，生成方案版本草稿
  adoptSolution: async (data: {
    runId: number
    opportunityId: number
    title: string
    items: { moduleName: string; name: string; description?: string }[]
  }): Promise<number> => {
    return await request.post({ url: `/channel/assistant/adopt-solution`, data })
  }
}

export interface MeetingMinutesItem {
  title: string
  content?: string
}

export interface MeetingMinutesResult {
  runId: number
  needs: MeetingMinutesItem[]
  questions: MeetingMinutesItem[]
  nextActions: string[]
}

export interface SolutionDraftItem {
  moduleName?: string
  name: string
  description?: string
}

export interface SolutionDraftResult {
  runId: number
  title: string
  items: SolutionDraftItem[]
}
