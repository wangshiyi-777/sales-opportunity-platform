<template>
  <Drawer v-model="visible" :title="'实际成本 · ' + (opportunityName || '')" width="560">
    <div v-loading="loading">
      <div v-for="item in list" :key="item.id" class="cost-row">
        <div class="cost-row__main">
          <el-tag size="small" type="info">{{ projectCostTypeLabel(item.costType) }}</el-tag>
          <b>{{ formatAmount(item.amount, '') }}</b>
          <span class="cost-row__muted">{{ item.occurredDate }}</span>
          <span v-if="item.payee" class="cost-row__muted">{{ item.payee }}</span>
        </div>
        <div v-if="item.remark" class="cost-row__sub">{{ item.remark }}</div>
        <el-button
          link
          type="danger"
          size="small"
          class="cost-row__del"
          v-hasPermi="['channel:opportunity:update']"
          @click="remove(item)"
        >
          删除
        </el-button>
      </div>
      <el-empty v-if="!list.length" description="还没有成本记录" :image-size="50" />
      <div v-if="summary" class="cost-summary">
        实际成本 <b>{{ formatAmount(summary.costAmount, '') }}</b> · 已收
        <b>{{ formatAmount(summary.receivedAmount, '') }}</b> · 真实毛利
        <b :class="Number(summary.grossProfit) < 0 ? 'is-neg' : 'is-pos'">{{
          formatAmount(summary.grossProfit, '')
        }}</b>
      </div>

      <el-divider />
      <el-form :model="form" label-position="top" size="small">
        <el-form-item label="类型" required>
          <el-radio-group v-model="form.costType">
            <el-radio v-for="item in PROJECT_COST_TYPES" :key="item.value" :value="item.value">
              {{ item.label }}
            </el-radio>
          </el-radio-group>
        </el-form-item>
        <template v-if="form.costType === 'labor'">
          <el-form-item label="人天">
            <el-input v-model="form.manDays" placeholder="如 5" />
          </el-form-item>
          <el-form-item label="人天单价">
            <el-input v-model="form.unitPrice" placeholder="如 2000">
              <template #append>元</template>
            </el-input>
          </el-form-item>
        </template>
        <el-form-item
          :label="form.costType === 'labor' ? '金额（可留空自动算）' : '金额'"
          :required="form.costType !== 'labor'"
        >
          <el-input v-model="form.amount" placeholder="金额">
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
        <el-form-item label="收款方">
          <el-input v-model="form.payee" placeholder="如某外包公司" maxlength="200" />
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
        v-hasPermi="['channel:opportunity:update']"
        @click="submit"
      >
        登记成本
      </el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { generateUUID } from '@/utils'
import {
  PROJECT_COST_TYPES,
  ProjectCost,
  ProjectCostApi,
  ProjectCostSummary,
  projectCostTypeLabel
} from '@/api/channel/projectcost'
import { formatAmount, formatAmountWan } from '../components/useChannelFormat'

/** 项目实际成本登记与毛利查看 */
defineOptions({ name: 'ChannelProjectCostDialog' })

const emit = defineEmits<{ success: [] }>()
const message = useMessage()
const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const opportunityId = ref<number>()
const opportunityName = ref('')
const list = ref<ProjectCost[]>([])
const summary = ref<ProjectCostSummary>()
const form = reactive<{
  costType: 'labor' | 'outsource' | 'purchase' | 'travel' | 'other'
  amount: string
  manDays: string
  unitPrice: string
  occurredDate: string
  payee: string
  remark: string
  /** 幂等键：同一次登记重复提交只落一笔（后端按它去重） */
  requestKey: string
}>({
  costType: 'labor',
  amount: '',
  manDays: '',
  unitPrice: '',
  occurredDate: '',
  payee: '',
  remark: '',
  requestKey: ''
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

const load = async () => {
  loading.value = true
  try {
    const [items, sum] = await Promise.all([
      ProjectCostApi.list(opportunityId.value),
      ProjectCostApi.summary(opportunityId.value!)
    ])
    list.value = items
    summary.value = sum
  } finally {
    loading.value = false
  }
}

const open = async (id: number, name: string) => {
  opportunityId.value = id
  opportunityName.value = name
  Object.assign(form, {
    costType: 'labor',
    amount: '',
    manDays: '',
    unitPrice: '',
    occurredDate: today(),
    payee: '',
    remark: '',
    // 每次新开 = 新的一笔；提交时复用，连点或超时重试不会记成两笔成本
    requestKey: 'cost-' + generateUUID()
  })
  visible.value = true
  await load()
}
defineExpose({ open })

const submit = async () => {
  const amount = Number(String(form.amount).replace(/,/g, ''))
  const manDays = Number(String(form.manDays).replace(/,/g, ''))
  const unitPrice = Number(String(form.unitPrice).replace(/,/g, ''))
  if (!amount && !(manDays && unitPrice)) {
    message.warning('请填写金额，或人天与人天单价')
    return
  }
  saving.value = true
  try {
    await ProjectCostApi.create({
      opportunityId: opportunityId.value!,
      costType: form.costType,
      amount: amount || null,
      manDays: form.costType === 'labor' && manDays ? manDays : null,
      unitPrice: form.costType === 'labor' && unitPrice ? unitPrice : null,
      occurredDate: form.occurredDate,
      payee: form.payee || undefined,
      remark: form.remark || undefined,
      requestKey: form.requestKey
    })
    message.success('已登记')
    Object.assign(form, { amount: '', manDays: '', unitPrice: '', payee: '', remark: '' })
    await load()
    emit('success')
  } finally {
    saving.value = false
  }
}

const remove = async (item: ProjectCost) => {
  await message.dangerConfirm('删除后这笔成本不再计入项目毛利，不可恢复。', {
    title: '删除这笔成本？',
    action: '删除'
  })
  await ProjectCostApi.remove(item.id!)
  message.success('已删除')
  await load()
  emit('success')
}
</script>

<style scoped>
.cost-row {
  position: relative;
  padding: 8px 0;
  border-top: 1px solid var(--el-border-color-extra-light);
}

.cost-row__main {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
}

.cost-row__muted {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.cost-row__sub {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-text-color-regular);
}

.cost-row__del {
  position: absolute;
  top: 8px;
  right: 0;
}

.cost-summary {
  margin-top: 8px;
  padding: 8px 12px;
  border-radius: 8px;
  background: var(--el-fill-color-light);
  font-size: 13px;
  font-variant-numeric: tabular-nums;
}

.cost-summary .is-pos {
  color: var(--el-color-success);
}

.cost-summary .is-neg {
  color: var(--el-color-danger);
}
</style>
