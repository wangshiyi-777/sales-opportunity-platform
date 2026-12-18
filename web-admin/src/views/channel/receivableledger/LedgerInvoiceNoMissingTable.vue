<template>
  <div>
    <div v-if="rows.length" class="ledger-by-channel">
      <span class="ledger-muted">
        共 {{ rows.length }} 张票待补，合计
        <b>{{ formatWan(total) }}</b>
      </span>
      <el-button link type="primary" size="small" @click="emit('copy')">复制待补清单</el-button>
      <el-button link size="small" @click="emit('export')">导出表格</el-button>
      <span v-if="rows.length >= recordLimit" class="ledger-muted"
        >（已达 {{ recordLimit }} 条上限）</span
      >
    </div>
    <el-table :data="rows" class="ch-table">
      <template #empty>
        <div class="ledger-empty">没有缺发票号的票。导入老账时没记票号的发票会出现在这里。</div>
      </template>
      <el-table-column label="项目 / 渠道" min-width="220">
        <template #default="{ row }">
          <div>{{ row.opportunityName }}</div>
          <div class="ledger-muted">
            {{ row.channelName || '—'
            }}<span v-if="row.contractCode"> · 合同 {{ row.contractCode }}</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="金额" align="right" width="140">
        <template #default="{ row }">{{ formatWan(row.amount) }}</template>
      </el-table-column>
      <el-table-column label="开票日期" align="center" width="180">
        <template #default="{ row }">
          <div>{{ row.issuedDate || '—' }}</div>
          <!-- 越老的票越该先补号：跨年票补号晚了对账要翻两年的账 -->
          <div
            v-if="daysAgo(row.issuedDate) != null && daysAgo(row.issuedDate)! >= 30"
            class="ledger-warning"
          >
            已过 {{ daysAgo(row.issuedDate) }} 天
          </div>
        </template>
      </el-table-column>
      <el-table-column label="操作" align="center" width="120">
        <template #default="{ row }">
          <el-button v-if="canUpdateInvoiceNo" link type="primary" @click="emit('fill', row)"
            >填发票号</el-button
          >
          <span v-else class="ledger-muted">需开票权限</span>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>

<script setup lang="ts">
import type { ReceivableLedgerInvoiceNo } from '@/api/channel/receivableledger'
import { formatWan } from '../components/useChannelFormat'

defineProps<{
  rows: ReceivableLedgerInvoiceNo[]
  total: number
  recordLimit: number
  canUpdateInvoiceNo: boolean
  daysAgo: (value?: number | string | null) => number | null
}>()

const emit = defineEmits<{
  (e: 'copy'): void
  (e: 'export'): void
  (e: 'fill', row: ReceivableLedgerInvoiceNo): void
}>()
</script>

<style lang="scss" scoped>
.ledger-by-channel {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px;
  margin-bottom: 10px;
  font-size: 12px;
}

.ledger-empty {
  padding: 18px 0;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.ledger-muted {
  color: var(--el-text-color-placeholder);
  font-size: 12px;
}

.ledger-warning {
  color: var(--el-color-warning);
}

html[data-ui-edition='liquid'] .ledger-muted {
  color: var(--tx3);
}

html[data-ui-edition='liquid'] .ledger-warning {
  color: var(--warn);
}
</style>
