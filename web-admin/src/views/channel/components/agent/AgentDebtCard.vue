<template>
  <div class="agent-card">
    <div class="agent-card__head">
      <span class="agent-card__title">{{ card.data.summary.channelName || '电信' }}还欠我们</span>
      <b class="agent-debt__total ml-auto" :title="exact(card.data.summary.outstandingAmount)">{{
        formatWan(card.data.summary.outstandingAmount)
      }}</b>
    </div>
    <div
      v-if="!card.data.summary.channelName && card.data.byChannel?.length > 1"
      class="agent-debt__channels"
    >
      <div
        v-for="item in card.data.byChannel"
        :key="item.channelPartyId"
        class="agent-debt__channel"
      >
        <span class="agent-debt__name">{{ item.channelName }}</span>
        <span class="agent-debt__bar"
          ><i
            :style="{ width: share(item.outstandingAmount, card.data.summary.outstandingAmount) }"
          ></i
        ></span>
        <b :title="exact(item.outstandingAmount)">{{ formatWan(item.outstandingAmount) }}</b>
      </div>
    </div>
    <div class="agent-kv">
      <div
        ><span>开发成本差额</span
        ><b :title="exact(card.data.summary.costGapAmount)">{{
          formatWan(card.data.summary.costGapAmount)
        }}</b></div
      >
      <div
        ><span>实际收款差额</span
        ><b :title="exact(card.data.summary.collectionGapAmount)">{{
          formatWan(card.data.summary.collectionGapAmount)
        }}</b></div
      >
      <div
        ><span>电信已还</span
        ><b :title="exact(card.data.summary.repaidAmount)">{{
          formatWan(card.data.summary.repaidAmount)
        }}</b></div
      >
      <div
        ><span>合同总额</span
        ><b :title="exact(card.data.summary.contractAmount)">{{
          formatWan(card.data.summary.contractAmount)
        }}</b></div
      >
      <div
        ><span>已收</span
        ><b :title="exact(card.data.summary.receivedAmount)">{{
          formatWan(card.data.summary.receivedAmount)
        }}</b></div
      >
      <div
        ><span>未收</span
        ><b :title="exact(card.data.summary.unreceivedAmount)">{{
          formatWan(card.data.summary.unreceivedAmount)
        }}</b></div
      >
    </div>
    <div v-if="Number(card.data.summary.retainedBalance) !== 0" class="agent-card__meta mt-6px">
      留存利润（电信多给的，存在我们这，不抵扣）
      {{ formatWan(card.data.summary.retainedBalance) }}
    </div>
    <div v-if="Number(card.data.summary.collectionGapNegativeAmount) < 0" class="agent-card__meta">
      合同价高于约定价，单独列出未抵扣
      {{ formatWan(card.data.summary.collectionGapNegativeAmount) }}
    </div>
    <div v-if="card.data.summary.missingCount" class="agent-card__meta">
      {{ card.data.summary.missingCount }} 个项目缺成本价或约定价，未计入
    </div>
    <div
      v-for="item in card.data.collectionChannels || []"
      :key="'fee-' + item.collectionPartyId"
      class="agent-card__meta"
    >
      经{{ item.collectionPartyName }}回款 {{ item.projectCount }} 个项目，通道费
      {{ formatWan(item.feeAmount) }}（单独留存，不计欠款）
    </div>
  </div>
</template>

<script setup lang="ts">
import type { AgentCard } from '@/api/channel/agent'
import { formatWan } from '../useChannelFormat'
import { exact, share } from './useAgentCardFormat'

defineOptions({ name: 'AgentDebtCard' })

defineProps<{ card: AgentCard }>()
</script>

<style scoped lang="scss">
@use './agentCard.scss';
</style>
