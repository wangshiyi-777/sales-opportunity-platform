<template>
  <!--
    E-11：交付事项一行。
    左侧是四段状态流 + 类型/标题/门禁原因，右侧是「派给谁 / 截止日」可原位直改的行内格。
    状态流转按钮只在有权限时出现；超范围待拍板的行整行变红并把原因写在标题下面。
  -->
  <div class="drow" :class="{ 'is-gated': gated, 'is-closed': item.status === 'closed' }">
    <DeliveryStatusFlow
      :status="item.status"
      :gate="item.scope_gate_status"
      :overdue-days="overdueDays"
    />

    <div class="drow__main">
      <div class="drow__title-line">
        <span class="drow__kind">{{ DELIVERY_KIND_LABELS[item.item_kind] }}</span>
        <span class="drow__title" :class="{ 'is-closed': item.status === 'closed' }">{{
          item.title
        }}</span>
        <span v-if="item.scope_gate_status === 'approved_free_gift'" class="drow__muted"
          >已批免费赠送</span
        >
        <span v-else-if="item.scope_gate_status === 'to_formal_change'" class="drow__muted"
          >已转正式变更</span
        >
        <span v-if="overdueDays > 0" class="drow__overdue">拖了 {{ overdueDays }} 天</span>
      </div>
      <!-- 为什么卡住：只说关键一句，不铺一整段 -->
      <div v-if="gated" class="drow__gate-reason">超合同范围待拍板 · 研发暂不排期</div>
    </div>

    <div class="drow__facts">
      <DeliveryQuickEdit
        :item="item"
        :editable="canAssign"
        :overdue-days="overdueDays"
        @saved="(patch) => emit('saved', patch)"
      />
      <span class="drow__days">{{ item.estimated_man_days }} 人天</span>
    </div>

    <div class="drow__actions">
      <template v-if="gated">
        <template v-if="canGate">
          <button type="button" class="drow__act" @click="emit('decide', item, 'free_gift')"
            >这次免费送</button
          >
          <button type="button" class="drow__act" @click="emit('decide', item, 'formal_change')"
            >算正式变更</button
          >
        </template>
        <span v-else class="drow__muted">等 PM 拍板</span>
      </template>
      <template v-else-if="item.status === 'to_verify' && !canAdvance">
        <span class="drow__muted">等验证人确认</span>
      </template>
      <template v-else-if="canAdvance && item.status !== 'closed'">
        <button type="button" class="drow__act is-primary" @click="emit('advance', item)">{{
          nextLabel
        }}</button>
      </template>
      <span v-else-if="item.status === 'closed'" class="drow__muted">已完成</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { DeliveryItem, DELIVERY_KIND_LABELS } from '@/api/channel/deliveryitem'
import DeliveryStatusFlow from './DeliveryStatusFlow.vue'
import DeliveryQuickEdit from './DeliveryQuickEdit.vue'

defineOptions({ name: 'DeliveryItemRow' })

const props = defineProps<{
  item: DeliveryItem
  canGate: boolean
  canAssign: boolean
  canAdvance: boolean
  nextLabel: string
  overdueDays: number
}>()

const emit = defineEmits<{
  (e: 'advance', item: DeliveryItem): void
  (e: 'decide', item: DeliveryItem, outcome: 'free_gift' | 'formal_change'): void
  (
    e: 'saved',
    payload: { id: number; assigneeUserId?: number | null; dueDate?: string | null }
  ): void
}>()

const gated = computed(() => props.item.scope_gate_status === 'pending_decision')
</script>

<style scoped lang="scss">
.drow {
  display: grid;
  grid-template-columns: 76px minmax(0, 1fr) 168px auto;
  gap: 10px;
  align-items: center;
  padding: 7px 0;
  font-size: 13px;
  border-bottom: 1px solid var(--el-border-color-lighter);

  &:last-child {
    border-bottom: none;
  }

  &.is-gated {
    /* 门禁未拍板：左侧一条细红边，比整行铺色克制 */
    box-shadow: inset 2px 0 0 var(--el-color-danger);
    padding-left: 8px;
  }
}

.drow__main {
  min-width: 0;
}

.drow__title-line {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 6px;
}

.drow__kind {
  flex: none;
  padding: 0 5px;
  font-size: 11px;
  line-height: 17px;
  color: var(--el-text-color-secondary);
  background: var(--el-fill-color-light);
  border-radius: 3px;
}

.drow__title {
  font-size: 13px;
  color: var(--el-text-color-primary);

  &.is-closed {
    color: var(--el-text-color-placeholder);
    text-decoration: line-through;
  }
}

.drow__muted {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.drow__gate-reason {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-color-danger);
}

.drow__overdue {
  font-size: 12px;
  color: var(--el-color-warning-dark-2);
}

.drow__facts {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.drow__days {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}

.drow__actions {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  justify-content: flex-end;
  min-width: 96px;
}

.drow__act {
  height: 24px;
  padding: 0 8px;
  font-size: 12px;
  color: var(--el-text-color-regular);
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
  cursor: pointer;
  white-space: nowrap;

  &:hover {
    color: var(--el-color-primary);
    border-color: var(--el-color-primary-light-5);
  }

  &.is-primary {
    color: var(--el-color-primary);
    border-color: var(--el-color-primary-light-5);
    background: var(--el-color-primary-light-9);
  }
}
</style>
