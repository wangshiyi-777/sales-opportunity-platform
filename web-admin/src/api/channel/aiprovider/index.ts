import request from '@/config/axios'

/** AI 接入配置（融光 afv_api_config） */
export interface ApiConfig {
  id?: number
  name: string
  platform: string
  textProtocol?: string | null
  imageProtocol?: string | null
  videoProtocol?: string | null
  apiUrl?: string | null
  autoAppendV1Path?: boolean
  proxyType?: string | null
  proxyHost?: string | null
  proxyPort?: number | null
  proxyUsername?: string | null
  proxyPassword?: string | null
  apiKey?: string | null
  appId?: string | null
  appSecret?: string | null
  modelId?: number | null
  status?: number
  remark?: string | null
  createTime?: string
  updateTime?: string
}

/** AI 模型（融光 afv_ai_model） */
export interface AiModel {
  id?: number
  name: string
  code: string
  modelProtocol?: string | null
  capabilityPresetCode?: string | null
  modelType: number
  icon?: string | null
  description?: string | null
  sort?: number
  status?: number
  config?: string | null
  maxConcurrency?: number
  defaultModel?: boolean
  supportVision?: boolean
  multimodalInputTypes?: string[]
  multimodalInputTransports?: Record<string, string[]>
  supportReasoning?: boolean
  reasoningEffortLevels?: string[]
  contextWindow?: number | null
  /** 结构化输出档位：json_schema（原生约束）/ json_object（只要 JSON 对象）/ prompt_only（仅靠提示词） */
  structuredOutputLevel?: string | null
  apiConfigId?: number | null
  comfyuiWorkflowId?: number | null
  createTime?: string
  updateTime?: string
}

/** 远端可用模型 */
export interface RemoteModel {
  id: string
  displayName?: string
  ownedBy?: string
  providerPlatform?: string
  modelType?: number
  capabilityPresetCode?: string
  modelProtocol?: string
  inferredMetadata?: boolean
}

export const AI_PLATFORMS = [
  { value: 'openai_compatible', label: 'OpenAI 兼容' },
  { value: 'openai', label: 'OpenAI' },
  { value: 'deepseek', label: 'DeepSeek' },
  { value: 'zhipu', label: '智谱' },
  { value: 'moonshot', label: 'Moonshot' },
  { value: 'volcengine', label: '火山方舟' },
  { value: 'siliconflow', label: '硅基流动' },
  { value: 'newapi', label: 'NewAPI' },
  { value: 'anthropic', label: 'Anthropic' },
  { value: 'gemini', label: 'Gemini' },
  { value: 'ollama', label: 'Ollama' }
]

export const MODEL_TYPES = [
  { value: 1, label: '文本对话' },
  { value: 2, label: '图片生成' },
  { value: 3, label: '视频生成' }
]

export const AiProviderApi = {
  apiConfigPage: async (params: any) =>
    await request.get({ url: `/channel/ai/api-config/page`, params }),
  apiConfigList: async (): Promise<ApiConfig[]> =>
    await request.get({ url: `/channel/ai/api-config/list` }),
  apiConfigGet: async (id: number): Promise<ApiConfig> =>
    await request.get({ url: `/channel/ai/api-config/get`, params: { id } }),
  apiConfigCreate: async (data: ApiConfig) =>
    await request.post({ url: `/channel/ai/api-config/create`, data }),
  apiConfigUpdate: async (data: ApiConfig) =>
    await request.put({ url: `/channel/ai/api-config/update`, data }),
  apiConfigDelete: async (id: number) =>
    await request.delete({ url: `/channel/ai/api-config/delete?id=` + id }),
  remoteModels: async (id: number): Promise<RemoteModel[]> =>
    await request.get({ url: `/channel/ai/api-config/remote-models`, params: { id } }),

  modelPage: async (params: any) => await request.get({ url: `/channel/ai/model/page`, params }),
  modelList: async (): Promise<AiModel[]> => await request.get({ url: `/channel/ai/model/list` }),
  modelGet: async (id: number): Promise<AiModel> =>
    await request.get({ url: `/channel/ai/model/get`, params: { id } }),
  modelCreate: async (data: AiModel) =>
    await request.post({ url: `/channel/ai/model/create`, data }),
  modelUpdate: async (data: AiModel) =>
    await request.put({ url: `/channel/ai/model/update`, data }),
  modelDelete: async (id: number) =>
    await request.delete({ url: `/channel/ai/model/delete?id=` + id }),
  presets: async (type?: number): Promise<any[]> =>
    await request.get({ url: `/channel/ai/model/presets`, params: { type } }),
  presetConfig: async (code: string): Promise<string> =>
    await request.get({ url: `/channel/ai/model/preset-config`, params: { code } }),
  /** 探测模型的结构化输出能力（从严到松试一遍，后端会把结果写回模型） */
  modelProbeStructuredOutput: async (
    id: number
  ): Promise<{ level: string; accepted: boolean; detail: string }> =>
    await request.post({ url: `/channel/ai/model/probe-structured-output`, params: { id } })
}
