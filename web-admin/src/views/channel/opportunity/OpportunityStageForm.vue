<template>
  <Drawer title="变更商机阶段" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="loading"
      class="stage-form"
    >
      <!-- ① 这一单现在在哪：商机名 + 当前阶段微环胶囊 -->
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="folder" :size="13" />
          <span>这一单</span>
          <span class="ap-form-group__hint">
            <ChBadge tone="cobalt" icon="ring" :progress="stageProgress">{{ stageLabel }}</ChBadge>
          </span>
        </div>
        <div class="af-cell__body">
          <div class="stage-form__row">
            <span class="stage-form__label"><ChIcon name="file-text" :size="14" />商机</span>
            <span class="stage-form__value">{{ opportunity?.name || '—' }}</span>
          </div>
          <div class="stage-form__row">
            <span class="stage-form__label"><ChIcon name="layers" :size="14" />当前阶段</span>
            <span class="stage-form__value">
              <dict-tag
                :type="DICT_TYPE.CHANNEL_OPPORTUNITY_STAGE"
                :value="opportunity?.stage ?? ''"
              />
            </span>
          </div>
        </div>
      </section>

      <!-- ② 要改成什么：目标阶段 + 丢单原因（选了丢单才出现） -->
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="arrow-right" :size="13" />
          <span>目标阶段</span>
          <span class="ap-form-group__hint">可前进、回退或丢单</span>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="layers" :size="13" />改成</div>
            <el-form-item prop="status">
              <el-select
                v-model="formData.status"
                placeholder="请选择下一阶段或回退阶段"
                class="!w-full"
              >
                <el-option
                  v-for="stage in stages"
                  :key="stage.value"
                  :label="stage.label"
                  :value="stage.value"
                />
              </el-select>
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="alert-circle" :size="13" />丢单原因</div>
            <el-form-item v-if="formData.status === 'lost'" prop="lostReasonCode" required>
              <el-select
                v-model="formData.lostReasonCode"
                placeholder="必须选择，供复盘统计"
                class="!w-full"
              >
                <el-option
                  v-for="item in lostReasons"
                  :key="item.value"
                  :label="item.label"
                  :value="item.value"
                />
              </el-select>
            </el-form-item>
            <div v-else class="af-static stage-form__muted">只有丢单时要填</div>
          </div>
        </div>
        <div v-if="formData.status === 'lost'" class="af-foot-note">
          丢单后会进复盘统计，写清原因比写得多更重要。
        </div>
      </section>

      <!-- ③ 留一句话：关单 / 回退 / 跳阶段时必须写 -->
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="file-text" :size="13" />
          <span>变更说明</span>
          <span v-if="requiresReason" class="ap-form-group__hint">
            <ChBadge tone="amber" icon="dot">本次必须写</ChBadge>
          </span>
          <span v-else class="ap-form-group__hint">可选</span>
        </div>
        <el-form-item prop="reason" :required="requiresReason" class="stage-form__remark">
          <el-input
            v-model="formData.reason"
            type="textarea"
            :rows="3"
            maxlength="1000"
            show-word-limit
            :placeholder="
              requiresReason ? '关闭、回退、跳过阶段或重新打开时必须填写说明' : '可填写本次推进说明'
            "
          />
        </el-form-item>
      </section>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="loading" @click="submitForm">确认变更阶段</el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { DICT_TYPE, getStrDictOptions } from '@/utils/dict'
import { OpportunityApi, Opportunity } from '@/api/channel/opportunity'
import type { FormRules } from 'element-plus'
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'

defineOptions({ name: 'ChannelOpportunityStageForm' })
const message = useMessage()
const dialogVisible = ref(false)
const loading = ref(false)
const opportunity = ref<Opportunity>()
const formRef = ref()
const formData = reactive({ status: '', reason: '', lostReasonCode: '' })
const activeStages = ['new', 'discovery', 'proposal', 'quotation', 'negotiation']
const lostReasons = computed(() => getStrDictOptions(DICT_TYPE.CHANNEL_LOST_REASON))
const currentIndex = computed(() => activeStages.indexOf(opportunity.value?.stage ?? ''))
const isLost = computed(() => opportunity.value?.stage === 'lost')
/** 头部微环胶囊：在谈五段按位置给 20/40/60/80/100，赢单 100、丢单 0 */
const stageProgress = computed(() => {
  if (opportunity.value?.stage === 'won') return 100
  if (isLost.value) return 0
  return currentIndex.value < 0
    ? 20
    : Math.round(((currentIndex.value + 1) / activeStages.length) * 100)
})
const stageLabel = computed(
  () =>
    getStrDictOptions(DICT_TYPE.CHANNEL_OPPORTUNITY_STAGE).find(
      (item) => item.value === opportunity.value?.stage
    )?.label ?? '阶段未知'
)
/**
 * 可选阶段：活跃阶段之间可前进（跳过中间阶段需填写说明）或回退；任意活跃阶段可丢单；
 * 招标/谈判阶段可赢单；已丢单的商机可重新打开到任一活跃阶段（需填写说明）。
 */
const stages = computed(() =>
  getStrDictOptions(DICT_TYPE.CHANNEL_OPPORTUNITY_STAGE).filter((stage) => {
    if (stage.value === opportunity.value?.stage) return false
    const index = activeStages.indexOf(stage.value)
    if (isLost.value) return index >= 0
    return (
      index >= 0 ||
      stage.value === 'lost' ||
      (stage.value === 'won' && opportunity.value?.stage === 'negotiation')
    )
  })
)
const requiresReason = computed(() => {
  const target = activeStages.indexOf(formData.status)
  return (
    ['won', 'lost'].includes(formData.status) ||
    isLost.value ||
    (target >= 0 && (target < currentIndex.value || target > currentIndex.value + 1))
  )
})
const formRules: FormRules = {
  status: [{ required: true, message: '请选择目标阶段', trigger: 'change' }],
  reason: [
    {
      validator: (_rule, value, callback) =>
        callback(requiresReason.value && !value?.trim() ? new Error('请填写变更说明') : undefined),
      trigger: 'blur'
    }
  ]
}
const open = async (id: number) => {
  dialogVisible.value = true
  loading.value = true
  formData.status = ''
  formData.reason = ''
  formData.lostReasonCode = ''
  formRef.value?.clearValidate()
  try {
    opportunity.value = await OpportunityApi.getOpportunity(id)
  } finally {
    loading.value = false
  }
}
const emit = defineEmits<{ success: [] }>()
const submitForm = async () => {
  await formRef.value.validate()
  if (formData.status === 'lost' && !formData.lostReasonCode) {
    message.warning('丢单必须选择丢单原因')
    return
  }
  if (!opportunity.value?.id || opportunity.value.lockVersion === undefined) return
  loading.value = true
  try {
    await OpportunityApi.changeStage({
      id: opportunity.value.id,
      lockVersion: opportunity.value.lockVersion,
      status: formData.status,
      reason: formData.reason.trim(),
      lostReasonCode: formData.status === 'lost' ? formData.lostReasonCode : undefined
    })
    message.success('阶段已更新')
    dialogVisible.value = false
    emit('success')
  } finally {
    loading.value = false
  }
}
defineExpose({ open })
</script>

<style lang="scss" scoped>
.stage-form__row {
  display: flex;
  gap: 12px;
  align-items: center;
  min-height: 44px;
  border-top: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));

  &:first-child {
    border-top: 0;
  }
}

.stage-form__label {
  display: flex;
  flex: none;
  gap: 7px;
  align-items: center;
  width: 82px;
  font-size: 12.5px;
  color: var(--ap-ink-2, var(--el-text-color-regular));
}

.stage-form__value {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  font-size: 13px;
  color: var(--ap-ink-1, var(--el-text-color-primary));
  text-overflow: ellipsis;
  white-space: nowrap;
}

.stage-form__muted {
  font-size: 12.5px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
}

.stage-form__remark {
  margin-bottom: 10px;
}
</style>
