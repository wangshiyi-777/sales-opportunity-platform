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
      <el-form-item label="实际付款主体" prop="payerPartyId">
        <PartySelect v-model="formData.payerPartyId" placeholder="搜索付款主体名称" />
      </el-form-item>
      <el-form-item label="实际到账金额" prop="amount">
        <el-input v-model="formData.amount" placeholder="最多两位小数">
          <template #append>元</template>
        </el-input>
        <!-- 25 的规则：金额按元输入，旁边实时换算成「万」，不用自己数位数 -->
        <div v-if="amountWan" class="mt-2px text-12px text-[#5C6066]">= {{ amountWan }}</div>
        <!--
          E-41：填金额时顺手比对「这一单还差多少 / 开票多少」——
          差得多就说明不是这一单的款，或者只是个手续费；给一句人话，不拦保存。
        -->
        <div v-if="amountCheck" class="receipt-check" :class="`is-${amountCheck.tone}`">
          <span class="receipt-check__label">{{ amountCheck.label }}</span>
          <span class="receipt-check__text">{{ amountCheck.text }}</span>
        </div>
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
      <el-button type="primary" :loading="formLoading" @click="submitForm">保存</el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import dayjs from 'dayjs'
import { ReceiptApi, Receipt } from '@/api/channel/receipt'
import { OpportunityApi } from '@/api/channel/opportunity'
import { OpportunityPartyApi } from '@/api/channel/opportunityparty'
import OpportunitySelect from '../components/OpportunitySelect.vue'
import PartySelect from '../components/PartySelect.vue'

import ChannelUploadFile from '../components/ChannelUploadFile.vue'
import { formatAmount, formatAmountWan } from '../components/useChannelFormat'
import { useChannelNames } from '../components/useChannelNames'
import { generateUUID } from '@/utils'
defineOptions({ name: 'ChannelReceiptForm' })
const { t } = useI18n()
const message = useMessage()
const { opportunityName } = useChannelNames()
const dialogVisible = ref(false)
const formLoading = ref(false)
const formType = ref<'create' | 'update'>('create')
const formRef = ref()
const moneyRule = {
  pattern: /^\d{1,16}(\.\d{1,2})?$/,
  message: '请输入非负金额，最多两位小数',
  trigger: 'blur'
}
const formData = ref<Receipt>({
  status: 'draft',
  currency: 'CNY',
  receivedTime: dayjs().format('x')
})
/** 标题写「动作 · 对象」，对象取所属商机名 */
const dialogTitle = computed(() => {
  const action = formType.value === 'create' ? '登记到账' : '编辑到账'
  const name = formData.value.opportunityId ? opportunityName(formData.value.opportunityId) : ''
  return name ? `${action} · ${name}` : action
})
/** 金额实时换算成「万」，避免用户数位数（25 的表单规范） */
const amountWan = computed(() => {
  const raw = formData.value.amount
  const num = Number(raw)
  if (!raw || Number.isNaN(num)) return ''
  return formatAmountWan(num)
})
const formRules = {
  opportunityId: [{ required: true, message: '所属商机不能为空', trigger: 'change' }],
  payerPartyId: [{ required: true, message: '实际付款主体不能为空', trigger: 'change' }],
  amount: [{ required: true, message: '实际到账金额不能为空', trigger: 'blur' }, moneyRule],
  receivedTime: [{ required: true, message: '实际到账时间不能为空', trigger: 'change' }]
}

const resetForm = () => {
  formData.value = { status: 'draft', currency: 'CNY', receivedTime: dayjs().format('x') }
  formRef.value?.resetFields()
}

/** E-41：最近一次取到的这个商机的金额概览（与上面带默认值共用同一次请求） */
const summaryFor = reactive<{ today: Awaited<ReturnType<typeof OpportunityApi.getAmountSummary>> | null }>({ today: null })

/** E-41：到账金额与「这一单还差 / 已开票未收」的比对结论 */
const amountCheck = computed(() => {
  const amount = Number(String(formData.value.amount ?? '').replace(/,/g, ''))
  if (!Number.isFinite(amount) || amount <= 0 || !summaryFor.today) return null
  const summary = summaryFor.today
  const unpaid = Number(summary.unpaidAmount ?? 0)
  const invoicedUnreceived = Number(summary.invoicedUnreceivedAmount ?? 0)
  const cents = (value: number) => Math.round(value * 100)
  if (invoicedUnreceived > 0 && Math.abs(cents(amount) - cents(invoicedUnreceived)) <= 100) {
    return { tone: 'ok', label: '对上了', text: `与已开票未收一致（${formatAmount(invoicedUnreceived, '')}）` }
  }
  if (unpaid > 0 && Math.abs(cents(amount) - cents(unpaid)) <= 100) {
    return { tone: 'ok', label: '对上了', text: `与这一单还差一致（${formatAmount(unpaid, '')}）` }
  }
  if (unpaid > 0 && cents(amount) < cents(unpaid) && cents(amount) >= cents(unpaid) - 3000) {
    return { tone: 'warn', label: '差额小', text: `比还差少的这一点像银行手续费（还差 ${formatAmount(unpaid, '')}）` }
  }
  if (unpaid > 0 && cents(amount) > cents(unpaid)) {
    return { tone: 'warn', label: '多收了', text: `比这一单还差 ${formatAmount(amount - unpaid, '')}：可能是分期款或别单的款，确认后再核销` }
  }
  if (unpaid > 0) {
    return { tone: 'info', label: '少于还差', text: `还差 ${formatAmount(unpaid, '')}，这笔只核销一部分` }
  }
  return { tone: 'info', label: '这单没有未收', text: '这一单的应收都已收齐，确认是不是别的单的款' }
})

/** 新增时按所选商机带默认：金额默认「还欠」、付款主体默认最终客户（可改成渠道） */
const applyOpportunityDefaults = async (opportunityId: number) => {
  try {
    const [summary, partyPage] = await Promise.all([
      OpportunityApi.getAmountSummary(opportunityId).catch(() => undefined),
      OpportunityPartyApi.getOpportunityPartyPage({
        pageNo: 1,
        pageSize: 100,
        opportunityId,
        role: 'end_customer'
      }).catch(() => ({ list: [] }))
    ])
    summaryFor.today = summary ?? null
    if (!formData.value.amount && summary && Number(summary.unpaidAmount) > 0) {
      formData.value.amount = Number(summary.unpaidAmount)
    }
    if (!formData.value.payerPartyId) {
      const customer = partyPage?.list?.find((item) => item.role === 'end_customer')
      if (customer?.partyId) formData.value.payerPartyId = customer.partyId
    }
  } catch {
    // 商机不可见时保持空值，不阻塞录入
  }
}
// 新增时选定商机后自动带出默认值（金额「还欠」、付款主体「客户」）
watch(
  () => formData.value.opportunityId,
  (id) => {
    if (formType.value === 'create' && id) applyOpportunityDefaults(id)
  }
)

/** 本次填写的幂等键：打开时生成、提交复用，连点或重试只建一条到账 */
let receiptKey = 'receipt-' + generateUUID()

const open = async (type: 'create' | 'update', id?: number, defaults?: Record<string, any>) => {
  // 新开一次 = 一条新到账；换新键，避免沿用上一次
  receiptKey = 'receipt-' + generateUUID()
  dialogVisible.value = true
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
      // 到账记录编码由系统生成，不让人填
      data.code = data.code || `R${dayjs().format('YYYYMMDDHHmmss')}${Math.floor(Math.random() * 90 + 10)}`
      // 打开表单时生成、提交时复用：连点或超时重试只建一条到账
      data.requestKey = data.requestKey || receiptKey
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
/* E-41：到账金额比对提示 */
.receipt-check {
  display: flex;
  gap: 6px;
  margin-top: 4px;
  font-size: 12px;

  &.is-ok .receipt-check__label {
    color: var(--el-color-success);
  }

  &.is-warn .receipt-check__label {
    color: var(--el-color-warning-dark-2);
  }

  &.is-info .receipt-check__label {
    color: var(--el-text-color-secondary);
  }
}

.receipt-check__label {
  flex: none;
  font-weight: 500;
}

.receipt-check__text {
  color: var(--el-text-color-secondary);
}

