<template>
  <ContentWrap>
    <div class="mb-8px text-13px text-[var(--el-text-color-secondary)]">
      里程碑模板用于商机转项目时生成交付里程碑。每个模板由若干步骤组成，最后一步是终验；
      步骤天数留空表示不自动排计划日期。
    </div>

    <div class="mb-8px flex items-center">
      <el-button type="primary" plain @click="openForm('create')">
        <Icon icon="ep:plus" class="mr-5px" /> 新增模板
      </el-button>
    </div>

    <el-skeleton v-if="firstLoading" :rows="6" animated />
    <el-table v-else v-loading="loading" :data="list" :stripe="true" row-key="id">
      <el-table-column label="模板名称" prop="name" min-width="180" />
      <el-table-column label="步骤" min-width="320">
        <template #default="scope">{{ stepsText(scope.row) }}</template>
      </el-table-column>
      <el-table-column label="默认" width="90" align="center">
        <template #default="scope">
          <el-tag v-if="scope.row.isDefault" type="success" size="small">默认</el-tag>
          <span v-else class="text-[var(--el-text-color-placeholder)]">—</span>
        </template>
      </el-table-column>
      <el-table-column label="说明" prop="remark" min-width="180" show-overflow-tooltip />
      <el-table-column label="操作" width="200" align="center" fixed="right">
        <template #default="scope">
          <el-button link type="primary" @click="openForm('update', scope.row.id)">编辑</el-button>
          <el-button v-if="!scope.row.isDefault" link type="primary" @click="setDefault(scope.row)"
            >设为默认</el-button
          >
          <el-button link type="danger" @click="handleDelete(scope.row)">删除</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty description="还没有里程碑模板" :image-size="80" />
      </template>
    </el-table>
  </ContentWrap>

  <Drawer :title="dialogTitle" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="formLoading"
    >
      <el-form-item label="模板名称" prop="name">
        <el-input v-model="formData.name" maxlength="64" placeholder="如：标准交付里程碑" />
      </el-form-item>
      <el-form-item label="说明" prop="remark">
        <el-input
          v-model="formData.remark"
          type="textarea"
          :rows="2"
          maxlength="200"
          placeholder="可填写适用范围等"
        />
      </el-form-item>
      <el-form-item label="步骤">
        <div class="w-full">
          <div v-for="(step, index) in steps" :key="index" class="mb-8px flex items-center gap-8px">
            <span class="w-20px text-12px text-[var(--el-text-color-secondary)]">
              {{ index + 1 }}
            </span>
            <el-input v-model="step.name" placeholder="步骤名称" class="flex-1" />
            <el-input-number
              v-model="step.days"
              :min="0"
              :max="3650"
              controls-position="right"
              placeholder="天数"
              class="!w-130px"
            />
            <el-button link title="上移" :disabled="index === 0" @click="moveUp(index)">
              <Icon icon="ep:arrow-up" />
            </el-button>
            <el-button
              link
              title="下移"
              :disabled="index === steps.length - 1"
              @click="moveDown(index)"
            >
              <Icon icon="ep:arrow-down" />
            </el-button>
            <el-button
              link
              type="danger"
              title="删除"
              :disabled="steps.length <= 1"
              @click="removeStep(index)"
            >
              <Icon icon="ep:delete" />
            </el-button>
          </div>
          <el-button plain size="small" @click="addStep">
            <Icon icon="ep:plus" class="mr-5px" /> 添加步骤
          </el-button>
          <div class="mt-4px text-12px text-[var(--el-text-color-secondary)]">
            最后一步是终验；天数留空表示不自动排日期。
          </div>
          <!-- 中间某步没写天数：后面里程碑都排不出日期，派单时会直接被拦下，这里先提醒 -->
          <el-alert
            v-if="gapStepNo > 0"
            type="warning"
            :closable="false"
            show-icon
            class="mt-6px"
            :title="`第 ${gapStepNo} 步没写天数，从这一步起后面的里程碑都不会有计划日期，立项派单时会被拒绝`"
          />
        </div>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="formLoading" @click="submitForm">保存</el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import {
  MilestoneTemplateApi,
  MilestoneTemplate,
  MilestoneStep,
  MilestoneTemplateSaveRequest
} from '@/api/channel/milestonetemplate'

defineOptions({ name: 'ChannelMilestoneTemplate' })

const message = useMessage()
const loading = ref(false)
/** 首次加载用骨架屏，之后的操作还用表格自带的 loading */
const firstLoading = ref(true)
const list = ref<MilestoneTemplate[]>([])

const dialogVisible = ref(false)
const dialogTitle = ref('')
const formLoading = ref(false)
const formType = ref<'create' | 'update'>('create')
const formRef = ref()

type FormModel = { id?: number; name?: string; remark?: string; isDefault?: boolean }
const formData = ref<FormModel>({})
/** 步骤编辑器：每行「名称」+「默认天数（可空）」，可增删、上移下移 */
type StepRow = { name: string; days?: number | null }
const steps = ref<StepRow[]>([{ name: '', days: undefined }])

const formRules = {
  name: [{ required: true, message: '模板名称不能为空', trigger: 'blur' }]
}

/** 后端可能返回数组，也可能是 JSON 字符串，统一解析成步骤数组 */
const parseSteps = (raw: MilestoneTemplate['steps']): StepRow[] => {
  let arr: any = raw
  if (typeof raw === 'string') {
    try {
      arr = JSON.parse(raw)
    } catch {
      arr = []
    }
  }
  if (!Array.isArray(arr)) return []
  return arr
    .map((item: any) => ({
      name: typeof item === 'string' ? item : String(item?.name ?? ''),
      days: item?.days ?? undefined
    }))
    .filter((item: StepRow) => item.name !== '' || item.days != null)
}

/**
 * 列表里展示：需求设计(签约+5天) → 开发(+12天) → 测试 → 试运行 → 终验
 *
 * 与后端生成里程碑同一算法：天数是从上一步（第一天从签约日）再往后加几天，累计；
 * 中途有一��没写天数，从这一步起就不再自动排日期了（后端 offset_days 留空），
 * 这里也要如实标出来，免得有人以为后面还会自己算。
 */
/** 编辑时第一个没写天数的中间步骤（最后一步是终验，允许为空）；0 表示没有断档 */
const gapStepNo = computed(() => {
  for (let index = 0; index < steps.value.length - 1; index++) {
    if (steps.value[index].days == null) return index + 1
  }
  return 0
})

const stepsText = (row: MilestoneTemplate) => {
  const arr = parseSteps(row.steps)
  if (!arr.length) return '-'
  let cumulative = 0
  let broken = false
  return arr
    .map((item) => {
      if (item.days == null) {
        broken = true
        return `${item.name}(未写天数，之后不再自动排日期)`
      }
      cumulative += item.days
      return broken ? `${item.name}(${item.days}天)` : `${item.name}(签约+${cumulative}天)`
    })
    .join(' → ')
}

const addStep = () => steps.value.push({ name: '', days: undefined })
const removeStep = (index: number) => {
  if (steps.value.length <= 1) return
  steps.value.splice(index, 1)
}
const moveUp = (index: number) => {
  if (index <= 0) return
  const arr = steps.value
  ;[arr[index - 1], arr[index]] = [arr[index], arr[index - 1]]
}
const moveDown = (index: number) => {
  if (index >= steps.value.length - 1) return
  const arr = steps.value
  ;[arr[index + 1], arr[index]] = [arr[index], arr[index + 1]]
}

/** 查询列表 */
const getList = async () => {
  loading.value = true
  try {
    list.value = (await MilestoneTemplateApi.getList()) ?? []
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

const openForm = async (type: 'create' | 'update', id?: number) => {
  dialogVisible.value = true
  dialogTitle.value = type === 'create' ? '新增里程碑模板' : '编辑里程碑模板'
  formType.value = type
  formData.value = {}
  steps.value = [{ name: '', days: undefined }]
  formRef.value?.clearValidate()
  if (type === 'update' && id) {
    formLoading.value = true
    try {
      const data = await MilestoneTemplateApi.get(id)
      formData.value = {
        id: data.id,
        name: data.name,
        remark: data.remark,
        isDefault: data.isDefault
      }
      const parsed = parseSteps(data.steps)
      steps.value = parsed.length ? parsed : [{ name: '', days: undefined }]
    } finally {
      formLoading.value = false
    }
  }
}

const submitForm = async () => {
  await formRef.value.validate()
  const stepsPayload: MilestoneStep[] = steps.value.map((item) => ({
    name: item.name.trim(),
    days: item.days == null ? null : Number(item.days)
  }))
  if (!stepsPayload.length) {
    message.warning('请至少添加一个步骤')
    return
  }
  if (stepsPayload.some((item) => !item.name)) {
    message.warning('请完善每一步的名称')
    return
  }
  formLoading.value = true
  try {
    const data: MilestoneTemplateSaveRequest = {
      id: formData.value.id,
      name: formData.value.name!.trim(),
      remark: formData.value.remark,
      isDefault: formData.value.isDefault,
      steps: stepsPayload
    }
    if (formType.value === 'create') {
      await MilestoneTemplateApi.create(data)
      message.success('创建成功')
    } else {
      await MilestoneTemplateApi.update(data)
      message.success('保存成功')
    }
    dialogVisible.value = false
    await getList()
  } finally {
    formLoading.value = false
  }
}

const setDefault = async (row: MilestoneTemplate) => {
  await MilestoneTemplateApi.setDefault(row.id!)
  message.success('已设为默认模板')
  await getList()
}

const handleDelete = async (row: MilestoneTemplate) => {
  try {
    await message.dangerConfirm('删除后不可恢复，商机转项目时不再能选择该模板。', {
      title: `删除模板「${row.name}」？`,
      action: '删除'
    })
  } catch {
    return
  }
  await MilestoneTemplateApi.delete(row.id!)
  message.success('删除成功')
  await getList()
}

onMounted(getList)
</script>
