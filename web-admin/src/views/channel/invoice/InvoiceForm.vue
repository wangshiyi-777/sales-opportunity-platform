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
      <el-form-item v-if="!fixedPlan" label="本方合同" required>
        <ContractSelect v-model="formData.contractId" :disabled="formType === 'update'" />
      </el-form-item>
      <el-form-item v-if="fixedPlan" label="应收计划">
        <ReceivablePlanSelect v-model="formData.receivablePlanId" disabled :contract-id="formData.contractId" />
      </el-form-item>
      <el-form-item v-else label="分摊方式">
        <el-radio-group v-model="allocationMode">
          <el-radio value="auto">按期次顺位</el-radio>
          <el-radio value="manual">手动分摊</el-radio>
        </el-radio-group>
      </el-form-item>
      <template v-if="!fixedPlan && allocationMode === 'manual'">
        <el-form-item v-for="(allocation, index) in allocations" :key="index" :label="'分摊 ' + (index + 1)">
          <div class="flex gap-8px w-full">
            <ReceivablePlanSelect v-model="allocation.receivablePlanId" :contract-id="formData.contractId" />
            <el-input v-model="allocation.amount" placeholder="金额" />
            <el-button link type="danger" @click="allocations.splice(index, 1)">移除</el-button>
          </div>
        </el-form-item>
        <el-button link type="primary" @click="allocations.push({ amount: '' })">添加分摊期次</el-button>
      </template>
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
import { InvoiceApi, Invoice, type InvoiceAllocation } from '@/api/channel/invoice'
import { ReceivablePlanApi } from '@/api/channel/receivableplan'
import { ContractApi } from '@/api/channel/contract'
import ContractSelect from '../components/ContractSelect.vue'
import { useUserStore } from '@/store/modules/user'
import ReceivablePlanSelect from '../components/ReceivablePlanSelect.vue'
import PartySelect from '../components/PartySelect.vue'
import UserSelect from '../components/UserSelect.vue'
import { formatAmountWan } from '../components/useChannelFormat'
import { generateUUID } from '@/utils'

defineOptions({ name: 'ChannelInvoiceForm' })

const message = useMessage()
const dialogVisible = ref(false)
const formLoading = ref(false)
const formType = ref<'create' | 'update'>('create')
const fixedPlan = ref(false)
const formRef = ref()
const allocationMode = ref<'auto' | 'manual'>('auto')
const allocations = ref<{ receivablePlanId?: number; amount: number | string }[]>([])
const formData = ref<Invoice>({ invoiceType: 'normal' })
/** 金额实时换算成「万」，避免用户数位数（25 的表单规范） */
const amountWan = computed(() => {
  const raw = formData.value.amount
  const num = Number(raw)
  if (!raw || Number.isNaN(num)) return ''
  return formatAmountWan(num)
})
const MONEY = /^\d{1,16}(\.\d{1,2})?$/
const formRules = {
  invoiceType: [{ required: true, message: '请选择发票类型', trigger: 'change' }],
  amount: [
    { required: true, message: '请输入开票金额', trigger: 'blur' },
    { pattern: MONEY, message: '金额须为正数，最多两位小数', trigger: 'blur' }
  ],
  taxRate: [{ pattern: /^\d{1,3}(\.\d{1,2})?$/, message: '税率格式不正确', trigger: 'blur' }],
  ownerUserId: [{ required: true, message: '请选择开票负责人', trigger: 'change' }]
}

watch(() => formData.value.contractId, async (id) => {
  if (!id || formType.value !== 'create') return
  allocations.value = []
  const contract = await ContractApi.getContract(id)
  if (formData.value.contractId === id && contract) {
    formData.value.invoiceType = contract.defaultInvoiceType ?? 'special'
    formData.value.taxRate = contract.defaultTaxRate ?? 6
  }
})

/** 本次填写的幂等键：按次生成，避免每次提交现生成导致重复草稿 */
let invoiceKey = 'invoice-' + generateUUID()

const open = async (type: 'create' | 'update', id?: number, defaults?: Partial<Invoice>) => {
  // 新开一次 = 一张新票；换新键，避免沿用上一次
  invoiceKey = 'invoice-' + generateUUID()
  dialogVisible.value = true
  formType.value = type
  fixedPlan.value = !!defaults?.receivablePlanId
  allocationMode.value = 'auto'
  allocations.value = []
  formData.value = {
    invoiceType: 'special',
    taxRate: 6,
    ownerUserId: useUserStore().getUser.id,
    // 打开表单时生成、提交时复用：连点或超时重试只建一张发票草稿
    requestKey: invoiceKey,
    ...(defaults ?? {})
  }
  nextTick(() => formRef.value?.clearValidate())
  if (fixedPlan.value && defaults?.receivablePlanId && !defaults.contractId) {
    const plan = await ReceivablePlanApi.getReceivablePlan(defaults.receivablePlanId)
    formData.value.contractId = plan?.contractId
    formData.value.buyerPartyId = plan?.payerPartyId ?? undefined
  }
  if (type === 'update' && id) {
    formLoading.value = true
    try {
      formData.value = await InvoiceApi.getInvoice(id)
      allocations.value = await InvoiceApi.allocations(id)
      allocationMode.value = allocations.value.length ? 'manual' : 'auto'
    } finally {
      formLoading.value = false
    }
  }
}

const emit = defineEmits<{ success: [] }>()
const submitForm = async () => {
  await formRef.value.validate()
  if (!formData.value.contractId && !formData.value.receivablePlanId) return message.warning('请选择本方合同')
  if (!fixedPlan.value && allocationMode.value === 'manual' &&
    (!allocations.value.length || allocations.value.some((item) => !item.receivablePlanId || !(Number(item.amount) > 0)))) {
    return message.warning('请填写分摊期次及金额')
  }
  formLoading.value = true
  try {
    await InvoiceApi.saveDraft({
      ...formData.value,
      receivablePlanId: fixedPlan.value ? formData.value.receivablePlanId : undefined,
      allocations: !fixedPlan.value && allocationMode.value === 'manual' ? allocations.value as InvoiceAllocation[] : undefined,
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
