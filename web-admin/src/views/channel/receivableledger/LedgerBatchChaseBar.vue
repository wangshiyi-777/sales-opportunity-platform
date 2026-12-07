<template>
  <!--
    E-29：回款台账多选后的批量催办条。
    显示已选份数与涉及欠款，一键按渠道分组生成合并话术并复制；可同时把这批标成「本周已催」。
  -->
  <transition name="lb">
    <div v-if="count > 0" class="lbar">
      <span class="lbar__count">已选 {{ count }} 份合同</span>
      <span v-if="amount > 0" class="lbar__amount">涉及 {{ formatWan(amount) }}</span>
      <span class="lbar__spacer"></span>
      <button type="button" class="lbar__btn is-primary" :disabled="busy" @click="emit('copy')">
        合并复制催款话术
      </button>
      <button type="button" class="lbar__btn" :disabled="busy" @click="emit('mark')">
        标为本周已催
      </button>
      <button type="button" class="lbar__btn is-text" :disabled="busy" @click="emit('clear')">清空</button>
    </div>
  </transition>
</template>

<script setup lang="ts">
import { formatWan } from '../components/useChannelFormat'

defineOptions({ name: 'LedgerBatchChaseBar' })

withDefaults(
  defineProps<{
    count: number
    /** 选中行的欠款 / 逾期合计（元） */
    amount?: number
    busy?: boolean
  }>(),
  { amount: 0, busy: false }
)

const emit = defineEmits<{
  (e: 'copy'): void
  (e: 'mark'): void
  (e: 'clear'): void
}>()
</script>

<style scoped lang="scss">
.lbar {
  position: fixed;
  left: 50%;
  bottom: 24px;
  z-index: 1900;
  transform: translateX(-50%);
  display: flex;
  align-items: center;
  gap: 12px;
  max-width: calc(100vw - 32px);
  padding: 8px 10px 8px 16px;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color);
  border-radius: 8px;
  font-size: 13px;
}

.lbar__count {
  color: var(--el-text-color-primary);
  font-weight: 600;
  white-space: nowrap;
}

.lbar__amount {
  color: var(--el-color-danger);
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.lbar__spacer {
  flex: 1;
}

.lbar__btn {
  height: 26px;
  padding: 0 10px;
  font-size: 12px;
  color: var(--el-text-color-regular);
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
  cursor: pointer;
  white-space: nowrap;

  &:hover:not(:disabled) {
    color: var(--el-color-primary);
    border-color: var(--el-color-primary-light-5);
  }

  &.is-primary {
    color: var(--el-color-primary);
    background: var(--el-color-primary-light-9);
    border-color: var(--el-color-primary-light-5);
  }

  &.is-text {
    border-color: transparent;
    color: var(--el-text-color-secondary);
  }

  &:disabled {
    opacity: 0.5;
    cursor: default;
  }
}

.lb-enter-active,
.lb-leave-active {
  transition:
    opacity 0.16s ease,
    transform 0.16s ease;
}

.lb-enter-from,
.lb-leave-to {
  opacity: 0;
  transform: translate(-50%, 8px);
}
</style>
