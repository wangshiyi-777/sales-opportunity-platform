<template>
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
        <span
          v-if="pendingPredecessor(scope.row)"
          class="ms-wait"
          :title="`「${predecessorName(scope.row)}」还没通过，这一条通常是等它完成才验收`"
        >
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
          <div v-for="plan in linkedPlans(scope.row.id)" :key="plan.id" class="milestone-pay-row">
            第 {{ plan.installmentNo }} 期 {{ planPercent(plan) }}% · {{ planTermText(plan) }}
          </div>
        </template>
        <span v-else class="opp-muted">{{
          canContract ? '—' : scope.row.linkedToReceivable ? '是' : '否'
        }}</span>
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
              >去开票</el-button
            >
          </template>
          <span v-else-if="billingState(scope.row) === 'no-plan'" class="bill-warn"
            >先补应收计划</span
          >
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
              <el-dropdown-item command="delete" v-hasPermi="['channel:acceptance:create']">
                删除
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </template>
    </el-table-column>
  </el-table>
</template>

<script setup lang="ts">
import type { Acceptance } from '@/api/channel/acceptance'
import type { ReceivablePlan } from '@/api/channel/receivableplan'
import { checkPermi } from '@/utils/permission'
import { useChannelPerm } from '../../components/useChannelPerm'
import { useProjectMilestone } from './useProjectMilestone'

/** 可编辑里程碑表：状态、依赖线、挂的收款、开票就绪、操作（动作都抛给父组件）。 */
defineOptions({ name: 'ProjectMilestoneTable' })

const props = defineProps<{
  acceptances: Acceptance[]
  plans: ReceivablePlan[]
  contractAmount: number
}>()
const emit = defineEmits<{
  billing: [milestone: Acceptance]
  edit: [milestone: Acceptance]
  start: [milestone: Acceptance]
  progress: [milestone: Acceptance, action?: 'complete' | 'reschedule' | 'reason']
  command: [command: string, milestone: Acceptance]
  move: [index: number, delta: number]
}>()

// E-67：开票就绪判断（只看本方合同的期次，且只读）
const canInvoice = computed(() => checkPermi(['channel:invoice:create']))

const acceptancesRef = computed(() => props.acceptances)
const plansRef = computed(() => props.plans)
const contractAmountRef = computed(() => props.contractAmount)
const {
  md,
  milestoneStatusText,
  milestoneStatusClass,
  milestoneRowClass,
  pendingPredecessor,
  passedCount,
  predecessorName,
  linkedPlans,
  planPercent,
  planTermText
} = useProjectMilestone(acceptancesRef, plansRef, contractAmountRef)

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

const { canContract } = useChannelPerm()
</script>

<style scoped lang="scss">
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

.opp-muted {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
</style>
