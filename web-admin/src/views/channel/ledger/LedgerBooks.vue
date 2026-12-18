<template>
  <!-- 账目（位于 ledger__main 玻璃卡内部，用标题 + 细分割线，不套第二层玻璃卡） -->
  <div class="card">
    <div class="card-head">
      <b>账目</b>
      <el-radio-group v-model="ledgerTab" size="small">
        <el-radio-button value="flow">流水</el-radio-button>
        <el-radio-button value="project">按项目</el-radio-button>
      </el-radio-group>
      <span class="card-head__hint">还款只冲总额，不分项目</span>
    </div>

    <el-table v-if="ledgerTab === 'flow'" :data="ledgerRows" class="ch-table" size="small">
      <el-table-column label="日期" width="100" prop="date" />
      <el-table-column label="类型" width="120">
        <template #default="{ row }">
          <span :class="'flow-type is-' + row.tone">{{ row.type }}</span>
        </template>
      </el-table-column>
      <el-table-column label="说明" min-width="200">
        <template #default="{ row }">
          <span>{{ row.desc }}</span>
          <el-tag v-if="row.tag" size="small" type="info" class="ml-6px">{{ row.tag }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="金额" width="130" align="right">
        <template #default="{ row }">
          <span :class="row.amount < 0 ? 'is-success' : row.amount > 0 ? 'is-danger' : ''">
            {{ row.amount > 0 ? '+' : '' }}{{ formatWan(row.amount) }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="余额" width="110" align="right">
        <template #default="{ row }">
          {{ row.noBalance ? '—' : formatWan(row.balance) }}
        </template>
      </el-table-column>
      <template #empty>
        <el-empty
          description="还没有流水：登记还款、通道费、留存利润后会出现在这里"
          :image-size="70"
        />
      </template>
    </el-table>

    <el-table v-else :data="projects" class="ch-table" size="small">
      <el-table-column v-bind="isLiquid ? { minWidth: 118 } : { minWidth: 200 }" label="项目">
        <template #default="{ row }">
          <span class="proj-link" @click="emit('openProject', row.opportunityId)">
            {{ row.opportunityName }}
          </span>
        </template>
      </el-table-column>
      <el-table-column
        v-bind="isLiquid ? { width: 72 } : { width: 110 }"
        label="成本价"
        align="right"
      >
        <template #default="{ row }">{{ formatWan(row.costPrice) }}</template>
      </el-table-column>
      <el-table-column
        v-bind="isLiquid ? { width: 72 } : { width: 110 }"
        label="约定价"
        align="right"
      >
        <template #default="{ row }">{{ formatWan(row.agreedPrice) }}</template>
      </el-table-column>
      <el-table-column
        v-bind="isLiquid ? { width: 72 } : { width: 110 }"
        label="本方合同"
        align="right"
      >
        <template #default="{ row }">{{ formatWan(row.contractAmount) }}</template>
      </el-table-column>
      <el-table-column
        v-bind="isLiquid ? { width: 72 } : { width: 110 }"
        label="已收"
        align="right"
      >
        <template #default="{ row }">{{ formatWan(row.receivedAmount) }}</template>
      </el-table-column>
      <el-table-column
        v-bind="isLiquid ? { width: 72 } : { width: 110 }"
        label="还欠"
        align="right"
      >
        <template #default="{ row }">
          <!-- F-27：两项差额都没算出来时显示「待算」，不把 NULL 当 0 写成「0」 -->
          <span v-if="!hasGap(row)" class="is-warning" :title="gapHint(row)">待算</span>
          <span v-else :class="{ 'is-danger': owedOf(row) > 0 }">{{ formatWan(owedOf(row)) }}</span>
        </template>
      </el-table-column>
      <el-table-column
        v-bind="isLiquid ? { width: 112, showOverflowTooltip: true } : { width: 130 }"
        :label="isLiquid ? '待补' : '缺价格'"
      >
        <template #default="{ row }">
          <!-- 悬停补全说明只在新版加，老版保持 HEAD 无 title -->
          <span v-if="row.missing" class="is-warning" :title="isLiquid ? row.missing : undefined">{{
            row.missing
          }}</span>
          <span v-else>—</span>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty description="这个渠道名下还没有项目" :image-size="70" />
      </template>
    </el-table>
  </div>
</template>

<script setup lang="ts">
import { formatWan } from '../components/useChannelFormat'
import type { DebtProject } from '@/api/channel/debt'

/**
 * 渠道账「账目」卡（从 ledger/index.vue 机械抽出，结构与类名原样搬）：
 * 流水 / 按项目两个视图；缺价「待算」口径与父组件一致，点项目名进项目详情。
 */
defineOptions({ name: 'LedgerBooks' })

const model = defineModel<{ ledgerTab: 'flow' | 'project' }>({
  default: () => ({ ledgerTab: 'project' })
})
defineProps<{
  isLiquid: boolean
  ledgerRows: any[]
  projects: DebtProject[]
  hasGap: (project: DebtProject) => boolean
  gapHint: (project: DebtProject) => string
  owedOf: (project: DebtProject) => number
}>()
const emit = defineEmits<{ openProject: [opportunityId: number] }>()

const ledgerTab = computed({
  get: () => model.value.ledgerTab,
  set: (v: 'flow' | 'project') => (model.value = { ledgerTab: v })
})
</script>

<style scoped lang="scss">
.card {
  padding: 12px;
  margin-bottom: 12px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
}

.card-head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 8px;

  &__hint {
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }
}

.line {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
  padding: 4px 0;
  font-size: 13px;

  &__main {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &__date {
    font-variant-numeric: tabular-nums;
    color: var(--el-text-color-secondary);
  }

  &__side {
    flex-shrink: 0;
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }
}

.proj-link {
  color: var(--el-color-primary);
  cursor: pointer;
}

.flow-type {
  &.is-danger {
    color: var(--el-color-danger);
  }

  &.is-success {
    color: var(--el-color-success);
  }

  &.is-warning {
    color: var(--el-color-warning-dark-2);
  }

  &.is-primary {
    color: var(--el-color-primary);
  }
}

.is-primary {
  color: var(--el-color-primary);
}

.muted-line {
  padding: 6px 0;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.is-danger {
  color: var(--el-color-danger);
}

.is-success {
  color: var(--el-color-success);
}

.is-warning {
  color: var(--el-color-warning-dark-2);
}

html[data-ui-edition='liquid'] .card {
  padding: 12px 0 0;
  margin-bottom: 12px;
  border: 0;
  border-top: 1px solid var(--line);
  border-radius: 0;
}

html[data-ui-edition='liquid'] .card-head b {
  font-size: 15px;
  font-weight: 600;
  color: var(--tx);
}

html[data-ui-edition='liquid'] .card-head__hint,
html[data-ui-edition='liquid'] .muted-line,
html[data-ui-edition='liquid'] .line__side,
html[data-ui-edition='liquid'] .line__date {
  color: var(--tx3);
}

html[data-ui-edition='liquid'] .line__main {
  color: var(--tx);
}

html[data-ui-edition='liquid'] .proj-link {
  color: var(--tx);
}

html[data-ui-edition='liquid'] .proj-link:hover {
  color: var(--ac);
}

html[data-ui-edition='liquid'] .flow-type.is-danger,
html[data-ui-edition='liquid'] .is-danger {
  color: var(--bad);
}

html[data-ui-edition='liquid'] .flow-type.is-success,
html[data-ui-edition='liquid'] .is-success {
  color: var(--ok);
}

html[data-ui-edition='liquid'] .flow-type.is-warning,
html[data-ui-edition='liquid'] .is-warning {
  color: var(--warn);
}

html[data-ui-edition='liquid'] .flow-type.is-primary,
html[data-ui-edition='liquid'] .is-primary {
  color: var(--ac);
}

html[data-ui-edition='liquid'] .card[data-glass='table'] {
  background: transparent;
  border-radius: var(--r);
}
</style>
