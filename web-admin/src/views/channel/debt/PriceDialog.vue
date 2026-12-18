<template>
  <Drawer v-model="visible" title="价格与结算" width="560">
    <el-form ref="formRef" :model="form" label-position="top" v-loading="loading" class="prd-form">
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="folder" :size="13" />
          <span>哪个项目</span>
          <span class="ap-form-group__hint">
            <ChBadge v-if="amountWan" tone="cobalt" icon="coin">{{ amountWan }}</ChBadge>
          </span>
        </div>
        <div class="af-cell__body">
          <div class="prd-form__row">
            <span class="prd-form__label"><ChIcon name="folder" :size="14" />商机</span>
            <span class="prd-form__value">{{ name || '—' }}</span>
          </div>
        </div>
      </section>

      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="coin" :size="13" />
          <span>价格</span>
          <span class="ap-form-group__hint">不知道就留空，不算差额</span>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="coin" :size="13" />成本价</div>
            <el-form-item>
              <el-input
                v-model="form.costPrice"
                placeholder="我们报的开发成本，不知道就留空"
                clearable
              >
                <template #append>元</template>
              </el-input>
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="coin" :size="13" />约定价</div>
            <el-form-item>
              <el-input
                v-model="form.agreedPrice"
                placeholder="电信约定给我们的价格，不知道就留空"
                clearable
              >
                <template #append>元</template>
              </el-input>
            </el-form-item>
          </div>
        </div>
        <div v-if="amountWan || agreedWan" class="af-foot-note">
          <span v-if="amountWan"
            >开发成本差额按成本价 {{ amountWan }} 与约定价 {{ agreedWan || '—' }} 计</span
          >
        </div>
      </section>

      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="wallet" :size="13" />
          <span>怎么结算</span>
          <span class="ap-form-group__hint">经季总回款的项目，扣费单独记</span>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="layers" :size="13" />结算方式</div>
            <el-form-item>
              <el-select
                v-model="form.settlementMethod"
                placeholder="未知"
                clearable
                class="!w-full"
              >
                <el-option
                  v-for="item in SETTLEMENT_OPTIONS"
                  :key="item.value"
                  :label="item.label"
                  :value="item.value"
                />
              </el-select>
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="building" :size="13" />回款通道</div>
            <el-form-item>
              <PartySelect
                v-model="form.collectionPartyId"
                placeholder="经谁回款，如季总；直接回款留空"
              />
            </el-form-item>
          </div>
        </div>
        <div class="af-foot-note">
          开发成本差额 = 成本价 − 约定价；实际收款差额 = 约定价 − 合同价 −
          签约时被扣的通道费。价格留空时使用确认报价里的我方成本 /
          给渠道结算价。经季总回款的项目，季总扣的通道费单独记录，不算欠款。
        </div>
      </section>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">保存价格与结算</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { OpportunityApi } from '@/api/channel/opportunity'
import { SETTLEMENT_OPTIONS } from '@/api/channel/debt'
import PartySelect from './PartySelect.vue'
import { formatWan } from '../components/useChannelFormat'
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'

/** 修改商机成本价、约定价、结算方式、回款通道（任意阶段可改，用于计算电信欠款） */
defineOptions({ name: 'ChannelPriceDialog' })

const emit = defineEmits<{ success: [] }>()
const message = useMessage()
const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const id = ref<number>()
const name = ref('')
const lockVersion = ref(0)
const original = reactive<{
  costPrice: string
  agreedPrice: string
  settlementMethod?: string | null
  collectionPartyId?: number | null
}>({ costPrice: '', agreedPrice: '' })
const form = reactive<{
  costPrice: string
  agreedPrice: string
  settlementMethod?: string | null
  collectionPartyId?: number | null
}>({
  costPrice: '',
  agreedPrice: ''
})

/** 金额实时换算成「万」，避免用户数位数（25 的表单规范）；口径与全站一致走 formatWan */
const toWan = (raw: string) => {
  const num = Number(raw)
  if (!raw || Number.isNaN(num)) return ''
  return formatWan(num)
}
const amountWan = computed(() => toWan(form.costPrice))
const agreedWan = computed(() => toWan(form.agreedPrice))

const text = (value: unknown) => (value === null || value === undefined ? '' : String(value))

const open = async (opportunityId: number) => {
  visible.value = true
  loading.value = true
  id.value = opportunityId
  try {
    const data = await OpportunityApi.getOpportunity(opportunityId)
    name.value = data.name || ''
    lockVersion.value = data.lockVersion ?? 0
    form.costPrice = text(data.costPrice)
    form.agreedPrice = text(data.agreedPrice)
    form.settlementMethod = data.settlementMethod ?? null
    form.collectionPartyId = data.collectionPartyId ?? null
    Object.assign(original, { ...form })
  } finally {
    loading.value = false
  }
}
defineExpose({ open })

const parse = (value: string) => {
  const raw = String(value ?? '')
    .replace(/,/g, '')
    .trim()
  if (!raw) return null
  const n = Number(raw)
  return Number.isNaN(n) || n < 0 ? undefined : n
}

const submit = async () => {
  const costPrice = parse(form.costPrice)
  const agreedPrice = parse(form.agreedPrice)
  if (costPrice === undefined || agreedPrice === undefined) {
    message.warning('价格需为不小于 0 的数字')
    return
  }
  const pricesChanged =
    parse(original.costPrice) !== costPrice || parse(original.agreedPrice) !== agreedPrice
  const settlementChanged =
    (original.settlementMethod ?? null) !== (form.settlementMethod ?? null) ||
    (original.collectionPartyId ?? null) !== (form.collectionPartyId ?? null)
  saving.value = true
  try {
    let version = lockVersion.value
    if (pricesChanged) {
      await OpportunityApi.updatePrices({
        id: id.value!,
        lockVersion: version,
        costPrice,
        agreedPrice
      })
      version++
    }
    if (settlementChanged) {
      await OpportunityApi.updateSettlement({
        id: id.value!,
        lockVersion: version,
        settlementMethod: form.settlementMethod || null,
        collectionPartyId: form.collectionPartyId || null
      })
    }
    message.success('已保存')
    visible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}
</script>

<style lang="scss" scoped>
.prd-form__row {
  display: flex;
  gap: 12px;
  align-items: center;
  min-height: 44px;
  border-top: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));

  &:first-child {
    border-top: 0;
  }
}

.prd-form__label {
  display: flex;
  flex: none;
  gap: 7px;
  align-items: center;
  width: 60px;
  font-size: 12.5px;
  color: var(--ap-ink-2, var(--el-text-color-regular));
}

.prd-form__value {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  font-size: 13px;
  color: var(--ap-ink-1, var(--el-text-color-primary));
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* 老版：字段轴收起 */
html[data-ui-edition='classic'] .prd-form__row {
  min-height: 0;
  border-top: 0;
}

html[data-ui-edition='classic'] .prd-form__label {
  width: auto;
  margin-right: 8px;
}
</style>
