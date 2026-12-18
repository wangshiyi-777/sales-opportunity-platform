<template>
  <div class="agent-card">
    <ChInsetGroup :title="`找到 ${card.data.length} 个商机`" icon="search">
      <ChInsetRow
        v-for="item in card.data"
        :key="item.id"
        :label="item.name"
        icon="folder"
        align="left"
        class="agent-card__linkrow"
        @click="emit('open', item.id)"
      >
        <dict-tag :type="DICT_TYPE.CHANNEL_OPPORTUNITY_STAGE" :value="item.stage" />
      </ChInsetRow>
    </ChInsetGroup>
  </div>
</template>

<script setup lang="ts">
import type { AgentCard } from '@/api/channel/agent'
import { DICT_TYPE } from '@/utils/dict'
import ChInsetGroup from '../ChInsetGroup.vue'
import ChInsetRow from '../ChInsetRow.vue'

defineOptions({ name: 'AgentOpportunitiesCard' })

defineProps<{ card: AgentCard }>()
const emit = defineEmits<{
  open: [opportunityId?: number]
}>()
</script>

<style scoped lang="scss">
@use './agentCard.scss';
</style>
