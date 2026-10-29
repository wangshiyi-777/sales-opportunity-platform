<template>
  <Dialog title="核销冲销" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="loading"
    >
      <el-form-item label="核销记录">{{ row?.id }}</el-form-item>
      <el-form-item label="冲销原因" prop="reason">
        <el-input
          v-model="formData.reason"
          type="textarea"
          :rows="3"
          maxlength="1000"
          show-word-limit
          placeholder="请填写冲销原因"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="loading" @click="submitForm">确认冲销</el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import { ReceiptAllocationApi, ReceiptAllocation } from '@/api/channel/receiptallocation'
import type { FormRules } from 'element-plus'

defineOptions({ name: 'ChannelReceiptAllocationReverseDialog' })
const message = useMessage()
const dialogVisible = ref(false)
const loading = ref(false)
const row = ref<ReceiptAllocation>()
const formRef = ref()
const formData = reactive({ reason: '' })
const formRules: FormRules = {
  reason: [{ required: true, message: '请填写冲销原因', trigger: 'blur' }]
}
const open = (data: ReceiptAllocation) => {
  dialogVisible.value = true
  row.value = data
  formData.reason = ''
  formRef.value?.clearValidate()
}
const emit = defineEmits<{ success: [] }>()
const submitForm = async () => {
  await formRef.value.validate()
  if (!row.value?.id) return
  loading.value = true
  try {
    await ReceiptAllocationApi.reverseReceiptAllocation({
      id: row.value.id,
      reason: formData.reason.trim()
    })
    message.success('已冲销')
    dialogVisible.value = false
    emit('success')
  } finally {
    loading.value = false
  }
}
defineExpose({ open })
</script>
