<template>
  <Drawer v-model="visible" title="登记回款通道费" width="480px">
    <el-form :model="form" label-position="top" v-loading="loading">
      <el-form-item label="商机">
        <span class="font-600">{{ name }}</span>
      </el-form-item>
      <el-form-item label="回款通道" required>
        <PartySelect v-model="form.collectionPartyId" placeholder="如季总" />
      </el-form-item>
      <el-form-item label="扣法" required>
        <el-radio-group v-model="form.deductMode">
          <el-radio value="contract">签约时扣</el-radio>
          <el-radio value="receipt">回款时扣</el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="费率">
        <el-input v-model="form.rate" placeholder="如 6 表示 6 个点；直接扣金额就留空" clearable>
          <template #append>个点</template>
        </el-input>
      </el-form-item>
      <el-form-item label="金额">
        <el-input v-model="form.amount" :placeholder="amountPlaceholder" clearable>
          <template #append>元</template>
        </el-input>
        <div v-if="amountWan" class="mt-2px text-12px text-[#5C6066]">= {{ amountWan }}</div>
      </el-form-item>
      <el-form-item label="日期" required>
        <el-date-picker
          v-model="form.occurredDate"
          type="date"
          value-format="YYYY-MM-DD"
          class="!w-full"
        />
      </el-form-item>
      <el-form-item label="依据">
        <el-input
          v-model="form.source"
          placeholder="原话或备注，如「跟季总签合同需要扣掉 6 个点」"
          maxlength="1000"
        />
      </el-form-item>
      <el-form-item label="说明">
        <el-input v-model="form.remark" maxlength="500" />
      </el-form-item>
      <div class="fee-hint">
        通道费单独留存，不算任何人欠我们的。签约时扣的从实际收款差额中扣除，回款时扣的从未收中扣除。
      </div>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">登记通道费</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { DebtApi } from '@/api/channel/debt'
import { generateUUID } from '@/utils'
import { OpportunityApi } from '@/api/channel/opportunity'
import { formatAmount, formatAmountWan } from '../components/useChannelFormat'
import PartySelect from './PartySelect.vue'

/** 登记季总等回款通道收取的费用 */
defineOptions({ name: 'ChannelFeeDialog' })

const emit = defineEmits<{ success: [] }>()
const message = useMessage()
const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const opportunityId = ref<number>()
const name = ref('')
const agreed = ref<number | null>(null)
const form = reactive<{
  collectionPartyId: number | null
  deductMode: 'contract' | 'receipt'
  rate: string
  amount: string
  occurredDate: string
  source: string
  remark: string
  requestKey: string
}>({
  collectionPartyId: null,
  deductMode: 'contract',
  rate: '',
  amount: '',
  occurredDate: '',
  source: '',
  remark: '',
  requestKey: ''
})

const amountPlaceholder = computed(() => {
  const rate = Number(form.rate)
  if (form.rate && rate > 0 && agreed.value) {
    return `按约定价自动算：${formatAmount(Math.round(agreed.value * rate) / 100, '')}`
  }
  return '按费率扣时可留空'
})

/** 金额实时换算成「万」，避免用户数位数（25 的表单规范） */
const amountWan = computed(() => {
  const raw = form.amount
  const num = Number(raw)
  if (!raw || Number.isNaN(num)) return ''
  return formatAmountWan(num)
})

const today = () => {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

const open = async (
  id: number,
  preset?: { agreedPrice?: number | null; rate?: number | null; source?: string }
) => {
  visible.value = true
  loading.value = true
  opportunityId.value = id
  Object.assign(form, {
    collectionPartyId: null,
    deductMode: 'contract',
    rate: '',
    amount: '',
    occurredDate: today(),
    source: preset?.source ?? '',
    remark: '',
    // 四期（B-4）：通道费登记必须带幂等键
    requestKey: 'fee-' + generateUUID()
  })
  if (preset?.rate) form.rate = String(preset.rate)
  try {
    const data = await OpportunityApi.getOpportunity(id)
    name.value = data.name || ''
    form.collectionPartyId = data.collectionPartyId ?? null
    agreed.value =
      preset?.agreedPrice ??
      (data.agreedPrice === null || data.agreedPrice === undefined
        ? null
        : Number(data.agreedPrice))
  } finally {
    loading.value = false
  }
}
defineExpose({ open })

const num = (value: string) => {
  const raw = String(value ?? '')
    .replace(/,/g, '')
    .trim()
  return raw ? Number(raw) : null
}

const submit = async () => {
  const rate = num(form.rate)
  const amount = num(form.amount)
  if (!form.collectionPartyId) {
    message.warning('请选择回款通道')
    return
  }
  if (
    (rate === null || Number.isNaN(rate) || rate <= 0) &&
    (amount === null || Number.isNaN(amount) || amount <= 0)
  ) {
    message.warning('请填写费率或金额')
    return
  }
  saving.value = true
  try {
    await DebtApi.createFee({
      opportunityId: opportunityId.value!,
      collectionPartyId: form.collectionPartyId,
      deductMode: form.deductMode,
      rate: rate && rate > 0 ? rate / 100 : null,
      amount: amount && amount > 0 ? amount : null,
      occurredDate: form.occurredDate,
      source: form.source || undefined,
      remark: form.remark || undefined,
      requestKey: form.requestKey
    })
    message.success('已登记通道费')
    visible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.fee-hint {
  margin-left: 0;
  font-size: 12px;
  line-height: 1.6;
  color: var(--el-text-color-secondary);
}
</style>
