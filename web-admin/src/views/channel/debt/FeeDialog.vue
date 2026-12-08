<template>
  <Drawer v-model="visible" title="登记回款通道费" width="540">
    <el-form :model="form" label-position="top" v-loading="loading" class="fee-form">
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="folder" :size="13" />
          <span>哪一单、经谁回款</span>
          <span class="ap-form-group__hint">
            <ChBadge v-if="amountWan" tone="amber" icon="coin">{{ amountWan }}</ChBadge>
          </span>
        </div>
        <div class="af-cell__body">
          <div class="fee-form__row">
            <span class="fee-form__label"><ChIcon name="folder" :size="14" />商机</span>
            <span class="fee-form__value">{{ name || '—' }}</span>
          </div>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="building" :size="13" />回款通道</div>
            <el-form-item required>
              <PartySelect v-model="form.collectionPartyId" placeholder="如季总" />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="layers" :size="13" />扣法</div>
            <div class="af-cell__body">
              <el-form-item required>
                <el-radio-group v-model="form.deductMode">
                  <el-radio value="contract">签约时扣</el-radio>
                  <el-radio value="receipt">回款时扣</el-radio>
                </el-radio-group>
              </el-form-item>
            </div>
          </div>
        </div>
      </section>

      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="coin" :size="13" />
          <span>扣多少</span>
          <span class="ap-form-group__hint">按费率或直接填金额</span>
        </div>
        <div class="ap-form-grid-3">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="sliders" :size="13" />费率</div>
            <el-form-item>
              <el-input v-model="form.rate" placeholder="如 6" clearable>
                <template #append>个点</template>
              </el-input>
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="coin" :size="13" />金额</div>
            <el-form-item>
              <el-input v-model="form.amount" :placeholder="amountPlaceholder" clearable>
                <template #append>元</template>
              </el-input>
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="calendar" :size="13" />日期</div>
            <el-form-item required>
              <el-date-picker
                v-model="form.occurredDate"
                type="date"
                value-format="YYYY-MM-DD"
                class="!w-full"
              />
            </el-form-item>
          </div>
        </div>
        <div v-if="amountWan" class="af-foot-note">= {{ amountWan }}</div>
      </section>

      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="file-text" :size="13" />
          <span>依据与说明</span>
        </div>
        <el-form-item class="fee-form__item--block">
          <el-input
            v-model="form.source"
            placeholder="原话或备注，如「跟季总签合同需要扣掉 6 个点」"
            maxlength="1000"
          />
        </el-form-item>
        <el-form-item class="fee-form__item--block">
          <el-input v-model="form.remark" maxlength="500" placeholder="补充说明，可留空" />
        </el-form-item>
        <div class="af-foot-note">
          通道费单独留存，不算任何人欠我们的。签约时扣的从实际收款差额中扣除，回款时扣的从未收中扣除。
        </div>
      </section>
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
import { formatAmount, formatWan } from '../components/useChannelFormat'
import PartySelect from './PartySelect.vue'
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'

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

/** 金额实时换算成「万」，避免用户数位数（25 的表单规范）；口径与全站一致走 formatWan */
const amountWan = computed(() => {
  const raw = form.amount
  const num = Number(raw)
  if (!raw || Number.isNaN(num)) return ''
  return formatWan(num)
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

<style lang="scss" scoped>
.fee-form__row {
  display: flex;
  gap: 12px;
  align-items: center;
  min-height: 44px;
  border-top: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));

  &:first-child {
    border-top: 0;
  }
}

.fee-form__label {
  display: flex;
  flex: none;
  gap: 7px;
  align-items: center;
  width: 60px;
  font-size: 12.5px;
  color: var(--ap-ink-2, var(--el-text-color-regular));
}

.fee-form__value {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  font-size: 13px;
  color: var(--ap-ink-1, var(--el-text-color-primary));
  text-overflow: ellipsis;
  white-space: nowrap;
}

.fee-form__item--block {
  margin-bottom: 8px;
}

/* 老版：字段轴收起 */
html[data-ui-edition='classic'] .fee-form__row {
  min-height: 0;
  border-top: 0;
}

html[data-ui-edition='classic'] .fee-form__label {
  width: auto;
  margin-right: 8px;
}
</style>
