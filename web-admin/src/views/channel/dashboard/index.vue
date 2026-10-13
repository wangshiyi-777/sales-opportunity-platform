<template>
  <div class="channel-dashboard" v-loading="loading">
    <div class="mb-12px flex items-center justify-between">
      <span class="text-16px font-600">经营看板</span>
      <el-button
        type="primary"
        :loading="aiLoading"
        v-hasPermi="['channel:assistant:query']"
        @click="loadSummary"
      >
        <Icon icon="ep:magic-stick" class="mr-5px" /> 生成经营摘要
      </el-button>
    </div>
    <el-alert
      v-if="aiSummary"
      :closable="false"
      type="success"
      :title="aiSummary"
      class="mb-12px"
    />
    <!-- 关键指标 -->
    <el-row :gutter="12">
      <el-col :xs="12" :sm="8" :md="4" v-for="card in cards" :key="card.label">
        <el-card shadow="hover" class="metric">
          <div class="metric__label">{{ card.label }}</div>
          <div class="metric__value" :style="{ color: card.color }">{{ card.value }}</div>
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="12" class="mt-12px">
      <!-- 风险提醒 -->
      <el-col :xs="24" :md="14">
        <el-card shadow="never">
          <template #header>
            <div class="flex items-center justify-between">
              <span>风险提醒</span>
              <span class="text-13px text-[var(--el-text-color-secondary)]">
                共 {{ risks.length }} 条
              </span>
            </div>
          </template>
          <div class="risk-chips">
            <el-tag
              v-for="item in riskChips"
              :key="item.kind"
              :type="activeKind === item.kind ? item.tagType : 'info'"
              :effect="activeKind === item.kind ? 'dark' : 'plain'"
              class="cursor-pointer"
              @click="activeKind = activeKind === item.kind ? '' : item.kind"
            >
              {{ item.label }} {{ item.count }}
            </el-tag>
          </div>
          <el-table
            :data="filteredRisks"
            :stripe="true"
            size="small"
            :max-height="360"
            class="mt-10px"
          >
            <template #empty>
              <el-empty :image-size="70" description="暂无风险" />
            </template>
            <el-table-column label="类型" width="120" align="center">
              <template #default="scope">
                <dict-tag :type="DICT_TYPE.CHANNEL_REMINDER_RULE_KIND" :value="scope.row.kind" />
              </template>
            </el-table-column>
            <el-table-column label="商机" min-width="160" show-overflow-tooltip>
              <template #default="scope">{{ scope.row.opportunityName || scope.row.title }}</template>
            </el-table-column>
            <el-table-column label="负责人" width="120" align="center">
              <template #default="scope">{{ userName(scope.row.ownerUserId) || '-' }}</template>
            </el-table-column>
            <el-table-column label="截止时间" width="160" align="center">
              <template #default="scope">{{ dateTimeFormatter(null, null, scope.row.dueTime) }}</template>
            </el-table-column>
            <el-table-column label="操作" width="90" align="center" fixed="right">
              <template #default="scope">
                <el-button link type="primary" @click="openOpportunity(scope.row)">查看</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-col>

      <!-- 按渠道汇总 -->
      <el-col :xs="24" :md="10">
        <el-card shadow="never">
          <template #header>按渠道汇总</template>
          <el-table :data="channels" :stripe="true" size="small" :max-height="430">
            <template #empty>
              <el-empty :image-size="70" description="暂无渠道数据" />
            </template>
            <el-table-column label="渠道" min-width="140" show-overflow-tooltip>
              <template #default="scope">{{ scope.row.channelName || '-' }}</template>
            </el-table-column>
            <el-table-column
              label="本方合同额"
              min-width="120"
              align="right"
              :formatter="amountFormatter"
              prop="ownContractAmount"
            />
            <el-table-column
              label="应收"
              min-width="110"
              align="right"
              :formatter="amountFormatter"
              prop="receivableAmount"
            />
            <el-table-column
              label="已收"
              min-width="110"
              align="right"
              :formatter="amountFormatter"
              prop="receivedAmount"
            />
            <el-table-column label="未收" min-width="110" align="right">
              <template #default="scope">
                {{ formatAmount(Math.max(0, (scope.row.receivableAmount || 0) - (scope.row.receivedAmount || 0))) }}
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-col>
    </el-row>

    <OpportunityDetailDrawer ref="detailRef" />
  </div>
</template>

<script setup lang="ts">
import { DICT_TYPE } from '@/utils/dict'
import { formatAmount, amountFormatter, dateTimeFormatter } from '../components/useChannelFormat'
import { DashboardApi, DashboardSummary, DashboardRisk } from '@/api/channel/dashboard'
import { AssistantApi } from '@/api/channel/assistant'
import { useChannelNames } from '../components/useChannelNames'
import OpportunityDetailDrawer from '../opportunity/OpportunityDetailDrawer.vue'

defineOptions({ name: 'ChannelDashboard' })

const { userName, loadUsers } = useChannelNames()

const loading = ref(true)
const summary = ref<DashboardSummary>()
const activeKind = ref('')

const RISK_META: { kind: string; label: string; tagType: 'primary' | 'warning' | 'danger' | 'success' | 'info' }[] = [
  { kind: 'stale_opportunity', label: '商机停滞', tagType: 'warning' },
  { kind: 'solution_feedback', label: '方案无反馈', tagType: 'warning' },
  { kind: 'quote_feedback', label: '报价无反馈', tagType: 'warning' },
  { kind: 'own_contract_unsigned', label: '本方合同未签', tagType: 'danger' },
  { kind: 'overdue_receivable', label: '逾期回款', tagType: 'danger' },
  { kind: 'unconfirmed_change', label: '变更未确认', tagType: 'primary' }
]

const cards = computed(() => [
  { label: '商机总数', value: summary.value?.opportunityCount ?? 0, color: '' },
  { label: '活跃商机', value: summary.value?.activeOpportunityCount ?? 0, color: 'var(--el-color-primary)' },
  { label: '本方合同额', value: formatAmount(summary.value?.ownContractAmount), color: '' },
  { label: '应收合计', value: formatAmount(summary.value?.receivableAmount), color: '' },
  { label: '已收合计', value: formatAmount(summary.value?.receivedAmount), color: 'var(--el-color-success)' },
  {
    label: '逾期金额',
    value: formatAmount(summary.value?.overdueAmount),
    color: (summary.value?.overdueAmount ?? 0) > 0 ? 'var(--el-color-danger)' : ''
  }
])

const risks = computed<DashboardRisk[]>(() => summary.value?.risks ?? [])
const channels = computed(() => summary.value?.channels ?? [])
const filteredRisks = computed(() =>
  activeKind.value ? risks.value.filter((item) => item.kind === activeKind.value) : risks.value
)
const riskChips = computed(() =>
  RISK_META.map((meta) => ({ ...meta, count: summary.value?.riskCounts?.[meta.kind] ?? 0 }))
)

const detailRef = ref()
const openOpportunity = (row: DashboardRisk) => {
  detailRef.value?.open({ id: row.opportunityId, name: row.opportunityName })
}

const getData = async () => {
  loading.value = true
  try {
    summary.value = await DashboardApi.getSummary()
  } finally {
    loading.value = false
  }
}

const aiLoading = ref(false)
const aiSummary = ref('')
const loadSummary = async () => {
  aiLoading.value = true
  try {
    const result = await AssistantApi.businessSummary()
    aiSummary.value = result.content
  } finally {
    aiLoading.value = false
  }
}

onMounted(() => {
  loadUsers()
  getData()
})
</script>

<style scoped>
.channel-dashboard {
  padding: 12px;
}

.metric__label {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.metric__value {
  margin-top: 8px;
  font-size: 22px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.risk-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
</style>
