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
          <span class="agent__mark"><Icon icon="ep:chat-dot-round" /></span>
          <div class="agent__titles">
            <span class="agent__title">业务助手</span>
            <span class="agent__subtitle">问数、记账、出卡片，确认后才写入</span>
          </div>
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
              问数据直接回答；新增、修改会先出一张卡片，你核对、可改，确认后才写入系统。
            </div>
            <div class="agent__welcome-label">可以这样问</div>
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
                    <Icon icon="ep:check" class="agent-step__icon" />
                    <span>{{ TOOL_LABELS[seg.name] || seg.name }}</span>
                  </div>
                  <AgentMarkdown
                    v-else
                    class="agent-answer"
                    :class="{
                      'is-typing': item.status === 'streaming' && si === item.segments.length - 1
                    }"
                    :content="seg.text"
                  />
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
                <!-- 回答结束后的操作：复制；23. 问答留痕（附当时的欠款数，之后可对比） -->
                <div v-if="item.status === 'done' && item.text" class="agent-actions">
                  <button type="button" class="agent-actions__btn" @click="copyAnswer(item)">
                    <Icon icon="ep:document-copy" /> 复制
                  </button>
                  <button
                    v-if="checkPermi(['channel:debt:create'])"
                    type="button"
                    class="agent-actions__btn"
                    :disabled="savedQa.has(item.id)"
                    @click="saveQa(item)"
                  >
                    <Icon :icon="savedQa.has(item.id) ? 'ep:check' : 'ep:notebook'" />
                    {{ savedQa.has(item.id) ? '已记入问答留痕' : '记入问答留痕' }}
                  </button>
                </div>
              </div>
            </div>
          </template>
        </div>

        <div v-if="messages.length || current" class="agent__chips">
          <button
            v-for="chip in chips"
            :key="chip"
            type="button"
            class="agent__chip"
            @click="send(chip)"
          >
            {{ chip }}
          </button>
        </div>
        <div class="composer" :class="{ 'is-focus': composerFocus }">
          <el-input
            ref="inputRef"
            v-model="input"
            type="textarea"
            :autosize="{ minRows: 2, maxRows: 6 }"
            resize="none"
            class="composer__input"
            placeholder="例如：华东渠道老王介绍了个新商机，XX医院信息化，预算200万，下个月招标"
            @focus="composerFocus = true"
            @blur="composerFocus = false"
            @keydown.enter.exact="onEnter"
          />
          <div class="composer__bar">
            <el-dropdown trigger="click" @command="applyPhrase">
              <button type="button" class="composer__tool" title="快捷记账句式">
                <Icon icon="ep:edit-pen" /> 记账
              </button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item
                    v-for="phrase in quickPhrases"
                    :key="phrase.label"
                    :command="phrase.text"
                  >
                    {{ phrase.text }}
                  </el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
            <el-upload
              :show-file-list="false"
              :http-request="uploadAttachment"
              accept="image/*,.pdf,.txt,.doc,.docx"
              class="composer__upload"
            >
              <button
                type="button"
                class="composer__tool"
                title="上传图片、PDF 或聊天截图，助手识别后出确认卡"
              >
                <Icon icon="ep:paperclip" /> 附件
              </button>
            </el-upload>
            <button
              v-if="speechSupported"
              type="button"
              class="composer__tool"
              :class="{ 'is-on': listening }"
              :title="listening ? '停止语音输入' : '语音输入'"
              @click="toggleVoice"
            >
              <Icon icon="ep:microphone" /> {{ listening ? '停止' : '语音' }}
            </button>
            <span class="composer__hint">Enter 发送，Shift+Enter 换行</span>
            <el-button v-if="busy" size="small" class="composer__send" @click="stop"
              >停止</el-button
            >
            <el-button
              v-else
              type="primary"
              size="small"
              class="composer__send"
              :disabled="!input.trim()"
              @click="send()"
            >
              发送
            </el-button>
          </div>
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
import AgentMarkdown from './AgentMarkdown.vue'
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
  lastBlockId?: string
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
const composerFocus = ref(false)
/** 回车发送；输入法正在组字（拼音选词按回车）时不发送 */
const onEnter = (event: KeyboardEvent) => {
  if (event.isComposing || event.keyCode === 229) return
  event.preventDefault()
  send()
}

/** 复制回答原文（Markdown），可直接粘到微信 */
const copyAnswer = async (item: ChatItem) => {
  try {
    await navigator.clipboard.writeText(item.text)
    useMessage().success('已复制')
  } catch {
    useMessage().warning('浏览器不允许复制，请手动选择文字')
  }
}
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
        // 只有换了文本块（blockId）才另起一段；messageId 每个分片都不同，用它判断会把一句话拆成好几段
        const newBlock =
          !!item.lastBlockId && !!event.blockId && event.blockId !== item.lastBlockId && !!item.text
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
  gap: 6px;
  align-items: center;
  padding: 10px 16px;
  color: #fff;
  cursor: pointer;
  user-select: none;
  background: var(--el-color-primary);
  border-radius: 24px;
  box-shadow: 0 6px 18px rgb(0 0 0 / 18%);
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

/* 头部 */
.agent__header {
  display: flex;
  gap: 10px;
  align-items: center;
  padding: 0 0 12px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.agent__mark {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 30px;
  font-size: 16px;
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  border-radius: 8px;
}

.agent__titles {
  display: flex;
  flex-direction: column;
  margin-right: auto;
  line-height: 1.3;
}

.agent__title {
  font-size: 15px;
  font-weight: 600;
}

.agent__subtitle {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.agent__context {
  display: flex;
  align-items: center;
  margin-top: 10px;
  padding: 6px 10px;
  font-size: 12px;
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  border-radius: 6px;
}

.agent__body {
  flex: 1;
  overflow-y: auto;
  padding: 16px 2px 8px;
}

/* 欢迎 */
.agent__welcome {
  padding: 8px 2px;
}

.agent__welcome-title {
  font-size: 18px;
  font-weight: 600;
}

.agent__welcome-sub {
  margin: 6px 0 18px;
  font-size: 13px;
  line-height: 1.7;
  color: var(--el-text-color-secondary);
}

.agent__welcome-label {
  margin-bottom: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.agent__example {
  margin-bottom: 8px;
  padding: 10px 12px;
  font-size: 13px;
  line-height: 1.5;
  cursor: pointer;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  transition: border-color 0.15s;
}

.agent__example:hover {
  color: var(--el-color-primary);
  border-color: var(--el-color-primary-light-5);
}

/* 对话 */
.agent-turn {
  margin-bottom: 20px;
}

.agent-turn.is-user {
  display: flex;
  justify-content: flex-end;
}

.agent-bubble {
  max-width: 85%;
  padding: 10px 14px;
  font-size: 15px;
  line-height: 1.65;
  color: var(--el-text-color-primary);
  word-break: break-word;
  white-space: pre-wrap;
  background: var(--el-fill-color);
  border-radius: 18px;
}

.agent-answer {
  margin: 2px 0 4px;
}

.agent-answer.is-error {
  padding: 8px 12px;
  font-size: 13px;
  color: var(--el-color-danger);
  background: var(--el-color-danger-light-9);
  border-radius: 8px;
}

.agent-step {
  display: inline-flex;
  gap: 5px;
  align-items: center;
  margin: 0 0 8px;
  padding: 2px 10px 2px 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  background: var(--el-fill-color-light);
  border-radius: 12px;
}

.agent-step + .agent-step {
  margin-left: 6px;
}

.agent-step__icon {
  color: var(--el-color-success);
}

.agent-step--live {
  display: flex;
  width: fit-content;
}

.agent-step--live .agent-step__icon {
  color: var(--el-color-primary);
}

.agent-step__icon.is-spin {
  animation: agent-spin 1s linear infinite;
}

@media (prefers-reduced-motion: reduce) {
  .agent-step__icon.is-spin {
    animation: none;
  }
}

.agent-card-wrap {
  margin: 0 0 12px;
}

.agent-actions {
  display: flex;
  gap: 4px;
  margin-top: 6px;
}

.agent-actions__btn {
  display: inline-flex;
  gap: 4px;
  align-items: center;
  padding: 2px 8px;
  font: inherit;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  cursor: pointer;
  background: none;
  border: 0;
  border-radius: 6px;
}

.agent-actions__btn:hover:not(:disabled) {
  color: var(--el-text-color-primary);
  background: var(--el-fill-color-light);
}

.agent-actions__btn:disabled {
  color: var(--el-color-success);
  cursor: default;
}

@keyframes agent-spin {
  to {
    transform: rotate(360deg);
  }
}

/* 追问建议：一行，可横向滚动 */
.agent__chips {
  display: flex;
  gap: 6px;
  padding: 8px 0;
  overflow-x: auto;
  scrollbar-width: none;
}

.agent__chip {
  flex-shrink: 0;
  padding: 4px 10px;
  font: inherit;
  font-size: 12px;
  color: var(--el-text-color-regular);
  cursor: pointer;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 14px;
}

.agent__chip:hover {
  color: var(--el-color-primary);
  border-color: var(--el-color-primary-light-5);
}

/* 输入框：工具条在框内 */
.composer {
  border: 1px solid var(--el-border-color);
  border-radius: 12px;
  transition:
    border-color 0.15s,
    box-shadow 0.15s;
}

.composer.is-focus {
  border-color: var(--el-color-primary);
  box-shadow: 0 0 0 3px var(--el-color-primary-light-9);
}

.composer__input :deep(.el-textarea__inner) {
  padding: 10px 12px 4px;
  font-size: 14px;
  line-height: 1.6;
  background: transparent;
  box-shadow: none !important;
}

.composer__bar {
  display: flex;
  gap: 2px;
  align-items: center;
  padding: 4px 6px 6px;
}

.composer__tool {
  display: inline-flex;
  gap: 4px;
  align-items: center;
  padding: 4px 8px;
  font: inherit;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  cursor: pointer;
  background: none;
  border: 0;
  border-radius: 6px;
}

.composer__tool:hover {
  color: var(--el-text-color-primary);
  background: var(--el-fill-color-light);
}

.composer__tool.is-on {
  color: var(--el-color-danger);
}

.composer__tool:focus-visible,
.agent__chip:focus-visible,
.agent-actions__btn:focus-visible {
  outline: 2px solid var(--el-color-primary);
  outline-offset: 1px;
}

.composer__upload {
  display: inline-flex;
}

.composer__hint {
  margin-left: auto;
  padding-right: 8px;
  font-size: 11px;
  color: var(--el-text-color-placeholder);
}

.composer__send {
  border-radius: 8px;
}

@media (width <= 480px) {
  .composer__hint {
    display: none;
  }

  .composer__send {
    margin-left: auto;
  }
}
</style>
