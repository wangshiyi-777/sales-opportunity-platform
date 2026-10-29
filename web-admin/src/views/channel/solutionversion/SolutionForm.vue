<template>
  <Drawer :title="dialogTitle" v-model="dialogVisible" width="640">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="formLoading"
    >
      <el-divider content-position="left">基本信息</el-divider>
      <el-form-item label="所属商机" prop="opportunityId">
        <OpportunitySelect
          v-model="formData.opportunityId"
          :disabled="formType === 'update'"
          placeholder="搜索商机名称"
        />
      </el-form-item>
      <el-form-item label="方案标题" prop="title">
        <el-input v-model="formData.title" placeholder="请输入方案标题" />
      </el-form-item>
      <el-form-item label="方案正文" prop="content">
        <el-input v-model="formData.content" type="textarea" :rows="4" />
      </el-form-item>
      <el-form-item label="方案附件" prop="attachmentFileIds">
        <ChannelUploadFile v-model="formData.attachmentFileIds" :limit="10" />
      </el-form-item>
    </el-form>

    <el-divider content-position="left">功能清单明细</el-divider>
    <el-button type="primary" plain size="small" class="mb-10px" @click="addItem">
      <Icon icon="ep:plus" class="mr-5px" /> 新增功能项
    </el-button>
    <el-table :data="items" border size="small">
      <el-table-column label="模块" width="150">
        <template #default="{ row }">
          <el-input v-model="row.moduleName" placeholder="模块名" size="small" />
        </template>
      </el-table-column>
      <el-table-column label="功能名称" min-width="160">
        <template #default="{ row }">
          <el-input v-model="row.name" placeholder="功能名称" size="small" />
        </template>
      </el-table-column>
      <el-table-column label="描述" min-width="200">
        <template #default="{ row }">
          <el-input v-model="row.description" size="small" />
        </template>
      </el-table-column>
      <el-table-column label="验收标准" min-width="160">
        <template #default="{ row }">
          <el-input v-model="row.acceptanceCriteria" size="small" />
        </template>
      </el-table-column>
      <el-table-column label="预估人天" width="120">
        <template #default="{ row }">
          <el-input-number v-model="row.estimatedDays" size="small" class="!w-full" />
        </template>
      </el-table-column>
      <el-table-column label="操作" width="70" align="center">
        <template #default="{ $index }">
          <el-button link type="danger" @click="items.splice($index, 1)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <template #footer>
      <el-button type="primary" :loading="formLoading" @click="submitForm">
        {{ formType === 'create' ? '新增方案草稿' : '保存修改' }}
      </el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import {
  SolutionVersionApi,
  SolutionVersion,
  SolutionItemRequest
} from '@/api/channel/solutionversion'
import { SolutionItemApi } from '@/api/channel/solutionitem'
import OpportunitySelect from '../components/OpportunitySelect.vue'

import ChannelUploadFile from '../components/ChannelUploadFile.vue'
defineOptions({ name: 'ChannelSolutionForm' })
const message = useMessage()
const dialogVisible = ref(false)
const dialogTitle = ref('')
const formLoading = ref(false)
const formType = ref<'create' | 'update'>('create')
const formRef = ref()
const items = ref<SolutionItemRequest[]>([])
const formData = ref<SolutionVersion>({})
const formRules = {
  opportunityId: [{ required: true, message: '所属商机不能为空', trigger: 'change' }],
  title: [{ required: true, message: '方案标题不能为空', trigger: 'blur' }]
}
const addItem = () => items.value.push({ moduleName: '', name: '' })
const resetForm = () => {
  formData.value = {}
  items.value = []
  formRef.value?.resetFields()
}
const open = async (type: 'create' | 'update', id?: number, defaults?: Record<string, any>) => {
  dialogVisible.value = true
  dialogTitle.value = type === 'create' ? '新增方案草稿' : '编辑方案草稿'
  formType.value = type
  resetForm()
  // 从商机详情等上下文发起新增时，预填所属商机/合同等字段
  if (type === 'create' && defaults) Object.assign(formData.value, defaults)
  if (type === 'update' && id) {
    formLoading.value = true
    try {
      formData.value = await SolutionVersionApi.getSolutionVersion(id)
      items.value = (
        await SolutionItemApi.getSolutionItemPage({
          pageNo: 1,
          pageSize: 100,
          solutionVersionId: id
        })
      ).list.map((item) => ({
        requirementId: item.requirementId,
        moduleName: item.moduleName ?? '',
        name: item.name ?? '',
        description: item.description,
        acceptanceCriteria: item.acceptanceCriteria,
        estimatedDays: item.estimatedDays,
        remark: item.remark
      }))
    } finally {
      formLoading.value = false
    }
  }
}
const emit = defineEmits<{ success: [] }>()
const submitForm = async () => {
  await formRef.value.validate()
  if (items.value.length === 0) {
    message.warning('请至少添加一条功能清单')
    return
  }
  if (items.value.some((item) => !item.moduleName?.trim() || !item.name?.trim())) {
    message.warning('请完善功能清单的模块与功能名称')
    return
  }
  formLoading.value = true
  try {
    await SolutionVersionApi.saveSolutionDraft({
      id: formData.value.id,
      lockVersion: formData.value.lockVersion,
      opportunityId: formData.value.opportunityId!,
      title: formData.value.title!,
      content: formData.value.content,
      attachmentFileIds: formData.value.attachmentFileIds,
      items: items.value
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
