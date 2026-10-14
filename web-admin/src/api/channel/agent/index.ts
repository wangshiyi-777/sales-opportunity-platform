import request from '@/config/axios'
import type { PipelineResult } from '../pipeline'

export interface AgentTurn {
  role: 'user' | 'assistant'
  content: string
}

export interface AgentOption {
  value: string
  label: string
}

/** 待确认卡片字段：text/textarea/number/date/select 可编辑，readonly 只展示，hidden 不展示 */
export interface AgentField {
  key: string
  label: string
  type: 'text' | 'textarea' | 'number' | 'date' | 'select' | 'readonly' | 'hidden'
  value?: any
  required?: boolean
  options?: AgentOption[]
}

export interface AgentPendingCard {
  actionId: number
  actionType: string
  title: string
  notes?: string[]
  fields: AgentField[]
  expireTime?: number
}

export interface AgentCard {
  type: 'pipeline' | 'opportunities' | 'opportunity' | 'summary' | 'pending'
  data?: any
  pending?: AgentPendingCard
}

export interface AgentChatResult {
  reply: string
  cards: AgentCard[]
  runId: number
  /** false 表示未配置大模型或调用失败，按规则识别 */
  llm: boolean
}

export type AgentPipelineCardData = PipelineResult

export const AgentApi = {
  chat: async (data: {
    message: string
    opportunityId?: number
    history?: AgentTurn[]
  }): Promise<AgentChatResult> => {
    return await request.post({ url: `/channel/agent/chat`, data, timeout: 120000 })
  },
  confirm: async (data: {
    actionId: number
    accept: boolean
    fields?: Record<string, any>
  }): Promise<{ reply: string; opportunityId?: number }> => {
    return await request.post({ url: `/channel/agent/confirm`, data })
  }
}
