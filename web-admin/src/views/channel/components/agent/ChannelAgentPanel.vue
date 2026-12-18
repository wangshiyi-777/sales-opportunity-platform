<template>
  <template v-if="allowed || canInbox">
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
            <span class="agent__title">{{ allowed ? '业务助手' : '记一笔' }}</span>
            <span class="agent__subtitle">{{
              allowed
                ? '问数、记账、出卡片，确认后才写入'
                : '粘一段聊天记录或拖个文件，AI 拆成待确认卡片'
            }}</span>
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

        <!-- 四期：抽屉内两个页签。没有助手权限的人（现场实施 / 研发）只有「待确认收件」 -->
        <div v-if="showTabs" class="agent__tabs">
          <button
            v-for="tab in tabs"
            :key="tab.key"
            type="button"
            class="agent__tab"
            :class="{ 'is-active': activeTab === tab.key }"
            @click="activate(tab.key)"
          >
            {{ tab.label
            }}<span v-if="tab.key === 'inbox' && inboxCount > 0" class="agent__tab-count">{{
              inboxCount
            }}</span>
          </button>
        </div>

        <div v-if="current" class="agent__context">
          <Icon icon="ep:link" class="mr-4px" />
          <span class="truncate">当前商机：{{ current.name || current.id }}</span>
          <el-button link size="small" class="ml-auto" @click="setOpportunity(null)"
            >取消关联</el-button
          >
        </div>

        <div v-show="activeTab === 'chat'" ref="scrollRef" class="agent__body">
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
              <div v-if="item.attachment" class="agent-bubble">
                <span class="agent-attach">
                  <Icon icon="ep:document" />
                  {{ item.attachment.name }}
                  <span class="agent-attach__meta">{{ item.attachment.chars }} 字</span>
                </span>
                <el-collapse class="agent-attach__more">
                  <el-collapse-item title="查看读到的原文" name="raw">
                    <div class="agent-attach__raw">{{ item.text }}</div>
                  </el-collapse-item>
                </el-collapse>
              </div>
              <div v-else class="agent-bubble">{{ item.text }}</div>
            </div>
            <!-- 助手：按到达顺序渲染「工具步骤 + 界面/文字回答」 -->
            <div v-else class="agent-turn is-assistant">
              <div class="agent-turn__body">
                <AgentAnswerSegments :item="item" @ask="send" @open="openOpportunity" />
                <div
                  v-if="item.status === 'error' && item.text && !item.segments.length"
                  class="agent-answer is-error"
                >
                  {{ item.text }}
                </div>
                <div v-if="item.pending" class="agent-card-wrap">
                  <AgentPendingForm
                    :pending="item.pending"
                    @decided="(accepted) => handleDecided(item, accepted)"
                  />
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
        <div v-show="activeTab === 'chat'" class="composer" :class="{ 'is-focus': composerFocus }">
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
              accept="image/*,.pdf,.txt,.md,.csv,.doc,.docx,.xls,.xlsx"
              class="composer__upload"
            >
              <button
                type="button"
                class="composer__tool"
                title="上传图片、PDF、Word、Excel、txt 等，助手读出内容后拆成可确认的记录"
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
            <el-button v-if="busy" size="small" class="composer__send" @click="stop(messages)"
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
        <ChannelAgentInboxPanel
          v-if="activeTab === 'inbox'"
          ref="inboxRef"
          @changed="notifyChanged()"
        />
      </div>
    </el-drawer>

    <el-drawer v-model="qaVisible" title="问答留痕" size="760px" append-to-body destroy-on-close>
      <QaLogPage />
    </el-drawer>
  </template>
</template>

<script setup lang="ts">
import { useWindowSize } from '@vueuse/core'
import { checkPermi } from '@/utils/permission'
import { AgentApi } from '@/api/channel/agent'
import type { ChatItem } from './agentChatTypes'
import { useAgentContext } from './useAgentContext'
import AgentPendingForm from './AgentPendingForm.vue'
import AgentAnswerSegments from './AgentAnswerSegments.vue'
import ChannelAgentInboxPanel from './ChannelAgentInboxPanel.vue'
import { openProjectDetail } from '../useOpenProject'
import { useUiEdition } from '@/hooks/web/useUiEdition'
import { QaLogApi } from '@/api/channel/qalog'
import { DebtApi } from '@/api/channel/debt'
import QaLogPage from '../../qalog/index.vue'
import { copyPlainText } from '../useChannelFormat'
import { extractGenuiPlainText, segmentsPlainText } from './genui/plainText'
import { useAgentStream } from './useAgentStream'
import { useAgentComposerExtras } from './useAgentComposerExtras'
import { useAgentPromptChips } from './useAgentPromptChips'

defineOptions({ name: 'ChannelAgentPanel' })

const { current, visible, pendingPrompt, setOpportunity, notifyChanged } = useAgentContext()

const allowed = computed(() => checkPermi(['channel:assistant:query']))
/** 四期：没有助手权限的现场实施 / 研发也要能记一笔，抽屉对他们只提供「收件拆卡」 */
const canInbox = computed(() => checkPermi(['channel:inbox:create']))
const canListInbox = computed(() => checkPermi(['channel:inbox:query']))
const activeTab = ref<'chat' | 'inbox'>('chat')
const inboxRef = ref<{ pendingCount: number; load: () => void }>()
const inboxCount = ref(0)
const tabs = computed(() => [
  ...(allowed.value ? [{ key: 'chat' as const, label: '对话问数' }] : []),
  ...(canListInbox.value ? [{ key: 'inbox' as const, label: '待确认收件' }] : [])
])
const showTabs = computed(() => tabs.value.length > 1)
/** 切页签：进收件时刷新一次（条数要准） */
const activate = async (key: 'chat' | 'inbox') => {
  activeTab.value = key
  if (key === 'inbox') {
    await nextTick()
    await inboxRef.value?.load()
    inboxCount.value = inboxRef.value?.pendingCount ?? 0
  }
}

const { width } = useWindowSize()

/** Apple 新版：右侧 440px 悬浮浮层；经典老版：沿用原推窄抽屉 */
const { isApple: isAppleEdition } = useUiEdition()
const classicPush = computed(() => !isAppleEdition.value && width.value >= 768)
const drawerSize = computed(() => (width.value < 768 ? '100%' : '460px'))

// 打开助手：经典老版保持「推窄主内容」；Apple 新版一律悬浮 Overlay，绝不挤压主舞台
// （八期 B-02：推窄会导致背景 KPI 标题被裁成「电信签了…」，是硬伤）
watch(
  () => visible.value,
  (open) => {
    document.documentElement.classList.toggle('agent-open', open && classicPush.value)
  }
)
onBeforeUnmount(() => document.documentElement.classList.remove('agent-open'))

const messages = ref<ChatItem[]>([])
const scrollRef = ref<HTMLElement>()
const qaVisible = ref(false)
const savedQa = reactive(new Set<number>())
const input = ref('')
const inputRef = ref()
let seq = 0

const busy = computed(() => messages.value.some((item) => item.status === 'streaming'))

const scrollToBottom = () =>
  nextTick(() => {
    if (scrollRef.value) scrollRef.value.scrollTop = scrollRef.value.scrollHeight
  })

const handleWriteDone = (result: { opportunityId?: number; name?: string; toolName?: string }) => {
  notifyChanged({ opportunityId: result.opportunityId })
  if (result.opportunityId && result.toolName === 'create_opportunity' && !current.value) {
    // 新建的商机自动成为后续对话的上下文，方便继续补充；带上名称，避免顶部只显示「当前商机：111」
    setOpportunity({ id: result.opportunityId, name: result.name })
  }
}

const { conversationId, handleEvent, consume, handoff, stop, abort } = useAgentStream({
  scrollToBottom,
  handleWriteDone
})

const send = async (text?: string, attachment?: { name: string; chars: number }) => {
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
    lastSequence: 0,
    attachment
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
  // genui: true 让后端在生成界面时按组件白名单出程序；经典老版推窄抽屉等既有行为保持不变
  const context = {
    ...(current.value
      ? {
          opportunityId: current.value.id,
          pageHint: `当前商机：编号 ${current.value.id}「${current.value.name || ''}」`
        }
      : {}),
    genui: true
  }
  await consume(item, (signal) =>
    AgentApi.run(
      { message: content, conversationId: conversationId.value, context },
      (event) => handleEvent(item, event),
      signal
    )
  )
}

const {
  composerFocus,
  focusInput,
  onEnter,
  applyPhrase,
  speechSupported,
  listening,
  toggleVoice,
  uploadAttachment
} = useAgentComposerExtras({ input, inputRef, send })

const { examples, chips, quickPhrases } = useAgentPromptChips(current)

/** 存问答：问题取这条回答之前最近的一条提问，附上当时的欠款数作为快照 */
const saveQa = async (item: ChatItem) => {
  const index = messages.value.indexOf(item)
  const question = [...messages.value.slice(0, index)]
    .reverse()
    .find((m) => m.role === 'user')?.text
  if (!question) return
  const answer = segmentsPlainText(item.segments) || extractGenuiPlainText(item.text)
  const debt = await DebtApi.summary().catch(() => undefined)
  await QaLogApi.create({
    question,
    answer,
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

/** 复制回答（界面转纯文本，可直接粘到微信） */
const copyAnswer = async (item: ChatItem) => {
  const text = segmentsPlainText(item.segments) || extractGenuiPlainText(item.text)
  const ok = await copyPlainText(text)
  if (ok) {
    useMessage().success('已复制')
  } else {
    useMessage().warning('浏览器不允许复制，请手动选择文字')
  }
}

/**
 * 八期 B-02：真机探针取证用入口（只读，不写业务数据）。
 *
 * 待确认卡片是纯前端组件，线上 AI 通道 422/402 时真对话调不出来；
 * 这里暴露一个「把一份已构造好的 pending 状态渲染出来」的入口，
 * 探针随即截屏，证明 AgentPendingForm 的 ChInsetGroup 模板确实在跑。
 */
const previewPending = (pending: ChatItem['pending']) => {
  if (!pending) return false
  visible.value = true
  activeTab.value = 'chat'
  const item: ChatItem = {
    id: -1,
    role: 'assistant',
    text: '',
    segments: [],
    cards: [],
    status: 'waiting',
    lastSequence: 0,
    pending
  }
  messages.value = [item]
  return true
}

/** GenUI 预览：把一段 OpenUI Lang 程序当内存消息渲染出来（只读，不发写接口） */
const previewGenui = (code: string) => {
  if (!code) return false
  visible.value = true
  activeTab.value = 'chat'
  const item: ChatItem = {
    id: -2,
    role: 'assistant',
    text: code,
    segments: [{ kind: 'text', text: code }],
    cards: [],
    status: 'done',
    lastSequence: 0
  }
  messages.value = [item]
  return true
}
defineExpose({ previewPending, previewGenui, previewGenuiAnswer: previewGenui })

/** 卡片确认/取消后，新起一条回复，从上次的序号继续接收助手的后续输出 */
const handleDecided = async (item: ChatItem, accepted: boolean) => {
  if (!item.runId) return
  const runId = item.runId
  item.status = 'done'
  // 确认完成后这张卡片就交出去了：清掉待确认数据，避免卡片一直挂在会话里
  // （之前不清，卡片会一直留在原消息上，看起来像「卡住」）
  item.pending = undefined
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
  // 原流还开着：后续输出继续从原流来，直接接力到新消息；原流已结束才用 /reconnect 补拉
  const live = handoff(item, next)
  if (live) {
    await live
  } else {
    await consume(next, (signal) =>
      AgentApi.reconnect(runId, next.lastSequence, (event) => handleEvent(next, event), signal)
    )
  }
  // 后端确认后没有继续产出（运行就地结束）时，给一句明确的回执，不留一个空消息
  if (!next.text && !next.cards.length) {
    next.text = accepted ? '已按你的确认处理完成。' : '已取消，未执行任何写操作。'
  }
  scrollToBottom()
}

const openOpportunity = (opportunityId?: number) => {
  if (opportunityId) openProjectDetail(opportunityId)
}

const reset = () => {
  abort()
  messages.value = []
  conversationId.value = undefined
}

watch(visible, async (open) => {
  if (!open) return
  // 没有助手权限的人只有收件页签，直接落到那里
  activeTab.value = allowed.value ? 'chat' : 'inbox'
  if (activeTab.value === 'inbox') {
    await nextTick()
    await inboxRef.value?.load()
    inboxCount.value = inboxRef.value?.pendingCount ?? 0
    return
  }
  if (pendingPrompt.value) {
    const prompt = pendingPrompt.value
    pendingPrompt.value = ''
    send(prompt)
  }
  focusInput()
})

onBeforeUnmount(() => abort())
</script>

<style scoped src="./ChannelAgentPanel.scoped.css"></style>

<!-- 非 scoped：抽屉 append-to-body 后不在组件根内，scoped 样式作用不到 -->
<style lang="scss">
@use './agentPanel.global.scss';
</style>
