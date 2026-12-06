<template>
  <section id="opp-section-receivable" class="opp-section">
    <div class="opp-section__head">
      <span class="opp-section__title">
        应收计划 {{ visiblePlans.length }}
        <el-button
          v-if="cancelledCount"
          link
          size="small"
          class="plan-muted"
          @click="showCancelled = !showCancelled"
          >{{ showCancelled ? '收起已取消' : '另有 ' + cancelledCount + ' 条已取消' }}</el-button
        >
      </span>
      <span v-if="receivablePlans.length" class="plan-sum">
        合计 {{ formatAmount(totals.total, '') }} · 已收 {{ formatAmount(totals.received, '') }}
        <span v-if="totals.remaining > 0" class="plan-muted">· 未收 {{ formatAmount(totals.remaining, '') }}</span>
        <span v-else class="plan-muted">· 已收齐</span>
        <!-- 有期次没填到期日：逾期和催收都算不出来，单独点一句 -->
        <span v-if="noDueCount > 0" class="plan-warn">· {{ noDueCount }} 期还没填到期日</span>
      </span>
    </div>
    <el-table v-if="visiblePlans.length" :data="visiblePlans" :stripe="true" size="small">
      <el-table-column label="期次" align="center" prop="installmentNo" width="80" />
      <el-table-column label="名称" align="left" prop="name" min-width="180" />
      <el-table-column label="合同" align="left" min-width="160">
        <template #default="scope">{{ contractName(scope.row.contractId) }}</template>
      </el-table-column>
      <el-table-column label="金额" align="right" prop="amount">
        <template #default="scope">{{ formatAmount(scope.row.amount) }}</template>
      </el-table-column>
      <el-table-column label="状态" align="center" prop="status">
        <template #default="scope">
          <dict-tag
            :type="DICT_TYPE.CHANNEL_RECEIVABLE_PLAN_STATUS"
            :value="scope.row.status"
          />
        </template>
      </el-table-column>
      <el-table-column label="到期日" align="center" min-width="120">
        <template #default="scope">
          <el-button
            v-if="!scope.row.dueDate"
            link
            type="warning"
            size="small"
            @click="emit('edit', scope.row.id)"
          >
            补到期日
          </el-button>
          <span v-else>{{ scope.row.dueDate }}</span>
          <!-- 按里程碑触发的期次：到期日是验收通过后再按账期算出来的，说清楚免得被当成排错 -->
          <div v-if="scope.row.triggerType === 'milestone'" class="plan-muted">按里程碑验收后起算</div>
          <div v-if="overdueDays(scope.row) > 0" class="plan-late">逾期 {{ overdueDays(scope.row) }} 天</div>
        </template>
      </el-table-column>
      <el-table-column label="已开票 / 已收" align="right" min-width="150">
        <template #default="scope">
          <div>{{ formatAmount((scope.row.invoicedAmount ?? 0), '') }}</div>
          <div class="plan-muted">{{ formatAmount((scope.row.allocatedAmount ?? 0), '') }}</div>
        </template>
      </el-table-column>
      <el-table-column label="操作" align="center" width="300" fixed="right">
        <template #default="scope">
          <el-button v-if="scope.row.status === 'active'" v-hasPermi="['channel:collection:query']"
            link type="primary" @click="emit('collection', scope.row)">催收</el-button>
          <el-button v-if="scope.row.status === 'active' && scope.row.contractId" link type="primary"
            v-hasPermi="['channel:receivable-plan:query']" @click="emit('chase', scope.row)">催办</el-button>
          <el-button v-if="scope.row.status === 'active' && canCostAccounting" link type="primary"
            @click="emit('collection', scope.row, 'deduction')">平账</el-button>
          <!-- 二期：给财务下指令（不直接开票/核销，交给财务在工作台处理） -->
          <el-button
            v-if="scope.row.status === 'active'"
            link
            type="primary"
            v-hasPermi="['channel:finance:instruction:create']"
            @click="emit('instruction', scope.row, 'issue_invoice')"
          >
            通知开票
          </el-button>
          <el-button
            v-if="scope.row.status === 'active'"
            link
            type="primary"
            v-hasPermi="['channel:finance:instruction:create']"
            @click="emit('instruction', scope.row, 'check_receipt')"
          >
            请查到账
          </el-button>
          <el-button
            v-if="
              scope.row.status === 'active' &&
              (scope.row.invoicedAmount ?? 0) < Number(scope.row.amount)
            "
            link
            type="primary"
            v-hasPermi="['channel:invoice:create']"
            @click="
              emit('invoice', scope.row)
            "
          >
            开票
          </el-button>
        </template>
      </el-table-column>
    </el-table>
  </section>
</template>

<script setup lang="ts">
import type { ReceivablePlan } from '@/api/channel/receivableplan'
import { DICT_TYPE } from '@/utils/dict'
import { formatAmount, sumAmounts } from '../../components/useChannelFormat'
import { useChannelPerm } from '../../components/useChannelPerm'

const props = defineProps<{ receivablePlans: ReceivablePlan[]; contractName: (id?: number) => string }>()

/** 这几个数只是把表格里的数加总，不改任何口径（已收 = 已核销 + 已批准扣减） */
/** 已取消的期次默认折叠：每天要看的是真正还在收的钱，历史期次不该占位 */
const showCancelled = ref(false)
const cancelledCount = computed(() => props.receivablePlans.filter((row) => row.status !== 'active').length)
const visiblePlans = computed(() =>
  showCancelled.value ? props.receivablePlans : props.receivablePlans.filter((row) => row.status === 'active')
)

const totals = computed(() => {
  const active = props.receivablePlans.filter((row) => row.status === 'active')
  // 按「分」累加，几十期的带小数金额不会众出 0.01 偏差（与台账清单同一口径）
  const total = sumAmounts(active.map((row) => row.amount))
  const received = sumAmounts(
    active.flatMap((row) => [row.allocatedAmount, row.deductedAmount])
  )
  return { total, received, remaining: Math.max(0, sumAmounts([total, -received])) }
})
/** 有效期内还没填到期日的期次数：这类期次不会进逾期与催收口径 */
const noDueCount = computed(
  () => props.receivablePlans.filter((row) => row.status === 'active' && !row.dueDate).length
)

const emit = defineEmits<{
  collection: [row: ReceivablePlan, tab?: string]
  edit: [id: number]
  invoice: [row: ReceivablePlan]
  /** 二期：给财务下指令——通知开票 / 请查到账 */
  instruction: [row: ReceivablePlan, type: 'issue_invoice' | 'check_receipt']
  /** 一键催办：按真实到期期次与发票号生成话术 */
  chase: [row: ReceivablePlan]
}>()
const { canCostAccounting } = useChannelPerm()

/** 这期逾期几天：只对「有效且没收清」的期次算，避免把已收齐的老期次标红 */
const overdueDays = (row: ReceivablePlan) => {
  if (row.status !== 'active' || !row.dueDate) return 0
  const settled = Number(row.allocatedAmount ?? 0) + Number(row.deductedAmount ?? 0)
  if (settled >= Number(row.amount ?? 0)) return 0
  const due = new Date(String(row.dueDate).slice(0, 10) + 'T00:00:00')
  if (Number.isNaN(due.getTime())) return 0
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return Math.max(0, Math.floor((today.getTime() - due.getTime()) / 86400000))
}
</script>

<style scoped src="./section.css"></style>

<style lang="scss" scoped>
.plan-sum {
  margin-left: auto;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}

.plan-late {
  font-size: 12px;
  color: var(--el-color-danger);
}

.plan-muted {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>

<style lang="scss" scoped>
.plan-warn {
  color: var(--el-color-warning-dark-2);
}
</style>
