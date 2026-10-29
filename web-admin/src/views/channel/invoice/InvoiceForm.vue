<template>
  <Drawer
    :title="formType === 'create' ? '登记待开票' : '修改待开票'"
    v-model="dialogVisible"
    width="560"
  >
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="formLoading"
    >
      <el-form-item label="应收计划" prop="receivablePlanId">
        <ReceivablePlanSelect
          v-model="formData.receivablePlanId"
          :disabled="formType === 'update' || fixedPlan"
          :contract-id="formData.contractId"
          placeholder="搜索应收计划"
        />
      </el-form-item>
      <el-form-item v-if="planHint" label="可开票余额">
        <span class="text-[var(--el-text-color-secondary)]">{{ planHint }}</span>
      </el-form-item>
      <el-form-item label="发票类型" prop="invoiceType">
        <el-radio-group v-model="formData.invoiceType">
          <el-radio
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_INVOICE_TYPE)"
            :key="dict.value"
            :value="dict.value"
          >
            {{ dict.label }}
          </el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="开票金额" prop="amount">
        <el-input v-model="formData.amount" placeholder="价税合计，最多两位小数">
          <template #append>元</template>
        </el-input>
        <div v-if="amountWan" class="mt-2px text-12px text-[#5C6066]">= {{ amountWan }}</div>
      </el-form-item>
      <el-form-item label="税率" prop="taxRate">
        <el-input v-model="formData.taxRate" placeholder="如 6，可不填" class="!w-160px">
          <template #append>%</template>
        </el-input>
      </el-form-item>
      <el-form-item label="购方主体" prop="buyerPartyId">
        <PartySelect v-model="formData.buyerPartyId" placeholder="默认取应收计划的付款方" />
      </el-form-item>
      <el-form-item label="开票负责人" prop="ownerUserId">
        <UserSelect v-model="formData.ownerUserId" />
      </el-form-item>
      <el-form-item label="备注" prop="remark">
        <el-input
          v-model="formData.remark"
          type="textarea"
          :rows="2"
          placeholder="开票内容、抬头说明等"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="formLoading" @click="submitForm">
        {{ formType === 'update' ? '保存修改' : '登记待开票' }}
      </el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { DICT_TYPE, getStrDictOptions } from '@/utils/dict'
import { InvoiceApi, Invoice } from '@/api/channel/invoice'
import { ReceivablePlanApi } from '@/api/channel/receivableplan'
import { useUserStore } from '@/store/modules/user'
import ReceivablePlanSelect from '../components/ReceivablePlanSelect.vue'
import PartySelect from '../components/PartySelect.vue'
import UserSelect from '../components/UserSelect.vue'
import { formatAmount, formatWan } from '../components/useChannelFormat'

defineOptions({ name: 'ChannelInvoiceForm' })

const message = useMessage()
const dialogVisible = ref(false)
const formLoading = ref(false)
const formType = ref<'create' | 'update'>('create')
const fixedPlan = ref(false)
const formRef = ref()
const planHint = ref('')
const formData = ref<Invoice>({ invoiceType: 'normal' })
/** 金额实时换算成「万」，避免用户数位数（25 的表单规范） */
const amountWan = computed(() => {
  const raw = formData.value.amount
  const num = Number(raw)
  if (!raw || Number.isNaN(num)) return ''
  return Math.abs(num) < 10000 ? `${num.toFixed(2)} 元` : formatWan(num)
})
const MONEY = /^\d{1,16}(\.\d{1,2})?$/
const formRules = {
  receivablePlanId: [{ required: true, message: '请选择应收计划', trigger: 'change' }],
  invoiceType: [{ required: true, message: '请选择发票类型', trigger: 'change' }],
  amount: [
    { required: true, message: '请输入开票金额', trigger: 'blur' },
    { pattern: MONEY, message: '金额须为正数，最多两位小数', trigger: 'blur' }
  ],
  taxRate: [{ pattern: /^\d{1,3}(\.\d{1,2})?$/, message: '税率格式不正确', trigger: 'blur' }],
  ownerUserId: [{ required: true, message: '请选择开票负责人', trigger: 'change' }]
}

/** 选中应收计划后提示该期金额，并默认带出付款方与未开票余额 */
const loadPlanHint = async (planId?: number) => {
  planHint.value = ''
  if (!planId) return
  try {
    const plan = await ReceivablePlanApi.getReceivablePlan(planId)
    const page = await InvoiceApi.getInvoicePage({
      pageNo: 1,
      pageSize: 200,
      receivablePlanId: planId
    })
    const occupied = (page.list as Invoice[])
      .filter(
        (item) => ['draft', 'issued'].includes(item.status ?? '') && item.id !== formData.value.id
      )
      .reduce((sum, item) => sum + Math.round(Number(item.amount ?? 0) * 100), 0)
    const left = Math.max(0, Math.round(Number(plan.amount ?? 0) * 100) - occupied) / 100
    planHint.value = `本期应收 ${formatAmount(plan.amount, '')}，已开/待开 ${formatAmount(occupied / 100, '')}，可开 ${formatAmount(left, '')}`
    if (formType.value === 'create') {
      if (!formData.value.amount && left > 0) formData.value.amount = left
      if (!formData.value.buyerPartyId && plan.payerPartyId)
        formData.value.buyerPartyId = plan.payerPartyId
    }
  } catch {
    planHint.value = ''
  }
}
watch(() => formData.value.receivablePlanId, loadPlanHint)

const open = async (type: 'create' | 'update', id?: number, defaults?: Partial<Invoice>) => {
  dialogVisible.value = true
  formType.value = type
  fixedPlan.value = !!defaults?.receivablePlanId
  formData.value = {
    invoiceType: 'normal',
    ownerUserId: useUserStore().getUser.id,
    requestKey: `invoice-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`,
    ...(defaults ?? {})
  }
  nextTick(() => formRef.value?.clearValidate())
  if (type === 'update' && id) {
    formLoading.value = true
    try {
      formData.value = await InvoiceApi.getInvoice(id)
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
    await InvoiceApi.saveDraft({
      ...formData.value,
      taxRate: formData.value.taxRate === '' ? undefined : formData.value.taxRate
    })
    message.success('已登记待开票')
    dialogVisible.value = false
    emit('success')
  } finally {
    formLoading.value = false
  }
}
defineExpose({ open })
</script>
