<template>
  <Drawer v-model="visible" :title="'最终客户回款 · ' + (opportunityName || '')" width="540">
    <div v-loading="loading" class="ecp-form">
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="wallet" :size="13" />
          <span>已登记的最终客户回款</span>
          <span class="ap-form-group__hint">
            <ChBadge tone="neutral" icon="dot" dense>{{ list.length }} 笔</ChBadge>
          </span>
        </div>
        <div v-for="item in list" :key="item.id" class="ecp-row">
          <div class="ecp-row__main">
            <b class="ecp-row__amount">{{ formatMoneyExact(item.amount) }}</b>
            <span class="ecp-row__muted">{{ item.payDate }}</span>
            <ChBadge tone="neutral" icon="dot" dense>{{
              endCustomerSourceLabel(item.source)
            }}</ChBadge>
            <button
              v-hasPermi="['channel:debt:create']"
              type="button"
              class="ecp-row__del"
              title="删除这笔回款"
              @click="remove(item)"
            >
              <ChIcon name="close" :size="13" />
            </button>
          </div>
          <div v-if="item.remark" class="ecp-row__sub">{{ item.remark }}</div>
        </div>
        <div v-if="!list.length" class="ecp-row__empty">还没有最终客户回款记录</div>
      </section>

      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="plus" :size="13" />
          <span>登记一笔回款</span>
          <span class="ap-form-group__hint">
            <ChBadge v-if="amountWan" tone="emerald" icon="coin">{{ amountWan }}</ChBadge>
          </span>
        </div>
        <el-form :model="form" label-position="top">
          <div class="ap-form-grid-2">
            <div class="af-cell">
              <div class="af-cell__head"><ChIcon name="coin" :size="13" />金额</div>
              <el-form-item required>
                <el-input v-model="form.amount" placeholder="最终客户付款金额">
                  <template #append>元</template>
                </el-input>
              </el-form-item>
            </div>
            <div class="af-cell">
              <div class="af-cell__head"><ChIcon name="calendar" :size="13" />日期</div>
              <el-form-item required>
                <el-date-picker
                  v-model="form.payDate"
                  type="date"
                  value-format="YYYY-MM-DD"
                  class="!w-full"
                />
              </el-form-item>
            </div>
          </div>
          <div class="ap-form-grid-2">
            <div class="af-cell">
              <div class="af-cell__head"><ChIcon name="layers" :size="13" />来源</div>
              <div class="af-cell__body">
                <el-form-item required>
                  <el-radio-group v-model="form.source">
                    <el-radio
                      v-for="item in END_CUSTOMER_SOURCES"
                      :key="item.value"
                      :value="item.value"
                    >
                      {{ item.label }}
                    </el-radio>
                  </el-radio-group>
                </el-form-item>
              </div>
            </div>
            <div class="af-cell">
              <div class="af-cell__head"><ChIcon name="file-text" :size="13" />备注</div>
              <el-form-item>
                <el-input v-model="form.remark" maxlength="500" placeholder="可留空" />
              </el-form-item>
            </div>
          </div>
          <div v-if="amountWan" class="af-foot-note">= {{ amountWan }}</div>
        </el-form>
      </section>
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
import { formatMoneyExact, formatWan } from '../components/useChannelFormat'
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'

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

<style lang="scss" scoped>
.ecp-row {
  padding: 8px 0;
  border-top: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));
}

.ecp-row__main {
  display: flex;
  gap: 8px;
  align-items: center;
  font-size: 13px;
}

.ecp-row__amount {
  font-weight: 500;
  color: var(--ap-ink-1, var(--el-text-color-primary));
  font-variant-numeric: tabular-nums;
}

.ecp-row__muted {
  font-size: 11.5px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
  font-variant-numeric: tabular-nums;
}

.ecp-row__sub {
  margin-top: 2px;
  font-size: 12px;
  color: var(--ap-ink-2, var(--el-text-color-regular));
}

.ecp-row__del {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 22px;
  height: 22px;
  margin-left: auto;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
  cursor: pointer;
  background: transparent;
  border: 0.5px solid transparent;
  border-radius: 999px;

  &:hover {
    color: var(--ap-ruby, var(--el-color-danger));
    background: var(--ap-ruby-bg, var(--el-color-danger-light-9));
    border-color: var(--ap-ruby-bd, var(--el-color-danger-light-7));
  }
}

.ecp-row__empty {
  padding: 14px 0;
  font-size: 12px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
}
</style>
