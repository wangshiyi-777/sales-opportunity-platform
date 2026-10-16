<template>
  <ContentWrap>
    <el-form :inline="true" label-width="60px" @submit.prevent>
      <el-form-item label="渠道">
        <ChannelPartySelect v-model="channelPartyId" class="!w-320px" />
      </el-form-item>
      <el-form-item>
        <el-button
          type="primary"
          :loading="starting"
          @click="start"
          v-hasPermi="['channel:debt:query']"
        >
          <Icon icon="ep:video-play" class="mr-5px" /> 开始陪练
        </el-button>
        <el-button @click="reset">重置</el-button>
      </el-form-item>
    </el-form>
  </ContentWrap>

  <ContentWrap v-if="persona">
    <el-alert type="info" :closable="false" class="mb-12px">
      <template #title>角色设定</template>
      {{ persona }}
    </el-alert>
    <div v-if="tips.length" class="mb-12px text-13px">
      <div class="mb-4px font-600">谈判建议</div>
      <div v-for="(tip, index) in tips" :key="index" class="text-[var(--el-text-color-secondary)]">
        · {{ tip }}
      </div>
    </div>
  </ContentWrap>

  <ContentWrap v-if="persona">
    <div class="chat-box">
      <div v-for="(item, index) in messages" :key="index" :class="['chat-row', item.role]">
        <div class="chat-bubble">{{ item.text }}</div>
      </div>
      <el-empty v-if="!messages.length" description="开始陪练后在这里对话" :image-size="60" />
    </div>
    <div class="mt-12px flex gap-8px">
      <el-input
        v-model="input"
        placeholder="输入你准备说的话，例如：这笔款下个月一定给你"
        @keyup.enter="send"
      />
      <el-button
        type="primary"
        :loading="replying"
        @click="send"
        v-hasPermi="['channel:debt:query']"
        >发送</el-button
      >
    </div>
  </ContentWrap>
</template>

<script setup lang="ts">
import { NegotiationApi } from '@/api/channel/negotiation'
import ChannelPartySelect from '../debt/PartySelect.vue'

defineOptions({ name: 'ChannelNegotiation' })

const message = useMessage()
const channelPartyId = ref<number | null>(null)
const starting = ref(false)
const replying = ref(false)
const persona = ref('')
const tips = ref<string[]>([])
const input = ref('')
const messages = ref<{ role: 'persona' | 'me' | 'hint'; text: string }[]>([])

const start = async () => {
  if (!channelPartyId.value) {
    message.warning('请先选择渠道')
    return
  }
  starting.value = true
  try {
    const result = await NegotiationApi.start(channelPartyId.value)
    persona.value = result.persona
    tips.value = result.tips ?? []
    messages.value = [{ role: 'persona', text: result.openingLine }]
  } finally {
    starting.value = false
  }
}

const send = async () => {
  if (!input.value.trim()) {
    return
  }
  const text = input.value.trim()
  input.value = ''
  messages.value.push({ role: 'me', text })
  replying.value = true
  try {
    const result = await NegotiationApi.reply({
      channelPartyId: channelPartyId.value ?? undefined,
      message: text
    })
    const tipText = result.tips?.length ? `\n建议：${result.tips.join(' ')}` : ''
    messages.value.push({ role: 'hint', text: `${result.hint}${tipText}` })
  } finally {
    replying.value = false
  }
}

const reset = () => {
  persona.value = ''
  tips.value = []
  messages.value = []
  input.value = ''
}
</script>

<style scoped>
.chat-box {
  min-height: 220px;
  max-height: 420px;
  overflow-y: auto;
  padding: 8px 4px;
}
.chat-row {
  display: flex;
  margin-bottom: 10px;
}
.chat-row.me {
  justify-content: flex-end;
}
.chat-bubble {
  max-width: 70%;
  padding: 8px 12px;
  border-radius: 8px;
  white-space: pre-wrap;
  line-height: 1.5;
  background: var(--el-fill-color-light);
}
.chat-row.me .chat-bubble {
  background: var(--el-color-primary-light-8);
}
.chat-row.hint .chat-bubble {
  background: var(--el-color-warning-light-9);
  border: 1px dashed var(--el-color-warning-light-5);
}
</style>
