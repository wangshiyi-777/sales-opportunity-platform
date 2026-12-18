<template>
  <template v-for="(seg, si) in item.segments" :key="si">
    <AgentToolFold
      v-if="seg.kind === 'tool'"
      :name="seg.name"
      :card="seg.card"
      @open="(id) => emit('open', id)"
    />
    <template v-else>
      <div v-if="stateOf(seg.text) === 'pending'" class="agent-genui-skeleton">
        <Icon icon="ep:loading" class="agent-genui-skeleton__icon is-spin" />
        <span>正在生成界面…</span>
      </div>
      <AgentGenui
        v-else-if="stateOf(seg.text) === 'genui'"
        :code="seg.text"
        :streaming="isTyping(si)"
        @ask="(message) => emit('ask', message)"
      />
      <AgentMarkdown
        v-else
        class="agent-answer"
        :class="{ 'is-typing': isTyping(si) }"
        :content="seg.text"
      />
    </template>
  </template>
  <div v-if="item.status === 'streaming'" class="agent-step agent-step--live">
    <Icon icon="ep:loading" class="agent-step__icon is-spin" />
    <span>{{ item.activeTool ? toolLabel(item.activeTool) : '思考中' }}…</span>
  </div>
</template>

<script setup lang="ts">
import AgentGenui from './AgentGenui.vue'
import AgentMarkdown from './AgentMarkdown.vue'
import AgentToolFold from './AgentToolFold.vue'
import { toolLabel } from './agentToolLabels'
import { genuiState } from './genui/plainText'
import type { ChatItem } from './agentChatTypes'

defineOptions({ name: 'ChannelAgentAnswerSegments' })

const props = defineProps<{ item: ChatItem }>()
const emit = defineEmits<{ ask: [message: string]; open: [opportunityId?: number] }>()

const stateOf = (text: string) => genuiState(text)

/** 只有最后一段才显示「正在输出」的光标 / 流式状态 */
const isTyping = (index: number) =>
  props.item.status === 'streaming' && index === props.item.segments.length - 1
</script>

<style scoped>
/* 从主面板接手：片段是多根节点，父组件的 scoped 样式传不过来 */
.agent-answer {
  margin: 2px 0 4px;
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

.agent-genui-skeleton {
  display: flex;
  gap: 6px;
  align-items: center;
  padding: 12px 0;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.agent-genui-skeleton__icon {
  color: var(--el-color-primary);
  animation: agent-spin 1s linear infinite;
}

@keyframes agent-spin {
  to {
    transform: rotate(360deg);
  }
}

@media (prefers-reduced-motion: reduce) {
  .agent-step__icon.is-spin,
  .agent-genui-skeleton__icon {
    animation: none;
  }
}
</style>
