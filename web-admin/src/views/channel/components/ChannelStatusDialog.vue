<template>
  <Dialog :title="title" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="loading"
    >
      <el-form-item label="业务对象">{{ row?.name || row?.id }}</el-form-item>
      <el-form-item label="当前状态">
        <dict-tag :type="dictType" :value="row?.status ?? ''" />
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
      <el-form-item v-if="showSignedDate" label="实际签署日期" prop="signedDate">
        <el-date-picker
          v-model="formData.signedDate"
          value-format="YYYY-MM-DD"
          type="date"
          class="!w-full"
        />
      </el-form-item>
      <el-form-item v-if="showSignedDate" label="签署附件" prop="attachmentFileIds">
        <ChannelUploadFile v-model="formData.attachmentFileIds" :limit="10" />
      </el-form-item>
      <el-form-item v-if="showEvidence" label="确认依据" prop="confirmationEvidence">
        <el-input
          v-model="formData.confirmationEvidence"
          type="textarea"
          :rows="3"
          maxlength="1000"
          show-word-limit
          placeholder="请填写客户确认依据或答复"
        />
      </el-form-item>
      <el-form-item v-if="requiresReason" label="变更原因" prop="reason">
        <el-input
          v-model="formData.reason"
          type="textarea"
          :rows="3"
          maxlength="1000"
          show-word-limit
          placeholder="请填写变更/作废原因"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="loading" @click="submitForm">确认变更</el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import { getStrDictOptions } from '@/utils/dict'
import type { ChannelStatusRequest } from '@/api/channel/common'
import ChannelUploadFile from './ChannelUploadFile.vue'
import type { FormRules } from 'element-plus'

defineOptions({ name: 'ChannelStatusDialog' })

interface StatusRow {
  id?: number
  lockVersion?: number
  status?: string
  name?: string
}

const props = withDefaults(
  defineProps<{
    title?: string
    dictType: string
    api: (data: ChannelStatusRequest) => Promise<unknown>
    transitions?: Record<string, string[]>
    requireReasonFor?: string[]
    requireEvidenceFor?: string[]
    requireSignedDateFor?: string[]
  }>(),
  {
    title: '状态变更',
    requireReasonFor: () => ['void', 'terminated', 'cancelled', 'rejected', 'lost'],
    requireEvidenceFor: () => [],
    requireSignedDateFor: () => []
  }
)

const message = useMessage()
const dialogVisible = ref(false)
const loading = ref(false)
const row = ref<StatusRow>()
const formRef = ref()
const formData = reactive({
  status: '',
  reason: '',
  confirmationEvidence: '',
  signedDate: '',
  attachmentFileIds: ''
})

const statusOptions = computed(() => {
  const all = getStrDictOptions(props.dictType)
  const allowed = props.transitions?.[row.value?.status ?? '']
  if (!allowed) return all.filter((option) => option.value !== row.value?.status)
  return all.filter((option) => allowed.includes(option.value))
})
const requiresReason = computed(() => props.requireReasonFor.includes(formData.status))
const showEvidence = computed(() => props.requireEvidenceFor.includes(formData.status))
const showSignedDate = computed(() => props.requireSignedDateFor.includes(formData.status))
const formRules: FormRules = {
  status: [{ required: true, message: '请选择目标状态', trigger: 'change' }],
  signedDate: [
    {
      validator: (_rule, value, callback) =>
        callback(showSignedDate.value && !value ? new Error('请选择实际签署日期') : undefined),
      trigger: 'change'
    }
  ],
  attachmentFileIds: [
    {
      validator: (_rule, value, callback) =>
        callback(showSignedDate.value && !value ? new Error('请上传签署附件') : undefined),
      trigger: 'change'
    }
  ],
  confirmationEvidence: [
    {
      validator: (_rule, value, callback) =>
        callback(showEvidence.value && !value?.trim() ? new Error('请填写确认依据') : undefined),
      trigger: 'blur'
    }
  ],
  reason: [
    {
      validator: (_rule, value, callback) =>
        callback(requiresReason.value && !value?.trim() ? new Error('请填写变更原因') : undefined),
      trigger: 'blur'
    }
  ]
}

/**
 * @param data 业务记录（需含 id、lockVersion、status）
 * @param presetStatus 指定目标状态（来自「发送」「确认」等按钮），不传则由用户在下拉中选择
 */
const open = (data: StatusRow, presetStatus?: string) => {
  dialogVisible.value = true
  row.value = data
  formData.status = ''
  formData.reason = ''
  formData.confirmationEvidence = ''
  formData.signedDate = ''
  formData.attachmentFileIds = ''
  formRef.value?.clearValidate()
  // 目标状态唯一时自动选中，减少一次点击
  nextTick(() => {
    const options = statusOptions.value
    if (presetStatus && options.some((option) => option.value === presetStatus)) {
      formData.status = presetStatus
    } else if (options.length === 1) {
      formData.status = options[0].value
    }
  })
}
const emit = defineEmits<{ success: [] }>()
const submitForm = async () => {
  await formRef.value.validate()
  if (!row.value?.id || row.value.lockVersion === undefined) return
  loading.value = true
  try {
    await props.api({
      id: row.value.id,
      lockVersion: row.value.lockVersion,
      status: formData.status,
      reason: requiresReason.value ? formData.reason.trim() : undefined,
      confirmationEvidence: showEvidence.value ? formData.confirmationEvidence.trim() : undefined,
      signedDate: showSignedDate.value ? formData.signedDate : undefined,
      attachmentFileIds: showSignedDate.value ? formData.attachmentFileIds : undefined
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
