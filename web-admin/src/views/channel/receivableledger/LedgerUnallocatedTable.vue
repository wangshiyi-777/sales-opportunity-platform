<template>
  <div>
    <div v-if="rows.length" class="ledger-by-channel">
      <span class="ledger-muted">
        共 {{ rows.length }} 笔，未核销合计
        <b>{{ formatWan(total) }}</b>
      </span>
      <!-- 拖得最久的一笔挂了多少天：钱到账没核销，越久越容易在对账时被漏掉 -->
      <span v-if="oldestDays > 0" class="ledger-warning"> 最长一笔已挂 {{ oldestDays }} 天 </span>
      <el-button link type="primary" size="small" @click="emit('copy')">复制清单</el-button>
      <el-button link size="small" @click="emit('export')">导出表格</el-button>
      <span v-if="rows.length >= recordLimit" class="ledger-muted"
        >（已达 {{ recordLimit }} 条上限，请先处理一部分）</span
      >
    </div>
    <el-table :data="rows" class="ch-table">
      <template #empty>
        <div class="ledger-empty">没有挂着没核销的到账。收到的钱都已核到应收期次上了。</div>
      </template>
      <el-table-column label="项目" prop="opportunityName" min-width="200" />
      <el-table-column label="到账金额" align="right" width="140">
        <template #default="{ row }">{{ formatWan(row.amount) }}</template>
      </el-table-column>
      <el-table-column label="未核销" align="right" width="140">
        <template #default="{ row }">
          <span class="ledger-danger">{{ formatWan(row.unallocated) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="能核到哪" align="center" width="150">
        <template #default="{ row }">
          <span v-if="Number(row.openPlanCount) > 0" class="ledger-muted">
            还有 {{ row.openPlanCount }} 期没收清
          </span>
          <span v-else class="ledger-warning">还没排应收计划</span>
        </template>
      </el-table-column>
      <el-table-column label="到账时间" align="center" width="180">
        <template #default="{ row }">
          <div>{{ formatDateTime(row.receivedTime) }}</div>
          <!-- 当天到账：第一行已是今天的日期，第二行「今天」多余，直接隐藏 -->
          <div
            v-if="daysAgo(row.receivedTime) != null && daysAgo(row.receivedTime) !== 0"
            class="ledger-muted ledger-days__ago"
          >
            {{ daysAgo(row.receivedTime) }} 天前
          </div>
        </template>
      </el-table-column>
      <el-table-column label="操作" align="center" width="100">
        <template #default="{ row }">
          <el-button link type="primary" @click="emit('allocate', row)">核销</el-button>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>

<script setup lang="ts">
import type { ReceivableLedgerUnallocated } from '@/api/channel/receivableledger'
import { formatWan, formatDateTime } from '../components/useChannelFormat'

defineProps<{
  rows: ReceivableLedgerUnallocated[]
  total: number
  oldestDays: number
  recordLimit: number
  daysAgo: (value?: number | string | null) => number | null
}>()

const emit = defineEmits<{
  (e: 'copy'): void
  (e: 'export'): void
  (e: 'allocate', row: ReceivableLedgerUnallocated): void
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

.ledger-danger {
  color: var(--el-color-danger);
}

.ledger-warning {
  color: var(--el-color-warning);
}

html[data-ui-edition='liquid'] .ledger-muted,
html[data-ui-edition='liquid'] .ledger-days__ago {
  color: var(--tx3);
}

html[data-ui-edition='liquid'] .ledger-danger {
  color: var(--bad);
}

html[data-ui-edition='liquid'] .ledger-warning {
  color: var(--warn);
}

html[data-ui-edition='liquid'] .ledger-days__ago {
  white-space: nowrap;
}
</style>
