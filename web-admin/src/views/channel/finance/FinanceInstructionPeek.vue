<template>
  <!--
    E-58：财务看板点某一条指令 → 右侧详情：项目、报称金额、备注、提交时间，以及「去处理」。
    「去处理」跳到对应台账（开票 / 回款台账），财务那边有按件处理的完整表单。
  -->
  <el-drawer v-model="visible" title="指令详情" size="380px" append-to-body>
    <div v-if="item" class="fd">
      <div class="fd__head">
        <span class="fd__type">{{ typeLabel }}</span>
        <b class="fd__amount">{{ item.requested_amount == null ? '—' : formatWan(item.requested_amount) }}</b>
      </div>
      <dl class="fd__list">
        <div class="fd__row"><dt>项目</dt><dd>{{ item.opportunity_name || '—' }}</dd></div>
        <div class="fd__row"><dt>合同</dt><dd>{{ item.contract_name || item.contract_code || '—' }}</dd></div>
        <div v-if="item.plan_name" class="fd__row"><dt>期次</dt><dd>{{ item.plan_name }}</dd></div>
        <div v-if="item.plan_outstanding != null" class="fd__row">
          <dt>本期还差</dt><dd class="fd__num">{{ formatWan(item.plan_outstanding) }}</dd>
        </div>
        <div class="fd__row"><dt>提交时间</dt><dd>{{ item.create_time ? String(item.create_time).replace('T', ' ').slice(0, 16) : '—' }}</dd></div>
        <div class="fd__row"><dt>等了</dt><dd>{{ waitDays == null ? '—' : `${waitDays} 天` }}</dd></div>
        <div v-if="item.requester_note" class="fd__row fd__row--block">
          <dt>商务说明</dt><dd class="fd__note">{{ item.requester_note }}</dd>
        </div>
      </dl>
      <div class="fd__tip">「去处理」会切到对应台账，那里有带核数提示的完整处理表单。</div>
    </div>
    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
      <el-button type="primary" @click="go">去处理</el-button>
    </template>
  </el-drawer>
</template>

<script setup lang="ts">
import { INSTRUCTION_TYPE_LABELS, type FinanceInstruction } from '@/api/channel/financeinstruction'
import { formatWan } from '../components/useChannelFormat'

defineOptions({ name: 'FinanceInstructionPeek' })

const visible = ref(false)
const item = ref<FinanceInstruction | null>(null)

const emit = defineEmits<{ (e: 'go', key: 'invoice' | 'receivable-ledger'): void }>()

const typeLabel = computed(() =>
  item.value ? (INSTRUCTION_TYPE_LABELS[item.value.instruction_type] ?? item.value.instruction_type) : ''
)

const waitDays = computed(() => {
  const time = item.value?.create_time
  if (!time) return null
  const then = new Date(time).getTime()
  if (Number.isNaN(then)) return null
  return Math.max(0, Math.floor((Date.now() - then) / 86400000))
})

const open = (row: FinanceInstruction) => {
  item.value = row
  visible.value = true
}

const go = () => {
  emit('go', item.value?.instruction_type === 'check_receipt' ? 'receivable-ledger' : 'invoice')
  visible.value = false
}

defineExpose({ open })
</script>

<style scoped lang="scss">
.fd__head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 10px;
  padding-bottom: 8px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.fd__type {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.fd__amount {
  font-size: 20px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.fd__list {
  margin: 0;
}

.fd__row {
  display: grid;
  grid-template-columns: 84px minmax(0, 1fr);
  gap: 8px;
  padding: 5px 0;
  font-size: 13px;

  dt {
    color: var(--el-text-color-secondary);
    font-size: 12px;
  }

  dd {
    margin: 0;
    color: var(--el-text-color-primary);
    overflow: hidden;
    text-overflow: ellipsis;
  }
}

.fd__row--block {
  grid-template-columns: 1fr;
}

.fd__num {
  font-variant-numeric: tabular-nums;
}

.fd__note {
  white-space: pre-wrap;
  font-size: 13px;
}

.fd__tip {
  margin-top: 10px;
  font-size: 12px;
  color: var(--el-text-color-placeholder);
}
</style>
