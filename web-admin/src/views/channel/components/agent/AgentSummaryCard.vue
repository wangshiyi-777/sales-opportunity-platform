<template>
  <div class="agent-card">
    <div class="agent-card__title mb-6px">经营汇总</div>
    <div class="agent-kv">
      <div
        ><span>渠道/客户合同</span
        ><b :title="exact(card.data.upstreamContractAmount)">{{
          formatWan(card.data.upstreamContractAmount)
        }}</b></div
      >
      <div
        ><span>本方合同</span
        ><b :title="exact(card.data.ownContractAmount)">{{
          formatWan(card.data.ownContractAmount)
        }}</b></div
      >
      <div
        ><span>已开票</span
        ><b :title="exact(card.data.invoicedAmount)">{{
          formatWan(card.data.invoicedAmount)
        }}</b></div
      >
      <div
        ><span>已收</span
        ><b :title="exact(card.data.receivedAmount)">{{
          formatWan(card.data.receivedAmount)
        }}</b></div
      >
      <div
        ><span>开票未收</span
        ><b :title="exact(card.data.invoicedUnreceivedAmount)">{{
          formatWan(card.data.invoicedUnreceivedAmount)
        }}</b></div
      >
      <div
        ><span>逾期未收</span
        ><b class="is-danger" :title="exact(card.data.overdueAmount)">{{
          formatWan(card.data.overdueAmount)
        }}</b></div
      >
    </div>
  </div>
</template>

<script setup lang="ts">
import type { AgentCard } from '@/api/channel/agent'
import { formatWan } from '../useChannelFormat'
import { exact } from './useAgentCardFormat'

defineOptions({ name: 'AgentSummaryCard' })

defineProps<{ card: AgentCard }>()
</script>

<style scoped lang="scss">
@use './agentCard.scss';
</style>
