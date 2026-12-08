<template>
  <FormDrawer
    v-model="dialogVisible"
    :title="dialogTitle"
    width="520"
    :loading="formLoading"
    :confirm-text="formType === 'create' ? '加上这个里程碑' : '保存'"
    :footer-hint="formType === 'create' ? '默认排在现有里程碑之后' : '改里程碑不影响已通过验收的记录'"
    @confirm="submitForm"
    @closed="onClosed"
  >
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="formLoading"
      class="milestone-form"
    >
      <!-- ① 叫什么、哪一类 -->
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="check" :size="13" />
          <span>里程碑</span>
          <span class="ap-form-group__hint">
            <ChBadge :tone="formData.kind === 'final' ? 'emerald' : 'cobalt'" icon="dot">
              {{ formData.kind === 'final' ? '最终验收' : '阶段里程碑' }}
            </ChBadge>
          </span>
        </div>
        <div class="af-cell__body">
          <div class="milestone-form__row">
            <span class="milestone-form__label"><ChIcon name="file-text" :size="14" />名称</span>
            <div class="milestone-form__value">
              <el-form-item prop="name" class="milestone-form__item">
                <el-input
                  v-model="formData.name"
                  maxlength="100"
                  placeholder="如：需求设计 / 开发 / 终验"
                  @keyup.enter="submitForm"
                />
              </el-form-item>
            </div>
          </div>
          <div v-if="formType === 'create'" class="milestone-form__row">
            <span class="milestone-form__label"><ChIcon name="layers" :size="14" />类型</span>
            <div class="milestone-form__value">
              <el-form-item prop="kind" class="milestone-form__item">
                <el-radio-group v-model="formData.kind">
                  <el-radio-button value="milestone">阶段里程碑</el-radio-button>
                  <el-radio-button value="final">最终验收</el-radio-button>
                </el-radio-group>
              </el-form-item>
            </div>
          </div>
        </div>
      </section>

      <!-- ② 什么时候：计划日期 + 快捷胶囊 -->
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="calendar" :size="13" />
          <span>计划完成</span>
          <span class="ap-form-group__hint">只到日，展示时缩成 MM-DD</span>
        </div>
        <div class="af-cell__body">
          <div class="milestone-form__row">
            <span class="milestone-form__label"><ChIcon name="calendar" :size="14" />计划日期</span>
            <div class="milestone-form__value">
              <el-form-item prop="plannedDate" class="milestone-form__item">
                <el-date-picker
                  v-model="formData.plannedDate"
                  value-format="YYYY-MM-DD"
                  type="date"
                  placeholder="选择计划完成日期"
                  class="!w-full"
                />
              </el-form-item>
              <div class="milestone-form__quick">
                <button
                  v-for="option in quickDates"
                  :key="option.days"
                  type="button"
                  class="milestone-form__quick-item"
                  @click="setQuickDate(option.days)"
                >
                  {{ option.label }}
                </button>
              </div>
            </div>
          </div>
        </div>
      </section>
    </el-form>
  </FormDrawer>
</template>

<script setup lang="ts">
import dayjs from 'dayjs'
import { AcceptanceApi, Acceptance } from '@/api/channel/acceptance'
import FormDrawer from '../components/FormDrawer.vue'
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'

/**
 * 里程碑表单（加一个里程碑 / 改里程碑）。
 *
 * 右侧小抽屉，字段只有名称、类型、计划日期；计划日期只到日（YYYY-MM-DD），
 * 展示时页面统一缩成 MM-DD。新增时类型可选「阶段里程碑 / 最终验收」，修改时不可改类型。
 *
 * 七期 A-13：收进 2 个 `13px` 圆角分组盒（里程碑 / 计划完成），
 * 并给计划日期配「今天 / 一周后 / 两周后 / 一个月后」快捷胶囊，省掉点日历。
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

const quickDates = [
  { label: '今天', days: 0 },
  { label: '一周后', days: 7 },
  { label: '两周后', days: 14 },
  { label: '一个月后', days: 30 }
]

const setQuickDate = (days: number) => {
  formData.plannedDate = dayjs().add(days, 'day').format('YYYY-MM-DD')
}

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

const onClosed = () => {
  resetForm()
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

<style lang="scss" scoped>
.milestone-form__row {
  display: flex;
  gap: 12px;
  align-items: center;
  min-height: 46px;
  border-top: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));

  &:first-child {
    border-top: 0;
  }
}

.milestone-form__label {
  display: flex;
  flex: none;
  gap: 7px;
  align-items: center;
  width: 76px;
  font-size: 12.5px;
  color: var(--ap-ink-2, var(--el-text-color-regular));
}

.milestone-form__value {
  flex: 1;
  min-width: 0;
}

.milestone-form__item {
  margin-bottom: 4px;
}

.milestone-form__quick {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  padding: 2px 0 8px;
}

.milestone-form__quick-item {
  height: 22px;
  padding: 0 9px;
  font-size: 11.5px;
  line-height: 20px;
  color: var(--ap-ink-2, var(--el-text-color-regular));
  cursor: pointer;
  background: transparent;
  border: 0.5px solid var(--ap-line, var(--el-border-color-lighter));
  border-radius: 999px;
  transition:
    color 0.15s ease,
    border-color 0.15s ease,
    background-color 0.15s ease;

  &:hover {
    color: var(--ap-cobalt, var(--el-color-primary));
    background: var(--ap-cobalt-bg, var(--el-color-primary-light-9));
    border-color: var(--ap-cobalt-bd, var(--el-color-primary-light-7));
  }
}

/* 老版：侧栏字段恢复普通堆叠，快捷胶囊收掉，避免改变老版观感 */
html[data-ui-edition='classic'] .milestone-form__row {
  display: block;
  min-height: 0;
  border-top: 0;
}

html[data-ui-edition='classic'] .milestone-form__label {
  display: none;
}

html[data-ui-edition='classic'] .milestone-form__quick {
  display: none;
}
</style>
