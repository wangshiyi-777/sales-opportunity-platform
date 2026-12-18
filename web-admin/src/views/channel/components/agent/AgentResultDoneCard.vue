<template>
  <div class="agent-card agent-card--done">
    <Icon icon="ep:circle-check-filled" class="agent-card__ok" />
    <span class="agent-card__result">{{ card.data.message }}</span>
    <el-button
      v-if="card.data.opportunityId"
      link
      type="primary"
      size="small"
      @click="emit('open', card.data.opportunityId)"
    >
      查看商机
    </el-button>
  </div>
</template>

<script setup lang="ts">
import type { AgentCard } from '@/api/channel/agent'

defineOptions({ name: 'AgentResultDoneCard' })

defineProps<{ card: AgentCard }>()
const emit = defineEmits<{
  open: [opportunityId?: number]
}>()
</script>

<style scoped lang="scss">
@use './agentCard.scss';
</style>
