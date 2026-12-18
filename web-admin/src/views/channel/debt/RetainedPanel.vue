<template>
  <div v-loading="loading">
    <div class="retained-head">
      <div>
        <div class="retained-label">留存利润余额</div>
        <b class="retained-balance">{{ formatMoneyExact(ledger?.balance) }}</b>
        <!-- 余额为负 = 花超过了存下的：这钱本来不能抵扣欠款，负了要人知道 -->
        <div v-if="Number(ledger?.balance) < 0" class="retained-negative">
          支出已超过留存，需核对
        </div>
      </div>
      <el-button
        size="small"
        type="primary"
        v-hasPermi="['channel:debt:create']"
        @click="openEntry('out')"
      >
        <Icon icon="ep:minus" class="mr-4px" /> 记支出
      </el-button>
    </div>
    <div class="retained-intro">
      电信多给我们、存在我们公司的钱（约定价高于成本价的部分，原表填了「留存利润」的以原表为准）。单独记账，不抵扣欠款。
    </div>
    <div class="retained-sum">
      项目留存 {{ formatMoneyExact(ledger?.projectAmount) }}
      <template v-if="Number(ledger?.inAmount) > 0">
        ＋ 补记 {{ formatMoneyExact(ledger?.inAmount) }}
      </template>
      − 支出 {{ formatMoneyExact(ledger?.outAmount) }}
      <el-button link size="small" type="primary" class="ml-6px" @click="openEntry('in')">
        补记
      </el-button>
    </div>

    <div v-if="ledger?.entries.length" class="retained-section">支出与补记</div>
    <div v-for="item in ledger?.entries ?? []" :key="'e' + item.id" class="retained-row">
      <div class="retained-row__main">
        <b :class="item.direction === 'out' ? 'is-out' : 'is-in'"
          >{{ item.direction === 'out' ? '−' : '＋' }}{{ formatMoneyExact(item.amount) }}</b
        >
        <span class="retained-row__date">{{ item.occurredDate }}</span>
        <span>{{ item.purpose || (item.direction === 'out' ? '支出' : '补记') }}</span>
      </div>
      <div class="retained-row__sub">
        {{ [item.channelName, item.opportunityName, item.source].filter(Boolean).join(' · ') }}
      </div>
      <el-button
        link
        type="danger"
        size="small"
        class="retained-row__del"
        v-hasPermi="['channel:debt:delete']"
        @click="remove(item)"
      >
        删除
      </el-button>
    </div>

    <div v-if="ledger?.projects.length" class="retained-section">项目留存</div>
    <div
      v-for="item in ledger?.projects ?? []"
      :key="'p' + item.opportunityId"
      class="retained-row"
    >
      <div class="retained-row__main">
        <b class="is-in">{{ formatMoneyExact(item.amount) }}</b>
        <span class="retained-row__name">{{ item.opportunityName }}</span>
        <el-tag v-if="item.origin === 'excel'" size="small" effect="plain">原表</el-tag>
      </div>
      <div class="retained-row__sub">
        {{ item.channelName || '未指定渠道' }}
        <template v-if="item.origin === 'derived'">
          · 约定价 {{ formatMoneyExact(item.agreedPrice) }} − 成本价
          {{ formatMoneyExact(item.costPrice) }}
        </template>
      </div>
    </div>
    <el-empty
      v-if="ledger && !ledger.projects.length && !ledger.entries.length"
      description="还没有留存利润"
      :image-size="60"
    />

    <Drawer
      v-model="visible"
      :title="form.direction === 'out' ? '留存利润支出' : '补记留存利润'"
      width="420px"
    >
      <el-form :model="form" label-position="top">
        <el-form-item label="渠道">
          <PartySelect v-model="form.channelPartyId" placeholder="如太仓电信，可不选" />
        </el-form-item>
        <el-form-item label="金额" required>
          <el-input v-model="form.amount" placeholder="金额">
            <template #append>元</template>
          </el-input>
          <div
            v-if="amountWan"
            class="mt-2px text-12px text-[var(--ap-ink-3,var(--el-text-color-secondary))]"
            >= {{ amountWan }}</div
          >
        </el-form-item>
        <el-form-item label="用途">
          <el-input v-model="form.purpose" placeholder="如：支局商务费" maxlength="200" />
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
          <el-input v-model="form.source" placeholder="原话或备注" maxlength="1000" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="visible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">
          {{ form.direction === 'out' ? '登记支出' : '登记补记' }}
        </el-button>
      </template>
    </Drawer>
  </div>
</template>

<script setup lang="ts">
import { DebtApi, RetainedEntry, RetainedLedger } from '@/api/channel/debt'
import { generateUUID } from '@/utils'
import { formatAmountWan, formatMoneyExact } from '../components/useChannelFormat'
import PartySelect from './PartySelect.vue'

/** 留存利润台账：项目留存（自动算）＋补记 − 支出，不抵扣欠款 */
defineOptions({ name: 'ChannelRetainedPanel' })

const props = defineProps<{ channelPartyId?: number }>()
const emit = defineEmits<{ changed: [] }>()
const message = useMessage()
const loading = ref(false)
const ledger = ref<RetainedLedger>()

const load = async () => {
  loading.value = true
  try {
    ledger.value = await DebtApi.retained(props.channelPartyId)
  } finally {
    loading.value = false
  }
}
watch(() => props.channelPartyId, load, { immediate: true })
defineExpose({ load })

const visible = ref(false)
const saving = ref(false)
const form = reactive<{
  direction: 'in' | 'out'
  channelPartyId: number | null
  amount: string
  purpose: string
  occurredDate: string
  source: string
  requestKey: string
}>({
  direction: 'out',
  channelPartyId: null,
  amount: '',
  requestKey: '',
  purpose: '',
  occurredDate: '',
  source: ''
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

const openEntry = (direction: 'in' | 'out') => {
  Object.assign(form, {
    direction,
    channelPartyId: props.channelPartyId || null,
    amount: '',
    purpose: '',
    occurredDate: today(),
    source: '',
    // 四期（B-4）：留存利润登记必须带幂等键
    requestKey: 'retained-' + generateUUID()
  })
  visible.value = true
}

const submit = async () => {
  const amount = Number(String(form.amount).replace(/,/g, ''))
  if (!amount || amount <= 0) {
    message.warning('请填写大于 0 的金额')
    return
  }
  saving.value = true
  try {
    await DebtApi.createRetained({
      direction: form.direction,
      channelPartyId: form.channelPartyId || undefined,
      amount,
      purpose: form.purpose || undefined,
      occurredDate: form.occurredDate,
      source: form.source || undefined,
      requestKey: form.requestKey
    })
    message.success('已登记')
    visible.value = false
    await load()
    emit('changed')
  } finally {
    saving.value = false
  }
}

const remove = async (item: RetainedEntry) => {
  await message.dangerConfirm('删除后不再计入留存利润台账，不可恢复。', {
    title: `删除这笔${item.direction === 'out' ? '支出' : '补记'}？`,
    action: '删除'
  })
  await DebtApi.deleteRetained(item.id)
  message.success('已删除')
  await load()
  emit('changed')
}
</script>

<style scoped>
.retained-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
}

.retained-label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.retained-balance {
  font-size: 22px;
  font-variant-numeric: tabular-nums;
  color: var(--el-color-success);
}

.retained-intro,
.retained-sum {
  margin-top: 6px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--el-text-color-secondary);
}

.retained-section {
  margin: 12px 0 4px;
  font-size: 13px;
  font-weight: 600;
}

.retained-row {
  position: relative;
  padding: 8px 0;
  border-top: 1px solid var(--el-border-color-extra-light);
}

.retained-row__main {
  display: flex;
  align-items: baseline;
  gap: 8px;
  font-size: 13px;
}

.retained-row__main b {
  font-variant-numeric: tabular-nums;
}

.retained-row__name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.retained-row__date,
.retained-row__sub {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.retained-row__del {
  position: absolute;
  top: 8px;
  right: 0;
}

.is-in {
  color: var(--el-color-success);
}

.is-out {
  color: var(--el-color-danger);
}

.retained-negative {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-color-danger);
}
</style>
