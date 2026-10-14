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
          <el-tag v-if="lastLlm === false" size="small" type="info" class="ml-8px">规则模式</el-tag>
          <el-button link class="ml-auto" title="清空对话" @click="reset"><Icon icon="ep:delete" /></el-button>
          <el-button link title="关闭" @click="visible = false"><Icon icon="ep:close" /></el-button>
        </div>

        <div v-if="current" class="agent__context">
          <Icon icon="ep:link" class="mr-4px" />
          <span class="truncate">当前商机：{{ current.name || current.id }}</span>
          <el-button link size="small" class="ml-auto" @click="setOpportunity(null)">取消关联</el-button>
        </div>

        <div ref="scrollRef" class="agent__body">
          <div v-if="!messages.length" class="agent__welcome">
            <div class="agent__welcome-title">直接说你要做什么</div>
            <div class="agent__welcome-sub">
              新增、修改都会先生成卡片，你核对确认后才写入系统。
            </div>
            <div class="agent__examples">
              <div v-for="example in examples" :key="example" class="agent__example" @click="send(example)">
                {{ example }}
              </div>
            </div>
          </div>
          <template v-for="item in messages" :key="item.id">
            <div class="agent-msg" :class="`is-${item.role}`">
              <div class="agent-msg__bubble">{{ item.text }}</div>
            </div>
            <div v-for="(card, index) in item.cards" :key="`${item.id}-${index}`" class="agent-msg__card">
              <AgentResultCard :card="card" @open="openOpportunity" @done="handleDone" />
            </div>
          </template>
          <div v-if="loading" class="agent-msg is-assistant">
            <div class="agent-msg__bubble agent-msg__typing">正在处理<span>…</span></div>
          </div>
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
          <el-button type="primary" :loading="loading" :disabled="!input.trim()" @click="send()">发送</el-button>
        </div>
      </div>
    </el-drawer>

    <OpportunityDetailDrawer ref="detailRef" />
  </template>
</template>

<script setup lang="ts">
import { useWindowSize } from '@vueuse/core'
import { checkPermi } from '@/utils/permission'
import { AgentApi, AgentCard, AgentTurn } from '@/api/channel/agent'
import { useAgentContext } from './useAgentContext'
import AgentResultCard from './AgentResultCard.vue'
import OpportunityDetailDrawer from '../../opportunity/OpportunityDetailDrawer.vue'

defineOptions({ name: 'ChannelAgentPanel' })

interface ChatItem {
  id: number
  role: 'user' | 'assistant'
  text: string
  cards: AgentCard[]
}

const { current, visible, pendingPrompt, setOpportunity, notifyChanged } = useAgentContext()
const allowed = computed(() => checkPermi(['channel:assistant:query']))
const { width } = useWindowSize()
const drawerSize = computed(() => (width.value < 768 ? '100%' : '460px'))

const messages = ref<ChatItem[]>([])
const input = ref('')
const loading = ref(false)
const lastLlm = ref<boolean>()
const scrollRef = ref<HTMLElement>()
const inputRef = ref()
const detailRef = ref()
let seq = 0

const examples = [
  '华东渠道老王介绍了个新商机，XX医院信息化项目，预算大概200万，下个月招标',
  '有哪些项目还没有签合同？',
  '哪些签了合同还没开票？',
  '哪些开票了还没收到款？'
]
const chips = computed(() =>
  current.value
    ? ['记跟进：', '这个项目现在什么情况？', '这个项目开了多少票、收了多少款？', '登记一笔到账']
    : ['哪些没签合同', '签了没开票', '开票未收款', '逾期回款', '很久没跟进的商机']
)

const scrollToBottom = () =>
  nextTick(() => {
    if (scrollRef.value) scrollRef.value.scrollTop = scrollRef.value.scrollHeight
  })

/** 最近 6 轮（12 条）作为上下文，不含卡片 */
const history = (): AgentTurn[] =>
  messages.value
    .slice(-12)
    .filter((item) => item.text)
    .map((item) => ({ role: item.role, content: item.text.slice(0, 2000) }))

const send = async (text?: string) => {
  const content = (text ?? input.value).trim()
  if (!content || loading.value) return
  if (content.endsWith('：')) {
    input.value = content
    inputRef.value?.focus()
    return
  }
  const turns = history()
  messages.value.push({ id: ++seq, role: 'user', text: content, cards: [] })
  input.value = ''
  loading.value = true
  scrollToBottom()
  try {
    const result = await AgentApi.chat({ message: content, opportunityId: current.value?.id, history: turns })
    lastLlm.value = result.llm
    messages.value.push({ id: ++seq, role: 'assistant', text: result.reply, cards: result.cards ?? [] })
  } catch (error: any) {
    messages.value.push({
      id: ++seq,
      role: 'assistant',
      text: typeof error === 'string' ? error : error?.message || '处理失败，请稍后重试',
      cards: []
    })
  } finally {
    loading.value = false
    scrollToBottom()
  }
}

const handleDone = (result: { reply: string; opportunityId?: number }) => {
  notifyChanged({ opportunityId: result.opportunityId })
  if (result.opportunityId && !current.value) {
    // 新建的商机自动成为后续对话的上下文，方便继续补充
    setOpportunity({ id: result.opportunityId })
  }
}

const openOpportunity = (opportunityId?: number) => {
  if (opportunityId) detailRef.value?.open({ id: opportunityId })
}

const reset = () => {
  messages.value = []
  lastLlm.value = undefined
}

watch(visible, (open) => {
  if (open && pendingPrompt.value) {
    const prompt = pendingPrompt.value
    pendingPrompt.value = ''
    send(prompt)
  }
  if (open) nextTick(() => inputRef.value?.focus())
})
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

.agent-msg {
  display: flex;
  margin-bottom: 8px;
}

.agent-msg.is-user {
  justify-content: flex-end;
}

.agent-msg__bubble {
  max-width: 86%;
  padding: 8px 12px;
  font-size: 14px;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-word;
  background: var(--el-fill-color-light);
  border-radius: 12px;
}

.agent-msg.is-user .agent-msg__bubble {
  color: #fff;
  background: var(--el-color-primary);
}

.agent-msg__typing span {
  animation: agent-blink 1s infinite;
}

.agent-msg__card {
  margin: 0 0 10px;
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

@keyframes agent-blink {
  50% {
    opacity: 0.2;
  }
}
</style>
