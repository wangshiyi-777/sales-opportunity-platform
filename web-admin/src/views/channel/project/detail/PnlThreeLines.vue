<template>
  <!--
    E-72：损益三条线。
    合同 / 成本 / 已收 画在同一条比例尺上（以三者最大值为满格），
    一眼看出「收了多少、花了多少、还剩多少没进来」；亏损单整条转红，并在右侧给出差额。
    金额只对总控底账（canSecret）显示；其它人只看到「已收 / 合同」进度，不出现成本数字。
  -->
  <div v-if="lines.length" class="lines">
    <div v-for="line in lines" :key="line.key" class="lines__row">
      <span class="lines__label">{{ line.label }}</span>
      <div class="lines__track">
        <div
          class="lines__bar"
          :class="`is-${line.key}`"
          :style="{ width: `${line.percent}%` }"
        ></div>
        <span class="lines__mark" :style="{ left: `${contractPercent}%` }"></span>
      </div>
      <span class="lines__value" :class="{ 'is-loss': line.negative }">{{ line.text }}</span>
    </div>
    <div class="lines__foot">
      <span v-if="canSecret" :class="gapTone">{{ gapText }}</span>
      <span v-else>竖线是合同额位置，灰条表示还差多少没收到</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { formatMoneyExact } from '../../components/useChannelFormat'
import { useChannelPerm } from '../../components/useChannelPerm'

defineOptions({ name: 'PnlThreeLines' })

const props = defineProps<{
  contractAmount: number
  receivedAmount: number
  /** 不含税净收入 / 成本合计（仅总控可见，别人传 0） */
  netIncome?: number
  costTotal?: number
}>()

const { canSecret } = useChannelPerm()

/** 满格刻度：取「合同 / 成本 / 已收」里最大的一个，三条线共用 */
const scale = computed(() =>
  Math.max(
    1,
    props.contractAmount,
    props.receivedAmount,
    props.netIncome ?? 0,
    props.costTotal ?? 0
  )
)

const contractPercent = computed(() => Math.min(100, (props.contractAmount / scale.value) * 100))

const lines = computed(() => {
  const rows = [
    { key: 'contract', label: '合同', value: props.contractAmount, negative: false },
    { key: 'received', label: '已收', value: props.receivedAmount, negative: false }
  ]
  if (canSecret.value && props.costTotal != null) {
    rows.push({ key: 'cost', label: '成本', value: props.costTotal, negative: false })
  }
  return rows.map((row) => ({
    ...row,
    percent: Math.min(100, (Math.max(0, row.value) / scale.value) * 100),
    text: formatMoneyExact(row.value)
  }))
})

/** 亏损：成本超过合同（只看得到成本的人才判断） */
const loss = computed(
  () => canSecret.value && props.costTotal != null && props.costTotal > props.contractAmount
)

const gapText = computed(() => {
  if (loss.value) {
    return `成本比合同多 ${formatMoneyExact((props.costTotal ?? 0) - props.contractAmount)}，这单在亏`
  }
  const gap = props.contractAmount - props.receivedAmount
  return gap > 0 ? `还有 ${formatMoneyExact(gap)} 没收到` : '合同款已全部收到'
})

const gapTone = computed(() => (loss.value ? 'is-loss' : 'is-mute'))
</script>

<style scoped lang="scss">
.lines {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin-bottom: 14px;
  padding: 10px 12px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: var(--el-fill-color-blank);
}

.lines__row {
  display: grid;
  grid-template-columns: 40px minmax(0, 1fr) 110px;
  gap: 10px;
  align-items: center;
}

.lines__label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.lines__track {
  position: relative;
  height: 10px;
  background: var(--el-fill-color);
  border-radius: 5px;
}

.lines__bar {
  height: 100%;
  border-radius: 5px;
  transition: width 0.2s ease;

  &.is-contract {
    background: var(--el-text-color-regular);
    opacity: 0.35;
  }

  &.is-received {
    background: var(--el-color-success);
  }

  &.is-cost {
    background: var(--el-color-warning);
  }
}

/* 亏损时成本条转红 */
.lines:has(.is-loss) .lines__bar.is-cost {
  background: var(--el-color-danger);
}

.lines__mark {
  position: absolute;
  top: -3px;
  bottom: -3px;
  width: 1px;
  background: var(--el-text-color-secondary);
}

.lines__value {
  text-align: right;
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-primary);

  &.is-loss {
    color: var(--el-color-danger);
  }
}

.lines__foot {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.is-loss {
  color: var(--el-color-danger);
}

.is-mute {
  color: var(--el-text-color-secondary);
}
</style>
