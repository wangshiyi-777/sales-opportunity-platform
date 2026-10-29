<template>
  <Dialog :title="dialogTitle" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="formLoading"
    >
      <el-form-item label="所属商机" prop="opportunityId">
        <OpportunitySelect
          v-model="formData.opportunityId"
          :disabled="formType === 'update'"
          placeholder="搜索商机名称"
        />
      </el-form-item>
      <el-form-item label="类型" prop="kind">
        <el-select v-model="formData.kind" placeholder="请选择类型" class="!w-full">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_REQUIREMENT_KIND)"
            :key="dict.value"
            :label="dict.label"
            :value="dict.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="标题" prop="title">
        <el-input v-model="formData.title" placeholder="请输入需求或问题标题" />
      </el-form-item>
      <el-form-item label="详细内容" prop="content">
        <el-input v-model="formData.content" type="textarea" :rows="4" />
      </el-form-item>
      <el-form-item label="确认负责人" prop="ownerUserId">
        <UserSelect v-model="formData.ownerUserId" placeholder="请选择确认负责人" />
      </el-form-item>
      <el-form-item label="确认附件" prop="attachmentFileIds">
        <ChannelUploadFile v-model="formData.attachmentFileIds" :limit="10" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="formLoading" @click="submitForm">
        {{ formType === 'update' ? '保存修改' : '提交需求' }}
      </el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { RequirementApi, Requirement } from '@/api/channel/requirement'
import OpportunitySelect from '../components/OpportunitySelect.vue'
import UserSelect from '../components/UserSelect.vue'

import ChannelUploadFile from '../components/ChannelUploadFile.vue'
defineOptions({ name: 'ChannelRequirementForm' })
const { t } = useI18n()
const message = useMessage()
const dialogVisible = ref(false)
const dialogTitle = ref('')
const formLoading = ref(false)
const formType = ref<'create' | 'update'>('create')
const formRef = ref()
const formData = ref<Requirement>({ status: 'pending', kind: 'requirement' })
const formRules = {
  opportunityId: [{ required: true, message: '所属商机不能为空', trigger: 'change' }],
  kind: [{ required: true, message: '类型不能为空', trigger: 'change' }],
  title: [{ required: true, message: '标题不能为空', trigger: 'blur' }],
  ownerUserId: [{ required: true, message: '确认负责人不能为空', trigger: 'change' }]
}
const resetForm = () => {
  formData.value = { status: 'pending', kind: 'requirement' }
  formRef.value?.resetFields()
}
const open = async (type: 'create' | 'update', id?: number, defaults?: Record<string, any>) => {
  dialogVisible.value = true
  dialogTitle.value = t(`action.${type}`)
  formType.value = type
  resetForm()
  // 从商机详情等上下文发起新增时，预填所属商机/合同等字段
  if (type === 'create' && defaults) Object.assign(formData.value, defaults)
  if (type === 'update' && id) {
    formLoading.value = true
    try {
      formData.value = await RequirementApi.getRequirement(id)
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
    if (formType.value === 'create') {
      await RequirementApi.createRequirement(formData.value)
      message.success(t('common.createSuccess'))
    } else {
      await RequirementApi.updateRequirement(formData.value)
      message.success(t('common.updateSuccess'))
    }
    dialogVisible.value = false
    emit('success')
  } finally {
    formLoading.value = false
  }
}
defineExpose({ open })
</script>
