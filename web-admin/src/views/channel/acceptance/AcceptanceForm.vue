<template>
  <FormDrawer
    v-model="dialogVisible"
    :title="dialogTitle"
    width="560"
    :loading="formLoading"
    confirm-text="新增验收"
    footer-hint="验收附件稍后补也行，先生成里程碑"
    @confirm="submitForm"
  >
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="formLoading"
      class="acceptance-form"
    >
      <!-- ① 挂在哪个项目下 -->
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="folder" :size="13" />
          <span>所属项目</span>
        </div>
        <div class="af-cell__body">
          <div class="acceptance-form__row">
            <span class="acceptance-form__label"><ChIcon name="folder" :size="14" />项目<span class="text-[var(--el-color-danger)]">*</span></span>
            <div class="acceptance-form__value">
              <el-form-item prop="projectId" class="acceptance-form__item">
                <ProjectSelect v-model="formData.projectId" placeholder="搜索项目名称" />
              </el-form-item>
            </div>
          </div>
        </div>
      </section>

      <!-- ② 验收什么、哪类、哪天 -->
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="check" :size="13" />
          <span>验收信息</span>
          <span class="ap-form-group__hint">名称写清客户认的那件事</span>
        </div>
        <div class="af-cell__body">
          <div class="acceptance-form__row">
            <span class="acceptance-form__label"><ChIcon name="file-text" :size="14" />验收名称<span class="text-[var(--el-color-danger)]">*</span></span>
            <div class="acceptance-form__value">
              <el-form-item prop="name" class="acceptance-form__item">
                <el-input v-model="formData.name" placeholder="请输入里程碑或验收名称" />
              </el-form-item>
            </div>
          </div>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="layers" :size="13" />验收类型</div>
            <el-form-item prop="kind">
              <el-select v-model="formData.kind" placeholder="请选择验收类型" class="!w-full">
                <el-option
                  v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_ACCEPTANCE_KIND)"
                  :key="dict.value"
                  :label="dict.label"
                  :value="dict.value"
                />
              </el-select>
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="calendar" :size="13" />计划验收日期</div>
            <el-form-item prop="plannedDate">
              <el-date-picker
                v-model="formData.plannedDate"
                value-format="YYYY-MM-DD"
                type="date"
                placeholder="选个目标日"
                class="!w-full"
              />
            </el-form-item>
          </div>
        </div>
      </section>

      <!-- ③ 结论与附件 -->
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="file-text" :size="13" />
          <span>结论与附件</span>
          <span class="ap-form-group__hint">验收后再填也不迟</span>
        </div>
        <div class="af-cell__body">
          <el-form-item prop="result" class="acceptance-form__item--block">
            <el-input
              v-model="formData.result"
              type="textarea"
              :rows="3"
              maxlength="1000"
              show-word-limit
              placeholder="可留空，验收后填写"
            />
          </el-form-item>
        </div>
        <div class="acceptance-form__files">
          <div class="af-cell__head"><ChIcon name="inbox" :size="13" />验收附件</div>
          <ChannelUploadFile v-model="formData.attachmentFileIds" :limit="10" />
        </div>
      </section>
    </el-form>
  </FormDrawer>
</template>

<script setup lang="ts">
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { AcceptanceApi, AcceptanceSaveRequest } from '@/api/channel/acceptance'
import ProjectSelect from '../components/ProjectSelect.vue'

import ChannelUploadFile from '../components/ChannelUploadFile.vue'
import FormDrawer from '../components/FormDrawer.vue'
import ChIcon from '../components/ChIcon.vue'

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
  dialogTitle.value = '新增验收'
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

<style lang="scss" scoped>
.acceptance-form__row {
  display: flex;
  gap: 12px;
  align-items: center;
  min-height: 46px;
  border-top: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));

  &:first-child {
    border-top: 0;
  }
}

.acceptance-form__label {
  display: flex;
  flex: none;
  gap: 7px;
  align-items: center;
  width: 104px;
  white-space: nowrap;
  font-size: 12.5px;
  color: var(--ap-ink-2, var(--el-text-color-regular));
}

.acceptance-form__value {
  flex: 1;
  min-width: 0;
}

.acceptance-form__item {
  margin-bottom: 6px;
}

.acceptance-form__item--block {
  margin-bottom: 6px;
}

.acceptance-form__files {
  padding: 2px 0 12px;
}

/* 老版：恢复普通堆叠，不出现新版左侧字段轴 */
html[data-ui-edition='classic'] .acceptance-form__row {
  display: block;
  min-height: 0;
  border-top: 0;
}

html[data-ui-edition='classic'] .acceptance-form__label {
  display: none;
}
</style>
