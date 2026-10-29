<template>
  <Drawer v-model="visible" title="价格与结算" width="480px">
    <el-form ref="formRef" :model="form" label-position="top" v-loading="loading">
      <el-form-item label="商机">
        <span class="font-600">{{ name }}</span>
      </el-form-item>
      <el-form-item label="成本价">
        <el-input v-model="form.costPrice" placeholder="我们报的开发成本，不知道就留空" clearable>
          <template #append>元</template>
        </el-input>
        <div v-if="amountWan" class="mt-2px text-12px text-[#5C6066]">= {{ amountWan }}</div>
      </el-form-item>
      <el-form-item label="约定价">
        <el-input
          v-model="form.agreedPrice"
          placeholder="电信约定给我们的价格，不知道就留空"
          clearable
        >
          <template #append>元</template>
        </el-input>
      </el-form-item>
      <el-form-item label="结算方式">
        <el-select v-model="form.settlementMethod" placeholder="未知" clearable class="!w-full">
          <el-option
            v-for="item in SETTLEMENT_OPTIONS"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="回款通道">
        <PartySelect
          v-model="form.collectionPartyId"
          placeholder="经谁回款，如季总；直接回款留空"
        />
      </el-form-item>
      <div class="price-hint">
        开发成本差额 = 成本价 − 约定价；实际收款差额 = 约定价 − 合同价 −
        签约时被扣的通道费。价格留空时使用确认报价里的我方成本 / 给渠道结算价。
        经季总回款的项目，季总扣的通道费单独记录，不算欠款。
      </div>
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

/** 金额实时换算成「万」，避免用户数位数（25 的表单规范） */
const amountWan = computed(() => {
  const raw = form.costPrice
  const num = Number(raw)
  if (!raw || Number.isNaN(num)) return ''
  return Math.abs(num) < 10000 ? `${num.toFixed(2)} 元` : formatWan(num)
})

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

<style scoped>
.price-hint {
  margin-left: 88px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--el-text-color-secondary);
}
</style>
