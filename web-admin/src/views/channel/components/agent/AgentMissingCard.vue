<template>
  <div class="agent-card">
    <div class="agent-card__head">
      <span class="agent-card__title">{{ card.data.count }} 个项目缺价格</span>
    </div>
    <div class="agent-card__meta">缺价格的项目差额算不了，欠款会少算</div>
    <el-table
      :data="card.data.items"
      size="small"
      :max-height="320"
      class="agent-card__table"
      @row-click="(row) => emit('open', row.opportunityId)"
    >
      <el-table-column label="项目" prop="opportunityName" min-width="140" show-overflow-tooltip />
      <el-table-column label="缺" min-width="90">
        <template #default="{ row }">{{
          [
            row.missingCost ? '成本价' : '',
            row.missingAgreed ? '约定价' : '',
            row.contractAbnormal ? '合同额为 0' : ''
          ]
            .filter(Boolean)
            .join('、')
        }}</template>
      </el-table-column>
      <el-table-column label="合同价" align="right" min-width="90">
        <template #default="{ row }">{{ formatMoneyExact(row.contractAmount) }}</template>
      </el-table-column>
    </el-table>
  </div>
</template>

<script setup lang="ts">
import type { AgentCard } from '@/api/channel/agent'
import { formatMoneyExact } from '../useChannelFormat'

defineOptions({ name: 'AgentMissingCard' })

defineProps<{ card: AgentCard }>()
const emit = defineEmits<{
  open: [opportunityId?: number]
}>()
</script>

<style scoped lang="scss">
@use './agentCard.scss';
</style>
