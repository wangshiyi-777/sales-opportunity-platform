<template>
  <Drawer v-model="visible" title="登记红字冲销" width="540">
    <el-form label-position="top">
      <el-form-item label="原蓝票">{{ invoice?.invoiceNo }} · {{ formatAmount(invoice?.amount) }}</el-form-item>
      <el-form-item label="红字发票号码" required><el-input v-model="form.invoiceNo" maxlength="64" /></el-form-item>
      <el-form-item label="开票日期" required><el-date-picker v-model="form.issuedDate" value-format="YYYY-MM-DD" /></el-form-item>
      <el-form-item label="冲销金额" required>
        <el-input v-model="form.amount" placeholder="可部分冲销，按原分摊从后一期向前释放"><template #append>元</template></el-input>
      </el-form-item>
      <el-form-item label="冲销原因" required><el-input v-model="form.reason" type="textarea" maxlength="500" /></el-form-item>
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
import { formatAmount } from '../components/useChannelFormat'
import { generateUUID } from '@/utils'

const message = useMessage()
const emit = defineEmits<{ success: [] }>()
const visible = ref(false)
const saving = ref(false)
const invoice = ref<Invoice>()
const form = reactive({ invoiceNo: '', issuedDate: '', amount: '', reason: '', requestKey: '' })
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
