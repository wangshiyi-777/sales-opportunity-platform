<template>
  <section id="opp-section-receivable" class="opp-section">
    <div class="opp-section__head">
      <span class="opp-section__title">应收计划 {{ receivablePlans.length }}</span>
    </div>
    <el-table v-if="receivablePlans.length" :data="receivablePlans" :stripe="true" size="small">
      <el-table-column label="期次" align="center" prop="installmentNo" width="80" />
      <el-table-column label="名称" align="left" prop="name" min-width="180" />
      <el-table-column label="合同" align="left" min-width="160">
        <template #default="scope">{{ contractName(scope.row.contractId) }}</template>
      </el-table-column>
      <el-table-column label="金额" align="right" prop="amount">
        <template #default="scope">{{ formatAmount(scope.row.amount) }}</template>
      </el-table-column>
      <el-table-column label="状态" align="center" prop="status">
        <template #default="scope">
          <dict-tag
            :type="DICT_TYPE.CHANNEL_RECEIVABLE_PLAN_STATUS"
            :value="scope.row.status"
          />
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
        </template>
      </el-table-column>
      <el-table-column label="已开票" align="right" min-width="110">
        <template #default="scope">{{ formatAmount((scope.row.invoicedAmount ?? 0), '') }}</template>
      </el-table-column>
      <el-table-column label="操作" align="center" width="300" fixed="right">
        <template #default="scope">
          <el-button v-if="scope.row.status === 'active'" v-hasPermi="['channel:collection:query']"
            link type="primary" @click="emit('collection', scope.row)">催收</el-button>
          <el-button v-if="scope.row.status === 'active' && scope.row.contractId" link type="primary"
            v-hasPermi="['channel:receivable-plan:query']" @click="emit('chase', scope.row)">催办</el-button>
          <el-button v-if="scope.row.status === 'active' && canCostAccounting" link type="primary"
            @click="emit('collection', scope.row, 'deduction')">平账</el-button>
          <!-- 二期：给财务下指令（不直接开票/核销，交给财务在工作台处理） -->
          <el-button
            v-if="scope.row.status === 'active'"
            link
            type="primary"
            v-hasPermi="['channel:finance:instruction:create']"
            @click="emit('instruction', scope.row, 'issue_invoice')"
          >
            通知开票
          </el-button>
          <el-button
            v-if="scope.row.status === 'active'"
            link
            type="primary"
            v-hasPermi="['channel:finance:instruction:create']"
            @click="emit('instruction', scope.row, 'check_receipt')"
          >
            请查到账
          </el-button>
          <el-button
            v-if="
              scope.row.status === 'active' &&
              (scope.row.invoicedAmount ?? 0) < Number(scope.row.amount)
            "
            link
            type="primary"
            v-hasPermi="['channel:invoice:create']"
            @click="
              emit('invoice', scope.row)
            "
          >
            开票
          </el-button>
        </template>
      </el-table-column>
    </el-table>
  </section>
</template>

<script setup lang="ts">
import type { ReceivablePlan } from '@/api/channel/receivableplan'
import { DICT_TYPE } from '@/utils/dict'
import { formatAmount } from '../../components/useChannelFormat'
import { useChannelPerm } from '../../components/useChannelPerm'

defineProps<{ receivablePlans: ReceivablePlan[]; contractName: (id?: number) => string }>()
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
</script>

<style scoped src="./section.css"></style>
