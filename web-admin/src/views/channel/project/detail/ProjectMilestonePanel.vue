<template>
  <section v-if="visible" id="opp-section-milestone" class="opp-section">
    <div class="opp-section__head">
      <span class="opp-section__title">里程碑</span>
      <span class="opp-section__sub">
        模板：{{ templateName || '默认' }} · {{ milestoneDoneCount }} / {{ acceptances.length }} 完成
      </span>
      <span class="opp-section__actions">
        <el-button
          link
          type="primary"
          size="small"
          v-hasPermi="['channel:acceptance:create']"
          @click="emit('add')"
        >
          <Icon icon="ep:plus" class="mr-4px" /> 加一个里程碑
        </el-button>
      </span>
    </div>

    <!--
      E-42：一屏看到「做到哪、下一步是谁、哪一步已经超期」。
      不在表格里逐行找：已完成 X/Y、下一个节点（名称 + 计划日 + 已过 N 天）。
    -->
    <div v-if="acceptances.length" class="ms-summary">
      <div class="ms-summary__progress">
        <span class="ms-summary__label">已完成</span>
        <b class="ms-summary__count">{{ milestoneDoneCount }} / {{ acceptances.length }}</b>
        <div class="ms-summary__bar">
          <i :style="{ width: (acceptances.length ? (milestoneDoneCount / acceptances.length) * 100 : 0) + '%' }"></i>
        </div>
      </div>
      <div v-if="nextMilestone" class="ms-summary__next">
        <span class="ms-summary__label">下一个</span>
        <span class="ms-summary__name">{{ nextMilestone.name }}</span>
        <span v-if="nextMilestone.plannedDate" class="ms-summary__date">
          计划 {{ String(nextMilestone.plannedDate).slice(5, 10) }}
        </span>
        <span v-if="milestoneOverdue(nextMilestone) > 0" class="ms-summary__late">
          已过 {{ milestoneOverdue(nextMilestone) }} 天
        </span>
      </div>
      <div v-if="overdueMilestones.length" class="ms-summary__overdue">
        <span class="ms-summary__label">超期</span>
        <span v-for="milestone in overdueMilestones" :key="milestone.id" class="ms-summary__tag">
          {{ milestone.name }} · {{ milestoneOverdue(milestone) }} 天
        </span>
      </div>
    </div>

    <el-alert
      v-if="showScheduleHint"
      type="info"
      :closable="false"
      class="opp-milestone-alert"
      @click="emit('schedule')"
    >
      <template #title>本方合同已签，按签约日排里程碑日期 →</template>
    </el-alert>

    <!-- 横向时间线 -->
    <div v-if="acceptances.length" class="milestone-line">
      <div
        v-for="milestone in acceptances"
        :key="milestone.id"
        class="milestone-node"
        :class="'is-' + (milestone.status ?? 'not_started')"
      >
        <div class="milestone-node__dot">
          <Icon v-if="milestone.status === 'passed'" icon="ep:check" />
        </div>
        <div class="milestone-node__name">{{ milestone.name }}</div>
        <div
          class="milestone-node__meta"
          :class="{ 'is-danger': milestoneOverdue(milestone) > 0 }"
        >
          <template v-if="milestone.status === 'passed'">
            完成 {{ md(milestone.completedTime) }}
          </template>
          <template v-else>
            计划 {{ md(milestone.plannedDate) }}<template v-if="milestoneOverdue(milestone) > 0"
              >· 超期 {{ milestoneOverdue(milestone) }} 天</template
            >
          </template>
        </div>
        <div v-if="linkedPlans(milestone.id).length" class="milestone-node__pay">
          <span v-for="plan in linkedPlans(milestone.id)" :key="plan.id">
            付 {{ planPercent(plan) }}%
          </span>
        </div>
      </div>
    </div>

    <!-- 可编辑表格 -->
    <el-table
      v-if="acceptances.length"
      :data="acceptances"
      :stripe="true"
      size="small"
      class="milestone-table"
      :row-class-name="milestoneRowClass"
    >
      <el-table-column label="" width="72" align="center">
        <template #default="scope">
          <el-button
            link
            size="small"
            :disabled="scope.$index === 0"
            @click="emit('move', scope.$index, -1)"
          >
            <Icon icon="ep:arrow-up" />
          </el-button>
          <el-button
            link
            size="small"
            :disabled="scope.$index === acceptances.length - 1"
            @click="emit('move', scope.$index, 1)"
          >
            <Icon icon="ep:arrow-down" />
          </el-button>
        </template>
      </el-table-column>
      <el-table-column label="里程碑" align="left" min-width="180">
        <template #header>
          <span>里程碑</span>
          <!-- E-83：整条链路里还有几条没通过，让人先看清这条线卡在哪 -->
          <span class="ms-chain">{{ passedCount }}/{{ acceptances.length }} 已通过</span>
        </template>
        <template #default="scope">
          <span>{{ scope.row.name }}</span>
          <span v-if="pendingPredecessor(scope.row)" class="ms-wait" :title="`「${predecessorName(scope.row)}」还没通过，这一条通常是等它完成才验收`">
            等前一条
          </span>
          <el-tag
            v-if="scope.row.kind === 'final'"
            size="small"
            type="info"
            effect="plain"
            class="ml-6px"
          >
            最终验收
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="计划完成" align="center" width="132">
        <template #default="scope">
          <!-- E-83：前一条没通过，就把后一条标成「等前一条」 -->
          <div class="ms-dep" :class="{ 'is-blocked': pendingPredecessor(scope.row) }">
            <span v-if="scope.$index > 0" class="ms-dep__arrow" aria-hidden="true">
              {{ pendingPredecessor(scope.row) ? '│ 等前一条' : '│' }}
            </span>
            <span>{{ md(scope.row.plannedDate) }}</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="状态" align="left" min-width="150">
        <template #default="scope">
          <span :class="milestoneStatusClass(scope.row)">
            {{ milestoneStatusText(scope.row) }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="挂的收款" align="left" min-width="220">
        <template #default="scope">
          <template v-if="canContract && linkedPlans(scope.row.id).length">
            <div
              v-for="plan in linkedPlans(scope.row.id)"
              :key="plan.id"
              class="milestone-pay-row"
            >
              第 {{ plan.installmentNo }} 期 {{ planPercent(plan) }}% · {{ planTermText(plan) }}
            </div>
          </template>
          <span v-else class="opp-muted">{{ canContract ? "—" : scope.row.linkedToReceivable ? "是" : "否" }}</span>
        </template>
      </el-table-column>
      <!--
        E-67：验收通过之后钱该动起来了。
        验收完但这一单还有没开票的应收 → 提示「可开票」；验收完却一条应收都没排 → 提示「先补应收计划」。
        没有开票权的人只看到状态文字，不出现入口。
      -->
      <el-table-column label="开票就绪" align="left" min-width="150">
        <template #default="scope">
          <template v-if="scope.row.status === 'passed' && canContract">
            <template v-if="billingState(scope.row) === 'ready'">
              <span class="bill-ready">可开票</span>
              <el-button
                v-if="canInvoice"
                link
                type="primary"
                size="small"
                v-hasPermi="['channel:invoice:create']"
                @click="emit('billing', scope.row)"
              >去开票</el-button>
            </template>
            <span v-else-if="billingState(scope.row) === 'no-plan'" class="bill-warn">先补应收计划</span>
            <span v-else class="opp-muted">已开票或已收</span>
          </template>
          <span v-else class="opp-muted">—</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" align="right" width="210" fixed="right">
        <template #default="scope">
          <el-button
            v-if="scope.row.status === 'not_started'"
            link
            type="primary"
            size="small"
            v-hasPermi="['channel:acceptance:create']"
            @click="emit('start', scope.row)"
          >
            开始
          </el-button>
          <el-button
            v-if="scope.row.status === 'in_progress'"
            link
            type="primary"
            size="small"
            v-hasPermi="['channel:acceptance:confirm']"
            @click="emit('progress', scope.row, 'complete')"
          >
            完成
          </el-button>
          <el-button
            link
            type="primary"
            size="small"
            v-hasPermi="['channel:acceptance:create']"
            @click="emit('edit', scope.row)"
          >
            改日期
          </el-button>
          <el-dropdown trigger="click" @command="emit('command', $event, scope.row)">
            <el-button link type="primary" size="small">
              …<Icon icon="ep:arrow-down" class="ml-2px" />
            </el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item
                  v-if="scope.row.status === 'passed'"
                  command="reopen"
                  v-hasPermi="['channel:acceptance:confirm']"
                >
                  退回
                </el-dropdown-item>
                <el-dropdown-item
                  command="delete"
                  v-hasPermi="['channel:acceptance:create']"
                >
                  删除
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </template>
      </el-table-column>
    </el-table>
    <div v-else class="opp-muted">还没有里程碑，点右上「加一个里程碑」开始排。</div>
  </section>
</template>

<script setup lang="ts">
import type { Acceptance } from '@/api/channel/acceptance'
import type { ReceivablePlan } from '@/api/channel/receivableplan'
import { useChannelPerm } from '../../components/useChannelPerm'
import { checkPermi } from '@/utils/permission'

/** 交付组：里程碑横向时间线 + 可编辑表（样稿 ⑨）。只管展示，动作都抛给父组件。 */
defineOptions({ name: 'ProjectMilestonePanel' })

const props = defineProps<{
  acceptances: Acceptance[]
  visible: boolean
  templateName: string
  /** 本方合同已签但计划日期全空：提示按签约日排期 */
  showScheduleHint: boolean
  /** 本项目本方合同的应收期次（挂的收款列与占比按它算） */
  plans: ReceivablePlan[]
  /** 本方合同额（占比 = 期次金额 / 合同额） */
  contractAmount: number
  /** 某期已核销到账金额，用于节点状态 */
  planReceived: (planId?: number) => number
}>()
// E-67：开票就绪判断（只看本方合同的期次，且只读）
const canInvoice = computed(() => checkPermi(['channel:invoice:create']))

/**
 * 这一条验收通过后，钱处于什么状态：
 *  - ready：还有期次没开票（开过票但没开满也算）；
 *  - no-plan：本方合同一份应收都没排（没排就催不出来）；
 *  - settled：该开的都开了。
 * 只挂在这条里程碑上的期次优先看，没挂的看全部期次——老数据很多没挂里程碑。
 */
const billingState = (milestone: Acceptance): 'ready' | 'no-plan' | 'settled' => {
  const active = props.plans.filter((plan) => plan.status === 'active')
  if (!active.length) return 'no-plan'
  const linked = linkedPlans(milestone.id)
  const scope = linked.length ? linked : active
  const pending = scope.some((plan) => Number(plan.invoicedAmount ?? 0) < Number(plan.amount ?? 0))
  return pending ? 'ready' : 'settled'
}

const emit = defineEmits<{
  billing: [milestone: Acceptance]
  add: []
  edit: [milestone: Acceptance]
  start: [milestone: Acceptance]
  progress: [milestone: Acceptance, action?: 'complete' | 'reschedule' | 'reason']
  command: [command: string, milestone: Acceptance]
  move: [index: number, delta: number]
  schedule: []
}>()

const { canContract } = useChannelPerm()

/** YYYY-MM-DD / datetime → MM-DD */
const md = (value?: string | null) => {
  if (!value) return '—'
  const match = String(value).match(/(\d{4})-(\d{2})-(\d{2})/)
  return match ? `${match[2]}-${match[3]}` : '—'
}

/** 里程碑超期天数：计划日期早于今天且还没完成 */
const milestoneOverdue = (milestone?: Acceptance) => {
  if (!milestone?.plannedDate || milestone.status === 'passed') return 0
  const pad = (n: number) => String(n).padStart(2, '0')
  const now = new Date()
  const today = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
  if (milestone.plannedDate >= today) return 0
  return Math.round((Date.parse(today) - Date.parse(milestone.plannedDate)) / 86400000)
}

/** E-42：下一个未完成节点（进行中优先，其次第一个未开始） */
const nextMilestone = computed(
  () =>
    props.acceptances.find((item) => item.status === 'in_progress') ??
    props.acceptances.find((item) => item.status === 'not_started')
)
/** E-42：所有已超期且未完成的节点 */
const overdueMilestones = computed(() => props.acceptances.filter((item) => milestoneOverdue(item) > 0))

const milestoneDoneCount = computed(
  () => props.acceptances.filter((item) => item.status === 'passed').length
)

const milestoneStatusText = (milestone: Acceptance) => {
  if (milestone.status === 'passed') return `已完成 · ${md(milestone.completedTime)}`
  if (milestone.status === 'in_progress') {
    const overdue = milestoneOverdue(milestone)
    return overdue > 0 ? `进行中 · 超期 ${overdue} 天` : '进行中'
  }
  if (milestone.status === 'failed') return '未通过'
  return '未开始'
}
const milestoneStatusClass = (milestone: Acceptance) => {
  if (milestone.status === 'passed') return 'is-done'
  if (milestone.status === 'in_progress') return 'is-doing'
  return 'is-muted'
}
/** 进行中的那一行高亮，和样稿一致 */
const milestoneRowClass = ({ row }: { row: Acceptance }) =>
  row.status === 'in_progress' ? 'milestone-row--active' : ''

/**
 * E-83：前一条里程碑还没通过时，后一条实际上开不了工。
 * 这里只做提示，不改状态——交付上允许并行的事项不会被误拦。
 */
const pendingPredecessor = (milestone: Acceptance) => {
  const index = props.acceptances.findIndex((item) => item.id === milestone.id)
  if (index <= 0) return false
  const prev = props.acceptances[index - 1]
  return prev?.status !== 'passed'
}

/** E-83：已通过的里程碑条数（表头用） */
const passedCount = computed(() => props.acceptances.filter((item) => item.status === 'passed').length)

/** 前一条的名字（提示里说清楚在等谁） */
const predecessorName = (milestone: Acceptance) => {
  const index = props.acceptances.findIndex((item) => item.id === milestone.id)
  return index > 0 ? props.acceptances[index - 1]?.name ?? '' : ''
}

/** 挂在某个里程碑上的收款节点（只算里程碑触发、未取消的） */
const linkedPlans = (acceptanceId?: number) =>
  props.plans.filter(
    (plan) => plan.triggerType === 'milestone' && plan.acceptanceId === acceptanceId
  )

/** 某期占比 = 本期金额 / 本方合同额 */
const planPercent = (plan: ReceivablePlan) => {
  const amount = Number(plan.amount ?? 0)
  if (!props.contractAmount || !amount) return 0
  return Math.round((amount / props.contractAmount) * 100)
}

/** 挂的收款列：完成后 N 天到期 */
const planTermText = (plan: ReceivablePlan) =>
  plan.paymentTermDays ? `完成后 ${plan.paymentTermDays} 天到期` : '完成后到期'
</script>

<style scoped src="./section.css"></style>

<style scoped lang="scss">
/* E-67：开票就绪小标 */
/* E-83：依赖线 / 链路进度 */
.ms-chain {
  margin-left: 8px;
  font-size: 11px;
  font-weight: 400;
  color: var(--el-text-color-placeholder);
}

.ms-wait {
  margin-left: 6px;
  padding: 0 5px;
  font-size: 11px;
  line-height: 17px;
  color: var(--el-color-warning-dark-2);
  background: var(--el-color-warning-light-9);
  border-radius: 3px;
}
.ms-dep {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  font-size: 12px;
}

.ms-dep__arrow {
  color: var(--el-border-color);
  font-family: var(--el-font-family, monospace);
  line-height: 1;
  white-space: nowrap;
}

.ms-dep.is-blocked .ms-dep__arrow {
  color: var(--el-color-warning);
}

.bill-ready {
  margin-right: 6px;
  padding: 0 5px;
  font-size: 11px;
  line-height: 17px;
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  border-radius: 3px;
}

.bill-warn {
  padding: 0 5px;
  font-size: 11px;
  line-height: 17px;
  color: var(--el-color-warning-dark-2);
  background: var(--el-color-warning-light-9);
  border-radius: 3px;
}
</style>

<style scoped>
.opp-section__sub {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.opp-muted {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.opp-milestone-alert {
  margin-bottom: 10px;
  cursor: pointer;
}

.milestone-line {
  display: flex;
  padding: 10px 0 6px;
}

.milestone-node {
  position: relative;
  flex: 1;
  min-width: 0;
  padding: 0 6px;
  text-align: center;
}

.milestone-node::before {
  position: absolute;
  top: 10px;
  left: -50%;
  z-index: 0;
  width: 100%;
  height: 2px;
  content: '';
  background: var(--el-border-color-lighter);
}

.milestone-node:first-child::before {
  display: none;
}

.milestone-node__dot {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 22px;
  height: 22px;
  margin: 0 auto;
  color: var(--el-color-white);
  background: var(--el-bg-color);
  border: 2px solid var(--el-border-color);
  border-radius: 50%;
}

.milestone-node.is-passed .milestone-node__dot {
  background: var(--el-color-success);
  border-color: var(--el-color-success);
}

.milestone-node.is-in_progress .milestone-node__dot {
  background: transparent;
  border: 3px solid var(--el-color-warning);
}

.milestone-node__name {
  margin-top: 6px;
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.milestone-node__meta {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.milestone-node__meta.is-danger {
  color: var(--el-color-danger);
}

.milestone-node__pay {
  margin-top: 4px;
  font-size: 12px;
  color: var(--el-color-success);
}

.milestone-pay-row {
  font-size: 12px;
  color: var(--el-text-color-regular);
}

.milestone-table :deep(.milestone-row--active) {
  --el-table-tr-bg-color: var(--el-color-warning-light-9);
}

.milestone-table .is-done {
  color: var(--el-color-success);
}

.milestone-table .is-doing {
  color: var(--el-color-warning);
}

.milestone-table .is-muted {
  color: var(--el-text-color-secondary);
}

/* E-42：里程碑概览条 */
.ms-summary {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 16px;
  margin-bottom: 10px;
  padding: 8px 12px;
  font-size: 12px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: var(--el-bg-color);
}

.ms-summary__progress,
.ms-summary__next,
.ms-summary__overdue {
  display: flex;
  align-items: center;
  gap: 6px;
}

.ms-summary__label {
  color: var(--el-text-color-secondary);
}

.ms-summary__count {
  font-size: 15px;
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-primary);
}

.ms-summary__bar {
  width: 96px;
  height: 4px;
  border-radius: 2px;
  background: var(--el-fill-color-dark);
  overflow: hidden;

  i {
    display: block;
    height: 100%;
    background: var(--el-color-success);
  }
}

.ms-summary__name {
  color: var(--el-text-color-primary);
}

.ms-summary__date {
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}

.ms-summary__late,
.ms-summary__tag {
  color: var(--el-color-danger);
}

.ms-summary__tag {
  padding: 0 6px;
  line-height: 18px;
  background: var(--el-color-danger-light-9);
  border-radius: 3px;
}
</style>
