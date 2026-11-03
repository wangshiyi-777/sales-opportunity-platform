<template>
  <Drawer :title="dialogTitle" v-model="dialogVisible" width="420">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="formLoading"
    >
      <el-form-item label="里程碑名称" prop="name">
        <el-input
          v-model="formData.name"
          maxlength="100"
          placeholder="如：需求设计 / 开发 / 终验"
          @keyup.enter="submitForm"
        />
      </el-form-item>
      <el-form-item v-if="formType === 'create'" label="类型" prop="kind">
        <el-radio-group v-model="formData.kind">
          <el-radio-button value="milestone">阶段里程碑</el-radio-button>
          <el-radio-button value="final">最终验收</el-radio-button>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="计划日期" prop="plannedDate">
        <el-date-picker
          v-model="formData.plannedDate"
          value-format="YYYY-MM-DD"
          type="date"
          placeholder="选择计划完成日期"
          class="!w-full"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="formLoading" @click="submitForm">保存</el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { AcceptanceApi, Acceptance } from '@/api/channel/acceptance'

/**
 * 里程碑表单（加一个里程碑 / 改里程碑）。
 *
 * 右侧小抽屉，字段只有名称、类型、计划日期；计划日期只到日（YYYY-MM-DD），
 * 展示时页面统一缩成 MM-DD。新增时类型可选「阶段里程碑 / 最终验收」，修改时不可改类型。
 */
defineOptions({ name: 'ChannelMilestoneFormDrawer' })

const message = useMessage()
const dialogVisible = ref(false)
const dialogTitle = ref('加一个里程碑')
const formType = ref<'create' | 'update'>('create')
const formLoading = ref(false)
const formRef = ref()
const projectId = ref<number>()
const milestoneId = ref<number>()

const formData = reactive<{
  name: string
  kind: string
  plannedDate: string | null
}>({
  name: '',
  kind: 'milestone',
  plannedDate: null
})

const formRules = {
  name: [{ required: true, message: '里程碑名称不能为空', trigger: 'blur' }],
  kind: [{ required: true, message: '请选择类型', trigger: 'change' }]
}

const resetForm = () => {
  formData.name = ''
  formData.kind = 'milestone'
  formData.plannedDate = null
  formRef.value?.clearValidate()
}

/**
 * @param params.projectId 所属交付项目
 * @param params.milestone 传了就是「改里程碑」，否则是「加一个里程碑」
 */
const open = (params: { projectId: number; milestone?: Acceptance }) => {
  dialogVisible.value = true
  projectId.value = params.projectId
  resetForm()
  if (params.milestone) {
    formType.value = 'update'
    dialogTitle.value = '改里程碑'
    milestoneId.value = params.milestone.id
    formData.name = params.milestone.name ?? ''
    formData.kind = params.milestone.kind ?? 'milestone'
    formData.plannedDate = params.milestone.plannedDate ?? null
  } else {
    formType.value = 'create'
    dialogTitle.value = '加一个里程碑'
    milestoneId.value = undefined
  }
}

const emit = defineEmits<{ success: [] }>()
const submitForm = async () => {
  await formRef.value.validate()
  formLoading.value = true
  try {
    if (formType.value === 'create') {
      if (!projectId.value) return
      await AcceptanceApi.createAcceptance({
        projectId: projectId.value,
        name: formData.name.trim(),
        kind: formData.kind,
        status: 'not_started',
        plannedDate: formData.plannedDate
      })
      message.success('已加一个里程碑')
    } else {
      if (!milestoneId.value) return
      await AcceptanceApi.updateMilestone({
        id: milestoneId.value,
        name: formData.name.trim(),
        plannedDate: formData.plannedDate
      })
      message.success('已保存')
    }
    dialogVisible.value = false
    emit('success')
  } finally {
    formLoading.value = false
  }
}

defineExpose({ open })
</script>
