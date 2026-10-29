<template>
  <Drawer title="登记已开票" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="loading"
    >
      <el-form-item label="开票金额">{{ formatAmount(invoice?.amount) }}</el-form-item>
      <el-form-item label="发票号码" prop="invoiceNo">
        <el-input v-model="formData.invoiceNo" placeholder="请输入发票号码" maxlength="64" />
      </el-form-item>
      <el-form-item label="开票日期" prop="issuedDate">
        <el-date-picker
          v-model="formData.issuedDate"
          type="date"
          value-format="YYYY-MM-DD"
          :disabled-date="(date: Date) => date.getTime() > Date.now()"
          class="!w-full"
        />
      </el-form-item>
      <el-form-item label="发票附件" prop="attachmentFileIds">
        <ChannelUploadFile v-model="formData.attachmentFileIds" :limit="5" />
      </el-form-item>
      <el-alert
        type="info"
        :closable="false"
        title="登记后发票金额与内容不可修改；如有错误请作废/红冲后重开。"
      />
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="loading" @click="submit">确认已开票</el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { InvoiceApi, Invoice } from '@/api/channel/invoice'
import ChannelUploadFile from '../components/ChannelUploadFile.vue'
import { formatAmount } from '../components/useChannelFormat'

defineOptions({ name: 'ChannelInvoiceIssueDialog' })

const message = useMessage()
const dialogVisible = ref(false)
const loading = ref(false)
const formRef = ref()
const invoice = ref<Invoice>()
const formData = reactive({ invoiceNo: '', issuedDate: '', attachmentFileIds: '' })
const formRules = {
  invoiceNo: [{ required: true, message: '请输入发票号码', trigger: 'blur' }],
  issuedDate: [{ required: true, message: '请选择开票日期', trigger: 'change' }]
}

const open = (row: Invoice) => {
  invoice.value = row
  formData.invoiceNo = ''
  formData.issuedDate = new Date().toISOString().slice(0, 10)
  formData.attachmentFileIds = row.attachmentFileIds ?? ''
  dialogVisible.value = true
  nextTick(() => formRef.value?.clearValidate())
}

const emit = defineEmits<{ success: [] }>()
const submit = async () => {
  await formRef.value.validate()
  if (!invoice.value?.id || invoice.value.lockVersion === undefined) return
  loading.value = true
  try {
    await InvoiceApi.issue({
      id: invoice.value.id,
      lockVersion: invoice.value.lockVersion,
      invoiceNo: formData.invoiceNo.trim(),
      issuedDate: formData.issuedDate,
      attachmentFileIds: formData.attachmentFileIds || undefined
    })
    message.success('已登记开票')
    dialogVisible.value = false
    emit('success')
  } finally {
    loading.value = false
  }
}
defineExpose({ open })
</script>
