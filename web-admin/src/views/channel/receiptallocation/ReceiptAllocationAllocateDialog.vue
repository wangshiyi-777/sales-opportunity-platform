<template>
  <Drawer title="到账核销" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="loading"
      class="raa-form"
    >
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="wallet" :size="13" />
          <span>哪笔钱、核到哪一期</span>
          <span class="ap-form-group__hint">
            <ChBadge v-if="amountWan" tone="cobalt" icon="coin">{{ amountWan }}</ChBadge>
          </span>
        </div>
        <div class="af-cell__body">
          <div class="raa-form__row">
            <span class="raa-form__label"><ChIcon name="wallet" :size="14" />已确认到账</span>
            <div class="raa-form__value">
              <el-form-item prop="receiptId" class="raa-form__item">
                <ReceiptSelect v-model="formData.receiptId" />
              </el-form-item>
            </div>
          </div>
          <div class="raa-form__row">
            <span class="raa-form__label"><ChIcon name="layers" :size="14" />应收计划</span>
            <div class="raa-form__value">
              <el-form-item prop="receivablePlanId" class="raa-form__item">
                <ReceivablePlanSelect v-model="formData.receivablePlanId" />
              </el-form-item>
            </div>
          </div>
        </div>
      </section>

      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="coin" :size="13" />
          <span>这次核掉多少</span>
          <span class="ap-form-group__hint">一笔到账可分多次核销</span>
        </div>
        <el-form-item prop="amount" class="raa-form__item--block">
          <el-input v-model="formData.amount" placeholder="最多两位小数">
            <template #append>元</template>
          </el-input>
          <div v-if="amountWan" class="raa-form__hint">= {{ amountWan }}</div>
        </el-form-item>
        <div class="af-foot-note">
          核销后这一期应收按已收进度推进；核错了在核销记录里冲销，不会动到账本身。
        </div>
      </section>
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
import { formatWan } from '../components/useChannelFormat'
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'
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
/** 本次核销金额实时换算成「万」，避免用户数位数（25 的表单规范）；口径与全站一致走 formatWan */
const amountWan = computed(() => {
  const raw = formData.amount
  const num = Number(raw)
  if (!raw || Number.isNaN(num)) return ''
  return formatWan(num)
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

<style lang="scss" scoped>
.raa-form__row {
  display: flex;
  gap: 12px;
  align-items: center;
  min-height: 46px;
  border-top: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));

  &:first-child {
    border-top: 0;
  }
}

.raa-form__label {
  display: flex;
  flex: none;
  gap: 7px;
  align-items: center;
  width: 86px;
  font-size: 12.5px;
  color: var(--ap-ink-2, var(--el-text-color-regular));
}

.raa-form__value {
  flex: 1;
  min-width: 0;
}

.raa-form__item {
  margin-bottom: 6px;
}

.raa-form__item--block {
  margin-bottom: 8px;
}

.raa-form__hint {
  margin-top: 2px;
  font-size: 11.5px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
  font-variant-numeric: tabular-nums;
}

/* 老版：字段轴收起 */
html[data-ui-edition='classic'] .raa-form__row {
  display: block;
  min-height: 0;
  border-top: 0;
}

html[data-ui-edition='classic'] .raa-form__label {
  display: none;
}
</style>
