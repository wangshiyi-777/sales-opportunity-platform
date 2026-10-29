<template>
  <Dialog :title="dialogTitle" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="formLoading"
    >
      <el-form-item label="所属项目" prop="projectId">
        <ProjectSelect v-model="formData.projectId" placeholder="搜索项目名称" />
      </el-form-item>
      <el-form-item label="验收名称" prop="name">
        <el-input v-model="formData.name" placeholder="请输入里程碑或验收名称" />
      </el-form-item>
      <el-form-item label="验收类型" prop="kind">
        <el-select v-model="formData.kind" placeholder="请选择验收类型" class="!w-full">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_ACCEPTANCE_KIND)"
            :key="dict.value"
            :label="dict.label"
            :value="dict.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="计划验收日期" prop="plannedDate">
        <el-date-picker
          v-model="formData.plannedDate"
          value-format="YYYY-MM-DD"
          type="date"
          class="!w-full"
        />
      </el-form-item>
      <el-form-item label="验收结论" prop="result">
        <el-input
          v-model="formData.result"
          type="textarea"
          :rows="3"
          placeholder="可留空，验收后填写"
        />
      </el-form-item>
      <el-form-item label="验收附件" prop="attachmentFileIds">
        <ChannelUploadFile v-model="formData.attachmentFileIds" :limit="10" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="formLoading" @click="submitForm">新增验收</el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { AcceptanceApi, AcceptanceSaveRequest } from '@/api/channel/acceptance'
import ProjectSelect from '../components/ProjectSelect.vue'

import ChannelUploadFile from '../components/ChannelUploadFile.vue'
defineOptions({ name: 'ChannelAcceptanceForm' })
const { t } = useI18n()
const message = useMessage()
const dialogVisible = ref(false)
const dialogTitle = ref('')
const formLoading = ref(false)
const formRef = ref()
const formData = ref<AcceptanceSaveRequest>({ status: 'pending', kind: 'milestone' })
const formRules = {
  projectId: [{ required: true, message: '所属项目不能为空', trigger: 'change' }],
  name: [{ required: true, message: '验收名称不能为空', trigger: 'blur' }],
  kind: [{ required: true, message: '验收类型不能为空', trigger: 'change' }]
}
const open = () => {
  dialogVisible.value = true
  dialogTitle.value = t('action.create')
  formData.value = { status: 'pending', kind: 'milestone' }
  formRef.value?.resetFields()
}
const emit = defineEmits<{ success: [] }>()
const submitForm = async () => {
  await formRef.value.validate()
  formLoading.value = true
  try {
    await AcceptanceApi.createAcceptance(formData.value)
    message.success(t('common.createSuccess'))
    dialogVisible.value = false
    emit('success')
  } finally {
    formLoading.value = false
  }
}
defineExpose({ open })
</script>
