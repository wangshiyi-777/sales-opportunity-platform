<template>
  <!--
    录本方合同时的「按付款比例排分期」：
    上面是模板胶囊（3-4-3 / 5-5 / 3-6-1 / 100%），点一下就地展开各期金额与触发依据，
    可以微调金额，下面实时显示「合计 / 合同额」是否严丝合缝。
  -->
  <section class="inst">
    <div class="inst__head">
      <span class="inst__title">同步生成回款分期</span>
      <span class="inst__note">
        <template v-if="hasExisting">这份合同已经有应收计划，不再自动排</template>
        <template v-else-if="!contractAmount">先填合同总额，再选分期</template>
        <template v-else>按「付款比例」一键排，保存合同时一起落库</template>
      </span>
    </div>

    <div v-if="!hasExisting" class="inst__chips">
      <button
        v-for="tpl in templates"
        :key="tpl.key"
        type="button"
        class="inst__chip"
        :class="{ 'is-active': activeKey === tpl.key }"
        :disabled="!contractAmount"
        :title="tpl.hint"
        @click="pick(tpl)"
      >
        {{ tpl.label }}
      </button>
    </div>

    <div v-if="rows.length && !hasExisting" class="inst__table">
      <div v-for="(row, index) in rows" :key="row.installmentNo" class="inst__row">
        <span class="inst__no">{{ row.installmentNo }}</span>
        <span class="inst__row-name">{{ row.name }}</span>
        <el-input v-model="row.amount" size="small" class="inst__amount" @change="emitChange">
          <template #append>元</template>
        </el-input>
        <span class="inst__ratio">{{ ratioOf(rows)[index] }}%</span>
        <el-select
          v-model="row.triggerType"
          size="small"
          class="inst__trigger"
          @change="onTrigger(row)"
        >
          <el-option label="签约即收" value="signing" />
          <el-option label="验收后收" value="acceptance" />
          <el-option label="按日期收" value="date" />
        </el-select>
      </div>

      <div class="inst__sum" :class="{ 'is-bad': !matches }">
        <span>合计 {{ sumRows(rows) }} 元</span>
        <span class="inst__sum-vs">/ 合同 {{ contractAmount || '—' }} 元</span>
        <span v-if="matches" class="inst__ok">对上了</span>
        <span v-else class="inst__diff">差 {{ diffText }}</span>
        <button type="button" class="inst__fit" @click="fitLast">把差额放最后一期</button>
      </div>
    </div>
  </section>
</template>

<script setup lang="ts">
import {
  INSTALLMENT_TEMPLATES,
  InstallmentRow,
  InstallmentTemplate,
  ratioOf,
  rowsMatchAmount,
  splitAmount,
  sumRows
} from './useInstallmentTemplate'
import { formatMoneyExact } from '../components/useChannelFormat'

defineOptions({ name: 'ContractInstallmentPlanner' })

const props = defineProps<{
  /** 合同有效额（元，字符串）；为空时模板胶囊不可点 */
  contractAmount?: string | number | null
  /** 这份合同是否已经有存量应收计划（有的话不给再排，避免重复） */
  hasExisting?: boolean
}>()

const emit = defineEmits<{
  (e: 'change', rows: InstallmentRow[]): void
}>()

const templates = INSTALLMENT_TEMPLATES
const activeKey = ref('')
const rows = ref<InstallmentRow[]>([])

const matches = computed(
  () => !!props.contractAmount && rowsMatchAmount(rows.value, props.contractAmount)
)

/** 差额的说话方式：多了说多，少了说缺，精确到分 */
const diffText = computed(() => {
  const total = Math.round(Number(props.contractAmount || 0) * 100)
  const sum = Math.round(Number(sumRows(rows.value)) * 100)
  const diff = Math.abs(total - sum) / 100
  return `${total - sum >= 0 ? '少' : '多'} ${formatMoneyExact(diff)}`
})

const emitChange = () => emit('change', rows.value)

const pick = (tpl: InstallmentTemplate) => {
  if (!props.contractAmount) return
  activeKey.value = activeKey.value === tpl.key ? '' : tpl.key
  if (!activeKey.value) {
    rows.value = []
    emitChange()
    return
  }
  rows.value = splitAmount(props.contractAmount, tpl)
  emitChange()
}

/** 切换触发依据时同步描述文案，落库时一期一条说明 */
const onTrigger = (row: InstallmentRow) => {
  const map: Record<string, string> = {
    signing: '签约后按账期支付',
    acceptance: '对应验收通过后按账期支付',
    date: '约定期满后支付'
  }
  row.triggerDescription = `${row.name}：${map[row.triggerType] ?? ''}`
  emitChange()
}

/** 手调后合计不相等：把差额一次性压到最后一期，省得用户自己算 */
const fitLast = () => {
  if (!props.contractAmount || !rows.value.length) return
  const total = Math.round(Number(props.contractAmount) * 100)
  const others = rows.value
    .slice(0, -1)
    .reduce((acc, row) => acc + Math.round(Number(row.amount || 0) * 100), 0)
  const lastCents = total - others
  rows.value[rows.value.length - 1].amount = (Math.max(0, lastCents) / 100).toFixed(2)
  emitChange()
}

/** 合同额在抽屉里改了：按当前模板重算 */
watch(
  () => props.contractAmount,
  (value) => {
    if (!activeKey.value || !value) {
      if (!value) {
        rows.value = []
        emitChange()
      }
      return
    }
    const tpl = templates.find((item) => item.key === activeKey.value)
    if (tpl) {
      rows.value = splitAmount(value, tpl)
      emitChange()
    }
  }
)

defineExpose({ rows })
</script>

<style scoped lang="scss">
.inst {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding-top: 4px;
}

.inst__head {
  display: flex;
  align-items: baseline;
  gap: 8px;
}

.inst__title {
  font-size: 13px;
  color: var(--el-text-color-primary);
}

.inst__note {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.inst__chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.inst__chip {
  height: 26px;
  padding: 0 10px;
  font-size: 12px;
  color: var(--el-text-color-regular);
  background: var(--el-fill-color-light);
  border: 1px solid transparent;
  border-radius: 13px;
  cursor: pointer;
  white-space: nowrap;

  &:hover:not(:disabled) {
    color: var(--el-color-primary);
  }

  &.is-active {
    color: var(--el-color-primary);
    background: var(--el-color-primary-light-9);
    border-color: var(--el-color-primary-light-5);
  }

  &:disabled {
    opacity: 0.45;
    cursor: default;
  }
}

.inst__table {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 8px 10px;
  background: var(--el-fill-color-lighter);
  border-radius: 6px;
}

.inst__row {
  display: grid;
  grid-template-columns: 18px 64px minmax(0, 1fr) 44px 92px;
  gap: 8px;
  align-items: center;
}

.inst__no {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}

.inst__row-name {
  font-size: 13px;
}

.inst__ratio {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.inst__sum {
  display: flex;
  align-items: baseline;
  gap: 6px;
  font-size: 12px;
  color: var(--el-text-color-regular);
  font-variant-numeric: tabular-nums;

  &.is-bad {
    color: var(--el-color-danger);
  }
}

.inst__ok {
  color: var(--el-color-success);
}

.inst__fit {
  margin-left: auto;
  padding: 0;
  font-size: 12px;
  color: var(--el-color-primary);
  background: none;
  border: none;
  cursor: pointer;
}
</style>
