<template>
  <section id="opp-section-change" class="opp-section">
    <div class="opp-section__head">
      <span class="opp-section__title">变更 {{ changes.length }}</span>
      <el-button
        v-if="projectId"
        v-hasPermi="['channel:change:create']"
        link
        type="primary"
        @click="emit('add', projectId)"
        >新增变更</el-button
      >
    </div>

    <!--
      E-57：金额影响汇总——进行中几单、预计增加多少、已确认累计多少，签合同与做预算时先看这一行。
      只有合同查看权限才出金额；没有就只给条数与状态分布。
    -->
    <div v-if="changes.length" class="chg-brief" :class="{ 'is-none': inProgress.length === 0 }">
      <button type="button" class="chg-brief__toggle" @click="expanded = !expanded">
        <span class="chg-brief__title">
          进行中 {{ inProgress.length }} 个
          <template v-if="showAmount">
            · 预计增加 <b>{{ formatWan(pendingDelta) }}</b>
          </template>
          <template v-if="showAmount && confirmedDelta > 0">
            · 已确认 <b>{{ formatWan(confirmedDelta) }}</b></template
          >
        </span>
        <span v-if="inProgress.length === 0" class="chg-brief__ok">没有卡着的变更</span>
        <span class="chg-brief__more">{{ expanded ? '收起' : '逐单看' }}</span>
      </button>
      <div v-if="expanded && inProgress.length" class="chg-brief__list">
        <div v-for="row in inProgress" :key="row.id!" class="chg-brief__row">
          <span class="chg-brief__name">{{ row.title || '未命名变更' }}</span>
          <dict-tag :type="DICT_TYPE.CHANNEL_CHANGE_STATUS" :value="row.status || ''" />
          <span v-if="showAmount" class="chg-brief__money">{{ formatWan(deltaOf(row)) }}</span>
          <span v-if="row.scheduleDeltaDays" class="chg-brief__days">
            {{ Number(row.scheduleDeltaDays) > 0 ? '+' : '' }}{{ row.scheduleDeltaDays }} 天
          </span>
          <el-button link type="primary" size="small" @click="emit('status', row)"
            >去推进</el-button
          >
        </div>
      </div>
      <div v-if="expanded && !inProgress.length" class="chg-brief__empty">已无进行中的变更</div>
    </div>

    <el-table v-if="changes.length" :data="changes" class="ch-table" size="small">
      <el-table-column label="标题" align="left" prop="title" min-width="180" />
      <el-table-column label="状态" align="center" prop="status">
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_CHANGE_STATUS" :value="scope.row.status" />
        </template>
      </el-table-column>
      <!-- E-57：金额增量单独成列（合同查看权才有），与汇总行同口径 -->
      <el-table-column v-if="showAmount" label="合同金额增减" align="right" width="130">
        <template #default="scope">
          <span
            :class="
              deltaOf(scope.row) > 0 ? 'chg-up' : deltaOf(scope.row) < 0 ? 'chg-down' : 'chg-muted'
            "
          >
            {{ formatWan(deltaOf(scope.row)) }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="评估人天" prop="estimatedManDays" width="100" align="right" />
      <el-table-column label="工期增减" align="right" prop="scheduleDeltaDays" width="100" />
      <el-table-column
        label="提出时间"
        align="center"
        prop="requestedTime"
        :formatter="dateTimeFormatter"
        min-width="160"
      />
      <el-table-column label="操作" width="200">
        <template #default="{ row }">
          <el-button
            v-if="['draft', 'assessing'].includes(row.status)"
            v-hasPermi="['channel:change:update']"
            link
            type="primary"
            @click="emit('edit', row.id)"
            >编辑评估</el-button
          >
          <el-button
            v-if="['draft', 'assessing', 'confirmed'].includes(row.status)"
            v-hasPermi="['channel:change:assess']"
            link
            type="primary"
            @click="emit('status', row)"
          >
            {{
              row.status === 'draft'
                ? '开始评估'
                : row.status === 'assessing'
                  ? '提交确认'
                  : '标记已实施'
            }}
          </el-button>
          <el-button
            v-if="row.status === 'pending_confirmation'"
            v-hasPermi="['channel:change:settle']"
            link
            type="primary"
            @click="emit('status', row, 'confirmed')"
            >确认变更</el-button
          >
        </template>
      </el-table-column>
    </el-table>
  </section>
</template>

<script setup lang="ts">
import type { Change } from '@/api/channel/change'
import { DICT_TYPE } from '@/utils/dict'
import { dateTimeFormatter, formatWan } from '../../components/useChannelFormat'
import { checkPermi } from '@/utils/permission'

const props = defineProps<{ changes: Change[]; projectId?: number }>()
const emit = defineEmits<{
  add: [id: number]
  edit: [id: number]
  status: [row: Change, status?: string]
}>()

// E-57：金额增量与汇总
const expanded = ref(false)
/** 合同金额增减只看合同查看权（与「合同额」列同一口径） */
const showAmount = computed(() => checkPermi(['channel:finance:contract']))

/** 变更对合同的增减：优先用结算报价增量，其次对外报价增量 */
const deltaOf = (row: Change) =>
  Math.round(Number(row.settlementQuoteDelta ?? row.externalQuoteDelta ?? 0) * 100) / 100

/** 进行中 = 还没实施完、也没作废的单（含待客户确认） */
const inProgress = computed(() =>
  props.changes.filter(
    (row) => !['implemented', 'void', 'rejected'].includes(String(row.status ?? ''))
  )
)
const pendingDelta = computed(
  () => Math.round(inProgress.value.reduce((acc, row) => acc + deltaOf(row), 0) * 100) / 100
)
const confirmedDelta = computed(
  () =>
    Math.round(
      props.changes
        .filter((row) => ['confirmed', 'implemented'].includes(String(row.status ?? '')))
        .reduce((acc, row) => acc + deltaOf(row), 0) * 100
    ) / 100
)
</script>

<style scoped src="./section.css"></style>

<style scoped lang="scss">
.chg-brief {
  margin-bottom: 8px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  overflow: hidden;

  &.is-none {
    opacity: 0.85;
  }
}

.chg-brief__toggle {
  display: flex;
  align-items: baseline;
  gap: 8px;
  width: 100%;
  padding: 7px 10px;
  text-align: left;
  background: var(--el-fill-color-lighter);
  border: none;
  cursor: pointer;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.chg-brief__title b {
  color: var(--el-text-color-primary);
  font-variant-numeric: tabular-nums;
}

.chg-brief__ok {
  color: var(--el-color-success);
}

.chg-brief__more {
  margin-left: auto;
  color: var(--el-color-primary);
}

.chg-brief__row {
  display: grid;
  grid-template-columns: minmax(140px, 1.4fr) auto 100px 70px auto;
  gap: 10px;
  align-items: center;
  padding: 5px 10px;
  font-size: 12px;
  border-top: 1px solid var(--el-border-color-lighter);
}

.chg-brief__name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.chg-brief__money,
.chg-brief__days {
  text-align: right;
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-regular);
}

.chg-brief__empty {
  padding: 6px 10px;
  font-size: 12px;
  color: var(--el-text-color-placeholder);
  border-top: 1px solid var(--el-border-color-lighter);
}

.chg-up {
  color: var(--el-color-danger);
}

.chg-down {
  color: var(--el-color-success);
}

.chg-muted {
  color: var(--el-text-color-placeholder);
}
</style>
