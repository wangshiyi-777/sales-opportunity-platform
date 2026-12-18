<template>
  <!--
    E-77：商机「收」页签头的收款进度环。
    三段同心弧：外圈合同（灰底满格）、中圈已开票、内圈已收；中心写还欠多少。
    只对能看合同金额的人显示；看不到金额时整块不出，避免把「没权限」画成「0 元」。
  -->
  <div v-if="contract > 0" class="arc">
    <svg
      class="arc__svg"
      viewBox="0 0 100 100"
      role="img"
      :aria-label="`合同 ${formatMoneyExact(contract)}，已开票 ${formatMoneyExact(invoiced)}，已收 ${formatMoneyExact(received)}`"
    >
      <g class="arc__rings">
        <!-- 三条轨道 -->
        <circle class="arc__track" cx="50" cy="50" r="42" />
        <circle class="arc__track" cx="50" cy="50" r="34" />
        <circle class="arc__track" cx="50" cy="50" r="26" />
        <!-- 三段进度（从 12 点方向顺时针） -->
        <circle
          class="arc__ring is-contract"
          cx="50"
          cy="50"
          r="42"
          :stroke-dasharray="`${dash(42, 1)} 999`"
        />
        <circle
          class="arc__ring is-invoiced"
          cx="50"
          cy="50"
          r="34"
          :stroke-dasharray="`${dash(34, invoiced / contract)} 999`"
        />
        <circle
          class="arc__ring is-received"
          cx="50"
          cy="50"
          r="26"
          :stroke-dasharray="`${dash(26, received / contract)} 999`"
        />
      </g>
    </svg>
    <div class="arc__center">
      <span class="arc__label">{{ owed > 0 ? '还欠' : '已收清' }}</span>
      <b class="arc__value" :class="{ 'is-clear': owed <= 0 }">{{
        owed > 0 ? formatMoneyExact(owed) : formatMoneyExact(contract)
      }}</b>
      <span class="arc__sub">合同 {{ formatMoneyExact(contract) }}</span>
    </div>
    <div class="arc__legend">
      <span class="arc__dot is-contract"></span>合同
      <span class="arc__dot is-invoiced"></span>已开票 {{ pctOf(invoiced) }}
      <span class="arc__dot is-received"></span>已收 {{ pctOf(received) }}
    </div>
  </div>
</template>

<script setup lang="ts">
import { formatMoneyExact } from '../components/useChannelFormat'

defineOptions({ name: 'ReceiptArc' })

const props = defineProps<{
  contract: number
  invoiced: number
  received: number
}>()

/** 还欠 = 合同 − 已收（按口径取正数，超收不显示负） */
const owed = computed(() => Math.max(0, props.contract - props.received))

const pctOf = (value: number) => {
  if (!props.contract) return '0%'
  return `${Math.round((value / props.contract) * 100)}%`
}

/** 圆弧长度：半径 r 的周长 × 比例（比例超过 1 按满圈画） */
const dash = (r: number, ratio: number) => {
  const circumference = 2 * Math.PI * r
  return (circumference * Math.min(1, Math.max(0, ratio))).toFixed(2)
}
</script>

<style scoped lang="scss">
/* 紧凑一条：环 + 数字 + 图例横排，宽度贴内容，不再撑满整行留一大片空白 */
.arc {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: 14px;
  max-width: 100%;
  margin-bottom: 10px;
  padding: 8px 14px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: var(--el-bg-color);
}

.arc__svg {
  flex: none;
  width: 64px;
  height: 64px;
}

/* 只把弧转 -90°：让 12 点方向成为起点；中心文字在 HTML 里，不受影响 */
.arc__rings {
  transform: rotate(-90deg);
  transform-origin: 50px 50px;
}

.arc__track {
  fill: none;
  stroke: var(--el-fill-color);
  stroke-width: 7;
}

.arc__ring {
  fill: none;
  stroke-width: 7;
  stroke-linecap: round;

  &.is-contract {
    stroke: var(--el-text-color-placeholder);
    opacity: 0.45;
  }

  &.is-invoiced {
    stroke: var(--el-color-primary-light-3);
  }

  &.is-received {
    stroke: var(--el-color-success);
  }
}

.arc__center {
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.arc__label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.arc__value {
  font-size: 18px;
  font-variant-numeric: tabular-nums;
  color: var(--el-color-danger);

  &.is-clear {
    color: var(--el-color-success);
  }
}

.arc__sub {
  font-size: 12px;
  color: var(--el-text-color-placeholder);
  font-variant-numeric: tabular-nums;
}

.arc__legend {
  display: flex;
  align-items: center;
  gap: 4px;
  margin-left: auto;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.arc__dot {
  width: 8px;
  height: 8px;
  margin-left: 8px;
  border-radius: 50%;

  &:first-child {
    margin-left: 0;
  }

  &.is-contract {
    background: var(--el-text-color-placeholder);
    opacity: 0.45;
  }

  &.is-invoiced {
    background: var(--el-color-primary-light-3);
  }

  &.is-received {
    background: var(--el-color-success);
  }
}
</style>
