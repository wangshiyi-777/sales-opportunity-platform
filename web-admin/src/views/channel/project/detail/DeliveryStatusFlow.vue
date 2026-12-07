<template>
  <!--
    一条事项的四段状态流：待处理 → 处理中 → 待验证 → 已完成。
    点是「走到哪一步了」，不是「有几个步骤」；超范围待拍板时整条变红并写明原因。
  -->
  <div class="flow" :class="{ 'is-gated': gated }" :title="hint">
    <span
      v-for="(step, index) in steps"
      :key="step.key"
      class="flow__seg"
      :class="segmentClass(step.key, index)"
    ></span>
  </div>
</template>

<script setup lang="ts">
import type { DeliveryItemStatus, GateStatus } from '@/api/channel/deliveryitem'

defineOptions({ name: 'DeliveryStatusFlow' })

const props = defineProps<{
  status: DeliveryItemStatus
  gate: GateStatus
  overdueDays?: number
}>()

const steps: { key: DeliveryItemStatus; label: string }[] = [
  { key: 'todo', label: '待处理' },
  { key: 'doing', label: '处理中' },
  { key: 'to_verify', label: '待验证' },
  { key: 'closed', label: '已完成' }
]
const ORDER: DeliveryItemStatus[] = ['todo', 'doing', 'to_verify', 'closed']

const gated = computed(() => props.gate === 'pending_decision')
const hint = computed(() => {
  if (gated.value) return '超出合同范围，待拍板前不开工'
  if (Number(props.overdueDays ?? 0) > 0) return `已拖 ${props.overdueDays} 天`
  return steps.find((step) => step.key === props.status)?.label ?? ''
})

/** 已走过的段用主色，当前段加粗一点；逾期用警示色，门禁用红色 */
const segmentClass = (key: DeliveryItemStatus, index: number) => {
  const current = ORDER.indexOf(props.status)
  const done = index <= current
  if (gated.value) return 'is-gated'
  if (Number(props.overdueDays ?? 0) > 0 && key === props.status) return 'is-overdue'
  if (key === 'closed' && props.status === 'closed') return 'is-done'
  if (done) return index === current ? 'is-current' : 'is-done'
  return 'is-todo'
}
</script>

<style scoped lang="scss">
.flow {
  display: flex;
  gap: 3px;
  width: 76px;
}

.flow__seg {
  flex: 1;
  height: 5px;
  border-radius: 2px;
  background: var(--el-fill-color-dark);

  &.is-done {
    background: var(--el-color-success);
  }

  &.is-current {
    background: var(--el-color-primary);
  }

  &.is-overdue {
    background: var(--el-color-warning);
  }

  &.is-gated {
    background: var(--el-color-danger-light-5);
  }
}
</style>
