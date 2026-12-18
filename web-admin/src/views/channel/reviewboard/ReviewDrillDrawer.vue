<template>
  <!--
    复盘下钻抽屉：点汇总数字 → 右侧滑出「组成这笔钱的每一笔」。
    列表可继续点进项目；商务主管（无欠款权限）看不到电信还款与私账列（这类行根本不会进来）。
  -->
  <el-drawer v-model="visible" :title="data?.title ?? '明细'" size="460px" append-to-body>
    <div v-if="data" class="drill">
      <div class="drill__head">
        <span v-if="data.hint" class="drill__hint">{{ data.hint }}</span>
        <b class="drill__sum">合计 {{ formatWan(total) }}</b>
        <span class="drill__count">共 {{ data.items.length }} 笔</span>
      </div>

      <div v-if="!data.items.length" class="drill__empty">这段时间没有对应的单据</div>

      <div
        v-for="item in data.items"
        :key="item.id"
        class="drill__row"
        :class="{ 'is-link': !!item.target }"
        @click="go(item)"
      >
        <div class="drill__main">
          <span class="drill__title">{{ item.title }}</span>
          <span class="drill__meta"
            >{{ item.date || '—' }}<template v-if="item.side"> · {{ item.side }}</template></span
          >
        </div>
        <span class="drill__amount">{{ formatWan(item.amount) }}</span>
        <Icon v-if="item.target" icon="ep:right" class="drill__go" />
      </div>
    </div>
  </el-drawer>
</template>

<script setup lang="ts">
import { Icon } from '@/components/Icon'
import { formatWan } from '../components/useChannelFormat'
import { drillTotal, type DrillResult } from './useDrillDown'

defineOptions({ name: 'ReviewDrillDrawer' })

const visible = ref(false)
const data = ref<DrillResult | null>(null)
const total = computed(() => (data.value ? drillTotal(data.value.items) : 0))

const open = (result: DrillResult) => {
  data.value = result
  visible.value = true
}

const emit = defineEmits<{
  (e: 'open', payload: { type: 'opportunity' | 'receipt' | 'contract'; id: number }): void
}>()
const go = (item: { target?: { type: 'opportunity' | 'receipt' | 'contract'; id: number } }) => {
  if (!item.target) return
  emit('open', item.target)
}

defineExpose({ open })
</script>

<style scoped lang="scss">
.drill {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.drill__head {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 10px;
  padding: 0 0 10px;
  border-bottom: 1px solid var(--el-border-color-lighter);
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.drill__sum {
  margin-left: auto;
  font-size: 15px;
  color: var(--el-text-color-primary);
  font-variant-numeric: tabular-nums;
}

.drill__row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 9px 4px;
  border-bottom: 1px solid var(--el-border-color-lighter);

  &.is-link {
    cursor: pointer;

    &:hover {
      background: var(--el-fill-color-light);
    }
  }
}

.drill__main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.drill__title {
  font-size: 13px;
  color: var(--el-text-color-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.drill__meta {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}

.drill__amount {
  font-size: 13px;
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-regular);
  white-space: nowrap;
}

.drill__go {
  color: var(--el-text-color-placeholder);
}

.drill__empty {
  padding: 24px 0;
  text-align: center;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
</style>
