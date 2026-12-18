<template>
  <!-- 链路查询结果 -->
  <AgentPipelineCard
    v-if="card.type === 'pipeline'"
    :card="card"
    @open="(id) => emit('open', id)"
  />
  <!-- 商机列表 -->
  <AgentOpportunitiesCard
    v-else-if="card.type === 'opportunities'"
    :card="card"
    @open="(id) => emit('open', id)"
  />
  <!-- 商机详情 -->
  <AgentOpportunityCard
    v-else-if="card.type === 'opportunity'"
    :card="card"
    @open="(id) => emit('open', id)"
  />
  <!-- 经营汇总 -->
  <AgentSummaryCard v-else-if="card.type === 'summary'" :card="card" />
  <!-- 电信欠款 -->
  <AgentDebtCard v-else-if="card.type === 'debt'" :card="card" />
  <!-- 缺价格的项目 -->
  <AgentMissingCard
    v-else-if="card.type === 'missing'"
    :card="card"
    @open="(id) => emit('open', id)"
  />
  <!-- 写操作执行结果 -->
  <AgentResultDoneCard
    v-else-if="card.type === 'result'"
    :card="card"
    @open="(id) => emit('open', id)"
  />
</template>

<script setup lang="ts">
import type { AgentCard } from '@/api/channel/agent'
import AgentPipelineCard from './AgentPipelineCard.vue'
import AgentOpportunitiesCard from './AgentOpportunitiesCard.vue'
import AgentOpportunityCard from './AgentOpportunityCard.vue'
import AgentSummaryCard from './AgentSummaryCard.vue'
import AgentDebtCard from './AgentDebtCard.vue'
import AgentMissingCard from './AgentMissingCard.vue'
import AgentResultDoneCard from './AgentResultDoneCard.vue'

defineOptions({ name: 'ChannelAgentResultCard' })

defineProps<{ card: AgentCard }>()
const emit = defineEmits<{
  open: [opportunityId?: number]
}>()
</script>

<style lang="scss">
@use './agentCard.global.scss';
</style>
