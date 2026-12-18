import request from '@/config/axios'
import { config } from '@/config/axios/config'
import { getAccessToken, getTenantId, getRefreshToken, setToken } from '@/utils/auth'
import axios from 'axios'

export interface AgentOption {
  value: string
  label: string
}

/** 确认卡片字段：text/textarea/number/date/select 可编辑，readonly 只展示，hidden 不展示 */
export interface AgentField {
  key: string
  label: string
  type: 'text' | 'textarea' | 'number' | 'date' | 'select' | 'readonly' | 'hidden'
  value?: any
  required?: boolean
  options?: AgentOption[]
}

/** 一个待确认的写操作 */
export interface AgentToolCard {
  toolCallId: string
  toolName: string
  actionType?: string
  title: string
  notes?: string[]
  fields: AgentField[]
  /** 无法执行的原因（没有权限等），有值时只能拒绝 */
  error?: string
}

/** 一次待确认（同一条回复里可能有多个写操作） */
export interface AgentPending {
  runId: string
  replyId: string
  expiresAt?: string
  cards: AgentToolCard[]
}

export interface AgentDecision {
  toolCallId: string
  approved: boolean
  fields?: Record<string, any>
}

/** Pipeline SSE 事件（后端 AiChatStreamRespVO） */
export interface PipelineEvent {
  runId?: string
  sequence?: number
  /** 每个分片都不同（服务端用事件编号兜底），不能用来判断换段 */
  messageId?: string
  /** 文本块编号：同一段回答的所有分片相同，换块才另起一段 */
  blockId?: string
  conversationId?: string
  outputType?: string
  content?: string
  toolCallId?: string
  toolName?: string
  toolResult?: string
  toolStatus?: string
  finished?: boolean
  error?: string
  replyId?: string
  controlType?: string
  expiresAt?: string
  cancellationReason?: string
}

/** 结果卡片：只读工具的结果或写操作执行结果 */
export interface AgentCard {
  type: 'pipeline' | 'opportunities' | 'opportunity' | 'summary' | 'debt' | 'missing' | 'result'
  data: any
}

const headers = (): Record<string, string> => {
  const result: Record<string, string> = { Accept: 'text/event-stream' }
  const token = getAccessToken()
  if (token) result.Authorization = `Bearer ${token}`
  if (import.meta.env.VITE_APP_TENANT_ENABLE === 'true') {
    const tenantId = getTenantId()
    if (tenantId) result['tenant-id'] = String(tenantId)
  }
  return result
}

/**
 * 读取 SSE 流，逐条回调事件，流结束时 resolve。
 * 不用 EventSource：需要 POST 与 Authorization 头；也不用 fetch-event-source：它会在流结束时自动重连。
 */
/**
 * 四期（W-3）：流式请求用的是裸 fetch，不走 axios 拦截器，
 * 令牌过期时不会自动刷新，用户只会看到「登录已过期」。
 * 这里在 401 时用 refreshToken 换一次新令牌再重试一次。
 */
const refreshAccessToken = async (): Promise<boolean> => {
  const refreshToken = getRefreshToken()
  if (!refreshToken) return false
  try {
    const res = await axios.post(
      `${config.base_url}/system/auth/refresh-token`,
      { refreshToken },
      { headers: { 'tenant-id': String(getTenantId() ?? '') } }
    )
    const token = res?.data?.data
    if (token?.accessToken) {
      setToken(token)
      return true
    }
  } catch {
    // 刷新失败：交给调用方提示重新登录
  }
  return false
}

const readStream = async (
  url: string,
  init: RequestInit,
  onEvent: (event: PipelineEvent) => void,
  signal?: AbortSignal,
  retried = false
): Promise<void> => {
  const response = await fetch(url, {
    ...init,
    signal,
    headers: { ...headers(), ...(init.headers as any) }
  })
  // 四期（W-3）：401 先刷新令牌再重试一次（只重试一次，避免死循环）
  if (!retried && (response.status === 401 || response.status === 403)) {
    if (await refreshAccessToken()) {
      return readStream(url, init, onEvent, signal, true)
    }
  }
  const contentType = response.headers.get('content-type') || ''
  if (!response.ok || contentType.includes('application/json')) {
    let message = `请求失败（${response.status}）`
    try {
      const body = await response.json()
      // R7-13：后端未登录时可能返回 HTTP 200 + 响应体 code=401，这里同样要触发一次刷新重试
      if (body?.code === 401) {
        if (!retried && (await refreshAccessToken())) {
          return readStream(url, init, onEvent, signal, true)
        }
        message = '登录已过期，请刷新页面后重试'
      } else if (body?.msg) {
        message = body.msg
      }
    } catch {
      // 非 JSON 错误体，使用默认提示
    }
    throw new Error(message)
  }
  if (!response.body) throw new Error('浏览器不支持流式响应')
  const reader = response.body.getReader()
  const decoder = new TextDecoder()
  let buffer = ''
  const flush = (block: string) => {
    const data = block
      .split(/\r?\n/)
      .filter((line) => line.startsWith('data:'))
      .map((line) => line.slice(5).replace(/^ /, ''))
      .join('\n')
    if (!data) return
    try {
      onEvent(JSON.parse(data))
    } catch {
      // 忽略无法解析的心跳等内容
    }
  }
  for (;;) {
    const { done, value } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })
    let index = buffer.search(/\r?\n\r?\n/)
    while (index >= 0) {
      flush(buffer.slice(0, index))
      buffer = buffer.slice(index).replace(/^\r?\n\r?\n/, '')
      index = buffer.search(/\r?\n\r?\n/)
    }
  }
  if (buffer.trim()) flush(buffer)
}

const PIPELINE = `${config.base_url}/channel/agent/pipeline`

export const AgentApi = {
  /** 发起一轮对话（SSE）；写操作会在流里出现 USER_CONFIRM_REQUIRED */
  run: (
    data: { message: string; conversationId?: string; context?: Record<string, any> },
    onEvent: (event: PipelineEvent) => void,
    signal?: AbortSignal
  ) =>
    readStream(
      `${PIPELINE}/run`,
      {
        method: 'POST',
        body: JSON.stringify(data),
        headers: { 'Content-Type': 'application/json' }
      },
      onEvent,
      signal
    ),

  /** 从某个序号之后继续接收（确认后恢复运行、断线重连） */
  reconnect: (
    runId: string,
    afterSequence: number,
    onEvent: (event: PipelineEvent) => void,
    signal?: AbortSignal
  ) =>
    readStream(
      `${PIPELINE}/reconnect?runId=${encodeURIComponent(runId)}&afterSequence=${afterSequence}`,
      { method: 'GET' },
      onEvent,
      signal
    ),

  cancel: async (runId: string) => {
    return await request.post({
      url: `/channel/agent/pipeline/cancel?runId=${encodeURIComponent(runId)}`
    })
  },

  /** 展开待确认的写操作为可编辑卡片 */
  pending: async (runId: string, replyId: string): Promise<AgentPending> => {
    return await request.get({ url: `/channel/agent/pending`, params: { runId, replyId } })
  },

  /** 确认/拒绝（可带修改后的字段），之后用 reconnect 接收后续输出 */
  confirm: async (data: {
    runId: string
    replyId: string
    decisions: AgentDecision[]
  }): Promise<boolean> => {
    return await request.post({ url: `/channel/agent/confirm`, data })
  }
}

export const WRITE_TOOLS = [
  'create_opportunity',
  'add_follow_up',
  'create_requirement',
  'change_opportunity_stage',
  'register_receipt',
  'register_invoice',
  'complete_task',
  'update_opportunity_prices',
  'register_debt_repayment',
  'register_collection_fee',
  'register_retained_profit',
  'record_price_evidence',
  'create_debt_statement'
]

/** 只读工具结果 → 展示卡片；写工具结果 → 执行结果卡片 */
export const toolCard = (event: PipelineEvent): AgentCard | null => {
  if (!event.toolName || !event.toolResult) return null
  let result: any
  try {
    result = JSON.parse(event.toolResult)
  } catch {
    return null
  }
  if (!result || result.status !== 'ok') return null
  const data = result.data
  switch (event.toolName) {
    case 'query_pipeline':
      return data ? { type: 'pipeline', data } : null
    case 'search_opportunities':
      return Array.isArray(data) && data.length ? { type: 'opportunities', data } : null
    case 'get_opportunity':
      return data ? { type: 'opportunity', data } : null
    case 'business_summary':
      return data ? { type: 'summary', data } : null
    case 'query_debt':
      return data?.summary ? { type: 'debt', data } : null
    case 'query_missing_prices':
      return data?.items?.length ? { type: 'missing', data } : null
    default:
      if (WRITE_TOOLS.includes(event.toolName)) {
        return {
          type: 'result',
          data: {
            message: result.message,
            opportunityId: data?.opportunityId,
            name: data?.name,
            toolName: event.toolName
          }
        }
      }
      return null
  }
}
