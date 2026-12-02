<template>
  <Drawer title="变更商机阶段" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="loading"
    >
      <el-form-item label="商机">{{ opportunity?.name }}</el-form-item>
      <el-form-item label="当前阶段"
        ><dict-tag :type="DICT_TYPE.CHANNEL_OPPORTUNITY_STAGE" :value="opportunity?.stage ?? ''"
      /></el-form-item>
      <el-form-item label="目标阶段" prop="status">
        <el-select v-model="formData.status" placeholder="请选择下一阶段或回退阶段" class="!w-full">
          <el-option
            v-for="stage in stages"
            :key="stage.value"
            :label="stage.label"
            :value="stage.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item v-if="formData.status === 'lost'" label="丢单原因" prop="lostReasonCode" required>
        <el-select v-model="formData.lostReasonCode" placeholder="必须选择，供复盘统计" class="!w-full">
          <el-option
            v-for="item in lostReasons"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="变更说明" prop="reason" :required="requiresReason">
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
