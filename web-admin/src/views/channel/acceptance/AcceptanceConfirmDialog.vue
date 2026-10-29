<template>
  <Dialog title="记录验收结果" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="loading"
    >
      <el-form-item label="验收记录">{{ row?.name }}</el-form-item>
      <el-form-item label="验收结果" prop="status">
        <el-radio-group v-model="formData.status">
          <el-radio value="passed">通过</el-radio>
          <el-radio value="failed">不通过</el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="验收结论" prop="result">
        <el-input
          v-model="formData.result"
          type="textarea"
          :rows="3"
          maxlength="1000"
          show-word-limit
          placeholder="请填写验收结论或待整改项"
        />
      </el-form-item>
      <el-form-item v-if="formData.status === 'passed'" label="付款到期日" prop="paymentDueDate">
        <el-date-picker
          v-model="formData.paymentDueDate"
          value-format="YYYY-MM-DD"
          type="date"
          class="!w-full"
        />
      </el-form-item>
      <el-form-item label="验收附件" prop="attachmentFileIds">
        <ChannelUploadFile v-model="formData.attachmentFileIds" :limit="10" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="loading" @click="submitForm">记录验收</el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import { AcceptanceApi, Acceptance } from '@/api/channel/acceptance'
import ChannelUploadFile from '../components/ChannelUploadFile.vue'
import type { FormRules } from 'element-plus'

defineOptions({ name: 'ChannelAcceptanceConfirmDialog' })
const message = useMessage()
const dialogVisible = ref(false)
const loading = ref(false)
const row = ref<Acceptance>()
const formRef = ref()
const formData = reactive({
  status: 'passed',
  result: '',
  paymentDueDate: '',
  attachmentFileIds: ''
})
const formRules: FormRules = {
  status: [{ required: true, message: '请选择验收结果', trigger: 'change' }],
  result: [{ required: true, message: '请填写验收结论', trigger: 'blur' }]
}
const open = (data: Acceptance) => {
  dialogVisible.value = true
  row.value = data
  formData.status = 'passed'
  formData.result = data.result ?? ''
  formData.paymentDueDate = ''
  formData.attachmentFileIds = data.attachmentFileIds ?? ''
  formRef.value?.clearValidate()
}
const emit = defineEmits<{ success: [] }>()
const submitForm = async () => {
  await formRef.value.validate()
  if (!row.value?.id) return
  loading.value = true
  try {
    await AcceptanceApi.confirmAcceptance({
      id: row.value.id,
      status: formData.status,
      result: formData.result.trim(),
      paymentDueDate:
        formData.status === 'passed' ? formData.paymentDueDate || undefined : undefined,
      attachmentFileIds: formData.attachmentFileIds || undefined
    })
    message.success('验收结果已记录')
    dialogVisible.value = false
    emit('success')
  } finally {
    loading.value = false
  }
}
defineExpose({ open })
</script>
