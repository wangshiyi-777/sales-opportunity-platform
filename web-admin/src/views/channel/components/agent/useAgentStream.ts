/**
 * 助手流式对话的状态机：事件消费、断线续收、停止。
 *
 * 铁律：所有「补一句说明」（加载确认卡失败 / 报错 / 已停止）都必须走 pushNote，
 * 绝不把中文说明拼进 OpenUI Lang 源码里（见 agentSegments.ts 的注释）。
 */
import { AgentApi, type AgentCard, type PipelineEvent, toolCard } from '@/api/channel/agent'
import type { ChatItem } from './agentChatTypes'
import { appendText, pushNote } from './agentSegments'

export { appendText, pushNote }

/**
 * 模型/传输层抛出的英文技术串（带内网地址）对用户没有意义：
 * 翻成一句人话，地址换成「模型服务」，其余中文业务原因原样保留。
 */
const friendlyError = (raw?: string): string => {
  const text = String(raw ?? '').trim()
  if (!text) return '处理失败，请稍后重试'
  if (/transport error|SSE|stream read failed|unexpected end of stream|socket/i.test(text))
    return '模型连接中断了，请稍后重试'
  if (/timeout|timed out|deadline/i.test(text)) return '模型响应超时，请稍后重试'
  return text.replace(/https?:\/\/\S+/g, '模型服务').slice(0, 200)
}

export interface AgentStreamDeps {
  scrollToBottom: () => void
  handleWriteDone: (result: { opportunityId?: number; name?: string; toolName?: string }) => void
}

export const useAgentStream = (deps: AgentStreamDeps) => {
  const conversationId = ref<string>()
  let controller: AbortController | null = null
  /**
   * 写操作确认后的「接力」：后端在等待确认时并不关闭原来的 /run 流，确认后的执行结果会继续从原流推下来。
   * 旧实现确认后先 abort 原流、再开 /reconnect 续收——但运行进行中 /reconnect 收不到实时事件，
   * 界面一直停在「思考中…」，输入框也被锁住（线上实测 2026-12-18）。
   * 现在原流还开着就把后续事件转给新消息（redirects），只有原流已经结束时才用 /reconnect 补拉。
   */
  const redirects = new WeakMap<ChatItem, ChatItem>()
  const liveStreams = new Map<ChatItem, Promise<void>>()

  const handleEvent = async (source: ChatItem, event: PipelineEvent) => {
    const item = redirects.get(source) ?? source
    if (event.sequence) {
      if (event.sequence <= item.lastSequence) return
      item.lastSequence = event.sequence
    }
    if (event.runId) item.runId = event.runId
    if (event.conversationId) conversationId.value = event.conversationId
    if (event.controlType === 'USER_CONFIRM_REQUIRED' && event.runId && event.replyId) {
      item.status = 'waiting'
      item.activeTool = undefined
      try {
        item.pending = await AgentApi.pending(event.runId, event.replyId)
      } catch (error: any) {
        item.status = 'error'
        pushNote(item, `（加载确认卡片失败：${error?.message || error}）`)
      }
      deps.scrollToBottom()
      return
    }
    switch (event.outputType) {
      case 'CONTENT':
        if (event.content) {
          // 只有换了文本块（blockId）才另起一段；messageId 每个分片都不同，用它判断会把一句话拆成好几段
          const newBlock =
            !!item.lastBlockId &&
            !!event.blockId &&
            event.blockId !== item.lastBlockId &&
            !!item.text
          if (event.blockId) item.lastBlockId = event.blockId
          const chunk = (newBlock ? '\n\n' : '') + event.content
          item.text += chunk
          appendText(item, chunk)
          item.activeTool = undefined
        }
        break
      case 'TOOL_CALL_STARTED':
      case 'TOOL_CALL':
        if (event.toolName) item.activeTool = event.toolName
        break
      case 'TOOL_FINISHED': {
        item.activeTool = undefined
        const card: AgentCard | null = toolCard(event)
        if (card) {
          item.cards.push(card)
          if (card.type === 'result') deps.handleWriteDone(card.data)
        }
        if (event.toolName) {
          item.segments.push({ kind: 'tool', name: event.toolName, card: card ?? undefined })
        }
        break
      }
      case 'ERROR':
        item.status = 'error'
        pushNote(item, friendlyError(event.error))
        break
      case 'CANCELLED':
        item.status = 'done'
        pushNote(item, '（已停止）')
        break
      case 'DONE':
        if (item.status === 'streaming') item.status = 'done'
        break
    }
    deps.scrollToBottom()
  }

  /** 读取一段流（首次发起或确认后恢复）；流结束但没收到终态时按结束处理 */
  const consume = async (item: ChatItem, start: (signal: AbortSignal) => Promise<void>) => {
    controller?.abort()
    controller = new AbortController()
    item.status = 'streaming'
    let finish!: () => void
    liveStreams.set(item, new Promise<void>((resolve) => (finish = resolve)))
    try {
      await start(controller.signal)
      if (item.status === 'streaming') item.status = 'done'
    } catch (error: any) {
      if (error?.name === 'AbortError') {
        if (item.status === 'streaming') item.status = 'done'
        return
      }
      const target = redirects.get(item) ?? item
      target.status = 'error'
      pushNote(target, friendlyError(error?.message))
    } finally {
      liveStreams.delete(item)
      item.activeTool = undefined
      const target = redirects.get(item)
      if (target) {
        target.activeTool = undefined
        if (target.status === 'streaming') target.status = 'done'
      } else if (!item.text && !item.cards.length && !item.pending && item.status === 'done') {
        item.text = '（没有回复内容）'
      }
      finish()
      deps.scrollToBottom()
    }
  }

  /**
   * 确认 / 取消后把原流的后续输出接到新消息上。原流还开着返回等待它结束的 Promise；
   * 原流已经结束返回 null，由调用方改用 /reconnect 补拉。
   */
  const handoff = (from: ChatItem, to: ChatItem): Promise<void> | null => {
    const live = liveStreams.get(from)
    if (!live) return null
    to.status = 'streaming'
    to.lastSequence = from.lastSequence
    redirects.set(from, to)
    return live
  }

  const stop = async (messages: ChatItem[]) => {
    const item = messages.find((message) => message.status === 'streaming')
    controller?.abort()
    if (item?.runId) {
      try {
        await AgentApi.cancel(item.runId)
      } catch {
        // 运行已结束时取消会失败，忽略
      }
    }
  }

  const abort = () => controller?.abort()

  return { conversationId, handleEvent, consume, handoff, stop, abort }
}
