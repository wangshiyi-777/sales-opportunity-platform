<template>
  <Dialog :title="dialogTitle" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="formLoading"
    >
      <el-form-item label="本方合同" prop="contractId">
        <ContractSelect
          v-model="formData.contractId"
          kind="own"
          :disabled="formType === 'update'"
          placeholder="搜索已签署/已终止的本方合同"
        />
      </el-form-item>
      <el-form-item label="调整单编码" prop="code">
        <el-input v-model="formData.code" placeholder="请输入调整单编码" />
      </el-form-item>
      <el-form-item label="合同增减额" prop="amountDelta">
        <el-input v-model="formData.amountDelta" placeholder="允许负数，最多两位小数">
          <template #append>元</template>
        </el-input>
        <div v-if="amountWan" class="mt-2px text-12px text-[#5C6066]">= {{ amountWan }}</div>
      </el-form-item>
      <el-form-item label="调整原因" prop="reason">
        <el-input v-model="formData.reason" type="textarea" :rows="3" />
      </el-form-item>
      <el-form-item label="调整依据附件" prop="attachmentFileIds">
        <ChannelUploadFile v-model="formData.attachmentFileIds" :limit="10" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="formLoading" @click="submitForm">
        {{ formType === 'update' ? '保存修改' : '新增调整草稿' }}
      </el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import { ContractAdjustmentApi, ContractAdjustment } from '@/api/channel/contractadjustment'
import ContractSelect from '../components/ContractSelect.vue'

import ChannelUploadFile from '../components/ChannelUploadFile.vue'
import { formatWan } from '../components/useChannelFormat'
defineOptions({ name: 'ChannelContractAdjustmentForm' })
const message = useMessage()
const dialogVisible = ref(false)
const dialogTitle = ref('')
const formLoading = ref(false)
const formType = ref<'create' | 'update'>('create')
const formRef = ref()
const moneyRule = {
  pattern: /^-?\d{1,16}(\.\d{1,2})?$/,
  message: '请输入金额，最多两位小数',
  trigger: 'blur'
}
const formData = ref<ContractAdjustment>({ status: 'draft' })
/** 合同增减额实时换算成「万」，避免用户数位数（25 的表单规范） */
const amountWan = computed(() => {
  const raw = formData.value.amountDelta
  const num = Number(raw)
  if (!raw || Number.isNaN(num)) return ''
  return Math.abs(num) < 10000 ? `${num.toFixed(2)} 元` : formatWan(num)
})
const formRules = {
  contractId: [{ required: true, message: '本方合同不能为空', trigger: 'change' }],
  code: [{ required: true, message: '调整单编码不能为空', trigger: 'blur' }],
  amountDelta: [{ required: true, message: '合同增减额不能为空', trigger: 'blur' }, moneyRule],
  reason: [{ required: true, message: '调整原因不能为空', trigger: 'blur' }]
}
const resetForm = () => {
  formData.value = { status: 'draft' }
  formRef.value?.resetFields()
}
const open = async (type: 'create' | 'update', id?: number) => {
  dialogVisible.value = true
  dialogTitle.value = type === 'create' ? '新增调整草稿' : '编辑调整草稿'
  formType.value = type
  resetForm()
  if (type === 'update' && id) {
    formLoading.value = true
    try {
      formData.value = await ContractAdjustmentApi.getContractAdjustment(id)
    } finally {
      formLoading.value = false
    }
  }
}
const emit = defineEmits<{ success: [] }>()
const submitForm = async () => {
  await formRef.value.validate()
  formLoading.value = true
  try {
    await ContractAdjustmentApi.saveContractAdjustmentDraft({
      ...formData.value,
      status: 'draft'
    })
    message.success('保存成功')
    dialogVisible.value = false
    emit('success')
  } finally {
    formLoading.value = false
  }
}
defineExpose({ open })
</script>
