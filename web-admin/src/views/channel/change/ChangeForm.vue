<template>
  <Drawer :title="dialogTitle" v-model="dialogVisible" width="640">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="formLoading"
      class="change-form"
    >
      <!-- ① 挂在哪一单：项目 + 编码 + 标题 -->
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="folder" :size="13" />
          <span>变更归属</span>
          <span class="ap-form-group__hint">
            <ChBadge tone="cobalt" icon="dot">{{
              formType === 'create' ? '新草稿' : '编辑草稿'
            }}</ChBadge>
          </span>
        </div>
        <div class="af-cell__body">
          <div class="change-form__row">
            <span class="change-form__label"><ChIcon name="folder" :size="14" />所属项目<span class="text-[var(--el-color-danger)]">*</span></span>
            <div class="change-form__value">
              <el-form-item prop="projectId" class="change-form__item">
                <ProjectSelect v-model="formData.projectId" :disabled="formType === 'update'" />
              </el-form-item>
            </div>
          </div>
          <div class="ap-form-grid-2">
            <div class="af-cell af-cell--inline">
              <span class="change-form__label"><ChIcon name="file-text" :size="14" />编码<span class="text-[var(--el-color-danger)]">*</span></span>
              <el-form-item prop="code" class="change-form__item">
                <el-input v-model="formData.code" placeholder="请输入变更单编码" />
              </el-form-item>
            </div>
            <div class="af-cell af-cell--inline">
              <span class="change-form__label"><ChIcon name="file-text" :size="14" />提出时间<span class="text-[var(--el-color-danger)]">*</span></span>
              <el-form-item prop="requestedTime" class="change-form__item">
                <el-date-picker
                  v-model="formData.requestedTime"
                  value-format="x"
                  type="datetime"
                  class="!w-full"
                />
              </el-form-item>
            </div>
          </div>
          <div class="change-form__row">
            <span class="change-form__label"><ChIcon name="layers" :size="14" />变更标题<span class="text-[var(--el-color-danger)]">*</span></span>
            <div class="change-form__value">
              <el-form-item prop="title" class="change-form__item">
                <el-input v-model="formData.title" placeholder="请输入变更标题" />
              </el-form-item>
            </div>
          </div>
          <div class="change-form__row">
            <span class="change-form__label"><ChIcon name="user" :size="14" />评估负责人<span class="text-[var(--el-color-danger)]">*</span></span>
            <div class="change-form__value">
              <el-form-item prop="ownerUserId" class="change-form__item">
                <UserSelect v-model="formData.ownerUserId" placeholder="请选择评估负责人" />
              </el-form-item>
            </div>
          </div>
        </div>
      </section>

      <!-- ② 为什么变：需求说明 + 影响说明 -->
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="file-text" :size="13" />
          <span>为什么变</span>
          <span class="ap-form-group__hint">客户原话抄进来最好</span>
        </div>
        <div class="af-cell__body">
          <el-form-item prop="description" class="change-form__item--block">
            <el-input
              v-model="formData.description"
              type="textarea"
              :rows="3"
              maxlength="2000"
              show-word-limit
              placeholder="客户要加什么、为什么加"
            />
          </el-form-item>
          <el-form-item prop="impactSummary" class="change-form__item--block">
            <el-input
              v-model="formData.impactSummary"
              type="textarea"
              :rows="2"
              maxlength="1000"
              placeholder="范围、交期与依赖影响"
            />
          </el-form-item>
        </div>
      </section>

      <!-- ③ 变多大：人天 / 工期 / 金额三格并排 -->
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="coin" :size="13" />
          <span>工作量与金额</span>
          <span class="ap-form-group__hint">
            <ChBadge v-if="amountWan" tone="amber" icon="coin">约 {{ amountWan }}</ChBadge>
            <template v-else>金额允许负数</template>
          </span>
        </div>
        <div class="ap-form-grid-3">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="clock" :size="13" />评估人天</div>
            <el-form-item prop="estimatedManDays">
              <el-input-number
                v-model="formData.estimatedManDays"
                :min="0"
                :precision="2"
                controls-position="right"
                class="!w-full"
              />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="calendar" :size="13" />工期增减天数</div>
            <el-form-item prop="scheduleDeltaDays">
              <el-input-number
                v-model="formData.scheduleDeltaDays"
                controls-position="right"
                class="!w-full"
              />
            </el-form-item>
          </div>
          <div v-if="canSecret" class="af-cell">
            <div class="af-cell__head"><ChIcon name="coin" :size="13" />我方成本增减</div>
            <el-form-item prop="ourCostDelta">
              <el-input v-model="formData.ourCostDelta" placeholder="可负数">
                <template #append>元</template>
              </el-input>
            </el-form-item>
          </div>
        </div>
        <div v-if="canSecret || canPresales" class="ap-form-grid-2">
          <div v-if="canSecret" class="af-cell">
            <div class="af-cell__head"><ChIcon name="wallet" :size="13" />结算报价增减</div>
            <el-form-item prop="settlementQuoteDelta">
              <el-input v-model="formData.settlementQuoteDelta" placeholder="可负数">
                <template #append>元</template>
              </el-input>
            </el-form-item>
          </div>
          <div v-if="canPresales" class="af-cell">
            <div class="af-cell__head"><ChIcon name="coin" :size="13" />对外报价增减</div>
            <el-form-item prop="externalQuoteDelta">
              <el-input v-model="formData.externalQuoteDelta" placeholder="可负数">
                <template #append>元</template>
              </el-input>
            </el-form-item>
          </div>
        </div>
        <div class="change-form__files">
          <div class="af-cell__head"><ChIcon name="inbox" :size="13" />变更附件</div>
          <ChannelUploadFile v-model="formData.attachmentFileIds" :limit="10" />
        </div>
      </section>

      <!-- ④ 具体改了哪几条 -->
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="layers" :size="13" />
          <span>具体改了什么</span>
        </div>
        <ChangeItemsEditor v-model="items" />
      </section>
    </el-form>

    <template #footer>
      <el-button type="primary" :loading="formLoading" @click="submitForm">
        {{ formType === 'update' ? '保存修改' : '新增变更' }}
      </el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { useChannelPerm } from '../components/useChannelPerm'
import { ChangeApi, Change, ChangeItemRequest } from '@/api/channel/change'
import { ChangeItemApi } from '@/api/channel/changeitem'
import ProjectSelect from '../components/ProjectSelect.vue'
import UserSelect from '../components/UserSelect.vue'
import { formatWan } from '../components/useChannelFormat'

import ChannelUploadFile from '../components/ChannelUploadFile.vue'
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'
import ChangeItemsEditor from './ChangeItemsEditor.vue'
defineOptions({ name: 'ChannelChangeForm' })
const message = useMessage()
const { canSecret, canPresales } = useChannelPerm()
const dialogVisible = ref(false)
const dialogTitle = ref('')
const formLoading = ref(false)
const formType = ref<'create' | 'update'>('create')
const formRef = ref()
const items = ref<ChangeItemRequest[]>([])
const moneyRule = {
  pattern: /^-?\d{1,16}(\.\d{1,2})?$/,
  message: '请输入金额，最多两位小数',
  trigger: 'blur'
}
const formData = ref<Change>({ status: 'draft' })
/** 金额实时换算成「万」，避免用户数位数（25 的表单规范）；口径与全站一致走 formatWan */
const amountWan = computed(() => {
  const raw = formData.value.ourCostDelta
  const num = Number(raw)
  if (!raw || Number.isNaN(num)) return ''
  return formatWan(num)
})
const formRules = {
  projectId: [{ required: true, message: '所属项目不能为空', trigger: 'change' }],
  code: [{ required: true, message: '变更单编码不能为空', trigger: 'blur' }],
  title: [{ required: true, message: '变更标题不能为空', trigger: 'blur' }],
  requestedTime: [{ required: true, message: '提出时间不能为空', trigger: 'change' }],
  ownerUserId: [{ required: true, message: '评估负责人不能为空', trigger: 'change' }],
  description: [{ required: true, message: '变更需求说明不能为空', trigger: 'blur' }],
  ourCostDelta: [moneyRule],
  settlementQuoteDelta: [moneyRule],
  externalQuoteDelta: [moneyRule]
}
const resetForm = () => {
  formData.value = { status: 'draft' }
  items.value = []
  formRef.value?.resetFields()
}
const open = async (type: 'create' | 'update', id?: number, projectId?: number) => {
  dialogVisible.value = true
  dialogTitle.value = type === 'create' ? '新增变更草稿' : '编辑变更草稿'
  formType.value = type
  resetForm()
  if (type === 'create') formData.value.projectId = projectId
  if (type === 'update' && id) {
    formLoading.value = true
    try {
      formData.value = await ChangeApi.getChange(id)
      items.value = (
        await ChangeItemApi.getChangeItemPage({ pageNo: 1, pageSize: 100, changeId: id })
      ).list.map((item) => ({
        id: item.id,
        itemNo: item.itemNo,
        action: item.action ?? 'add',
        originalScopeId: item.originalScopeId,
        name: item.name ?? '',
        description: item.description,
        acceptanceCriteria: item.acceptanceCriteria,
        estimatedDaysDelta: item.estimatedDaysDelta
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
    message.warning('请至少添加一条变更明细')
    return
  }
  if (items.value.some((item) => !item.name?.trim() || !item.action)) {
    message.warning('请完善变更明细的动作与功能名称')
    return
  }
  formLoading.value = true
  try {
    await ChangeApi.saveChangeDraft({
      ...formData.value,
      status: 'draft',
      items: items.value.map((item, index) => ({ ...item, itemNo: index + 1 }))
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

<style lang="scss" scoped>
.change-form__row {
  display: flex;
  gap: 12px;
  align-items: center;
  min-height: 46px;
  border-top: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));

  &:first-child {
    border-top: 0;
  }
}

.change-form__label {
  display: flex;
  flex: none;
  gap: 7px;
  align-items: center;
  width: 104px;
  white-space: nowrap;
  font-size: 12.5px;
  color: var(--ap-ink-2, var(--el-text-color-regular));
}

.change-form__value {
  flex: 1;
  min-width: 0;
}

.change-form__item {
  margin-bottom: 6px;
}

.change-form__item--block {
  margin-bottom: 8px;
}

/* 盒内双列里的「字段名 + 控件」横排一格 */
/* 盒内双列里的「字段名 + 控件」横排一格：必须比 apple-form 的 .ap-form-grid-2 > .af-cell
   纵向 flex 规则更具体，否则字段名被挤到输入框上方居中错位 */
html:is([data-ui-edition='apple'], [data-ui-edition='liquid']) .af-cell--inline {
  flex-direction: row;
  align-items: center;
  gap: 12px;
  min-height: 46px;
  padding-top: 0;

  .el-form-item {
    flex: 1;
    min-width: 0;
    margin-bottom: 0;
  }

  .change-form__label {
    flex: none;
    width: auto;
    white-space: nowrap;
  }
}

.change-form__files {
  padding: 2px 0 12px;
}

/* 老版：恢复普通上下堆叠，不出现新版字段轴 */
html[data-ui-edition='classic'] .change-form__row,
html[data-ui-edition='classic'] .af-cell--inline {
  display: block;
  min-height: 0;
  border-top: 0;
}

html[data-ui-edition='classic'] .change-form__label {
  display: none;
}
</style>
