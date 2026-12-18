<template>
  <Drawer v-model="visible" :title="'实际成本 · ' + (opportunityName || '')" width="580">
    <div v-loading="loading" class="cost-form">
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="wallet" :size="13" />
          <span>已登记的成本</span>
          <span class="ap-form-group__hint">
            <ChBadge tone="neutral" icon="dot" dense>{{ list.length }} 笔</ChBadge>
          </span>
        </div>
        <div v-for="item in list" :key="item.id" class="cost-row">
          <div class="cost-row__main">
            <ChBadge tone="neutral" icon="dot" dense>{{
              projectCostTypeLabel(item.costType)
            }}</ChBadge>
            <b class="cost-row__amount">{{ formatMoneyExact(item.amount) }}</b>
            <span class="cost-row__muted">{{ item.occurredDate }}</span>
            <span v-if="item.payee" class="cost-row__muted">{{ item.payee }}</span>
            <button
              v-hasPermi="['channel:opportunity:update']"
              type="button"
              class="cost-row__del"
              title="删除这笔成本"
              @click="remove(item)"
            >
              <ChIcon name="close" :size="13" />
            </button>
          </div>
          <div v-if="item.remark" class="cost-row__sub">{{ item.remark }}</div>
        </div>
        <div v-if="!list.length" class="cost-row__empty">还没有成本记录，下面登记第一笔</div>
        <!-- 盒尾三格：实际成本 / 已收 / 真实毛利，亏损给红胶囊 -->
        <div v-if="summary" class="cost-strip">
          <div class="cost-strip__cell">
            <span class="cost-strip__label">实际成本</span>
            <span class="cost-strip__value">{{ formatMoneyExact(summary.costAmount) }}</span>
          </div>
          <div class="cost-strip__cell">
            <span class="cost-strip__label">已收</span>
            <span class="cost-strip__value">{{ formatMoneyExact(summary.receivedAmount) }}</span>
          </div>
          <div class="cost-strip__cell">
            <span class="cost-strip__label">真实毛利</span>
            <span
              class="cost-strip__value"
              :class="Number(summary.grossProfit) < 0 ? 'is-neg' : 'is-pos'"
            >
              {{ formatMoneyExact(summary.grossProfit) }}
            </span>
          </div>
        </div>
      </section>

      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="plus" :size="13" />
          <span>登记一笔成本</span>
          <span class="ap-form-group__hint">
            <ChBadge v-if="amountWan" tone="cobalt" icon="coin">{{ amountWan }}</ChBadge>
          </span>
        </div>
        <el-form :model="form" label-position="top">
          <div class="ap-form-grid-2">
            <div class="af-cell">
              <div class="af-cell__head"><ChIcon name="layers" :size="13" />类型</div>
              <div class="af-cell__body">
                <el-form-item required>
                  <el-radio-group v-model="form.costType">
                    <el-radio
                      v-for="item in PROJECT_COST_TYPES"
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
          <div v-if="form.costType === 'labor'" class="ap-form-grid-3">
            <div class="af-cell">
              <div class="af-cell__head"><ChIcon name="clock" :size="13" />人天</div>
              <el-form-item>
                <el-input v-model="form.manDays" placeholder="如 5" />
              </el-form-item>
            </div>
            <div class="af-cell">
              <div class="af-cell__head"><ChIcon name="coin" :size="13" />人天单价</div>
              <el-form-item>
                <el-input v-model="form.unitPrice" placeholder="如 2000">
                  <template #append>元</template>
                </el-input>
              </el-form-item>
            </div>
            <div class="af-cell">
              <div class="af-cell__head"><ChIcon name="coin" :size="13" />金额（可自动算）</div>
              <el-form-item>
                <el-input v-model="form.amount" placeholder="留空自动算">
                  <template #append>元</template>
                </el-input>
              </el-form-item>
            </div>
          </div>
          <div v-else class="ap-form-grid-2">
            <div class="af-cell">
              <div class="af-cell__head"><ChIcon name="coin" :size="13" />金额</div>
              <el-form-item required>
                <el-input v-model="form.amount" placeholder="金额">
                  <template #append>元</template>
                </el-input>
              </el-form-item>
            </div>
            <div class="af-cell">
              <div class="af-cell__head"><ChIcon name="building" :size="13" />收款方</div>
              <el-form-item>
                <el-input v-model="form.payee" placeholder="如某外包公司" maxlength="200" />
              </el-form-item>
            </div>
          </div>
          <div class="ap-form-grid-2">
            <div v-if="form.costType === 'labor'" class="af-cell">
              <div class="af-cell__head"><ChIcon name="building" :size="13" />收款方</div>
              <el-form-item>
                <el-input v-model="form.payee" placeholder="如某外包公司" maxlength="200" />
              </el-form-item>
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
import { formatMoneyExact, formatWan } from '../components/useChannelFormat'
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'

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

<style lang="scss" scoped>
.cost-row {
  padding: 8px 0;
  border-top: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));
}

.cost-row__main {
  display: flex;
  gap: 8px;
  align-items: center;
  font-size: 13px;
}

.cost-row__amount {
  font-weight: 500;
  color: var(--ap-ink-1, var(--el-text-color-primary));
  font-variant-numeric: tabular-nums;
}

.cost-row__muted {
  font-size: 11.5px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
  font-variant-numeric: tabular-nums;
}

.cost-row__sub {
  margin-top: 2px;
  font-size: 12px;
  color: var(--ap-ink-2, var(--el-text-color-regular));
}

.cost-row__del {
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

.cost-row__empty {
  padding: 14px 0;
  font-size: 12px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
}

/* 盒尾三格竖切线：实际成本 / 已收 / 真实毛利 */
.cost-strip {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  padding: 10px 0;

  &__cell {
    display: flex;
    flex-direction: column;
    gap: 3px;
    min-width: 0;
    padding-left: 12px;
    border-left: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));

    &:first-child {
      padding-left: 0;
      border-left: 0;
    }
  }

  &__label {
    font-size: 11px;
    color: var(--ap-ink-3, var(--el-text-color-secondary));
  }

  &__value {
    font-size: 14px;
    font-weight: 500;
    color: var(--ap-ink-1, var(--el-text-color-primary));
    font-variant-numeric: tabular-nums;

    &.is-pos {
      color: var(--ap-emerald, var(--el-color-success));
    }

    &.is-neg {
      color: var(--ap-ruby, var(--el-color-danger));
    }
  }
}
</style>
