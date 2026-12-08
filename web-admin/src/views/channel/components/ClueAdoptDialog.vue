<template>
  <Drawer v-model="visible" title="采纳线索" width="520px">
    <div v-if="clue" class="clue-adopt">
      <div class="clue-adopt__row">
        <el-tag size="small" type="warning" effect="plain">{{ CLUE_LABEL[clue.type] }}</el-tag>
        <span class="clue-adopt__text">{{ clue.text }}</span>
      </div>
      <el-alert
        v-if="clue.suggestion"
        :title="clue.suggestion"
        type="info"
        :closable="false"
        show-icon
        class="mb-8px"
      />
      <el-alert
        v-if="clue.blocker"
        :title="clue.blocker"
        type="warning"
        :closable="false"
        show-icon
        class="mb-8px"
      />
      <el-form label-position="top">
        <el-form-item v-if="showAmount" label="金额">
          <el-input-number
            v-model="form.amount"
            :precision="2"
            :min="0"
            :controls="false"
            class="w-full"
          />
          <div v-if="amountWan" class="mt-2px text-12px text-[var(--ap-ink-3,var(--el-text-color-secondary))]">= {{ amountWan }}</div>
        </el-form-item>
        <el-form-item v-if="showDate" label="日期">
          <el-date-picker
            v-model="form.targetDate"
            type="date"
            value-format="YYYY-MM-DD"
            class="w-full"
          />
        </el-form-item>
        <el-form-item v-if="showRate" label="费率">
          <el-input-number
            v-model="form.rate"
            :precision="2"
            :min="0"
            :controls="false"
            class="w-full"
            @change="onRateChange"
          />
        </el-form-item>
      </el-form>
    </div>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button
        type="primary"
        :loading="loading"
        :disabled="clue?.adoptable === false"
        @click="handleConfirm"
        >采纳线索</el-button
      >
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { ElMessage } from 'element-plus'
import { ClueApi, CLUE_LABEL, type ImportClue } from '@/api/channel/import'
import { useAgentContext, CHANNEL_DATA_VIEW } from './agent/useAgentContext'
import { formatAmountWan } from './useChannelFormat'

defineOptions({ name: 'ClueAdoptDialog' })

const emit = defineEmits(['success'])
const { notifyChanged } = useAgentContext()

const visible = ref(false)
const loading = ref(false)
const clue = ref<ImportClue | null>(null)
const form = reactive<{ amount: number | null; targetDate: string | null; rate: number | null }>({
  amount: null,
  targetDate: null,
  rate: null
})

/** 金额实时换算成「万」，避免用户数位数（25 的表单规范） */
const amountWan = computed(() => {
  const raw = form.amount
  const num = Number(raw)
  if (!raw || Number.isNaN(num)) return ''
  return formatAmountWan(num)
})

const showAmount = computed(() =>
  ['fee_points', 'annual_fee', 'debt_promise', 'debt_hint'].includes(clue.value?.type ?? '')
)
const showDate = computed(() => ['annual_fee', 'debt_promise'].includes(clue.value?.type ?? ''))
const showRate = computed(() => clue.value?.type === 'fee_points')

const open = (item: ImportClue) => {
  clue.value = item
  form.amount = item.amount ?? null
  form.targetDate = item.targetDate ?? null
  form.rate = item.rate ?? null
  visible.value = true
}

/** 改了费率就清空金额，让后端按「约定价 × 新费率」重算，避免沿用旧金额 */
const onRateChange = () => {
  form.amount = null
}

const handleConfirm = async () => {
  if (!clue.value) {
    return
  }
  loading.value = true
  try {
    const result = await ClueApi.adopt({
      id: clue.value.id,
      amount: form.amount,
      targetDate: form.targetDate,
      rate: form.rate
    })
    ElMessage.success(result || '已采纳')
    notifyChanged({
      opportunityId: clue.value.opportunityId,
      view: CHANNEL_DATA_VIEW.clue,
      id: clue.value.opportunityId
    })
    emit('success', clue.value)
    visible.value = false
  } finally {
    loading.value = false
  }
}

defineExpose({ open })
</script>

<style lang="scss" scoped>
.clue-adopt__row {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  margin-bottom: 12px;
}

.clue-adopt__text {
  flex: 1;
  line-height: 1.5;
  color: var(--el-text-color-regular);
}
</style>
