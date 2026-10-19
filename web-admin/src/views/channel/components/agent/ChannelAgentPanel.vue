<template>
  <template v-if="allowed">
    <!-- 悬浮入口 -->
    <div v-show="!visible" class="agent-fab" title="业务助手" @click="visible = true">
      <Icon icon="ep:chat-dot-round" :size="22" />
      <span class="agent-fab__text">助手</span>
    </div>

    <el-drawer
      v-model="visible"
      :size="drawerSize"
      :with-header="false"
      :modal="false"
      :lock-scroll="false"
      class="agent-drawer"
      append-to-body
    >
      <div class="agent">
        <div class="agent__header">
          <Icon icon="ep:chat-dot-round" class="mr-6px" />
          <span class="agent__title">业务助手</span>
          <el-button
            v-if="checkPermi(['channel:debt:query'])"
            link
            class="ml-auto"
            title="问答留痕：老板问过的问题和当时的数"
            @click="qaVisible = true"
            ><Icon icon="ep:notebook"
          /></el-button>
          <el-button
            link
            :class="{ 'ml-auto': !checkPermi(['channel:debt:query']) }"
            title="清空对话"
            @click="reset"
            ><Icon icon="ep:delete"
          /></el-button>
          <el-button link title="关闭" @click="visible = false"><Icon icon="ep:close" /></el-button>
        </div>

        <div v-if="current" class="agent__context">
          <Icon icon="ep:link" class="mr-4px" />
          <span class="truncate">当前商机：{{ current.name || current.id }}</span>
          <el-button link size="small" class="ml-auto" @click="setOpportunity(null)"
            >取消关联</el-button
          >
        </div>

        <div ref="scrollRef" class="agent__body">
          <div v-if="!messages.length" class="agent__welcome">
            <div class="agent__welcome-title">直接说你要做什么</div>
            <div class="agent__welcome-sub">
              新增、修改都会先生成卡片，你核对、可修改，确认后才写入系统。
            </div>
            <div class="agent__examples">
              <div
                v-for="example in examples"
                :key="example"
                class="agent__example"
                @click="send(example)"
              >
                {{ example }}
              </div>
            </div>
          </div>
          <template v-for="item in messages" :key="item.id">
            <!-- 用户 -->
            <div v-if="item.role === 'user'" class="agent-turn is-user">
              <div class="agent-bubble">{{ item.text }}</div>
            </div>
            <!-- 助手：按到达顺序渲染「工具步骤 + Markdown 回答」 -->
            <div v-else class="agent-turn is-assistant">
              <div class="agent-turn__body">
                <template v-for="(seg, si) in item.segments" :key="si">
                  <div v-if="seg.kind === 'tool'" class="agent-step">
                    <Icon icon="ep:finished" class="agent-step__icon" />
                    <span>{{ TOOL_LABELS[seg.name] || seg.name }}</span>
                  </div>
                  <div v-else class="agent-answer"><MarkdownView :content="seg.text" /></div>
                  <div v-if="seg.kind === 'tool' && seg.card" class="agent-card-wrap">
                    <AgentResultCard :card="seg.card" @open="openOpportunity" />
                  </div>
                </template>
                <div v-if="item.status === 'streaming'" class="agent-step agent-step--live">
                  <Icon icon="ep:loading" class="agent-step__icon is-spin" />
                  <span
                    >{{
                      item.activeTool ? TOOL_LABELS[item.activeTool] || '处理中' : '思考中'
                    }}…</span
                  >
                </div>
                <div
                  v-if="item.status === 'error' && item.text && !item.segments.length"
                  class="agent-answer is-error"
                >
                  {{ item.text }}
                </div>
                <div v-if="item.pending" class="agent-card-wrap">
                  <AgentPendingForm :pending="item.pending" @decided="handleDecided(item)" />
                </div>
                <!-- 23. 问答留痕：把这次问答和当时的欠款数存下来，之后可对比 -->
                <el-button
                  v-if="item.status === 'done' && item.text && checkPermi(['channel:debt:create'])"
                  link
                  size="small"
                  class="agent-save"
                  :disabled="savedQa.has(item.id)"
                  @click="saveQa(item)"
                >
                  {{ savedQa.has(item.id) ? '已记入问答留痕' : '记入问答留痕' }}
                </el-button>
              </div>
            </div>
          </template>
        </div>

        <div class="agent__chips">
          <el-tag
            v-for="chip in chips"
            :key="chip"
            effect="plain"
            round
            class="cursor-pointer"
            @click="send(chip)"
          >
            {{ chip }}
          </el-tag>
        </div>
        <div class="agent__quick">
          <el-button
            v-for="phrase in quickPhrases"
            :key="phrase.label"
            size="small"
            plain
            @click="applyPhrase(phrase.text)"
          >
            {{ phrase.label }}
          </el-button>
          <el-upload
            :show-file-list="false"
            :http-request="uploadAttachment"
            accept="image/*,.pdf,.txt,.doc,.docx"
            class="agent__upload"
          >
            <el-button size="small" plain title="上传图片、PDF 或聊天截图，助手识别后出确认卡">
              <Icon icon="ep:upload" class="mr-4px" /> 转发录入
            </el-button>
          </el-upload>
          <el-button
            v-if="speechSupported"
            size="small"
            :type="listening ? 'danger' : 'default'"
            plain
            @click="toggleVoice"
          >
            <Icon icon="ep:microphone" class="mr-4px" /> {{ listening ? '停止' : '语音' }}
          </el-button>
        </div>
        <div class="agent__composer">
          <el-input
            ref="inputRef"
            v-model="input"
            type="textarea"
            :autosize="{ minRows: 1, maxRows: 5 }"
            resize="none"
            placeholder="例如：华东渠道老王介绍了个新商机，XX医院信息化，预算200万，下个月招标"
            @keydown.enter.exact.prevent="send()"
          />
          <el-button v-if="busy" @click="stop">停止</el-button>
          <el-button v-else type="primary" :disabled="!input.trim()" @click="send()"
            >发送</el-button
          >
        </div>
      </div>
    </el-drawer>

    <el-drawer v-model="qaVisible" title="问答留痕" size="760px" append-to-body destroy-on-close>
      <QaLogPage />
    </el-drawer>

    <OpportunityDetailDrawer ref="detailRef" />
  </template>
</template>

<script setup lang="ts">
import { useWindowSize } from '@vueuse/core'
import { checkPermi } from '@/utils/permission'
import { AgentApi, AgentCard, AgentPending, PipelineEvent, toolCard } from '@/api/channel/agent'
import { useAgentContext } from './useAgentContext'
import AgentResultCard from './AgentResultCard.vue'
import AgentPendingForm from './AgentPendingForm.vue'
import MarkdownView from '@/components/MarkdownView/index.vue'
import OpportunityDetailDrawer from '../../opportunity/OpportunityDetailDrawer.vue'
import { uploadChannelFile } from '../useChannelFiles'
import { QaLogApi } from '@/api/channel/qalog'
import { DebtApi } from '@/api/channel/debt'
import QaLogPage from '../../qalog/index.vue'

defineOptions({ name: 'ChannelAgentPanel' })

interface ChatItem {
  id: number
  role: 'user' | 'assistant'
  text: string
  /** 按到达顺序排列的片段：工具步骤 / 文本回答，用于流式渲染 */
  segments: Segment[]
  cards: AgentCard[]
  pending?: AgentPending
  /** streaming 输出中；waiting 等你确认；done 结束；error 失败 */
  status: 'streaming' | 'waiting' | 'done' | 'error'
  runId?: string
  lastSequence: number
  lastMessageId?: string
  /** 正在执行的工具名，用于“正在查询…”提示 */
  activeTool?: string
}

type Segment = { kind: 'text'; text: string } | { kind: 'tool'; name: string; card?: AgentCard }

/** 把文本追加到末尾的文本片段（没有就新建），保证同一段回答连续渲染 */
const appendText = (item: ChatItem, text: string) => {
  const last = item.segments[item.segments.length - 1]
  if (last && last.kind === 'text') {
    last.text += text
  } else {
    item.segments.push({ kind: 'text', text })
  }
}

const { current, visible, pendingPrompt, setOpportunity, notifyChanged } = useAgentContext()
const allowed = computed(() => checkPermi(['channel:assistant:query']))
const { width } = useWindowSize()
const drawerSize = computed(() => (width.value < 768 ? '100%' : '460px'))

const messages = ref<ChatItem[]>([])

const qaVisible = ref(false)
const savedQa = reactive(new Set<number>())
/** 存问答：问题取这条回答之前最近的一条提问，附上当时的欠款数作为快照 */
const saveQa = async (item: ChatItem) => {
  const index = messages.value.indexOf(item)
  const question = [...messages.value.slice(0, index)]
    .reverse()
    .find((m) => m.role === 'user')?.text
  if (!question) return
  const debt = await DebtApi.summary().catch(() => undefined)
  await QaLogApi.create({
    question,
    answer: item.text,
    snapshot: debt
      ? JSON.stringify({
          还欠: debt.outstandingAmount,
          欠款合计: debt.owedAmount,
          已还: debt.repaidAmount,
          未收: debt.unreceivedAmount
        })
      : null
  })
  savedQa.add(item.id)
  useMessage().success('已记入问答留痕')
}
const input = ref('')
const conversationId = ref<string>()
const scrollRef = ref<HTMLElement>()
const inputRef = ref()
const detailRef = ref()
let seq = 0
let controller: AbortController | null = null

const busy = computed(() => messages.value.some((item) => item.status === 'streaming'))

const TOOL_LABELS: Record<string, string> = {
  query_pipeline: '查询业务链路',
  search_opportunities: '搜索商机',
  get_opportunity: '查看商机详情',
  list_receivable_plans: '查询应收计划',
  search_parties: '查询主体',
  business_summary: '汇总经营数据',
  list_my_tasks: '查询待办',
  list_project_progress: '查询项目进展',
  query_receivables: '汇总收款',
  query_debt: '计算电信欠款'
}

const examples = [
  '电信一共欠我们多少？开发成本差额和实际收款差额分别多少？',
  '哪些项目电信签了，还没跟我们签合同？',
  '哪些签了合同还没收完款？',
  '所有合同总额多少，已收多少，未收多少？'
]
const chips = computed(() =>
  current.value
    ? [
        '记跟进：',
        '这个项目现在什么情况？',
        '这个项目成本价、约定价：',
        '这个项目开了多少票、收了多少款？'
      ]
    : ['电信欠我们多少', '电信签了我们没签', '签了没收完款', '合同总额已收未收', '开票未收款']
)

/** 手机一句话记账的快捷句式 */
const quickPhrases = [
  { label: '还款', text: '登记电信还款：' },
  { label: '回款', text: '登记回款：' },
  { label: '承诺', text: '记录还款承诺：' },
  { label: '成本', text: '登记实际成本：' },
  { label: '跟进', text: '记跟进：' }
]

const applyPhrase = (text: string) => {
  input.value = text
  nextTick(() => inputRef.value?.focus())
}

// 语音输入（浏览器原生语音识别）
const speechCtor =
  typeof window !== 'undefined'
    ? (window as any).SpeechRecognition || (window as any).webkitSpeechRecognition
    : undefined
const speechSupported = !!speechCtor
const listening = ref(false)
let recognition: any = null

const toggleVoice = () => {
  if (!speechSupported) return
  if (listening.value) {
    recognition?.stop()
    return
  }
  recognition = new speechCtor()
  recognition.lang = 'zh-CN'
  recognition.interimResults = true
  recognition.continuous = false
  recognition.onresult = (event: any) => {
    let text = ''
    for (let i = 0; i < event.results.length; i++) {
      text += event.results[i][0].transcript
    }
    input.value = text
  }
  recognition.onend = () => {
    listening.value = false
  }
  recognition.onerror = () => {
    listening.value = false
  }
  listening.value = true
  recognition.start()
}

/** 转发即录入：上传图片/PDF/文本，作为附件交给助手识别 */
const uploadAttachment = async (options: any) => {
  try {
    const item = await uploadChannelFile(options.file)
    if (!item) {
      useMessage().warning('上传失败，请重试')
      return
    }
    useMessage().success('已上传，助手开始识别')
    await send(
      `[转发录入] 我上传了附件「${item.name}」（文件编号 ${item.id}），请识别其中的金额、日期、项目等信息，生成确认卡让我核对后再入账，原文件作为凭证附件挂到对应记录。`
    )
  } catch {
    useMessage().warning('上传失败，请重试')
  }
}

const scrollToBottom = () =>
  nextTick(() => {
    if (scrollRef.value) scrollRef.value.scrollTop = scrollRef.value.scrollHeight
  })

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
      const msg = `\n（加载确认卡片失败：${error?.message || error}）`
      item.text += msg
      appendText(item, msg)
    }
    scrollToBottom()
    return
  }
  switch (event.outputType) {
    case 'CONTENT':
      if (event.content) {
        const newMessage =
          item.lastMessageId &&
          event.messageId &&
          event.messageId !== item.lastMessageId &&
          item.text
        if (event.messageId) item.lastMessageId = event.messageId
        const chunk = (newMessage ? '\n\n' : '') + event.content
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
      const card = toolCard(event)
      if (card) {
        item.cards.push(card)
        if (card.type === 'result') handleWriteDone(card.data)
      }
      if (event.toolName) {
        item.segments.push({ kind: 'tool', name: event.toolName, card: card ?? undefined })
      }
      break
    }
    case 'ERROR': {
      item.status = 'error'
      const msg = (item.text ? '\n' : '') + (event.error || '处理失败，请稍后重试')
      item.text += msg
      appendText(item, msg)
      break
    }
    case 'CANCELLED': {
      item.status = 'done'
      const msg = (item.text ? '\n' : '') + '（已停止）'
      item.text += msg
      appendText(item, msg)
      break
    }
    case 'DONE':
      if (item.status === 'streaming') item.status = 'done'
      break
  }
  scrollToBottom()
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
    item.text += (item.text ? '\n' : '') + (error?.message || '处理失败，请稍后重试')
  } finally {
    item.activeTool = undefined
    if (!item.text && !item.cards.length && !item.pending && item.status === 'done') {
      item.text = '（没有回复内容）'
    }
    scrollToBottom()
  }
}

const send = async (text?: string) => {
  const content = (text ?? input.value).trim()
  if (!content || busy.value) return
  if (content.endsWith('：')) {
    input.value = content
    inputRef.value?.focus()
    return
  }
  messages.value.push({
    id: ++seq,
    role: 'user',
    text: content,
    segments: [],
    cards: [],
    status: 'done',
    lastSequence: 0
  })
  messages.value.push({
    id: ++seq,
    role: 'assistant',
    text: '',
    segments: [],
    cards: [],
    status: 'streaming',
    lastSequence: 0
  })
  const item = messages.value[messages.value.length - 1]
  input.value = ''
  scrollToBottom()
  const context = current.value
    ? {
        opportunityId: current.value.id,
        pageHint: `当前商机：编号 ${current.value.id}「${current.value.name || ''}」`
      }
    : undefined
  await consume(item, (signal) =>
    AgentApi.run(
      { message: content, conversationId: conversationId.value, context },
      (event) => handleEvent(item, event),
      signal
    )
  )
}

/** 卡片确认/取消后，新起一条回复，从上次的序号继续接收助手的后续输出 */
const handleDecided = async (item: ChatItem) => {
  if (!item.runId) return
  const runId = item.runId
  item.status = 'done'
  messages.value.push({
    id: ++seq,
    role: 'assistant',
    text: '',
    segments: [],
    cards: [],
    status: 'streaming',
    runId,
    lastSequence: item.lastSequence
  })
  const next = messages.value[messages.value.length - 1]
  scrollToBottom()
  await consume(next, (signal) =>
    AgentApi.reconnect(runId, next.lastSequence, (event) => handleEvent(next, event), signal)
  )
}

const handleWriteDone = (result: { opportunityId?: number; toolName?: string }) => {
  notifyChanged({ opportunityId: result.opportunityId })
  if (result.opportunityId && result.toolName === 'create_opportunity' && !current.value) {
    // 新建的商机自动成为后续对话的上下文，方便继续补充
    setOpportunity({ id: result.opportunityId })
  }
}

const stop = async () => {
  const item = messages.value.find((message) => message.status === 'streaming')
  controller?.abort()
  if (item?.runId) {
    try {
      await AgentApi.cancel(item.runId)
    } catch {
      // 运行已结束时取消会失败，忽略
    }
  }
}

const openOpportunity = (opportunityId?: number) => {
  if (opportunityId) detailRef.value?.open({ id: opportunityId })
}

const reset = () => {
  controller?.abort()
  messages.value = []
  conversationId.value = undefined
}

watch(visible, (open) => {
  if (open && pendingPrompt.value) {
    const prompt = pendingPrompt.value
    pendingPrompt.value = ''
    send(prompt)
  }
  if (open) nextTick(() => inputRef.value?.focus())
})

onBeforeUnmount(() => controller?.abort())
</script>

<style scoped>
.agent-fab {
  position: fixed;
  right: 24px;
  bottom: 88px;
  z-index: 2000;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 10px 16px;
  color: #fff;
  background: var(--el-color-primary);
  border-radius: 24px;
  box-shadow: 0 6px 18px rgb(0 0 0 / 18%);
  cursor: pointer;
  user-select: none;
}

.agent-fab:hover {
  background: var(--el-color-primary-light-3);
}

.agent-fab__text {
  font-size: 14px;
  font-weight: 600;
}

.agent {
  display: flex;
  flex-direction: column;
  height: 100%;
}

.agent__header {
  display: flex;
  align-items: center;
  padding: 0 0 10px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.agent__title {
  font-size: 16px;
  font-weight: 600;
}

.agent__context {
  display: flex;
  align-items: center;
  margin-top: 8px;
  padding: 4px 10px;
  font-size: 12px;
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  border-radius: 6px;
}

.agent__body {
  flex: 1;
  overflow-y: auto;
  padding: 12px 2px;
}

.agent__welcome {
  padding: 12px 4px;
}

.agent__welcome-title {
  font-size: 15px;
  font-weight: 600;
}

.agent__welcome-sub {
  margin: 4px 0 12px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.agent__example {
  margin-bottom: 8px;
  padding: 8px 10px;
  font-size: 13px;
  line-height: 1.5;
  background: var(--el-fill-color-light);
  border-radius: 8px;
  cursor: pointer;
}

.agent__example:hover {
  background: var(--el-color-primary-light-9);
}

.agent-turn {
  margin-bottom: 14px;
}

.agent-turn.is-user {
  display: flex;
  justify-content: flex-end;
}

.agent-bubble {
  max-width: 86%;
  padding: 8px 12px;
  font-size: 14px;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-word;
  color: #fff;
  background: var(--el-color-primary);
  border-radius: 12px;
}

.agent-answer {
  font-size: 14px;
  line-height: 1.7;
  color: var(--el-text-color-primary);
  word-break: break-word;
}

.agent-answer.is-error {
  color: var(--el-color-danger);
}

.agent-answer :deep(.markdown-view) {
  font-size: 14px;
  line-height: 1.7;
  color: var(--el-text-color-primary);
}

.agent-answer :deep(.markdown-view h1),
.agent-answer :deep(.markdown-view h2),
.agent-answer :deep(.markdown-view h3),
.agent-answer :deep(.markdown-view h4),
.agent-answer :deep(.markdown-view h5),
.agent-answer :deep(.markdown-view h6) {
  margin: 12px 0 6px;
  font-size: 15px;
  line-height: 1.5;
  color: var(--el-text-color-primary);
}

.agent-answer :deep(.markdown-view p) {
  margin: 0 0 6px;
}

.agent-answer :deep(.markdown-view ul),
.agent-answer :deep(.markdown-view ol) {
  margin: 4px 0 8px;
  padding-left: 20px;
  font-size: 14px;
}

.agent-answer :deep(.markdown-view li) {
  margin: 2px 0;
  font-size: 14px;
  line-height: 1.7;
}

.agent-answer :deep(.markdown-view table) {
  width: 100%;
  margin: 6px 0;
  border-collapse: collapse;
  font-size: 13px;
}

.agent-answer :deep(.markdown-view th),
.agent-answer :deep(.markdown-view td) {
  padding: 4px 8px;
  border: 1px solid var(--el-border-color-lighter);
}

.agent-step {
  display: flex;
  align-items: center;
  gap: 6px;
  margin: 6px 0;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.agent-step__icon {
  color: var(--el-color-success);
}

.agent-step--live .agent-step__icon {
  color: var(--el-color-primary);
}

.agent-step__icon.is-spin {
  animation: agent-spin 1s linear infinite;
}

.agent-card-wrap {
  margin: 6px 0 10px;
}

.agent-save {
  margin-top: 2px;
  font-size: 12px;
}

@keyframes agent-spin {
  to {
    transform: rotate(360deg);
  }
}

.agent__chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  padding: 8px 0;
  border-top: 1px solid var(--el-border-color-lighter);
}

.agent__composer {
  display: flex;
  gap: 8px;
  align-items: flex-end;
}

.agent__quick {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  padding: 8px 0;
  border-top: 1px solid var(--el-border-color-lighter);
}

.agent__upload {
  display: inline-block;
}
</style>
