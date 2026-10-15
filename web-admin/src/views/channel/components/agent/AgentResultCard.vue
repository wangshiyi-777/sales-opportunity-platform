<template>
  <!-- 链路查询结果 -->
  <div v-if="card.type === 'pipeline'" class="agent-card">
    <div class="agent-card__head">
      <span class="agent-card__title">{{ card.data.title }}</span>
      <el-tooltip :content="card.data.definition" placement="top">
        <Icon icon="ep:question-filled" class="agent-card__help" />
      </el-tooltip>
    </div>
    <div class="agent-card__meta">
      共 {{ card.data.count }} 项 · {{ card.data.amountLabel }}合计
      <b>{{ formatAmount(card.data.totalAmount, '') }}</b>
    </div>
    <el-table
      v-if="card.data.rows?.length"
      :data="card.data.rows"
      size="small"
      :max-height="320"
      class="agent-card__table"
      @row-click="(row) => emit('open', row.opportunityId)"
    >
      <el-table-column
        v-for="(label, key) in card.data.columns"
        :key="key"
        :label="label"
        :prop="String(key)"
        :align="isAmount(String(key)) ? 'right' : 'left'"
        :min-width="String(key) === 'opportunityName' ? 140 : 100"
        show-overflow-tooltip
      >
        <template #default="scope">{{ cell(String(key), scope.row[key]) }}</template>
      </el-table-column>
    </el-table>
  </div>

  <!-- 商机列表 -->
  <div v-else-if="card.type === 'opportunities'" class="agent-card">
    <div class="agent-card__title mb-6px">找到 {{ card.data.length }} 个商机</div>
    <div
      v-for="item in card.data"
      :key="item.id"
      class="agent-card__row"
      @click="emit('open', item.id)"
    >
      <span class="agent-card__name">{{ item.name }}</span>
      <dict-tag :type="DICT_TYPE.CHANNEL_OPPORTUNITY_STAGE" :value="item.stage" />
    </div>
  </div>

  <!-- 商机详情 -->
  <div
    v-else-if="card.type === 'opportunity'"
    class="agent-card agent-card--link"
    @click="emit('open', card.data.opportunity?.id)"
  >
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
        ><b>{{ formatAmount(card.data.amounts?.ownContractAmount, '') }}</b></div
      >
      <div
        ><span>已开票</span><b>{{ formatAmount(card.data.amounts?.invoicedAmount, '') }}</b></div
      >
      <div
        ><span>已收</span><b>{{ formatAmount(card.data.amounts?.receivedAmount, '') }}</b></div
      >
      <div
        ><span>开票未收</span
        ><b>{{ formatAmount(card.data.amounts?.invoicedUnreceivedAmount, '') }}</b></div
      >
    </div>
    <div v-if="card.data.opportunity?.nextAction" class="agent-card__meta mt-6px">
      下一步：{{ card.data.opportunity.nextAction }}
    </div>
  </div>

  <!-- 经营汇总 -->
  <div v-else-if="card.type === 'summary'" class="agent-card">
    <div class="agent-card__title mb-6px">经营汇总</div>
    <div class="agent-kv">
      <div
        ><span>渠道/客户合同</span
        ><b>{{ formatAmount(card.data.upstreamContractAmount, '') }}</b></div
      >
      <div
        ><span>本方合同</span><b>{{ formatAmount(card.data.ownContractAmount, '') }}</b></div
      >
      <div
        ><span>已开票</span><b>{{ formatAmount(card.data.invoicedAmount, '') }}</b></div
      >
      <div
        ><span>已收</span><b>{{ formatAmount(card.data.receivedAmount, '') }}</b></div
      >
      <div
        ><span>开票未收</span><b>{{ formatAmount(card.data.invoicedUnreceivedAmount, '') }}</b></div
      >
      <div
        ><span>逾期未收</span
        ><b class="text-[var(--el-color-danger)]">{{
          formatAmount(card.data.overdueAmount, '')
        }}</b></div
      >
    </div>
  </div>

  <!-- 电信欠款 -->
  <div v-else-if="card.type === 'debt'" class="agent-card">
    <div class="agent-card__head">
      <span class="agent-card__title">{{ card.data.summary.channelName || '渠道' }}还欠</span>
      <b class="agent-debt__total ml-auto">{{
        formatAmount(card.data.summary.outstandingAmount, '')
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
        <span>{{ item.channelName }}</span>
        <b>{{ formatAmount(item.outstandingAmount, '') }}</b>
      </div>
    </div>
    <div class="agent-kv">
      <div
        ><span>开发成本差额</span
        ><b>{{ formatAmount(card.data.summary.costGapAmount, '') }}</b></div
      >
      <div
        ><span>实际收款差额</span
        ><b>{{ formatAmount(card.data.summary.collectionGapAmount, '') }}</b></div
      >
      <div
        ><span>电信已还</span><b>{{ formatAmount(card.data.summary.repaidAmount, '') }}</b></div
      >
      <div
        ><span>合同总额</span><b>{{ formatAmount(card.data.summary.contractAmount, '') }}</b></div
      >
      <div
        ><span>已收</span><b>{{ formatAmount(card.data.summary.receivedAmount, '') }}</b></div
      >
      <div
        ><span>未收</span><b>{{ formatAmount(card.data.summary.unreceivedAmount, '') }}</b></div
      >
    </div>
    <div v-if="Number(card.data.summary.retainedBalance) !== 0" class="agent-card__meta mt-6px">
      留存利润（电信多给的，存在我们这，不抵扣）
      {{ formatAmount(card.data.summary.retainedBalance, '') }}
    </div>
    <div v-if="Number(card.data.summary.collectionGapNegativeAmount) < 0" class="agent-card__meta">
      合同价高于约定价，单独列出未抵扣
      {{ formatAmount(card.data.summary.collectionGapNegativeAmount, '') }}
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
      {{ formatAmount(item.feeAmount, '') }}（单独留存，不计欠款）
    </div>
  </div>

  <!-- 缺价格的项目 -->
  <div v-else-if="card.type === 'missing'" class="agent-card">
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
        <template #default="{ row }">{{ formatAmount(row.contractAmount, '') }}</template>
      </el-table-column>
    </el-table>
  </div>

  <!-- 写操作执行结果 -->
  <div v-else-if="card.type === 'result'" class="agent-card agent-card--done">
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
import { DICT_TYPE, getDictLabel } from '@/utils/dict'
import type { AgentCard } from '@/api/channel/agent'
import { formatAmount } from '../useChannelFormat'

defineOptions({ name: 'ChannelAgentResultCard' })

defineProps<{ card: AgentCard }>()
const emit = defineEmits<{
  open: [opportunityId?: number]
}>()

const isAmount = (key: string) => /Amount$|Budget$/.test(key)
const formatTime = (value: number) => {
  const date = new Date(value)
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}
const cell = (key: string, value: any) => {
  if (value === null || value === undefined || value === '') return '-'
  if (isAmount(key)) return formatAmount(value, '')
  if (key === 'stage') return getDictLabel(DICT_TYPE.CHANNEL_OPPORTUNITY_STAGE, value)
  if (key === 'status') return getDictLabel(DICT_TYPE.CHANNEL_CONTRACT_STATUS, value)
  if (/Time$/.test(key) && typeof value === 'number') return formatTime(value)
  return value
}
</script>

<style scoped>
.agent-card {
  padding: 10px 12px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: var(--el-bg-color);
}

.agent-card--done {
  display: flex;
  align-items: center;
  gap: 6px;
  border-color: var(--el-color-success-light-5);
}

.agent-card__ok {
  flex-shrink: 0;
  color: var(--el-color-success);
}

.agent-card__result {
  flex: 1;
  font-size: 13px;
}

.agent-card--link {
  cursor: pointer;
}

.agent-card__head {
  display: flex;
  align-items: center;
  gap: 6px;
}

.agent-card__title {
  font-weight: 600;
}

.agent-card__help {
  color: var(--el-text-color-secondary);
  cursor: help;
}

.agent-card__meta {
  margin: 4px 0 6px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.agent-card__meta b {
  color: var(--el-text-color-primary);
  font-variant-numeric: tabular-nums;
}

.agent-card__table :deep(.el-table__row) {
  cursor: pointer;
}

.agent-card__row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 6px 0;
  border-top: 1px solid var(--el-border-color-extra-light);
  cursor: pointer;
}

.agent-card__name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.agent-kv {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 6px 12px;
  margin-top: 6px;
}

.agent-kv span {
  display: block;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.agent-debt__channels {
  margin-top: 6px;
  padding: 4px 0;
  border-top: 1px solid var(--el-border-color-extra-light);
  border-bottom: 1px solid var(--el-border-color-extra-light);
}

.agent-debt__channel {
  display: flex;
  justify-content: space-between;
  padding: 2px 0;
  font-size: 13px;
}

.agent-debt__channel b {
  font-variant-numeric: tabular-nums;
}

.agent-debt__total {
  font-size: 18px;
  color: var(--el-color-danger);
  font-variant-numeric: tabular-nums;
}

.agent-kv b {
  font-variant-numeric: tabular-nums;
}
</style>
