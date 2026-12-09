<template>
  <!-- 链路查询结果 -->
  <div v-if="card.type === 'pipeline'" class="agent-card">
    <ChInsetGroup :title="card.data.title" icon="route" :hint="`共 ${card.data.count} 项 · ${card.data.amountLabel}合计`">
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

  <!-- 商机列表 -->
  <div v-else-if="card.type === 'opportunities'" class="agent-card">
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

  <!-- 经营汇总 -->
  <div v-else-if="card.type === 'summary'" class="agent-card">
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

  <!-- 电信欠款 -->
  <div v-else-if="card.type === 'debt'" class="agent-card">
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
import { formatAmount, formatWan } from '../useChannelFormat'
import ChInsetGroup from '../ChInsetGroup.vue'
import ChInsetRow from '../ChInsetRow.vue'
import ChIcon from '../ChIcon.vue'

defineOptions({ name: 'ChannelAgentResultCard' })

defineProps<{ card: AgentCard }>()
const emit = defineEmits<{
  open: [opportunityId?: number]
}>()

/** 悬停看精确金额 */
const exact = (value: any) => formatAmount(value, '元')
const share = (part: any, whole: any) => {
  const w = Number(whole)
  return w > 0 ? `${Math.max(2, Math.min(100, (Number(part) / w) * 100)).toFixed(1)}%` : '0%'
}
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
  padding: 12px 14px;
  font-variant-numeric: tabular-nums;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 10px;
}

/* 八期 B-02：已换成 ChInsetGroup 的卡片不再需要外层白框，交给分组盒自己出线 */
html[data-ui-edition='apple'] .agent-card:has(> .ch-inset) {
  padding: 0;
  background: transparent;
  border: 0;
}

.agent-card__blank {
  padding: 14px 0;
  font-size: 12.5px;
  color: var(--el-text-color-placeholder);
  text-align: center;
}

.agent-card__linkrow {
  cursor: pointer;
}

.agent-card__linkrow:hover {
  background: var(--el-fill-color-lighter);
}

.agent-card__cells {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  justify-content: flex-end;
}

.agent-card__cell {
  display: inline-flex;
  gap: 4px;
  align-items: baseline;
  font-size: 11.5px;
}

.agent-card__cell em {
  font-style: normal;
  color: var(--el-text-color-placeholder);
}

.agent-card__cell b {
  font-weight: 500;
  color: var(--el-text-color-primary);
}

.agent-card__cell b.is-num,
.agent-card__foot b {
  font-family: ui-monospace, 'SFMono-Regular', monospace;
  font-variant-numeric: tabular-nums;
}

.agent-card__foot {
  padding-top: 7px;
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  text-align: right;
  border-top: 0.5px solid var(--el-border-color-lighter);
}

.agent-card--done {
  display: flex;
  gap: 8px;
  align-items: center;
  padding: 10px 12px;
  background: var(--el-color-success-light-9);
  border-color: transparent;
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

.agent-card--link:hover {
  border-color: var(--el-color-primary-light-5);
}

.agent-card__head {
  display: flex;
  gap: 6px;
  align-items: baseline;
}

.agent-card__title {
  font-size: 13px;
  font-weight: 600;
}

.agent-card__help {
  color: var(--el-text-color-secondary);
  cursor: help;
}

.agent-card__meta {
  margin: 6px 0 0;
  font-size: 12px;
  line-height: 1.6;
  color: var(--el-text-color-secondary);
}

.agent-card__meta b {
  color: var(--el-text-color-primary);
}

.agent-card__table {
  margin-top: 8px;
}

.agent-card__table :deep(.el-table__row) {
  cursor: pointer;
}

.agent-card__row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 7px 0;
  font-size: 13px;
  cursor: pointer;
  border-top: 1px solid var(--el-border-color-extra-light);
}

.agent-card__row:hover .agent-card__name {
  color: var(--el-color-primary);
}

.agent-card__name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.agent-kv {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px 12px;
  margin-top: 10px;
}

.agent-kv span {
  display: block;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.agent-kv b {
  font-size: 14px;
  font-weight: 600;
}

.agent-kv .is-danger {
  color: var(--el-color-danger);
}

.agent-debt__total {
  font-size: 20px;
  font-weight: 600;
  color: #b42318;
}

.agent-debt__channels {
  margin-top: 10px;
}

.agent-debt__channel {
  display: grid;
  grid-template-columns: 76px minmax(0, 1fr) 72px;
  gap: 10px;
  align-items: center;
  padding: 3px 0;
  font-size: 13px;
}

.agent-debt__name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.agent-debt__bar {
  display: block;
  height: 6px;
  overflow: hidden;
  background: var(--el-fill-color-light);
  border-radius: 3px;
}

.agent-debt__bar i {
  display: block;
  height: 100%;
  background: #d97066;
  border-radius: 3px;
}

.agent-debt__channel b {
  font-weight: 500;
  text-align: right;
}

@media (width <= 400px) {
  .agent-kv {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
