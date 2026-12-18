<template>
  <Drawer :title="dialogTitle" v-model="dialogVisible" width="580">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="formLoading"
      class="rfm-form"
    >
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="wallet" :size="13" />
          <span>这笔钱是哪一单的</span>
          <span class="ap-form-group__hint">
            <ChBadge v-if="amountWan" tone="emerald" icon="coin">{{ amountWan }}</ChBadge>
          </span>
        </div>
        <div class="af-cell__body">
          <div class="rfm-form__row">
            <span class="rfm-form__label"><ChIcon name="folder" :size="14" />所属商机</span>
            <div class="rfm-form__value">
              <el-form-item prop="opportunityId" class="rfm-form__item">
                <OpportunitySelect
                  v-model="formData.opportunityId"
                  :disabled="formType === 'update'"
                  placeholder="搜索商机名称"
                />
              </el-form-item>
            </div>
          </div>
          <div class="rfm-form__row">
            <span class="rfm-form__label"><ChIcon name="building" :size="14" />付款主体</span>
            <div class="rfm-form__value">
              <el-form-item prop="payerPartyId" class="rfm-form__item">
                <PartySelect v-model="formData.payerPartyId" placeholder="搜索付款主体名称" />
              </el-form-item>
            </div>
          </div>
        </div>
      </section>

      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="coin" :size="13" />
          <span>收到多少、哪天到的</span>
          <span class="ap-form-group__hint">金额按实际银行流水填</span>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="coin" :size="13" />实际到账金额</div>
            <el-form-item prop="amount">
              <el-input v-model="formData.amount" placeholder="最多两位小数">
                <template #append>元</template>
              </el-input>
              <div v-if="amountWan" class="rfm-form__hint">= {{ amountWan }}</div>
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="calendar" :size="13" />实际到账时间</div>
            <el-form-item prop="receivedTime">
              <el-date-picker
                v-model="formData.receivedTime"
                value-format="x"
                type="datetime"
                class="!w-full"
              />
            </el-form-item>
          </div>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="file-text" :size="13" />银行交易参考号</div>
            <el-form-item prop="bankReference">
              <el-input v-model="formData.bankReference" placeholder="可留空，对账时更好查" />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="file-text" :size="13" />到账备注</div>
            <el-form-item prop="remark">
              <el-input v-model="formData.remark" placeholder="例如：首款 30% 先到" />
            </el-form-item>
          </div>
        </div>
        <div class="rfm-form__files">
          <div class="af-cell__head"><ChIcon name="inbox" :size="13" />到账凭证</div>
          <ChannelUploadFile v-model="formData.attachmentFileIds" :limit="10" />
        </div>
      </section>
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
import { formatWan } from '../components/useChannelFormat'
import { useChannelNames } from '../components/useChannelNames'
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'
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
  receivedTime: dayjs().startOf('second').valueOf()
})
/** 标题写「动作 · 对象」，对象取所属商机名 */
const dialogTitle = computed(() => {
  const action = formType.value === 'create' ? '登记到账' : '编辑到账'
  const name = formData.value.opportunityId ? opportunityName(formData.value.opportunityId) : ''
  return name ? `${action} · ${name}` : action
})
/** 金额实时换算成「万」，避免用户数位数（25 的表单规范）；口径与全站一致走 formatWan */
const amountWan = computed(() => {
  const raw = formData.value.amount
  const num = Number(raw)
  if (!raw || Number.isNaN(num)) return ''
  return formatWan(num)
})
const formRules = {
  opportunityId: [{ required: true, message: '所属商机不能为空', trigger: 'change' }],
  payerPartyId: [{ required: true, message: '实际付款主体不能为空', trigger: 'change' }],
  amount: [{ required: true, message: '实际到账金额不能为空', trigger: 'blur' }, moneyRule],
  receivedTime: [{ required: true, message: '实际到账时间不能为空', trigger: 'change' }]
}

const resetForm = () => {
  formData.value = { status: 'draft', currency: 'CNY', receivedTime: dayjs().startOf('second').valueOf() }
  formRef.value?.resetFields()
}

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

<style lang="scss" scoped>
.rfm-form__row {
  display: flex;
  gap: 12px;
  align-items: center;
  min-height: 46px;
  border-top: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));

  &:first-child {
    border-top: 0;
  }
}

.rfm-form__label {
  display: flex;
  flex: none;
  gap: 7px;
  align-items: center;
  width: 86px;
  font-size: 12.5px;
  color: var(--ap-ink-2, var(--el-text-color-regular));
}

.rfm-form__value {
  flex: 1;
  min-width: 0;
}

.rfm-form__item {
  margin-bottom: 6px;
}

.rfm-form__hint {
  margin-top: 2px;
  font-size: 11.5px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
  font-variant-numeric: tabular-nums;
}

.rfm-form__files {
  padding: 2px 0 12px;
}

/* 老版：字段轴收起，恢复普通上下堆叠 */
html[data-ui-edition='classic'] .rfm-form__row {
  display: block;
  min-height: 0;
  border-top: 0;
}

html[data-ui-edition='classic'] .rfm-form__label {
  display: none;
}
</style>
