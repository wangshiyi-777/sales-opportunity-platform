import request from '@/config/axios'

/** 渠道业务助手结果 */
export interface AssistantResult {
  runId: number
  agentCode: string
  content: string
  highlights: string[]
  generatedTime: number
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
  }
}
