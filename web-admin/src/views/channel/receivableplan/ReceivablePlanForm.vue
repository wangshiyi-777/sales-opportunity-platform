<template>
  <Drawer :title="dialogTitle" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="formLoading"
    >
      <el-divider content-position="left">基本信息</el-divider>
      <el-form-item label="本方合同" prop="contractId">
        <ContractSelect
          v-model="formData.contractId"
          kind="own"
          :disabled="formType === 'update'"
          placeholder="搜索本方合同名称"
        />
      </el-form-item>
      <el-form-item label="合同内期次编号" prop="installmentNo">
        <el-input-number v-model="formData.installmentNo" :min="1" class="!w-full" />
      </el-form-item>
      <el-form-item label="应收款项名称" prop="name">
        <el-input v-model="formData.name" placeholder="请输入应收款项名称" />
      </el-form-item>
      <el-form-item label="预计付款主体" prop="payerPartyId">
        <PartySelect v-model="formData.payerPartyId" placeholder="搜索付款主体名称" />
      </el-form-item>
      <el-divider content-position="left">金额与触发</el-divider>
      <el-form-item label="本期应收金额" prop="amount">
        <el-input v-model="formData.amount" placeholder="最多两位小数">
          <template #append>元</template>
        </el-input>
        <div v-if="amountWan" class="mt-2px text-12px text-[#5C6066]">= {{ amountWan }}</div>
      </el-form-item>
      <el-form-item label="触发依据" prop="triggerType">
        <el-select
          v-model="formData.triggerType"
          placeholder="请选择触发依据"
          class="!w-full"
          @change="handleTriggerChange"
        >
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_RECEIVABLE_PLAN_TRIGGER_TYPE)"
            :key="dict.value"
            :label="dict.label"
            :value="dict.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item
        v-if="formData.triggerType === 'milestone'"
        label="挂到哪个里程碑"
        prop="acceptanceId"
      >
        <el-select
          v-model="formData.acceptanceId"
          :placeholder="formData.contractId ? '请选择里程碑' : '请先选择本方合同'"
          :disabled="!formData.contractId"
          :loading="milestoneLoading"
          clearable
          class="!w-full"
        >
          <el-option
            v-for="item in milestones"
            :key="item.id"
            :label="milestoneLabel(item)"
            :value="item.id!"
          >
            <span>{{ milestoneName(item) }}</span>
            <span
              v-if="milestoneStatusText(item)"
              class="ml-6px text-12px text-[var(--el-text-color-secondary)]"
            >
              {{ milestoneStatusText(item) }}
            </span>
          </el-option>
        </el-select>
      </el-form-item>
      <el-form-item label="付款触发条件" prop="triggerDescription">
        <el-input v-model="formData.triggerDescription" placeholder="可填写付款触发条件描述" />
      </el-form-item>
      <el-form-item label="收款类型">
        <el-select v-model="formData.planKind" class="!w-full" placeholder="阶段款">
          <el-option label="预付款" value="advance" />
          <el-option label="阶段款" value="progress" />
          <el-option label="终验款" value="final_accept" />
          <el-option label="质保尾款" value="warranty" />
          <el-option label="按年维保费" value="annual" />
        </el-select>
      </el-form-item>
      <el-form-item v-if="formData.planKind === 'warranty'" label="质保期（天）">
        <el-input-number v-model="formData.warrantyDays" :min="0" placeholder="默认 365" />
      </el-form-item>
      <el-form-item label="到期日" prop="dueDate">
        <el-date-picker
          v-model="formData.dueDate"
          value-format="YYYY-MM-DD"
          type="date"
          class="!w-full"
        />
      </el-form-item>
      <el-form-item
        v-if="['signing', 'milestone'].includes(formData.triggerType ?? '')"
        label="账期天数"
        prop="paymentTermDays"
      >
        <el-input-number
          v-model="formData.paymentTermDays"
          :min="0"
          :max="3650"
          :step="15"
          controls-position="right"
          class="!w-180px"
        />
        <span class="ml-8px text-12px text-[var(--el-text-color-secondary)]">
          {{ formData.triggerType === 'signing' ? '合同签署' : '里程碑完成' }}后 N
          天到期；不填按当天到期
        </span>
      </el-form-item>
      <el-divider content-position="left">催收与备注</el-divider>
      <el-form-item label="催收负责人" prop="ownerUserId">
        <UserSelect v-model="formData.ownerUserId" placeholder="请选择催收负责人" />
      </el-form-item>
      <el-form-item label="应收备注" prop="remark">
        <el-input v-model="formData.remark" type="textarea" :rows="3" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="formLoading" @click="submitForm">
        {{ formType === 'update' ? '保存修改' : '新增应收计划' }}
      </el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { ReceivablePlanApi, ReceivablePlan } from '@/api/channel/receivableplan'
import { AcceptanceApi, Acceptance } from '@/api/channel/acceptance'
import ContractSelect from '../components/ContractSelect.vue'
import PartySelect from '../components/PartySelect.vue'
import UserSelect from '../components/UserSelect.vue'
import { formatAmountWan } from '../components/useChannelFormat'

defineOptions({ name: 'ChannelReceivablePlanForm' })
const { t } = useI18n()
const message = useMessage()
const dialogVisible = ref(false)
const dialogTitle = ref('')
const formLoading = ref(false)
const formType = ref<'create' | 'update'>('create')
const formRef = ref()
const moneyRule = {
  pattern: /^-?\d{1,16}(\.\d{1,2})?$/,
  message: '请输入金额，最多两位小数',
  trigger: 'blur'
}
type FormModel = Omit<ReceivablePlan, 'payerPartyId'> & { payerPartyId?: number }
const formData = ref<FormModel>({ status: 'active', currency: 'CNY', triggerType: 'date' })
/** 金额实时换算成「万」，避免用户数位数（25 的表单规范） */
const amountWan = computed(() => {
  const raw = formData.value.amount
  const num = Number(raw)
  if (!raw || Number.isNaN(num)) return ''
  return formatAmountWan(num)
})

/** 里程碑触发：按所选合同拉该合同所在项目的里程碑 */
const milestones = ref<Acceptance[]>([])
const milestoneLoading = ref(false)
const loadMilestones = async () => {
  const contractId = formData.value.contractId
  if (!contractId) {
    milestones.value = []
    return
  }
  milestoneLoading.value = true
  try {
    milestones.value = (await AcceptanceApi.listByContract(contractId)) ?? []
  } catch {
    milestones.value = []
  } finally {
    milestoneLoading.value = false
  }
}
/** 选项名称：终验加「（最终验收）」 */
const milestoneName = (item: Acceptance) => {
  const name = item.name || `#${item.id}`
  return item.kind === 'final' ? `${name}（最终验收）` : name
}
/** 已完成 / 进行中加状态小字；未开始不显示 */
const milestoneStatusText = (item: Acceptance) => {
  if (item.status !== 'passed' && item.status !== 'in_progress') return ''
  const fallback = item.status === 'passed' ? '已完成' : '进行中'
  const label = getStrDictOptions(DICT_TYPE.CHANNEL_ACCEPTANCE_STATUS).find(
    (dict) => dict.value === item.status
  )?.label
  return label ?? fallback
}
const milestoneLabel = (item: Acceptance) => {
  const status = milestoneStatusText(item)
  return status ? `${milestoneName(item)} · ${status}` : milestoneName(item)
}

/** 合同变了：重新拉里程碑；已选的里程碑不在新列表里就清掉 */
watch(
  () => formData.value.contractId,
  async (contractId, oldContractId) => {
    if (contractId === oldContractId) return
    await loadMilestones()
    if (
      formData.value.acceptanceId &&
      !milestones.value.some((item) => item.id === formData.value.acceptanceId)
    ) {
      formData.value.acceptanceId = undefined
    }
  }
)

/** 触发依据切换：清掉另一套字段的校验残留 */
const handleTriggerChange = () => {
  nextTick(() => formRef.value?.clearValidate(['dueDate', 'acceptanceId']))
  if (
    formData.value.triggerType === 'milestone' &&
    formData.value.contractId &&
    !milestones.value.length
  ) {
    loadMilestones()
  }
}

const formRules = {
  contractId: [{ required: true, message: '本方合同不能为空', trigger: 'change' }],
  installmentNo: [{ required: true, message: '期次编号不能为空', trigger: 'blur' }],
  name: [{ required: true, message: '应收款项名称不能为空', trigger: 'blur' }],
  amount: [{ required: true, message: '本期应收金额不能为空', trigger: 'blur' }, moneyRule],
  triggerType: [{ required: true, message: '触发依据不能为空', trigger: 'change' }],
  // 里程碑触发时，必须挂到一个里程碑上
  acceptanceId: [
    {
      validator: (_rule: any, value: any, callback: any) => {
        if (formData.value.triggerType === 'milestone' && !value) {
          callback(new Error('请选择挂靠的里程碑'))
        } else {
          callback()
        }
      },
      trigger: 'change'
    }
  ],
  // 指定日期触发时才要求填到期日
  dueDate: [
    {
      validator: (_rule: any, value: any, callback: any) => {
        if (formData.value.triggerType === 'date' && !value) {
          callback(new Error('指定日期触发时到期日不能为空'))
        } else {
          callback()
        }
      },
      trigger: 'change'
    }
  ],
  ownerUserId: [{ required: true, message: '催收负责人不能为空', trigger: 'change' }]
}

const resetForm = () => {
  formData.value = { status: 'active', currency: 'CNY', triggerType: 'date' }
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
      const data = await ReceivablePlanApi.getReceivablePlan(id)
      formData.value = { ...data, payerPartyId: data.payerPartyId ?? undefined }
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
    const data: ReceivablePlan = {
      ...formData.value,
      // 首期只支持 CNY：币种不在表单中暴露，提交时兜底固定为 CNY
      currency: formData.value.currency || 'CNY',
      // 只有里程碑触发才保留挂靠的里程碑；其他触发方式提交时清空
      acceptanceId:
        formData.value.triggerType === 'milestone' ? (formData.value.acceptanceId ?? null) : null,
      amount: formData.value.amount === '' ? undefined : formData.value.amount
    }
    if (formType.value === 'create') {
      await ReceivablePlanApi.createReceivablePlan(data)
      message.success(t('common.createSuccess'))
    } else {
      await ReceivablePlanApi.updateReceivablePlan(data)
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
