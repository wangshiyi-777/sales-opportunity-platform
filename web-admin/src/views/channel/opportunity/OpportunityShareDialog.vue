<template>
  <Drawer title="共享商机" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="loading"
    >
      <el-form-item label="商机">{{ opportunity?.name }}</el-form-item>
      <el-form-item label="协作成员" prop="userId">
        <UserSelect v-model="formData.userId" placeholder="请选择协作成员" />
      </el-form-item>
      <el-form-item label="访问级别" prop="accessLevel">
        <el-select v-model="formData.accessLevel" placeholder="请选择访问级别" class="!w-full">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_OPPORTUNITY_MEMBER_ACCESS_LEVEL)"
            :key="dict.value"
            :label="dict.label"
            :value="dict.value"
          />
        </el-select>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="loading" @click="submitForm">共享商机</el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { OpportunityApi, Opportunity } from '@/api/channel/opportunity'
import UserSelect from '../components/UserSelect.vue'
import type { FormRules } from 'element-plus'

defineOptions({ name: 'ChannelOpportunityShareDialog' })
const message = useMessage()
const dialogVisible = ref(false)
const loading = ref(false)
const opportunity = ref<Opportunity>()
const formRef = ref()
const formData = reactive<{ userId?: number; accessLevel: string }>({
  userId: undefined,
  accessLevel: 'read'
})
const formRules: FormRules = {
  userId: [{ required: true, message: '请选择协作成员', trigger: 'change' }],
  accessLevel: [{ required: true, message: '请选择访问级别', trigger: 'change' }]
}
const open = async (row: Opportunity) => {
  dialogVisible.value = true
  loading.value = true
  formData.userId = undefined
  formData.accessLevel = 'read'
  formRef.value?.clearValidate()
  try {
    opportunity.value = row.id ? await OpportunityApi.getOpportunity(row.id) : row
  } finally {
    loading.value = false
  }
}
const emit = defineEmits<{ success: [] }>()
const submitForm = async () => {
  await formRef.value.validate()
  if (!opportunity.value?.id || opportunity.value.lockVersion === undefined || !formData.userId)
    return
  loading.value = true
  try {
    await OpportunityApi.shareOpportunity({
      opportunityId: opportunity.value.id,
      lockVersion: opportunity.value.lockVersion,
      userId: formData.userId,
      accessLevel: formData.accessLevel
    })
    message.success('已共享商机')
    dialogVisible.value = false
    emit('success')
  } finally {
    loading.value = false
  }
}
defineExpose({ open })
</script>
