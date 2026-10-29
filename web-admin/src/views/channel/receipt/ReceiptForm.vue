<template>
  <Drawer :title="dialogTitle" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="formLoading"
    >
      <el-form-item label="所属商机" prop="opportunityId">
        <OpportunitySelect
          v-model="formData.opportunityId"
          :disabled="formType === 'update'"
          placeholder="搜索商机名称"
        />
      </el-form-item>
      <el-form-item label="到账记录编码" prop="code">
        <el-input v-model="formData.code" placeholder="请输入到账记录编码" />
      </el-form-item>
      <el-form-item label="实际付款主体" prop="payerPartyId">
        <PartySelect v-model="formData.payerPartyId" placeholder="搜索付款主体名称" />
      </el-form-item>
      <el-form-item label="实际到账金额" prop="amount">
        <el-input v-model="formData.amount" placeholder="最多两位小数">
          <template #append>元</template>
        </el-input>
        <!-- 25 的规则：金额按元输入，旁边实时换算成「万」，不用自己数位数 -->
        <div v-if="amountWan" class="mt-2px text-12px text-[#5C6066]">= {{ amountWan }}</div>
      </el-form-item>
      <el-form-item label="币种" prop="currency">
        <el-input v-model="formData.currency" placeholder="如 CNY" />
      </el-form-item>
      <el-form-item label="实际到账时间" prop="receivedTime">
        <el-date-picker
          v-model="formData.receivedTime"
          value-format="x"
          type="datetime"
          class="!w-full"
        />
      </el-form-item>
      <el-form-item label="银行交易参考号" prop="bankReference">
        <el-input v-model="formData.bankReference" placeholder="可留空" />
      </el-form-item>
      <el-form-item label="到账凭证" prop="attachmentFileIds">
        <ChannelUploadFile v-model="formData.attachmentFileIds" :limit="10" />
      </el-form-item>
      <el-form-item label="到账备注" prop="remark">
        <el-input v-model="formData.remark" type="textarea" :rows="3" />
      </el-form-item>
    </el-form>
    <template #footer>
      <!-- 25 的规则：按钮写动作，不写「确定」 -->
      <el-button type="primary" :loading="formLoading" @click="submitForm">
        {{ formType === 'create' ? '登记到账' : '保存修改' }}
      </el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { ReceiptApi, Receipt } from '@/api/channel/receipt'
import OpportunitySelect from '../components/OpportunitySelect.vue'
import PartySelect from '../components/PartySelect.vue'

import ChannelUploadFile from '../components/ChannelUploadFile.vue'
import { formatWan } from '../components/useChannelFormat'
defineOptions({ name: 'ChannelReceiptForm' })
const { t } = useI18n()
const message = useMessage()
const dialogVisible = ref(false)
const dialogTitle = ref('')
const formLoading = ref(false)
const formType = ref<'create' | 'update'>('create')
const formRef = ref()
const moneyRule = {
  pattern: /^\d{1,16}(\.\d{1,2})?$/,
  message: '请输入非负金额，最多两位小数',
  trigger: 'blur'
}
const formData = ref<Receipt>({ status: 'draft', currency: 'CNY' })
/** 金额实时换算成「万」，避免用户数位数（25 的表单规范） */
const amountWan = computed(() => {
  const raw = formData.value.amount
  const num = Number(raw)
  if (!raw || Number.isNaN(num)) return ''
  return Math.abs(num) < 10000 ? `${num.toFixed(2)} 元` : formatWan(num)
})
const formRules = {
  opportunityId: [{ required: true, message: '所属商机不能为空', trigger: 'change' }],
  code: [{ required: true, message: '到账记录编码不能为空', trigger: 'blur' }],
  payerPartyId: [{ required: true, message: '实际付款主体不能为空', trigger: 'change' }],
  amount: [{ required: true, message: '实际到账金额不能为空', trigger: 'blur' }, moneyRule],
  currency: [{ required: true, message: '币种不能为空', trigger: 'blur' }],
  receivedTime: [{ required: true, message: '实际到账时间不能为空', trigger: 'change' }]
}

const resetForm = () => {
  formData.value = { status: 'draft', currency: 'CNY' }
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
      formData.value = await ReceiptApi.getReceipt(id)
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
    const data: Receipt = {
      ...formData.value,
      amount: formData.value.amount === '' ? undefined : formData.value.amount
    }
    if (formType.value === 'create') {
      data.requestKey =
        data.requestKey || `receipt-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`
      await ReceiptApi.createReceipt(data)
      message.success(t('common.createSuccess'))
    } else {
      await ReceiptApi.updateReceipt(data)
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
