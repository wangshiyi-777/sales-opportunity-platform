<template>
  <Drawer title="到账核销" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="loading"
    >
      <el-form-item label="已确认到账" prop="receiptId">
        <ReceiptSelect v-model="formData.receiptId" />
      </el-form-item>
      <el-form-item label="应收计划" prop="receivablePlanId">
        <ReceivablePlanSelect v-model="formData.receivablePlanId" />
      </el-form-item>
      <el-form-item label="本次核销金额" prop="amount">
        <el-input v-model="formData.amount" placeholder="最多两位小数">
          <template #append>元</template>
        </el-input>
        <div v-if="amountWan" class="mt-2px text-12px text-[#5C6066]">= {{ amountWan }}</div>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="loading" @click="submitForm">确认核销</el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { ReceiptAllocationApi, ReceiptAllocationSaveRequest } from '@/api/channel/receiptallocation'
import ReceiptSelect from '../components/ReceiptSelect.vue'
import ReceivablePlanSelect from '../components/ReceivablePlanSelect.vue'
import type { FormRules } from 'element-plus'
import { formatAmountWan } from '../components/useChannelFormat'
import { generateUUID } from '@/utils'

defineOptions({ name: 'ChannelReceiptAllocationAllocateDialog' })
const message = useMessage()
const dialogVisible = ref(false)
const loading = ref(false)
const formRef = ref()
const moneyRule = {
  pattern: /^\d{1,16}(\.\d{1,2})?$/,
  message: '请输入非负金额，最多两位小数',
  trigger: 'blur'
}
const formData = reactive<{
  receiptId?: number
  receivablePlanId?: number
  amount?: number | string
}>({ receiptId: undefined, receivablePlanId: undefined, amount: undefined })
const formRules: FormRules = {
  receiptId: [{ required: true, message: '请选择已确认到账', trigger: 'change' }],
  receivablePlanId: [{ required: true, message: '请选择应收计划', trigger: 'change' }],
  amount: [{ required: true, message: '请输入本次核销金额', trigger: 'blur' }, moneyRule]
}
/** 本次核销金额实时换算成「万」，避免用户数位数（25 的表单规范） */
const amountWan = computed(() => {
  const raw = formData.amount
  const num = Number(raw)
  if (!raw || Number.isNaN(num)) return ''
  return formatAmountWan(num)
})
/** @param preset 从商机详情发起时预填到账、应收计划和金额（默认填到账未核销余额） */
const open = (preset?: {
  receiptId?: number
  receivablePlanId?: number
  amount?: number | string
}) => {
  dialogVisible.value = true
  formData.receiptId = preset?.receiptId
  formData.receivablePlanId = preset?.receivablePlanId
  formData.amount = preset?.amount
  // 每次打开核销 = 一次新的核销；提交时复用，连点或超时重试不会核销两次
  allocateKey.value = `allocate-${generateUUID()}`
  nextTick(() => formRef.value?.clearValidate())
}
const emit = defineEmits<{ success: [] }>()
/** 本次打开的幂等键（打开时生成，提交时复用） */
const allocateKey = ref('')
const submitForm = async () => {
  await formRef.value.validate()
  if (!formData.receiptId || !formData.receivablePlanId || formData.amount === undefined) return
  loading.value = true
  try {
    const data: ReceiptAllocationSaveRequest = {
      receiptId: formData.receiptId,
      receivablePlanId: formData.receivablePlanId,
      amount: formData.amount,
      requestKey: allocateKey.value
    }
    await ReceiptAllocationApi.allocateReceiptAllocation(data)
    message.success('核销成功')
    dialogVisible.value = false
    emit('success')
  } finally {
    loading.value = false
  }
}
defineExpose({ open })
</script>
