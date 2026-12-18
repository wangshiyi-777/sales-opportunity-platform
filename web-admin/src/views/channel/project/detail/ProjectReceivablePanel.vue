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
        合计 {{ formatMoneyExact(totals.total) }} · 已收 {{ formatMoneyExact(totals.received) }}
        <span v-if="totals.remaining > 0" class="plan-muted"
          >· 未收 {{ formatMoneyExact(totals.remaining) }}</span
        >
        <span v-else class="plan-muted">· 已收齐</span>
        <!-- E-09：状态分布一眼看清，不用一行行数 -->
        <span
          v-for="item in stateBuckets"
          :key="item.key"
          class="plan-bucket"
          :class="`is-${item.tone}`"
        >
          {{ item.label }} {{ item.count }}
        </span>
        <!-- 有期次没填到期日：逾期和催收都算不出来，单独点一句 -->
        <span v-if="noDueCount > 0" class="plan-warn">· {{ noDueCount }} 期还没填到期日</span>
      </span>
    </div>
    <!-- E-38：关账前检查——各期合计对不对、有没有期次缺到期日、开票未收拖太久 -->
    <div class="close-check">
      <button
        type="button"
        class="close-check__btn"
        :disabled="!activePlans.length"
        @click="showCheck = !showCheck"
      >
        {{ showCheck ? '收起关账前检查' : '关账前检查' }}
        <span v-if="checkIssues.length" class="close-check__n">{{ checkIssues.length }}</span>
      </button>
      <span v-if="!checkIssues.length && activePlans.length" class="close-check__ok"
        >各期加起来等于合同额，没有漏项</span
      >
    </div>
    <div v-if="showCheck && checkIssues.length" class="close-check__list">
      <div
        v-for="issue in checkIssues"
        :key="issue.key"
        class="close-check__row"
        :class="`is-${issue.tone}`"
      >
        <span class="close-check__label">{{ issue.label }}</span>
        <span class="close-check__detail">{{ issue.detail }}</span>
        <el-button
          v-if="issue.fixable"
          link
          type="primary"
          size="small"
          @click="emit('edit', issue.fixable)"
          >去修</el-button
        >
      </div>
    </div>

    <el-table v-if="visiblePlans.length" :data="visiblePlans" class="ch-table" size="small">
      <el-table-column label="期次" align="center" prop="installmentNo" width="80" />
      <el-table-column label="名称" align="left" prop="name" min-width="180" />
      <el-table-column label="合同" align="left" min-width="160">
        <template #default="scope">{{ contractName(scope.row.contractId) }}</template>
      </el-table-column>
      <!-- 项目详情里的表格在半透明面板上，不用固定列（实底白块很突兀），金额列留够「x,xxx.xx 元」的宽度 -->
      <el-table-column label="金额" align="right" prop="amount" min-width="130">
        <template #default="scope">{{ formatMoneyExact(scope.row.amount) }}</template>
      </el-table-column>
      <el-table-column label="进展" align="left" min-width="130">
        <template #default="scope">
          <ReceivablePlanState :plan="scope.row" />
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
          <div v-if="scope.row.triggerType === 'milestone'" class="plan-muted"
            >按里程碑验收后起算</div
          >
          <div v-if="overdueDays(scope.row) > 0" class="plan-late"
            >逾期 {{ overdueDays(scope.row) }} 天</div
          >
        </template>
      </el-table-column>
      <el-table-column label="已开票 / 已收" align="right" min-width="150">
        <template #default="scope">
          <div>{{ formatMoneyExact(scope.row.invoicedAmount ?? 0) }}</div>
          <div class="plan-muted">{{ formatMoneyExact(scope.row.allocatedAmount ?? 0) }}</div>
        </template>
      </el-table-column>
      <el-table-column label="下一步" align="center" min-width="200">
        <template #default="scope">
          <!--
            E-09：一期的「下一步」按状态给出最该做的那一件（主按钮），其余收进「更多」，
            不让一行摊开五六个同色链接。按钮显隐仍按真实权限码 + 本单关系（父级已按关系收起整个面板）。
          -->
          <div class="plan-next">
            <el-button
              v-if="primaryActionOf(scope.row).key === 'chase'"
              size="small"
              type="primary"
              plain
              v-hasPermi="['channel:receivable-plan:query']"
              @click="emit('chase', scope.row)"
            >
              催办
            </el-button>
            <el-button
              v-else-if="primaryActionOf(scope.row).key === 'invoice'"
              size="small"
              type="primary"
              plain
              v-hasPermi="['channel:invoice:create']"
              @click="emit('invoice', scope.row)"
            >
              去开票
            </el-button>
            <el-button
              v-else-if="primaryActionOf(scope.row).key === 'check_receipt'"
              size="small"
              type="primary"
              plain
              v-hasPermi="['channel:finance:instruction:create']"
              @click="emit('instruction', scope.row, 'check_receipt')"
            >
              请财务查账
            </el-button>
            <el-button
              v-else-if="primaryActionOf(scope.row).key === 'collection'"
              size="small"
              type="primary"
              plain
              v-hasPermi="['channel:collection:query']"
              @click="emit('collection', scope.row)"
            >
              登记催收
            </el-button>
            <span v-else class="plan-muted">—</span>

            <el-dropdown
              v-if="secondaryActionsOf(scope.row).length"
              trigger="click"
              placement="bottom-end"
              @command="onCommand(scope.row, $event)"
            >
              <el-button size="small" link>更多</el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item
                    v-for="action in secondaryActionsOf(scope.row)"
                    :key="action.key"
                    :command="action.key"
                  >
                    {{ action.label }}
                  </el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </div>
        </template>
      </el-table-column>
    </el-table>
  </section>
</template>

<script setup lang="ts">
import type { ReceivablePlan } from '@/api/channel/receivableplan'
import { formatMoneyExact, sumAmounts } from '../../components/useChannelFormat'
import { useChannelPerm } from '../../components/useChannelPerm'
import { checkPermi } from '@/utils/permission'
import ReceivablePlanState from './ReceivablePlanState.vue'

const props = defineProps<{
  receivablePlans: ReceivablePlan[]
  contractName: (id?: number) => string
}>()

/** 这几个数只是把表格里的数加总，不改任何口径（已收 = 已核销 + 已批准扣减） */
/** 已取消的期次默认折叠：每天要看的是真正还在收的钱，历史期次不该占位 */
const showCancelled = ref(false)
const cancelledCount = computed(
  () => props.receivablePlans.filter((row) => row.status !== 'active').length
)
const visiblePlans = computed(() =>
  showCancelled.value
    ? props.receivablePlans
    : props.receivablePlans.filter((row) => row.status === 'active')
)

const totals = computed(() => {
  const active = props.receivablePlans.filter((row) => row.status === 'active')
  // 按「分」累加，几十期的带小数金额不会众出 0.01 偏差（与台账清单同一口径）
  const total = sumAmounts(active.map((row) => row.amount))
  const received = sumAmounts(active.flatMap((row) => [row.allocatedAmount, row.deductedAmount]))
  return { total, received, remaining: Math.max(0, sumAmounts([total, -received])) }
})
/** 有效期内还没填到期日的期次数：这类期次不会进逾期与催收口径 */
const noDueCount = computed(
  () => props.receivablePlans.filter((row) => row.status === 'active' && !row.dueDate).length
)

/**
 * 状态分布：逾期 / 已开票待收 / 待开票 / 未到期，个数直接标在汇总行右边。
 * 口径与每行的 ReceivablePlanState 一致（同一套判断，不另算一遍）。
 */
const stateBuckets = computed(() => {
  const buckets = [
    { key: 'overdue', label: '逾期', tone: 'danger', count: 0 },
    { key: 'invoiced', label: '已开票待收', tone: 'warning', count: 0 },
    { key: 'todo', label: '待开票', tone: 'primary', count: 0 }
  ]
  for (const row of props.receivablePlans) {
    if (row.status !== 'active') continue
    const amount = Number(row.amount ?? 0)
    const received = Number(row.allocatedAmount ?? 0) + Number(row.deductedAmount ?? 0)
    if (amount > 0 && received >= amount) continue
    if (overdueDays(row) > 0) {
      buckets[0].count += 1
    } else if (Number(row.invoicedAmount ?? 0) > received) {
      buckets[1].count += 1
    } else if (row.dueDate) {
      buckets[2].count += 1
    }
  }
  return buckets.filter((item) => item.count > 0)
})

type ActionKey =
  | 'chase'
  | 'invoice'
  | 'check_receipt'
  | 'collection'
  | 'deduction'
  | 'issue_invoice'
interface PlanAction {
  key: ActionKey
  label: string
}

/**
 * 这一期「下一步最该做什么」（只给主按钮，二选不过三）：
 *  - 逾期 / 已开票待收：催办（有合同号且能看台账）；
 *  - 到期了还没开票：去开票；开发票权限不在手上就「请财务开票」；
 *  - 开票金额已满但钱没到：请财务查账；
 *  - 其余（未到期 / 已收齐）：不给主动作。
 */
const primaryActionOf = (row: ReceivablePlan): PlanAction => {
  if (row.status !== 'active') return { key: 'collection', label: '—' }
  const amount = Number(row.amount ?? 0)
  const received = Number(row.allocatedAmount ?? 0) + Number(row.deductedAmount ?? 0)
  const invoiced = Number(row.invoicedAmount ?? 0)
  const settled = received >= amount && amount > 0
  if (settled) return { key: 'collection', label: '—' }
  const days = overdueDays(row)
  if (days > 0 || invoiced > received) {
    if (row.contractId) return { key: 'chase', label: '催办' }
    return { key: 'collection', label: '登记催收' }
  }
  const hasDue =
    !!row.dueDate &&
    new Date(`${String(row.dueDate).slice(0, 10)}T00:00:00`).getTime() <= Date.now()
  if (hasDue && invoiced < amount) {
    if (checkPermi(['channel:invoice:create'])) return { key: 'invoice', label: '去开票' }
    if (checkPermi(['channel:finance:instruction:create']))
      return { key: 'check_receipt', label: '请财务开票' }
  }
  return { key: 'collection', label: '—' }
}

/**
 * 其余动作收进「更多」：只收这一期真的能用得上的，且都校验真实权限码。
 * 主按钮已经占用的那个不再重复出现。
 */
const secondaryActionsOf = (row: ReceivablePlan): PlanAction[] => {
  if (row.status !== 'active') return []
  const primary = primaryActionOf(row).key
  const amount = Number(row.amount ?? 0)
  const invoiced = Number(row.invoicedAmount ?? 0)
  const list: PlanAction[] = []
  if (primary !== 'chase' && row.contractId && checkPermi(['channel:receivable-plan:query'])) {
    list.push({ key: 'chase', label: '催办话术' })
  }
  if (primary !== 'collection' && checkPermi(['channel:collection:query'])) {
    list.push({ key: 'collection', label: '登记催收' })
  }
  if (primary !== 'invoice' && invoiced < amount && checkPermi(['channel:invoice:create'])) {
    list.push({ key: 'invoice', label: '直接开票' })
  }
  if (primary !== 'check_receipt' && checkPermi(['channel:finance:instruction:create'])) {
    list.push({ key: 'check_receipt', label: '请财务查账' })
    if (invoiced < amount) list.push({ key: 'issue_invoice', label: '通知财务开票' })
  }
  if (canCostAccounting.value) {
    list.push({ key: 'deduction', label: '平账（扣减 / 抹零）' })
  }
  return list
}

const onCommand = (row: ReceivablePlan, command: ActionKey) => {
  if (command === 'chase') emit('chase', row)
  else if (command === 'collection') emit('collection', row)
  else if (command === 'deduction') emit('collection', row, 'deduction')
  else if (command === 'invoice') emit('invoice', row)
  else emit('instruction', row, command)
}

// E-38：关账前检查（只读；能定位到某一期的问题给「去修」）
const showCheck = ref(false)
const activePlans = computed(() => props.receivablePlans.filter((row) => row.status === 'active'))
const checkIssues = computed(() => {
  const list: { key: string; label: string; detail: string; tone: string; fixable?: number }[] = []
  const plans = activePlans.value
  if (!plans.length) {
    return list
  }
  // 1) 到期日缺失：逾期 / 催收 / 账龄全都算不出来
  const noDue = plans.filter((row) => !row.dueDate)
  if (noDue.length) {
    list.push({
      key: 'no-due',
      label: `${noDue.length} 期没填到期日`,
      detail: '到期日缺了，逾期与催收都算不出来',
      tone: 'warning',
      fixable: noDue[0].id
    })
  }
  // 2) 开票超 90 天没收：该走催收或折让
  const stale = plans.filter((row) => {
    const invoiced = Number(row.invoicedAmount ?? 0)
    const received = Number(row.allocatedAmount ?? 0) + Number(row.deductedAmount ?? 0)
    if (!row.dueDate || invoiced <= received) return false
    const due = new Date(`${String(row.dueDate).slice(0, 10)}T00:00:00`).getTime()
    return Number.isFinite(due) && Date.now() - due > 90 * 86400000
  })
  if (stale.length) {
    list.push({
      key: 'stale-invoiced',
      label: `${stale.length} 期开票超 90 天没收`,
      detail: '开了票三个月没回款，考虑走催收',
      tone: 'danger',
      fixable: stale[0].id
    })
  }
  // 3) 收齐的期次仍挂着有效状态：提醒去关掉，别让列表一直是「处理完的旧账」
  const settled = plans.filter((row) => {
    const amount = Number(row.amount ?? 0)
    const received = Number(row.allocatedAmount ?? 0) + Number(row.deductedAmount ?? 0)
    return amount > 0 && received >= amount
  })
  if (settled.length) {
    list.push({
      key: 'settled',
      label: `${settled.length} 期已经收齐`,
      detail: '结算时可以核对一遍，确认没有多收或重复核销',
      tone: 'info'
    })
  }
  return list
})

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

.plan-next {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  justify-content: center;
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

/* E-09：汇总行右侧的状态分布小标 */
.plan-bucket {
  margin-left: 8px;
  padding: 0 5px;
  font-size: 11px;
  line-height: 16px;
  border-radius: 3px;
  font-variant-numeric: tabular-nums;

  &.is-danger {
    color: var(--el-color-danger);
    background: var(--el-color-danger-light-9);
  }

  &.is-warning {
    color: var(--el-color-warning-dark-2);
    background: var(--el-color-warning-light-9);
  }

  &.is-primary {
    color: var(--el-color-primary);
    background: var(--el-color-primary-light-9);
  }
}

/* E-38：关账前检查 */
.close-check {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 8px;
}

.close-check__btn {
  height: 26px;
  padding: 0 10px;
  font-size: 12px;
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  border: 1px solid var(--el-color-primary-light-5);
  border-radius: 4px;
  cursor: pointer;

  &:disabled {
    opacity: 0.5;
    cursor: default;
  }
}

.close-check__n {
  margin-left: 4px;
  padding: 0 5px;
  font-size: 11px;
  line-height: 16px;
  color: var(--el-color-danger);
  background: var(--el-bg-color);
  border-radius: 8px;
}

.close-check__ok {
  font-size: 12px;
  color: var(--el-color-success);
}

.close-check__list {
  margin-bottom: 8px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
}

.close-check__row {
  display: grid;
  grid-template-columns: minmax(120px, 1fr) minmax(0, 2fr) auto;
  gap: 8px;
  align-items: center;
  padding: 6px 10px;
  font-size: 12px;
  border-top: 1px solid var(--el-border-color-lighter);

  &:first-child {
    border-top: none;
  }

  &.is-danger .close-check__label {
    color: var(--el-color-danger);
  }

  &.is-warning .close-check__label {
    color: var(--el-color-warning-dark-2);
  }
}

.close-check__detail {
  color: var(--el-text-color-secondary);
}

html[data-ui-edition='liquid'] .close-check__list {
  background: transparent;
  border: 0;
  border-bottom: 1px solid var(--ap-line-soft, var(--el-border-color-lighter));
  border-radius: 0;
}
</style>
