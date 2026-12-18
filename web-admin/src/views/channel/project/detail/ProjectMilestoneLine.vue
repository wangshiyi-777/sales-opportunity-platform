<template>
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
      <div class="milestone-node__meta" :class="{ 'is-danger': milestoneOverdue(milestone) > 0 }">
        <template v-if="milestone.status === 'passed'">
          完成 {{ md(milestone.completedTime) }}
        </template>
        <template v-else>
          计划 {{ md(milestone.plannedDate)
          }}<template v-if="milestoneOverdue(milestone) > 0"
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
</template>

<script setup lang="ts">
import type { Acceptance } from '@/api/channel/acceptance'
import type { ReceivablePlan } from '@/api/channel/receivableplan'
import { useProjectMilestone } from './useProjectMilestone'

/** 里程碑横向时间线（只读展示，数据与动作都在父组件） */
defineOptions({ name: 'ProjectMilestoneLine' })

const props = defineProps<{
  acceptances: Acceptance[]
  plans: ReceivablePlan[]
  contractAmount: number
}>()

const acceptancesRef = computed(() => props.acceptances)
const plansRef = computed(() => props.plans)
const contractAmountRef = computed(() => props.contractAmount)
const { md, milestoneOverdue, linkedPlans, planPercent } = useProjectMilestone(
  acceptancesRef,
  plansRef,
  contractAmountRef
)
</script>

<style scoped>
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
</style>
