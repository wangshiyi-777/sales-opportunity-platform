<template>
  <Dialog title="合同状态迁移" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="loading"
    >
      <el-form-item label="合同">{{ contract?.name }}（{{ contract?.code }}）</el-form-item>
      <el-form-item label="当前状态">
        <dict-tag :type="DICT_TYPE.CHANNEL_CONTRACT_STATUS" :value="contract?.status ?? ''" />
      </el-form-item>
      <el-form-item label="目标状态" prop="status">
        <el-select v-model="formData.status" placeholder="请选择目标状态" class="!w-full">
          <el-option
            v-for="option in statusOptions"
            :key="option.value"
            :label="option.label"
            :value="option.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item v-if="formData.status === 'signed'" label="实际签署日期" prop="signedDate">
        <el-date-picker
          v-model="formData.signedDate"
          value-format="YYYY-MM-DD"
          type="date"
          class="!w-full"
        />
      </el-form-item>
      <el-form-item v-if="formData.status === 'signed'" label="签署附件" prop="attachmentFileIds">
        <ChannelUploadFile v-model="formData.attachmentFileIds" :limit="10" />
      </el-form-item>
      <el-form-item v-if="requiresReason" label="变更原因" prop="reason">
        <el-input
          v-model="formData.reason"
          type="textarea"
          :rows="3"
          maxlength="1000"
          show-word-limit
          placeholder="作废或终止时必须填写原因"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="loading" @click="submitForm">确认变更状态</el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import { DICT_TYPE, getStrDictOptions } from '@/utils/dict'
import { ContractApi, Contract } from '@/api/channel/contract'
import ChannelUploadFile from '../components/ChannelUploadFile.vue'
import type { FormRules } from 'element-plus'

defineOptions({ name: 'ChannelContractStatusDialog' })
const message = useMessage()
const dialogVisible = ref(false)
const loading = ref(false)
const contract = ref<Contract>()
const formRef = ref()
const formData = reactive({
  status: '',
  reason: '',
  signedDate: '',
  attachmentFileIds: ''
})
const transitions: Record<string, string[]> = {
  draft: ['pending_sign', 'void'],
  pending_sign: ['signed', 'void'],
  signed: ['terminated']
}
const statusOptions = computed(() =>
  getStrDictOptions(DICT_TYPE.CHANNEL_CONTRACT_STATUS).filter((option) =>
    (transitions[contract.value?.status ?? ''] ?? []).includes(option.value)
  )
)
const requiresReason = computed(() => ['void', 'terminated'].includes(formData.status))
const formRules: FormRules = {
  status: [{ required: true, message: '请选择目标状态', trigger: 'change' }],
  signedDate: [{ required: true, message: '请选择实际签署日期', trigger: 'change' }],
  attachmentFileIds: [{ required: true, message: '请上传签署附件', trigger: 'change' }],
  reason: [
    {
      validator: (_rule, value, callback) =>
        callback(requiresReason.value && !value?.trim() ? new Error('请填写变更原因') : undefined),
      trigger: 'blur'
    }
  ]
}
const open = async (row: Contract) => {
  dialogVisible.value = true
  loading.value = true
  formData.status = ''
  formData.reason = ''
  formData.signedDate = ''
  formData.attachmentFileIds = ''
  formRef.value?.clearValidate()
  try {
    contract.value = row.id ? await ContractApi.getContract(row.id) : row
  } finally {
    loading.value = false
  }
}
const emit = defineEmits<{ success: [] }>()
const submitForm = async () => {
  await formRef.value.validate()
  if (!contract.value?.id || contract.value.lockVersion === undefined) return
  loading.value = true
  try {
    await ContractApi.changeContractStatus({
      id: contract.value.id,
      lockVersion: contract.value.lockVersion,
      status: formData.status,
      reason: formData.reason.trim() || undefined,
      signedDate: formData.status === 'signed' ? formData.signedDate : undefined,
      attachmentFileIds: formData.status === 'signed' ? formData.attachmentFileIds : undefined
    })
    message.success('状态已更新')
    dialogVisible.value = false
    emit('success')
  } finally {
    loading.value = false
  }
}
defineExpose({ open })
</script>
