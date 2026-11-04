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
  /** 输入模态，如 text / image / pdf */
  inputModalities?: string[]
  /** 上下文窗口（token 数） */
  contextWindow?: number
  /** 是否支持思考 */
  supportReasoning?: boolean
  /** 可选思考等级，如 low / medium / high */
  reasoningEfforts?: string[]
  /** 目录展示名 */
  catalogName?: string
}

/** 供应商预设分组：常用厂商 / 中转网关 / 本地·自定义 */
export type ProviderGroup = 'common' | 'gateway' | 'local'

/** 卡片墙分组顺序与标题 */
export const PROVIDER_GROUPS: { key: ProviderGroup; label: string }[] = [
  { key: 'common', label: '常用厂商' },
  { key: 'gateway', label: '中转网关' },
  { key: 'local', label: '本地 / 自定义' }
]

/** 供应商预设：选中后自动填 platform / apiUrl / textProtocol，减少手填 */
export interface ProviderPreset {
  /** 预设标识 */
  key: string
  /** 展示名称 */
  label: string
  /** 后端平台标识（不认识的一律用 openai_compatible） */
  platform: string
  /** 接口地址（域名级，/v1 由 autoAppendV1Path 自动补） */
  baseUrl?: string
  /** 文本协议（有的话才填） */
  protocol?: string
  /** 是否自动补 /v1（默认 true；地址已自带版本前缀的设 false，如百度千帆 /v2） */
  autoAppendV1Path?: boolean
  /** 卡片墙分组，缺省归入「常用厂商」 */
  group?: ProviderGroup
}

/**
 * 常见 OpenAI 兼容 / 原生供应商预设。
 * baseUrl 一律填「域名级」地址，与后端 autoAppendV1Path（默认补 /v1）约定一致。
 */
export const PROVIDER_PRESETS: ProviderPreset[] = [
  {
    key: 'openai',
    label: 'OpenAI',
    platform: 'openai',
    baseUrl: 'https://api.openai.com',
    protocol: 'openai_compatible',
    group: 'common'
  },
  {
    key: 'moonshot',
    label: 'Kimi / Moonshot',
    platform: 'moonshot',
    baseUrl: 'https://api.moonshot.cn',
    protocol: 'openai_compatible',
    group: 'common'
  },
  {
    key: 'dashscope',
    label: '阿里云百炼（DashScope）',
    platform: 'openai_compatible',
    baseUrl: 'https://dashscope.aliyuncs.com/compatible-mode',
    protocol: 'openai_compatible',
    group: 'common'
  },
  {
    key: 'openrouter',
    label: 'OpenRouter',
    platform: 'openai_compatible',
    baseUrl: 'https://openrouter.ai/api',
    protocol: 'openai_compatible',
    group: 'gateway'
  },
  {
    key: 'together',
    label: 'Together AI',
    platform: 'openai_compatible',
    baseUrl: 'https://api.together.xyz',
    protocol: 'openai_compatible',
    group: 'gateway'
  },
  {
    key: 'groq',
    label: 'Groq',
    platform: 'openai_compatible',
    baseUrl: 'https://api.groq.com/openai',
    protocol: 'openai_compatible',
    group: 'gateway'
  },
  {
    key: 'xai',
    label: 'xAI (Grok)',
    platform: 'openai_compatible',
    baseUrl: 'https://api.x.ai',
    protocol: 'openai_compatible',
    group: 'common'
  },
  {
    key: 'hunyuan',
    label: '腾讯混元',
    platform: 'openai_compatible',
    baseUrl: 'https://api.hunyuan.cloud.tencent.com',
    protocol: 'openai_compatible',
    group: 'common'
  },
  {
    key: 'qianfan',
    label: '百度千帆',
    platform: 'openai_compatible',
    // 千帆的 OpenAI 兼容端点是 /v2/chat/completions，不能再补 /v1
    baseUrl: 'https://qianfan.baidubce.com/v2',
    protocol: 'openai_compatible',
    autoAppendV1Path: false,
    group: 'common'
  },
  {
    key: 'zhipu',
    label: '智谱 GLM',
    platform: 'zhipu',
    baseUrl: 'https://open.bigmodel.cn',
    protocol: 'openai_compatible',
    group: 'common'
  },
  {
    key: 'volcengine',
    label: '火山方舟（豆包）',
    platform: 'volcengine',
    baseUrl: 'https://ark.cn-beijing.volces.com',
    protocol: 'openai_compatible',
    group: 'common'
  },
  {
    key: 'siliconflow',
    label: '硅基流动',
    platform: 'siliconflow',
    baseUrl: 'https://api.siliconflow.cn',
    protocol: 'openai_compatible',
    group: 'common'
  },
  {
    key: 'deepseek',
    label: 'DeepSeek',
    platform: 'deepseek',
    baseUrl: 'https://api.deepseek.com',
    protocol: 'openai_compatible',
    group: 'common'
  },
  {
    key: 'newapi',
    label: 'NewAPI',
    platform: 'newapi',
    protocol: 'openai_compatible',
    group: 'gateway'
  },
  {
    key: 'ollama',
    label: 'Ollama（本地）',
    platform: 'ollama',
    baseUrl: 'http://localhost:11434',
    group: 'local'
  },
  {
    key: 'anthropic',
    label: 'Anthropic (Claude)',
    platform: 'anthropic',
    baseUrl: 'https://api.anthropic.com',
    group: 'common'
  },
  {
    key: 'gemini',
    label: 'Google Gemini',
    platform: 'gemini',
    baseUrl: 'https://generativelanguage.googleapis.com',
    group: 'common'
  }
]

/** 全局可用模型：按接入配置分组的远端模型清单 */
export interface AvailableModelGroup {
  /** 接入配置编号 */
  configId: number
  /** 接入配置名称 */
  configName: string
  /** 平台标识 */
  platform?: string
  /** 接口地址 */
  apiUrl?: string | null
  /** 该配置是否拉取成功 */
  ok: boolean
  /** 失败原因（ok=false 时有值） */
  error?: string | null
  /** 该配置下的远端模型 */
  models: RemoteModel[]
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
  /** 全局可用模型：一次拉取所有接入配置下的远端模型（refresh=true 强制刷新） */
  availableModels: async (refresh?: boolean): Promise<{ groups: AvailableModelGroup[] }> =>
    await request.get({
      url: `/channel/ai/api-config/available-models`,
      params: { refresh }
    }),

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
    await request.post({ url: `/channel/ai/model/probe-structured-output`, params: { id } }),
  /** 探测模型是否支持看图（视觉），返回识别到的多模态输入类型 */
  modelProbeVision: async (
    id: number
  ): Promise<{ accepted: boolean; detail: string; multimodalInputTypes: string[] }> =>
    await request.post({ url: `/channel/ai/model/probe-vision`, params: { id } })
}
