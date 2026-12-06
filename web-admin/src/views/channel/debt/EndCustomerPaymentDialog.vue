<template>
  <Drawer v-model="visible" :title="'最终客户回款 · ' + (opportunityName || '')" width="520px">
    <div v-loading="loading">
      <div v-for="item in list" :key="item.id" class="ecp-row">
        <div class="ecp-row__main">
          <b>{{ formatAmount(item.amount, '') }}</b>
          <span class="ecp-row__muted">{{ item.payDate }}</span>
          <el-tag size="small" type="info">{{ endCustomerSourceLabel(item.source) }}</el-tag>
        </div>
        <div v-if="item.remark" class="ecp-row__sub">{{ item.remark }}</div>
        <el-button
          link
          type="danger"
          size="small"
          class="ecp-row__del"
          v-hasPermi="['channel:debt:create']"
          @click="remove(item)"
        >
          删除
        </el-button>
      </div>
      <el-empty v-if="!list.length" description="还没有最终客户回款记录" :image-size="50" />

      <el-divider />
      <el-form :model="form" label-position="top" size="small">
        <el-form-item label="金额" required>
          <el-input v-model="form.amount" placeholder="最终客户付款金额">
            <template #append>元</template>
          </el-input>
          <div v-if="amountWan" class="mt-2px text-12px text-[#5C6066]">= {{ amountWan }}</div>
        </el-form-item>
        <el-form-item label="日期" required>
          <el-date-picker
            v-model="form.payDate"
            type="date"
            value-format="YYYY-MM-DD"
            class="!w-full"
          />
        </el-form-item>
        <el-form-item label="来源" required>
          <el-radio-group v-model="form.source">
            <el-radio v-for="item in END_CUSTOMER_SOURCES" :key="item.value" :value="item.value">
              {{ item.label }}
            </el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" maxlength="500" />
        </el-form-item>
      </el-form>
    </div>
    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
      <el-button
        type="primary"
        :loading="saving"
        v-hasPermi="['channel:debt:create']"
        @click="submit"
      >
        登记回款
      </el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { generateUUID } from '@/utils'
import {
  END_CUSTOMER_SOURCES,
  EndCustomerPayment,
  EndCustomerPaymentApi,
  EndCustomerSource,
  endCustomerSourceLabel
} from '@/api/channel/endcustomer'
import { formatAmount, formatAmountWan } from '../components/useChannelFormat'

/** 最终客户回款追踪 */
defineOptions({ name: 'ChannelEndCustomerPaymentDialog' })

const emit = defineEmits<{ success: [] }>()
const message = useMessage()
const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const opportunityId = ref<number>()
const opportunityName = ref('')
const list = ref<EndCustomerPayment[]>([])
const form = reactive<{
  amount: string
  payDate: string
  source: EndCustomerSource
  remark: string
  /** 幂等键：同一次登记重复提交只落一笔（后端按它去重） */
  requestKey: string
}>({ amount: '', payDate: '', source: 'telecom', remark: '', requestKey: '' })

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

const load = async () => {
  loading.value = true
  try {
    list.value = await EndCustomerPaymentApi.list(opportunityId.value)
  } finally {
    loading.value = false
  }
}

const open = async (id: number, name: string) => {
  opportunityId.value = id
  opportunityName.value = name
  // 每次新开 = 新的一笔；提交时复用，连点或超时重试不会记成两笔回款
  Object.assign(form, {
    amount: '',
    payDate: today(),
    source: 'telecom',
    remark: '',
    requestKey: 'ecp-' + generateUUID()
  })
  visible.value = true
  await load()
}
defineExpose({ open })

const submit = async () => {
  const amount = Number(String(form.amount).replace(/,/g, ''))
  if (!amount || amount <= 0) {
    message.warning('请填写大于 0 的金额')
    return
  }
  saving.value = true
  try {
    await EndCustomerPaymentApi.create({
      opportunityId: opportunityId.value!,
      amount,
      payDate: form.payDate,
      source: form.source,
      remark: form.remark || undefined,
      requestKey: form.requestKey
    })
    message.success('已登记')
    Object.assign(form, { amount: '', remark: '' })
    await load()
    emit('success')
  } finally {
    saving.value = false
  }
}

const remove = async (item: EndCustomerPayment) => {
  await message.dangerConfirm('删除后这笔回款不再显示，不可恢复。', {
    title: '删除这笔最终客户回款？',
    action: '删除'
  })
  await EndCustomerPaymentApi.remove(item.id!)
  message.success('已删除')
  await load()
  emit('success')
}
</script>

<style scoped>
.ecp-row {
  position: relative;
  padding: 8px 0;
  border-top: 1px solid var(--el-border-color-extra-light);
}

.ecp-row__main {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
}

.ecp-row__muted {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.ecp-row__sub {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-text-color-regular);
}

.ecp-row__del {
  position: absolute;
  top: 8px;
  right: 0;
}
</style>
