<template>
  <div class="agent-card">
    <ChInsetGroup
      :title="card.data.title"
      icon="route"
      :hint="`共 ${card.data.count} 项 · ${card.data.amountLabel}合计`"
    >
      <template #actions>
        <el-tooltip :content="card.data.definition" placement="top">
          <ChIcon name="info" :size="13" class="agent-card__help" />
        </el-tooltip>
      </template>
      <div v-if="!card.data.rows?.length" class="agent-card__blank">这里暂时没有对得上的项目</div>
      <ChInsetRow
        v-for="row in card.data.rows || []"
        :key="row.opportunityId ?? row.name"
        :label="row.opportunityName || row.name || '未命名'"
        icon="folder"
        align="left"
        class="agent-card__linkrow"
        @click="emit('open', row.opportunityId)"
      >
        <span class="agent-card__cells">
          <span v-for="(label, key) in card.data.columns" :key="key" class="agent-card__cell">
            <em>{{ label }}</em>
            <b :class="{ 'is-num': isAmount(String(key)) }">{{ cell(String(key), row[key]) }}</b>
          </span>
        </span>
      </ChInsetRow>
      <div class="agent-card__foot">
        合计 <b :title="exact(card.data.totalAmount)">{{ formatWan(card.data.totalAmount) }}</b>
      </div>
    </ChInsetGroup>
  </div>
</template>

<script setup lang="ts">
import type { AgentCard } from '@/api/channel/agent'
import { formatWan } from '../useChannelFormat'
import ChInsetGroup from '../ChInsetGroup.vue'
import ChInsetRow from '../ChInsetRow.vue'
import ChIcon from '../ChIcon.vue'
import { exact, cell, isAmount } from './useAgentCardFormat'

defineOptions({ name: 'AgentPipelineCard' })

defineProps<{ card: AgentCard }>()
const emit = defineEmits<{
  open: [opportunityId?: number]
}>()
</script>

<style scoped lang="scss">
@use './agentCard.scss';
</style>
