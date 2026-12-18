<template>
  <el-table-column v-if="!isHidden('id')" label="编号" align="center" prop="id" width="80" />
  <el-table-column
    v-if="!isHidden('code')"
    label="商机编码"
    align="center"
    prop="code"
    width="150"
  />
  <el-table-column
    v-if="!isHidden('name')"
    label="商机名称"
    align="left"
    prop="name"
    min-width="160"
  />
  <el-table-column v-if="!isHidden('owner')" label="商机负责人" align="left" min-width="150">
    <template #default="scope">{{ userName(scope.row.ownerUserId) }}</template>
  </el-table-column>
  <el-table-column v-if="!isHidden('stage')" label="阶段" align="center" prop="stage" width="110">
    <template #default="scope">
      <dict-tag :type="DICT_TYPE.CHANNEL_OPPORTUNITY_STAGE" :value="scope.row.stage" />
    </template>
  </el-table-column>
  <el-table-column v-if="!isHidden('chain')" label="业务链路" align="center" width="170">
    <template #default="scope">
      <ChainStatusCell :status="chainMap[scope.row.id]" />
    </template>
  </el-table-column>
  <el-table-column v-if="hasDebtPermi && !isHidden('owed')" label="欠款" align="right" width="150">
    <template #default="scope">
      <el-button
        v-if="owedOf(scope.row.id) > 0"
        link
        type="danger"
        @click.stop="openDebt(scope.row)"
        >{{ formatWan(owedOf(scope.row.id)) }}</el-button
      >
      <span v-else class="opp-muted">—</span>
    </template>
  </el-table-column>
  <el-table-column
    v-if="hasDebtPermi && !isHidden('stuck')"
    label="卡了几天"
    align="center"
    width="150"
  >
    <template #default="scope">
      <span
        v-if="insightOf(scope.row.id)?.stuckDays"
        :class="stuckTone(insightOf(scope.row.id)?.stuckDays)"
      >
        {{ insightOf(scope.row.id)?.stuckDays }} 天
        <em class="opp-stuck-type">{{ stuckLabel(insightOf(scope.row.id)?.stuckType) }}</em>
      </span>
      <span v-else-if="insightOf(scope.row.id)?.devNeedRepo" class="opp-stuck-type">
        未挂仓库
      </span>
      <span v-else-if="insightOf(scope.row.id)?.devStaleDays" class="opp-stuck-type">
        开发停滞 {{ insightOf(scope.row.id)?.devStaleDays }} 天
      </span>
      <span v-else class="opp-muted">—</span>
    </template>
  </el-table-column>
  <el-table-column v-if="hasDebtPermi && !isHidden('risk')" label="风险" align="center" width="110">
    <template #default="scope">
      <el-tooltip
        v-if="insightOf(scope.row.id)?.riskLevel"
        :content="insightOf(scope.row.id)?.riskReason || ''"
        placement="top"
      >
        <el-tag size="small" :type="riskTagType(insightOf(scope.row.id)?.riskLevel)">
          {{ riskLabel(insightOf(scope.row.id)?.riskLevel) }}
        </el-tag>
      </el-tooltip>
      <span v-else class="opp-muted">—</span>
    </template>
  </el-table-column>
  <el-table-column v-if="!isHidden('clue')" label="线索" align="center" width="110">
    <template #default="scope">
      <el-badge
        v-if="clueCountOf(scope.row.id) > 0"
        :value="clueCountOf(scope.row.id)"
        type="warning"
      >
        <el-button link type="primary" @click.stop="openClues(scope.row)">查看</el-button>
      </el-badge>
      <span v-else class="opp-muted">—</span>
    </template>
  </el-table-column>
  <el-table-column
    v-if="!isHidden('primaryChannelParty')"
    label="主渠道主体"
    align="left"
    min-width="170"
  >
    <template #default="scope">{{ partyName(scope.row.primaryChannelPartyId) }}</template>
  </el-table-column>
  <el-table-column
    v-if="!isHidden('customerBudget')"
    label="客户预算"
    align="right"
    prop="customerBudget"
    :formatter="amountFormatter"
    sortable
    min-width="140"
  />
  <el-table-column
    v-if="!isHidden('awardedAmount')"
    label="中标金额"
    align="right"
    prop="awardedAmount"
    :formatter="amountFormatter"
    sortable
    min-width="140"
  />
  <el-table-column
    v-if="!isHidden('currency')"
    label="币种"
    align="center"
    prop="currency"
    width="110"
  />
  <el-table-column
    v-if="!isHidden('lastFollowUpTime')"
    label="最后跟进时间"
    align="center"
    prop="lastFollowUpTime"
    :formatter="dateFormatter"
    width="180"
  />
  <el-table-column
    v-if="!isHidden('nextFollowUpTime')"
    label="下次跟进时间"
    align="center"
    prop="nextFollowUpTime"
    :formatter="dateFormatter"
    width="180"
  />
  <el-table-column
    v-if="!isHidden('nextAction')"
    label="下一步动作"
    align="left"
    prop="nextAction"
    min-width="160"
  />
  <el-table-column
    v-if="!isHidden('expectedSignDate')"
    label="预计签约日期"
    align="center"
    prop="expectedSignDate"
    :formatter="dateFormatter2"
    width="120"
  />
  <el-table-column
    v-if="!isHidden('createTime')"
    label="创建时间"
    align="center"
    prop="createTime"
    :formatter="dateFormatter"
    sortable
    width="180"
  />
  <el-table-column label="操作" align="center" fixed="right" min-width="200">
    <template #default="scope">
      <el-button link type="primary" @click="openProjectDetail(scope.row.id)">详情</el-button>
      <el-button
        v-if="scope.row.stage === 'won' && scope.row.canWriteCommercial === true"
        link
        type="primary"
        @click="convertToProject(scope.row)"
        v-hasPermi="['channel:project:create']"
        >转项目</el-button
      >
      <el-button
        v-if="!['won', 'lost'].includes(scope.row.stage) && scope.row.canWriteCommercial === true"
        link
        type="primary"
        @click="openForm('update', scope.row.id)"
        v-hasPermi="['channel:opportunity:update']"
        >编辑</el-button
      >
      <el-dropdown
        v-if="scope.row.canWriteCommercial === true"
        trigger="click"
        v-hasPermi="[
          'channel:opportunity:change-stage',
          'channel:follow-up:create',
          'channel:opportunity:share',
          'channel:opportunity:relate',
          'channel:opportunity:delete'
        ]"
      >
        <el-button link type="primary"><Icon icon="ep:d-arrow-right" /> 更多</el-button>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item
              v-if="scope.row.stage !== 'won'"
              @click="stageFormRef.open(scope.row.id)"
              v-hasPermi="['channel:opportunity:change-stage']"
            >
              {{ scope.row.stage === 'lost' ? '重新打开' : '变更阶段' }}
            </el-dropdown-item>
            <el-dropdown-item
              @click="followUpFormRef.open('create', undefined, scope.row.id)"
              v-hasPermi="['channel:follow-up:create']"
            >
              记跟进
            </el-dropdown-item>
            <el-dropdown-item
              @click="shareRef.open(scope.row)"
              v-hasPermi="['channel:opportunity:share']"
            >
              共享
            </el-dropdown-item>
            <el-dropdown-item
              @click="partyLinkRef.open(scope.row)"
              v-hasPermi="['channel:opportunity:relate']"
            >
              关联参与方
            </el-dropdown-item>
            <el-dropdown-item
              v-if="scope.row.stage === 'new'"
              divided
              class="text-[var(--el-color-danger)]"
              @click="handleDelete(scope.row.id)"
              v-hasPermi="['channel:opportunity:delete']"
            >
              删除
            </el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </template>
  </el-table-column>
</template>

<script setup lang="ts">
import type {
  Opportunity,
  OpportunityChainStatus,
  OpportunityInsight
} from '@/api/channel/opportunity'
import {
  dateFormatter,
  dateFormatter2,
  amountFormatter,
  formatWan
} from '../components/useChannelFormat'
import { DICT_TYPE } from '@/utils/dict'
import ChainStatusCell from '../components/ChainStatusCell.vue'

/**
 * 商机列表数据列（从 opportunity/index.vue 机械抽取）：业务链路、欠款、卡了几天、风险、线索、金额、
 * 跟进时间等列原样保留。行内审批 / 打开动作通过 emit 抛回父组件，列显隐与状态数据经 props 传入。
 */
defineOptions({ name: 'OpportunityTableColumns' })

const props = defineProps<{
  isHidden: (key: string) => boolean
  hasDebtPermi: boolean
  chainMap: Record<number, OpportunityChainStatus>
  insightMap: Record<number, OpportunityInsight>
  userName: (id?: number) => string
  partyName: (id?: number) => string
  openDebt: (row: Opportunity) => void
  openClues: (row: Opportunity) => void
  convertToProject: (row: Opportunity) => void
  openForm: (type: 'create' | 'update', id?: number) => void
  handleDelete: (id: number) => void
  stageFormRef: any
  followUpFormRef: any
  shareRef: any
  partyLinkRef: any
}>()
const emit = defineEmits<{ detail: [id: number] }>()
const isHidden = (key: string) => props.isHidden(key)
const insightOf = (id?: number) => (id ? props.insightMap[id] : undefined)
const owedOf = (id?: number) => Number(insightOf(id)?.owedAmount ?? 0)
const clueCountOf = (id?: number) => Number(insightOf(id)?.pendingClues ?? 0)
const stuckLabel = (type?: string | null) =>
  type === 'unsigned_contract' ? '赢单未签' : type === 'signed_not_received' ? '签了没收完' : ''
const stuckTone = (days?: number | null) => {
  const value = Number(days ?? 0)
  return value >= 60 ? 'opp-danger' : value >= 30 ? 'opp-warning' : ''
}
const riskLabel = (level?: string | null) =>
  level === 'high' ? '高' : level === 'medium' ? '中' : level === 'low' ? '低' : ''
const riskTagType = (level?: string | null) =>
  level === 'high' ? 'danger' : level === 'medium' ? 'warning' : 'info'
const openProjectDetail = (id?: number) => emit('detail', id!)
void dateFormatter
void dateFormatter2
void amountFormatter
void DICT_TYPE
void ChainStatusCell
</script>
<style scoped>
/* 列片段：多根 fragment，scoped 会给每个元素加 data-v，规则生效 */
.opp-muted {
  color: var(--el-text-color-placeholder);
}

.opp-stuck-type {
  margin-left: 2px;
  font-style: normal;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
