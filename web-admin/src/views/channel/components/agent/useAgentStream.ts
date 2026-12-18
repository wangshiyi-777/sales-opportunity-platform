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

export interface AgentStreamDeps {
  scrollToBottom: () => void
  handleWriteDone: (result: { opportunityId?: number; toolName?: string }) => void
}

export const useAgentStream = (deps: AgentStreamDeps) => {
  const conversationId = ref<string>()
  let controller: AbortController | null = null

  const handleEvent = async (item: ChatItem, event: PipelineEvent) => {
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
        pushNote(item, event.error || '处理失败，请稍后重试')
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
    try {
      await start(controller.signal)
      if (item.status === 'streaming') item.status = 'done'
    } catch (error: any) {
      if (error?.name === 'AbortError') {
        if (item.status === 'streaming') item.status = 'done'
        return
      }
      item.status = 'error'
      pushNote(item, error?.message || '处理失败，请稍后重试')
    } finally {
      item.activeTool = undefined
      if (!item.text && !item.cards.length && !item.pending && item.status === 'done') {
        item.text = '（没有回复内容）'
      }
      deps.scrollToBottom()
    }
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

  return { conversationId, handleEvent, consume, stop, abort }
}
