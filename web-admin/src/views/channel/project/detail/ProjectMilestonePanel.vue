<template>
  <section v-if="visible" id="opp-section-milestone" class="opp-section">
    <div class="opp-section__head">
      <span class="opp-section__title">里程碑</span>
      <span class="opp-section__sub">
        模板：{{ templateName || '默认' }} · {{ milestoneDoneCount }} /
        {{ acceptances.length }} 完成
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
          <i
            :style="{
              width:
                (acceptances.length ? (milestoneDoneCount / acceptances.length) * 100 : 0) + '%'
            }"
          ></i>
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

    <ProjectMilestoneLine
      :acceptances="acceptances"
      :plans="plans"
      :contract-amount="contractAmount"
    />

    <ProjectMilestoneTable
      :acceptances="acceptances"
      :plans="plans"
      :contract-amount="contractAmount"
      @billing="emit('billing', $event)"
      @edit="emit('edit', $event)"
      @start="emit('start', $event)"
      @progress="(m, a) => emit('progress', m, a)"
      @command="(c, m) => emit('command', c, m)"
      @move="(i, d) => emit('move', i, d)"
    />
  </section>
</template>

<script setup lang="ts">
import type { Acceptance } from '@/api/channel/acceptance'
import type { ReceivablePlan } from '@/api/channel/receivableplan'
import { useProjectMilestone } from './useProjectMilestone'
import ProjectMilestoneLine from './ProjectMilestoneLine.vue'
import ProjectMilestoneTable from './ProjectMilestoneTable.vue'

/** 交付组：里程碑概览条 + 横向时间线 + 可编辑表（样稿 ⑨）。只管展示，动作都抛给父组件。 */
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

const acceptancesRef = computed(() => props.acceptances)
const plansRef = computed(() => props.plans)
const contractAmountRef = computed(() => props.contractAmount)
const { milestoneOverdue, nextMilestone, overdueMilestones, milestoneDoneCount } =
  useProjectMilestone(acceptancesRef, plansRef, contractAmountRef)
</script>

<style scoped src="./section.css"></style>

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
