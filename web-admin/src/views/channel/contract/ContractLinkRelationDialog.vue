<template>
  <Drawer title="关联合同关系" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="loading"
    >
      <el-form-item label="上游合同" prop="upstreamContractId">
        <ContractSelect v-model="formData.upstreamContractId" kind="upstream" />
      </el-form-item>
      <el-form-item label="本方合同" prop="ownContractId">
        <ContractSelect v-model="formData.ownContractId" kind="own" />
      </el-form-item>
      <el-form-item label="关系说明" prop="remark">
        <el-input v-model="formData.remark" type="textarea" :rows="3" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="loading" @click="submitForm">关联合同</el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { ContractApi, Contract } from '@/api/channel/contract'
import ContractSelect from '../components/ContractSelect.vue'
import type { FormRules } from 'element-plus'

defineOptions({ name: 'ChannelContractLinkRelationDialog' })
const message = useMessage()
const dialogVisible = ref(false)
const loading = ref(false)
const formRef = ref()
const formData = reactive<{
  upstreamContractId?: number
  ownContractId?: number
  remark: string
}>({ upstreamContractId: undefined, ownContractId: undefined, remark: '' })
const formRules: FormRules = {
  upstreamContractId: [{ required: true, message: '请选择上游合同', trigger: 'change' }],
  ownContractId: [{ required: true, message: '请选择本方合同', trigger: 'change' }]
}
const open = async (row: Contract) => {
  dialogVisible.value = true
  loading.value = true
  formData.upstreamContractId = undefined
  formData.ownContractId = undefined
  formData.remark = ''
  formRef.value?.clearValidate()
  try {
    const contract = row.id ? await ContractApi.getContract(row.id) : row
    if (contract.kind === 'upstream') formData.upstreamContractId = contract.id
    else if (contract.kind === 'own') formData.ownContractId = contract.id
  } finally {
    loading.value = false
  }
}
const emit = defineEmits<{ success: [] }>()
const submitForm = async () => {
  await formRef.value.validate()
  if (!formData.upstreamContractId || !formData.ownContractId) return
  loading.value = true
  try {
    await ContractApi.linkContractRelation({
      upstreamContractId: formData.upstreamContractId,
      ownContractId: formData.ownContractId,
      remark: formData.remark.trim() || undefined
    })
    message.success('已关联合同关系')
    dialogVisible.value = false
    emit('success')
  } finally {
    loading.value = false
  }
}
defineExpose({ open })
</script>
