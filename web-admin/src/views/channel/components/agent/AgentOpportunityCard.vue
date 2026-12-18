<template>
  <div class="agent-card agent-card--link" @click="emit('open', card.data.opportunity?.id)">
    <div class="agent-card__head">
      <span class="agent-card__title">{{ card.data.opportunity?.name }}</span>
      <dict-tag
        :type="DICT_TYPE.CHANNEL_OPPORTUNITY_STAGE"
        :value="card.data.opportunity?.stage"
        class="ml-auto"
      />
    </div>
    <div class="agent-kv">
      <div
        ><span>本方合同</span
        ><b :title="exact(card.data.amounts?.ownContractAmount)">{{
          formatWan(card.data.amounts?.ownContractAmount)
        }}</b></div
      >
      <div
        ><span>已开票</span
        ><b :title="exact(card.data.amounts?.invoicedAmount)">{{
          formatWan(card.data.amounts?.invoicedAmount)
        }}</b></div
      >
      <div
        ><span>已收</span
        ><b :title="exact(card.data.amounts?.receivedAmount)">{{
          formatWan(card.data.amounts?.receivedAmount)
        }}</b></div
      >
      <div
        ><span>开票未收</span
        ><b :title="exact(card.data.amounts?.invoicedUnreceivedAmount)">{{
          formatWan(card.data.amounts?.invoicedUnreceivedAmount)
        }}</b></div
      >
    </div>
    <div v-if="card.data.opportunity?.nextAction" class="agent-card__meta mt-6px">
      下一步：{{ card.data.opportunity.nextAction }}
    </div>
  </div>
</template>

<script setup lang="ts">
import type { AgentCard } from '@/api/channel/agent'
import { DICT_TYPE } from '@/utils/dict'
import { formatWan } from '../useChannelFormat'
import { exact } from './useAgentCardFormat'

defineOptions({ name: 'AgentOpportunityCard' })

defineProps<{ card: AgentCard }>()
const emit = defineEmits<{
  open: [opportunityId?: number]
}>()
</script>

<style scoped lang="scss">
@use './agentCard.scss';
</style>
