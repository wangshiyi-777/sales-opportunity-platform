<template>
  <!--
    多选后屏幕底部居中的批量操作条（方案 A：白底、细边框、无重阴影）。
    左边是「已选 N 项 · 涉及 X 万」，右边是三条批量动作 + 清空。
  -->
  <transition name="batch">
    <div v-if="count > 0" class="batch-bar" role="toolbar" aria-label="批量操作">
      <div class="batch-bar__summary">
        <span class="batch-bar__count">已选 {{ count }} 项</span>
        <span v-if="amount > 0" class="batch-bar__amount">涉及 {{ formatWan(amount) }}</span>
        <span class="batch-bar__muted">{{ lockedCount > 0 ? `${lockedCount} 项本次不动` : '' }}</span>
      </div>

      <div class="batch-bar__actions">
        <button type="button" class="batch-bar__btn" :disabled="busy" @click="emit('snooze', 3)">
          顺延 3 天
        </button>
        <button type="button" class="batch-bar__btn" :disabled="busy" @click="emit('snooze', -1)">
          顺延到下周一
        </button>
        <button type="button" class="batch-bar__btn" :disabled="busy" @click="emit('done')">
          批量完成
        </button>
        <button type="button" class="batch-bar__btn is-primary" :disabled="busy" @click="emit('copy')">
          合并复制催办清单
        </button>
        <button type="button" class="batch-bar__btn is-text" :disabled="busy" @click="emit('clear')">
          清空选择
        </button>
      </div>
      <span v-if="busy" class="batch-bar__busy">处理中…</span>
    </div>
  </transition>
</template>

<script setup lang="ts">
import { formatWan } from '../components/useChannelFormat'

defineOptions({ name: 'TodoBatchBar' })

withDefaults(
  defineProps<{
    /** 选中条数（只算这次能动的） */
    count: number
    /** 选中项的金额合计；没有金额的行不计入 */
    amount?: number
    /** 选中有、但没权限动 / 没有合同可催的条数 */
    lockedCount?: number
    busy?: boolean
  }>(),
  { amount: 0, lockedCount: 0, busy: false }
)

/** -1 = 顺延到下周一，其余 = 顺延 N 天 */
const emit = defineEmits<{
  /** E-52：批量完成（弹一行统一回执） */
  (e: 'done'): void
  (e: 'snooze', days: number): void
  (e: 'copy'): void
  (e: 'clear'): void
}>()
</script>

<style scoped>
.batch-bar {
  position: fixed;
  left: 50%;
  bottom: 24px;
  z-index: 1900;
  transform: translateX(-50%);
  display: flex;
  align-items: center;
  gap: 16px;
  max-width: calc(100vw - 32px);
  padding: 8px 10px 8px 16px;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color);
  border-radius: 8px;
}

.batch-bar__summary {
  display: flex;
  align-items: baseline;
  gap: 10px;
  font-size: 13px;
  white-space: nowrap;
}

.batch-bar__count {
  color: var(--el-text-color-primary);
  font-weight: 600;
}

.batch-bar__amount {
  color: var(--el-color-danger);
  font-variant-numeric: tabular-nums;
}

.batch-bar__muted {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.batch-bar__actions {
  display: flex;
  align-items: center;
  gap: 6px;
}

.batch-bar__btn {
  height: 26px;
  padding: 0 10px;
  font-size: 12px;
  color: var(--el-text-color-regular);
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
  cursor: pointer;
  white-space: nowrap;
}

.batch-bar__btn:hover:not(:disabled) {
  color: var(--el-color-primary);
  border-color: var(--el-color-primary-light-5);
}

.batch-bar__btn.is-primary {
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  border-color: var(--el-color-primary-light-5);
}

.batch-bar__btn.is-text {
  border-color: transparent;
  color: var(--el-text-color-secondary);
}

.batch-bar__btn:disabled {
  opacity: 0.5;
  cursor: default;
}

.batch-bar__busy {
  font-size: 12px;
  color: var(--el-color-primary);
  white-space: nowrap;
}

.batch-enter-active,
.batch-leave-active {
  transition:
    opacity 0.16s ease,
    transform 0.16s ease;
}

.batch-enter-from,
.batch-leave-to {
  opacity: 0;
  transform: translate(-50%, 8px);
}
</style>
