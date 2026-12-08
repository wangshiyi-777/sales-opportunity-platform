<template>
  <Drawer v-model="visible" title="登记红字冲销" width="540">
    <el-form label-position="top" class="iro-form">
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="file-text" :size="13" />
          <span>要冲的原蓝票</span>
          <span class="ap-form-group__hint">
            <ChBadge tone="amber" icon="alert">冲销不可撤</ChBadge>
          </span>
        </div>
        <div class="af-cell__body">
          <div class="iro-form__row">
            <span class="iro-form__label"><ChIcon name="file-text" :size="14" />票号与金额</span>
            <span class="iro-form__value">{{ invoice?.invoiceNo || '—' }} · {{ formatAmount(invoice?.amount) }}</span>
          </div>
        </div>
      </section>

      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="file-text" :size="13" />
          <span>红字发票</span>
        </div>
        <div class="ap-form-grid-2 af-grid">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="file-text" :size="13" />红字发票号码</div>
            <el-form-item required>
              <el-input v-model="form.invoiceNo" maxlength="64" placeholder="填红字发票号" />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="calendar" :size="13" />开票日期</div>
            <el-form-item required>
              <el-date-picker v-model="form.issuedDate" value-format="YYYY-MM-DD" type="date" class="!w-full" />
            </el-form-item>
          </div>
        </div>
        <el-form-item required class="iro-form__item--block">
          <template #label>冲销金额</template>
          <el-input v-model="form.amount" placeholder="可部分冲销，按原分摊从后一期向前释放">
            <template #append>元</template>
          </el-input>
          <div v-if="amountWan" class="iro-form__hint">= {{ amountWan }}</div>
        </el-form-item>
      </section>

      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="alert-circle" :size="13" />
          <span>为什么要冲</span>
          <span class="ap-form-group__hint">写清原因，财务与审计都看这里</span>
        </div>
        <el-form-item required class="iro-form__item--block">
          <el-input
            v-model="form.reason"
            type="textarea"
            maxlength="500"
            show-word-limit
            :rows="3"
            placeholder="例如：抬头有误，客户退回重开"
          />
        </el-form-item>
      </section>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="saving" @click="submit">确认红冲</el-button>
      <el-button @click="visible = false">取消</el-button>
    </template>
  </Drawer>
</template>
<script setup lang="ts">
import { InvoiceApi, type Invoice } from '@/api/channel/invoice'
import { formatDate } from '@/utils/formatTime'
import { formatAmount, formatWan } from '../components/useChannelFormat'
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'
import { generateUUID } from '@/utils'

const message = useMessage()
const emit = defineEmits<{ success: [] }>()
const visible = ref(false)
const saving = ref(false)
const invoice = ref<Invoice>()
const form = reactive({ invoiceNo: '', issuedDate: '', amount: '', reason: '', requestKey: '' })
/** 冲销金额实时换算成「万」 */
const amountWan = computed(() => {
  const raw = form.amount
  const num = Number(raw)
  if (!raw || Number.isNaN(num)) return ''
  return formatWan(num)
})
const open = (row: Invoice) => {
  invoice.value = row
  Object.assign(form, { invoiceNo: '', issuedDate: formatDate(new Date(), 'YYYY-MM-DD'),
    amount: '', reason: '', requestKey: 'red-' + generateUUID() })
  visible.value = true
}
const submit = async () => {
  if (!invoice.value?.id || !form.invoiceNo.trim() || !form.issuedDate || !(Number(form.amount) > 0) || !form.reason.trim()) {
    return message.warning('请填写红字发票号码、日期、金额和原因')
  }
  saving.value = true
  try {
    await InvoiceApi.redOffset({ ...form, invoiceId: invoice.value.id })
    message.success('红字冲销已登记')
    visible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}
defineExpose({ open })
</script>

<style lang="scss" scoped>
.iro-form__row {
  display: flex;
  gap: 12px;
  align-items: center;
  min-height: 44px;
  border-top: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));

  &:first-child {
    border-top: 0;
  }
}

.iro-form__label {
  display: flex;
  flex: none;
  gap: 7px;
  align-items: center;
  width: 86px;
  font-size: 12.5px;
  color: var(--ap-ink-2, var(--el-text-color-regular));
}

.iro-form__value {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  font-size: 13px;
  color: var(--ap-ink-1, var(--el-text-color-primary));
  text-overflow: ellipsis;
  white-space: nowrap;
  font-variant-numeric: tabular-nums;
}

.iro-form__item--block {
  margin-bottom: 8px;
}

.iro-form__hint {
  margin-top: 2px;
  font-size: 11.5px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
  font-variant-numeric: tabular-nums;
}

/* 老版：字段轴收起 */
html[data-ui-edition='classic'] .iro-form__row {
  min-height: 0;
  border-top: 0;
}

html[data-ui-edition='classic'] .iro-form__label {
  width: auto;
  margin-right: 8px;
}
</style>
