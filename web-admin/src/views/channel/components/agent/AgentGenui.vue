<template>
  <div class="agent-genui">
    <!-- 非流式且解析不出界面时回退纯文本，绝不留白屏 -->
    <AgentMarkdown v-if="fallback" :content="code" />
    <Renderer
      v-else
      :response="program"
      :library="genuiLibrary"
      :is-streaming="streaming"
      :on-action="onAction"
      :on-error="onError"
      :on-parse-result="onParseResult"
    />
  </div>
</template>

<script setup lang="ts">
import { Renderer } from '@openuidev/vue-lang'
import AgentMarkdown from './AgentMarkdown.vue'
import { genuiLibrary } from './genui/library'
import { GENUI_ASK } from './genui/context'
import { stripGenuiFence } from './genui/plainText'

defineOptions({ name: 'ChannelAgentGenui' })

const props = withDefaults(defineProps<{ code: string; streaming?: boolean }>(), {
  streaming: false
})
const emit = defineEmits<{ ask: [message: string] }>()

/** 图表点某一条时也走追问 */
provide(GENUI_ASK, (message: string) => emit('ask', message))

const program = computed(() => stripGenuiFence(props.code))
const seen = ref(false)
const hasRoot = ref(false)
const errored = ref(false)

const fallback = computed(
  () => !props.streaming && (errored.value || (seen.value && !hasRoot.value))
)

const onParseResult = (result: { root?: unknown } | null) => {
  seen.value = true
  hasRoot.value = !!result?.root
}

const onError = (errors: unknown[]) => {
  errored.value = errors.length > 0
  if (errors.length) console.warn('[genui]', errors)
}

const onAction = (event: {
  type: string
  params?: Record<string, unknown>
  humanFriendlyMessage?: string
}) => {
  if (event.type === 'continue_conversation') {
    const message = event.humanFriendlyMessage
    if (message) emit('ask', message)
    return
  }
  if (event.type === 'open_url') {
    const url = String(event.params?.url ?? '')
    // 只放行绝对 http(s) 链接，避免 javascript: 之类的伪协议
    if (/^https?:\/\//i.test(url)) {
      window.open(url, '_blank', 'noopener,noreferrer')
    }
  }
}
</script>

<style lang="scss">
@use './genui/genui.scss';
</style>
