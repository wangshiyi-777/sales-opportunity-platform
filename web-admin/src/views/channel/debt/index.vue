<template>
  <div class="debt" v-loading="loading">
    <!-- 渠道切换：每个渠道显示还欠 -->
    <div class="debt-channels">
      <div
        class="debt-channel"
        :class="{ 'is-active': channel === undefined }"
        @click="selectChannel(undefined)"
      >
        <span>全部渠道</span>
        <b>{{ formatAmount(total?.outstandingAmount, '') }}</b>
      </div>
      <div
        v-for="item in channels"
        :key="item.channelPartyId ?? 0"
        class="debt-channel"
        :class="{ 'is-active': channel === item.channelPartyId }"
        @click="selectChannel(item.channelPartyId ?? 0)"
      >
        <span>{{ item.channelName }}</span>
        <b>{{ formatAmount(item.outstandingAmount, '') }}</b>
        <em>{{ item.projectCount }} 个项目</em>
      </div>
      <el-button
        class="ml-auto"
        type="primary"
        plain
        v-hasPermi="['channel:debt:query']"
        @click="statementRef.open(channel, channel === undefined ? '' : channelLabel)"
      >
        <Icon icon="ep:document" class="mr-4px" /> 对账单
      </el-button>
    </div>

    <!-- 汇总 -->
    <div class="debt-summary">
      <div class="debt-main">
        <div class="debt-main__label">{{ channelLabel }}还欠我们</div>
        <div class="debt-main__value">{{ formatAmount(summary?.outstandingAmount, '') }}</div>
        <div class="debt-main__hint">
          欠款合计 {{ formatAmount(summary?.owedAmount, '') }} − 已还
          {{ formatAmount(summary?.repaidAmount, '') }}
        </div>
      </div>
      <div class="debt-cell">
        <div class="debt-cell__label">开发成本差额</div>
        <div class="debt-cell__value">{{ formatAmount(summary?.costGapAmount, '') }}</div>
        <div class="debt-cell__hint">成本价 − 约定价 · {{ summary?.costGapCount ?? 0 }} 个项目</div>
      </div>
      <div class="debt-cell">
        <div class="debt-cell__label">实际收款差额</div>
        <div class="debt-cell__value">{{ formatAmount(summary?.collectionGapAmount, '') }}</div>
        <div class="debt-cell__hint"
          >约定价 − 合同价 − 签约扣的通道费 · {{ summary?.collectionGapCount ?? 0 }} 个项目</div
        >
      </div>
      <div class="debt-cell">
        <div class="debt-cell__label">电信已还</div>
        <div class="debt-cell__value">{{ formatAmount(summary?.repaidAmount, '') }}</div>
        <div class="debt-cell__hint">{{ visibleRepayments.length }} 笔，冲减该渠道总额</div>
      </div>
    </div>

    <div class="debt-totals">
      <span>
        已签合同总额 <b>{{ formatAmount(summary?.contractAmount, '') }}</b>
      </span>
      <span>
        已收 <b>{{ formatAmount(summary?.receivedAmount, '') }}</b>
      </span>
      <span>
        未收 <b>{{ formatAmount(summary?.unreceivedAmount, '') }}</b>
      </span>
      <span v-if="Number(summary?.feeAmount) > 0" class="debt-totals__fee">
        通道费（季总等扣，不计欠款）<b>{{ formatAmount(summary?.feeAmount, '') }}</b>
      </span>
      <span v-if="Number(summary?.retainedBalance) !== 0" class="debt-totals__neg">
        留存利润（电信多给的，存在我们这，不抵扣）<b>{{
          formatAmount(summary?.retainedBalance, '')
        }}</b>
      </span>
      <span v-if="Number(summary?.collectionGapNegativeAmount) < 0" class="debt-totals__neg">
        合同价高于约定价（单独列出，未抵扣）{{
          formatAmount(summary?.collectionGapNegativeAmount, '')
        }}
      </span>
    </div>

    <div v-if="summary?.missingCount" class="debt-missing">
      <Icon icon="ep:warning-filled" class="debt-missing__icon" />
      <span>
        {{ summary.missingCount }} 个项目缺价格<template
          v-if="Number(summary.missingContractAmount) > 0"
          >（涉及合同额 {{ formatAmount(summary.missingContractAmount, '') }}）</template
        >，欠款可能少算
      </span>
      <el-button
        size="small"
        type="warning"
        class="ml-auto"
        v-hasPermi="['channel:opportunity:update']"
        @click="missingRef.open(channel)"
      >
        去补
      </el-button>
    </div>

    <el-row :gutter="12" class="mt-12px">
      <!-- 按项目 -->
      <el-col :xs="24" :lg="16">
        <el-card shadow="never">
          <template #header>
            <div class="flex items-center justify-between">
              <span
                >按项目（已赢单或已签本方合同{{
                  channel === undefined ? '' : '，' + channelLabel
                }}）</span
              >
              <el-radio-group v-model="filter" size="small">
                <el-radio-button value="all">全部</el-radio-button>
                <el-radio-button value="gap">有差额</el-radio-button>
                <el-radio-button value="missing">缺价格</el-radio-button>
                <el-radio-button value="noEvidence">无凭证</el-radio-button>
              </el-radio-group>
            </div>
          </template>
          <el-table :data="filteredProjects" :max-height="560" size="small" @row-click="openDetail">
            <template #empty>
              <el-empty description="还没有已赢单或已签合同的项目" :image-size="60" />
            </template>
            <el-table-column
              label="项目"
              prop="opportunityName"
              min-width="160"
              show-overflow-tooltip
            />
            <el-table-column
              v-if="channel === undefined"
              label="渠道"
              min-width="100"
              show-overflow-tooltip
            >
              <template #default="{ row }">{{ row.channelName || '未指定' }}</template>
            </el-table-column>
            <el-table-column label="回款" min-width="96">
              <template #default="{ row }">
                <el-tooltip
                  v-if="row.collectionPartyName"
                  :content="
                    '经' +
                    row.collectionPartyName +
                    '回款' +
                    (row.settlementMethod ? '，' + settlementLabel(row.settlementMethod) : '')
                  "
                >
                  <el-tag size="small" type="warning">{{ row.collectionPartyName }}</el-tag>
                </el-tooltip>
                <span v-else class="text-muted">{{
                  settlementLabel(row.settlementMethod) || '直接'
                }}</span>
              </template>
            </el-table-column>
            <el-table-column label="成本价" align="right" min-width="110">
              <template #default="{ row }">
                <span>{{ formatAmount(row.costPrice, '') }}</span>
                <el-tooltip v-if="row.costPriceSource === 'quote'" content="来自确认报价的我方成本">
                  <Icon icon="ep:document" class="ml-2px source-icon" />
                </el-tooltip>
              </template>
            </el-table-column>
            <el-table-column label="约定价" align="right" min-width="110">
              <template #default="{ row }">
                <span>{{ formatAmount(row.agreedPrice, '') }}</span>
                <el-tooltip
                  v-if="row.agreedPriceSource === 'quote'"
                  content="来自确认报价的给渠道结算价"
                >
                  <Icon icon="ep:document" class="ml-2px source-icon" />
                </el-tooltip>
              </template>
            </el-table-column>
            <el-table-column label="约定价凭证" min-width="96">
              <template #default="{ row }">
                <el-tag
                  v-if="row.agreedEvidenceType"
                  size="small"
                  type="success"
                  effect="plain"
                  class="cursor-pointer"
                  @click.stop="evidenceRef.open(row.opportunityId, row.opportunityName)"
                  >{{ evidenceLabel(row.agreedEvidenceType) }}
                  {{ (row.agreedEvidenceDate || '').slice(5) }}</el-tag
                >
                <el-button
                  v-else-if="row.agreedPrice != null"
                  link
                  type="warning"
                  size="small"
                  @click.stop="evidenceRef.open(row.opportunityId, row.opportunityName)"
                  >无凭证</el-button
                >
              </template>
            </el-table-column>
            <el-table-column label="合同价" align="right" min-width="110">
              <template #default="{ row }">{{ formatAmount(row.contractAmount, '') }}</template>
            </el-table-column>
            <el-table-column label="开发成本差额" align="right" min-width="120">
              <template #default="{ row }">
                <span :class="gapClass(row.costGap)">{{ formatAmount(row.costGap, '') }}</span>
              </template>
            </el-table-column>
            <el-table-column label="实际收款差额" align="right" min-width="120">
              <template #default="{ row }">
                <span :class="gapClass(row.collectionGap)">{{
                  formatAmount(row.collectionGap, '')
                }}</span>
              </template>
            </el-table-column>
            <el-table-column label="已收" align="right" min-width="100">
              <template #default="{ row }">{{ formatAmount(row.receivedAmount, '') }}</template>
            </el-table-column>
            <el-table-column label="通道费" align="right" min-width="96">
              <template #default="{ row }">
                <span v-if="projectFee(row) > 0" class="fee-amount">{{
                  formatAmount(projectFee(row), '')
                }}</span>
              </template>
            </el-table-column>
            <el-table-column label="" width="150" align="center" fixed="right">
              <template #default="{ row }">
                <el-tooltip v-if="row.missing" :content="'缺：' + row.missing">
                  <Icon icon="ep:warning-filled" class="missing-icon mr-4px" />
                </el-tooltip>
                <el-button
                  link
                  type="primary"
                  v-hasPermi="['channel:opportunity:update']"
                  @click.stop="priceRef.open(row.opportunityId)"
                >
                  价格/结算
                </el-button>
                <el-button
                  v-if="row.collectionPartyId"
                  link
                  type="primary"
                  v-hasPermi="['channel:debt:create']"
                  @click.stop="feeRef.open(row.opportunityId, { agreedPrice: row.agreedPrice })"
                >
                  通道费
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-col>

      <!-- 还款 -->
      <el-col :xs="24" :lg="8">
        <el-card shadow="never">
          <template #header>
            <div class="flex items-center justify-between">
              <el-radio-group v-model="side" size="small">
                <el-radio-button value="repay">电信还款</el-radio-button>
                <el-radio-button value="fee">回款通道</el-radio-button>
                <el-radio-button value="retained">留存利润</el-radio-button>
              </el-radio-group>
              <el-button
                v-if="side === 'repay'"
                size="small"
                type="primary"
                v-hasPermi="['channel:debt:create']"
                @click="openRepay"
              >
                <Icon icon="ep:plus" class="mr-4px" /> 登记还款
              </el-button>
            </div>
          </template>
          <RetainedPanel
            v-if="side === 'retained'"
            :channel-party-id="channel"
            @changed="getData"
          />
          <template v-else-if="side === 'fee'">
            <div class="fee-intro">
              经季总等回款时被扣的钱，单独留存，不算任何人欠我们的。在左侧项目上点「通道费」登记。
            </div>
            <el-empty
              v-if="!collectionChannels.length"
              description="还没有经回款通道的项目"
              :image-size="60"
            />
            <div
              v-for="item in collectionChannels"
              :key="item.collectionPartyId"
              class="fee-channel"
            >
              <div class="fee-channel__head">
                <b>{{ item.collectionPartyName }}</b>
                <span>{{ item.projectCount }} 个项目</span>
              </div>
              <div class="fee-channel__row">
                <span>通道费合计</span><b>{{ formatAmount(item.feeAmount, '') }}</b>
              </div>
              <div class="fee-channel__row">
                <span>签约时扣 / 回款时扣</span>
                <span
                  >{{ formatAmount(item.contractFeeAmount, '') }} /
                  {{ formatAmount(item.receiptFeeAmount, '') }}</span
                >
              </div>
              <div class="fee-channel__row">
                <span>合同额 / 已收</span>
                <span
                  >{{ formatAmount(item.contractAmount, '') }} /
                  {{ formatAmount(item.receivedAmount, '') }}</span
                >
              </div>
              <div v-if="item.years.length" class="fee-channel__years">
                <span v-for="y in item.years" :key="y.year"
                  >{{ y.year }} 年 {{ formatAmount(y.amount, '') }}</span
                >
              </div>
            </div>
            <div v-for="item in fees" :key="item.id" class="repay">
              <div class="repay__main">
                <b class="repay__amount">{{ formatAmount(item.amount, '') }}</b>
                <span class="repay__date">{{ item.occurredDate }}</span>
                <el-tag size="small" type="warning">{{
                  item.deductMode === 'contract' ? '签约时扣' : '回款时扣'
                }}</el-tag>
                <span v-if="item.rate" class="repay__date"
                  >{{ +(item.rate * 100).toFixed(2) }} 个点</span
                >
              </div>
              <div class="repay__remark">
                {{ item.opportunityName }} · {{ item.collectionPartyName }}
                <template v-if="item.source">· {{ item.source }}</template>
              </div>
              <el-button
                link
                type="danger"
                size="small"
                class="repay__del"
                v-hasPermi="['channel:debt:delete']"
                @click="removeFee(item)"
              >
                删除
              </el-button>
            </div>
          </template>
          <template v-else>
            <el-empty
              v-if="!visibleRepayments.length"
              description="还没有还款记录"
              :image-size="60"
            />
            <div v-for="item in visibleRepayments" :key="item.id" class="repay">
              <div class="repay__main">
                <b class="repay__amount">{{ formatAmount(item.amount, '') }}</b>
                <span class="repay__date">{{ item.repaidDate }}</span>
                <el-tag size="small" type="info">{{
                  item.channelPartyName || '未指定渠道'
                }}</el-tag>
              </div>
              <div v-if="item.remark" class="repay__remark">{{ item.remark }}</div>
              <el-button
                link
                type="danger"
                size="small"
                class="repay__del"
                v-hasPermi="['channel:debt:delete']"
                @click="removeRepay(item)"
              >
                删除
              </el-button>
            </div>
          </template>
        </el-card>
      </el-col>
    </el-row>

    <Dialog v-model="repayVisible" title="登记电信还款" width="420px">
      <el-form :model="repayForm" label-width="80px">
        <el-form-item label="渠道">
          <el-select
            v-model="repayForm.channelPartyId"
            placeholder="不选则只计入总额"
            clearable
            class="!w-full"
          >
            <el-option
              v-for="item in channels.filter((c) => c.channelPartyId)"
              :key="item.channelPartyId!"
              :label="item.channelName!"
              :value="item.channelPartyId!"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="金额" required>
          <el-input v-model="repayForm.amount" placeholder="还款金额">
            <template #append>元</template>
          </el-input>
        </el-form-item>
        <el-form-item label="日期" required>
          <el-date-picker
            v-model="repayForm.repaidDate"
            type="date"
            value-format="YYYY-MM-DD"
            class="!w-full"
          />
        </el-form-item>
        <el-form-item label="说明">
          <el-input v-model="repayForm.remark" placeholder="如：补 XX 项目差额" maxlength="500" />
        </el-form-item>
        <div class="price-hint">还款冲减该渠道的欠款总额，不分摊到具体项目。</div>
      </el-form>
      <template #footer>
        <el-button @click="repayVisible = false">取消</el-button>
        <el-button type="primary" :loading="repaySaving" @click="submitRepay">登记</el-button>
      </template>
    </Dialog>

    <PriceDialog ref="priceRef" @success="getData" />
    <FeeDialog ref="feeRef" @success="getData" />
    <MissingPriceDrawer ref="missingRef" @success="getData" />
    <EvidenceDialog ref="evidenceRef" @success="getData" />
    <StatementDrawer ref="statementRef" />
    <OpportunityDetailDrawer ref="detailRef" @changed="getData" />
  </div>
</template>

<script setup lang="ts">
import { CHANNEL_DATA_CHANGED } from '../components/agent/useAgentContext'
import { formatAmount } from '../components/useChannelFormat'
import {
  CollectionChannel,
  CollectionFee,
  DebtApi,
  DebtProject,
  DebtRepayment,
  DebtSummary,
  settlementLabel
} from '@/api/channel/debt'
import PriceDialog from './PriceDialog.vue'
import FeeDialog from './FeeDialog.vue'
import RetainedPanel from './RetainedPanel.vue'
import EvidenceDialog from './EvidenceDialog.vue'
import StatementDrawer from './StatementDrawer.vue'
import { evidenceLabel } from '@/api/channel/evidence'
import MissingPriceDrawer from './MissingPriceDrawer.vue'
import OpportunityDetailDrawer from '../opportunity/OpportunityDetailDrawer.vue'

/** 电信欠款：开发成本差额、实际收款差额分开看，减去电信已还 */
defineOptions({ name: 'ChannelDebt' })

const message = useMessage()
const loading = ref(true)
const summary = ref<DebtSummary>()
const total = ref<DebtSummary>()
const channels = ref<DebtSummary[]>([])
/** undefined 为全部渠道；0 为未指定渠道 */
const channel = ref<number>()
const channelLabel = computed(() =>
  channel.value === undefined
    ? '各渠道'
    : channels.value.find((item) => (item.channelPartyId ?? 0) === channel.value)?.channelName ||
      '该渠道'
)
const visibleRepayments = computed(() =>
  channel.value === undefined
    ? repayments.value
    : repayments.value.filter((item) => (item.channelPartyId ?? 0) === channel.value)
)
const selectChannel = (value?: number) => {
  channel.value = value
  getData()
}
const projects = ref<DebtProject[]>([])
const repayments = ref<DebtRepayment[]>([])
const filter = ref<'all' | 'gap' | 'missing' | 'noEvidence'>('all')
const priceRef = ref()
const feeRef = ref()
const missingRef = ref()
const evidenceRef = ref()
const statementRef = ref()
const detailRef = ref()
const side = ref<'repay' | 'fee' | 'retained'>('repay')
const collectionChannels = ref<CollectionChannel[]>([])
const fees = ref<CollectionFee[]>([])
const projectFee = (row: DebtProject) =>
  Number(row.contractFeeAmount ?? 0) + Number(row.receiptFeeAmount ?? 0)

const filteredProjects = computed(() => {
  if (filter.value === 'gap') {
    return projects.value.filter(
      (row) => Number(row.costGap) !== 0 || Number(row.collectionGap) !== 0
    )
  }
  if (filter.value === 'missing') return projects.value.filter((row) => row.missing)
  if (filter.value === 'noEvidence')
    return projects.value.filter((row) => row.agreedPrice != null && !row.agreedEvidenceType)
  return projects.value
})
const gapClass = (value?: number | null) =>
  value === null || value === undefined
    ? ''
    : Number(value) > 0
      ? 'gap-owed'
      : Number(value) < 0
        ? 'gap-negative'
        : ''

const getData = async () => {
  loading.value = true
  try {
    const scoped = channel.value
    const [all, s, p, r, byChannel, cc, f] = await Promise.all([
      DebtApi.summary(),
      scoped === undefined ? Promise.resolve(undefined) : DebtApi.summary(scoped),
      DebtApi.projects(scoped),
      DebtApi.repayments(),
      DebtApi.byChannel(),
      DebtApi.collectionChannels(),
      DebtApi.fees()
    ])
    total.value = all
    summary.value = s ?? all
    projects.value = p
    repayments.value = r
    channels.value = byChannel
    collectionChannels.value = cc
    fees.value = f
  } finally {
    loading.value = false
  }
}

const openDetail = (row: DebtProject) =>
  detailRef.value?.open({ id: row.opportunityId, name: row.opportunityName })

const repayVisible = ref(false)
const repaySaving = ref(false)
const repayForm = reactive<{
  amount: string
  repaidDate: string
  remark: string
  channelPartyId?: number
}>({
  amount: '',
  repaidDate: '',
  remark: ''
})
const today = () => {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}
const openRepay = () => {
  repayForm.amount = ''
  repayForm.repaidDate = today()
  repayForm.remark = ''
  repayForm.channelPartyId = channel.value
    ? channel.value
    : (channels.value.find((c) => c.channelPartyId)?.channelPartyId ?? undefined)
  repayVisible.value = true
}
const submitRepay = async () => {
  const amount = Number(String(repayForm.amount).replace(/,/g, ''))
  if (!amount || amount <= 0) {
    message.warning('请填写大于 0 的还款金额')
    return
  }
  repaySaving.value = true
  try {
    await DebtApi.createRepayment({
      amount,
      repaidDate: repayForm.repaidDate,
      remark: repayForm.remark,
      channelPartyId: repayForm.channelPartyId || undefined
    })
    message.success('已登记还款')
    repayVisible.value = false
    await getData()
  } finally {
    repaySaving.value = false
  }
}
const removeRepay = async (item: DebtRepayment) => {
  await message.confirm(
    `删除 ${item.repaidDate} 的还款 ${formatAmount(item.amount, '')}？删除后欠款会相应增加。`
  )
  await DebtApi.deleteRepayment(item.id)
  message.success('已删除')
  await getData()
}

const removeFee = async (item: CollectionFee) => {
  await message.confirm(`删除 ${item.opportunityName} 的通道费 ${formatAmount(item.amount, '')}？`)
  await DebtApi.deleteFee(item.id)
  message.success('已删除')
  await getData()
}

onMounted(getData)
const refreshOnChange = () => getData()
onMounted(() => window.addEventListener(CHANNEL_DATA_CHANGED, refreshOnChange))
onBeforeUnmount(() => window.removeEventListener(CHANNEL_DATA_CHANGED, refreshOnChange))
</script>

<style scoped>
.debt {
  padding: 0 0 16px;
}

.debt-channels {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 12px;
}

.debt-channel {
  display: flex;
  align-items: baseline;
  gap: 8px;
  padding: 8px 14px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: var(--el-bg-color);
  cursor: pointer;
  font-size: 13px;
}

.debt-channel b {
  font-size: 15px;
  font-variant-numeric: tabular-nums;
}

.debt-channel em {
  font-style: normal;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.debt-channel.is-active {
  border-color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  color: var(--el-color-primary);
}

.debt-summary {
  display: grid;
  grid-template-columns: 1.4fr repeat(3, 1fr);
  gap: 12px;
}

.debt-main,
.debt-cell {
  padding: 16px 18px;
  border-radius: 8px;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
}

.debt-main {
  background: var(--el-color-danger-light-9);
  border-color: var(--el-color-danger-light-7);
}

.debt-main__label,
.debt-cell__label {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.debt-main__value {
  margin-top: 4px;
  font-size: 30px;
  font-weight: 700;
  color: var(--el-color-danger);
  font-variant-numeric: tabular-nums;
}

.debt-cell__value {
  margin-top: 4px;
  font-size: 22px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}

.debt-main__hint,
.debt-cell__hint {
  margin-top: 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.debt-totals {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 24px;
  margin-top: 12px;
  padding: 10px 14px;
  border-radius: 8px;
  background: var(--el-fill-color-light);
  font-size: 13px;
  color: var(--el-text-color-regular);
}

.debt-totals b {
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-primary);
}

.debt-missing {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 12px;
  padding: 8px 14px;
  border-radius: 8px;
  background: var(--el-color-warning-light-9);
  border: 1px solid var(--el-color-warning-light-7);
  font-size: 13px;
  color: var(--el-color-warning-dark-2);
}

.debt-missing__icon {
  font-size: 16px;
}

.debt-totals__fee {
  color: var(--el-color-warning-dark-2);
}

.fee-amount {
  color: var(--el-color-warning-dark-2);
}

.text-muted {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.fee-intro {
  margin-bottom: 8px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--el-text-color-secondary);
}

.fee-channel {
  margin-bottom: 10px;
  padding: 10px 12px;
  border-radius: 8px;
  background: var(--el-color-warning-light-9);
}

.fee-channel__head {
  display: flex;
  justify-content: space-between;
  margin-bottom: 4px;
  font-size: 13px;
}

.fee-channel__head span,
.fee-channel__years {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.fee-channel__row {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
  font-variant-numeric: tabular-nums;
}

.fee-channel__years {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
  margin-top: 4px;
}

.debt-totals__neg {
  color: var(--el-color-success);
}

.debt-totals__warn {
  color: var(--el-color-warning-dark-2);
}

.gap-owed {
  font-weight: 600;
  color: var(--el-color-danger);
}

.gap-negative {
  color: var(--el-color-success);
}

.source-icon {
  color: var(--el-text-color-placeholder);
}

.missing-icon {
  vertical-align: middle;
  color: var(--el-color-warning);
}

.repay {
  position: relative;
  padding: 10px 0;
  border-top: 1px solid var(--el-border-color-extra-light);
}

.repay:first-of-type {
  border-top: 0;
}

.repay__main {
  display: flex;
  align-items: baseline;
  gap: 10px;
}

.repay__amount {
  font-size: 16px;
  font-variant-numeric: tabular-nums;
}

.repay__date {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.repay__remark {
  margin-top: 2px;
  font-size: 13px;
  color: var(--el-text-color-regular);
}

.repay__del {
  position: absolute;
  top: 10px;
  right: 0;
}

.price-hint {
  margin-left: 80px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

@media (max-width: 992px) {
  .debt-summary {
    grid-template-columns: 1fr 1fr;
  }

  .debt-main {
    grid-column: 1 / -1;
  }
}
</style>
