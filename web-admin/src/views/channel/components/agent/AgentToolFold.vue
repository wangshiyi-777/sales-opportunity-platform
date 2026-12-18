<template>
  <div class="agent-tool">
    <div class="agent-step">
      <Icon icon="ep:check" class="agent-step__icon" />
      <span>{{ toolLabel(name) }}</span>
      <span v-if="summary" class="agent-tool__summary">{{ summary }}</span>
      <button
        v-if="foldable"
        type="button"
        class="agent-tool__toggle"
        @click="expanded = !expanded"
      >
        {{ expanded ? '收起' : '展开' }}
      </button>
    </div>
    <!-- v-show 而非 v-if：折叠时保住卡内滚动位置与内部状态 -->
    <div v-if="card" v-show="!foldable || expanded" class="agent-card-wrap">
      <AgentResultCard :card="card" @open="(id) => emit('open', id)" />
    </div>
  </div>
</template>

<script setup lang="ts">
import type { AgentCard } from '@/api/channel/agent'
import AgentResultCard from './AgentResultCard.vue'
import { toolLabel, toolSummary } from './agentToolLabels'

defineOptions({ name: 'ChannelAgentToolFold' })

const props = defineProps<{ name: string; card?: AgentCard }>()
const emit = defineEmits<{ open: [opportunityId?: number] }>()

/** 写操作回执（result）不折叠，直接展示；只读工具卡默认收起 */
const foldable = computed(() => !!props.card && props.card.type !== 'result')
const expanded = ref(false)
const summary = computed(() => toolSummary(props.card))
</script>

<style scoped>
.agent-tool {
  margin-bottom: 8px;
}

.agent-step {
  display: inline-flex;
  gap: 5px;
  align-items: center;
  padding: 2px 10px 2px 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  background: var(--el-fill-color-light);
  border-radius: 12px;
}

.agent-step__icon {
  color: var(--el-color-success);
}

.agent-tool__summary {
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-placeholder);
}

.agent-tool__toggle {
  padding: 0 2px;
  font: inherit;
  font-size: 12px;
  color: var(--el-color-primary);
  cursor: pointer;
  background: none;
  border: 0;
}

.agent-tool__toggle:focus-visible {
  outline: 2px solid var(--el-color-primary);
  outline-offset: 1px;
}

.agent-card-wrap {
  margin: 6px 0 0;
}
</style>
