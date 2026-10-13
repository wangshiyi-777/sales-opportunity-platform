import request from '@/config/axios'

/** AI受限工具调用及确认留痕信息 */
export interface AiToolCall {
  id?: number
  aiRunId?: number
  sequenceNo?: number
  toolCode?: string
  operation?: string
  inputSnapshot?: string
  previewSnapshot?: string | null
  outputSnapshot?: string | null
  status?: string
  confirmedBy?: number | null
  confirmedTime?: string | null
  startedTime?: string | null
  endedTime?: string | null
  requestKey?: string
  errorSummary?: string | null
  createTime?: string
}

// AI受限工具调用及确认留痕 API
export const AiToolCallApi = {
  // 查询AI受限工具调用及确认留痕分页
  getAiToolCallPage: async (params: any) => {
    return await request.get({ url: `/channel/ai-tool-call/page`, params })
  },

  // 查询AI受限工具调用及确认留痕详情
  getAiToolCall: async (id: number) => {
    return await request.get({ url: `/channel/ai-tool-call/get?id=` + id })
  },

  // 导出AI受限工具调用及确认留痕 Excel
  exportAiToolCall: async (params) => {
    return await request.download({ url: `/channel/ai-tool-call/export-excel`, params })
  }
}
