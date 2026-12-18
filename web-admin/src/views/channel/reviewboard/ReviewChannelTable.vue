<template>
  <section class="card">
    <div class="card-head">
      <b>按渠道</b>
      <span class="card-head__hint">{{
        canLedger ? '累计口径：本方合同 / 已收 / 渠道还款 / 还欠' : '累计口径：本方合同 / 已收'
      }}</span>
    </div>
    <div
      class="rv-table-wrap"
      :class="{ cd: isLiquid }"
      :data-glass="isLiquid ? 'table' : undefined"
    >
      <el-table :data="channelRows" class="ch-table" size="small">
        <el-table-column label="渠道" min-width="140">
          <template #default="{ row }">
            <span
              class="chan-link"
              :class="{ 'is-plain': !canLedger }"
              @click="openLedger(row.channelPartyId)"
            >
              {{ row.channelName || '未指定渠道' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="签约" align="right" width="110">
          <template #default="{ row }">
            <span class="drill-num" @click="openChannelDrill(row)">{{
              formatWan(row.contractAmount)
            }}</span>
          </template>
        </el-table-column>
        <el-table-column label="回款" align="right" width="110">
          <template #default="{ row }">
            <span class="drill-num" @click="openChannelDrill(row)">{{
              formatWan(row.receivedAmount)
            }}</span>
          </template>
        </el-table-column>
        <el-table-column v-if="canLedger" label="电信还款" align="right" width="110">
          <template #default="{ row }">{{ formatWan(row.repaidAmount) }}</template>
        </el-table-column>
        <el-table-column v-if="canLedger" label="月底还欠" align="right" width="140">
          <template #default="{ row }">
            <!-- 只有还款、没有在账项目的渠道：不给负值，显示「未分配」 -->
            <span v-if="isRepaymentOnlyRow(row)" class="muted-line"
              >未分配 {{ formatWan(row.repaidAmount) }}</span
            >
            <span v-else :class="{ 'is-danger': Number(row.outstandingAmount) > 0 }">
              {{ formatWan(row.outstandingAmount) }}
            </span>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="还没有渠道数据" :image-size="70" />
        </template>
      </el-table>
    </div>
  </section>
</template>

<script setup lang="ts">
import { formatWan } from '../components/useChannelFormat'
import type { DebtSummary } from '@/api/channel/debt'

/**
 * 复盘「按渠道」累计表（从 reviewboard/index.vue 机械抽出，结构与类名原样搬）：
 * 渠道 / 签约 / 回款 / 电信还款 / 月底还欠；点渠道或数字分别跳到台账与该渠道下钻。
 */
defineOptions({ name: 'ReviewChannelTable' })

defineProps<{ isLiquid: boolean; canLedger: boolean; channelRows: DebtSummary[] }>()
const emit = defineEmits<{
  openLedger: [channelPartyId?: number | null]
  openChannelDrill: [
    row: {
      channelPartyId?: number | null
      channelName?: string | null
      contractAmount?: number
      receivedAmount?: number
    }
  ]
}>()

/** 只有还款、没有可见项目的渠道行：还欠不给负值，改说「已还未分配」 */
const isRepaymentOnlyRow = (row: DebtSummary) =>
  Number(row.projectCount ?? 0) === 0 && Number(row.repaidAmount ?? 0) > 0

const openLedger = (channelPartyId?: number | null) => emit('openLedger', channelPartyId)
const openChannelDrill = (row: DebtSummary) =>
  emit('openChannelDrill', {
    channelPartyId: row.channelPartyId,
    channelName: row.channelName,
    contractAmount: row.contractAmount,
    receivedAmount: row.receivedAmount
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
  align-items: baseline;
  gap: 10px;
  margin-bottom: 8px;

  &__hint {
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }
}

.chan-link {
  color: var(--el-color-primary);
  cursor: pointer;
}

.chan-link.is-plain {
  color: var(--el-text-color-primary);
  cursor: default;
}

.muted-line {
  padding: 6px 0;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.is-danger {
  color: var(--el-color-danger);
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

html[data-ui-edition='liquid'] .chan-link {
  color: var(--tx);
}

html[data-ui-edition='liquid'] .chan-link:hover {
  color: var(--ac);
}

html[data-ui-edition='liquid'] .chan-link.is-plain {
  color: var(--tx);
}

html[data-ui-edition='liquid'] .card-head__hint,
html[data-ui-edition='liquid'] .muted-line {
  color: var(--tx3);
}

html[data-ui-edition='liquid'] .is-danger {
  color: var(--bad);
}

html[data-ui-edition='liquid'] .rv-table-wrap {
  padding: 6px 8px;
  background: transparent;
  border-radius: var(--r);
}

html[data-ui-edition='liquid'] .card.cd {
  padding: 14px 16px;
  background: transparent;
  border: 0;
  border-top: 0;
  border-radius: var(--r);
}
.drill-num {
  cursor: pointer;
  border-bottom: 1px dashed transparent;

  &:hover {
    color: var(--el-color-primary);
    border-bottom-color: var(--el-color-primary-light-5);
  }
}

html[data-ui-edition='liquid'] .drill-num {
  font-variant-numeric: tabular-nums;
  font-feature-settings: 'tnum' 1;
  border-bottom-color: transparent;
}

html[data-ui-edition='liquid'] .drill-num:hover {
  color: var(--ac);
  border-bottom-color: var(--ac);
}
</style>
