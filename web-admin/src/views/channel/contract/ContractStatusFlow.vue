<template>
  <!--
    E-27：合同列表顶部「状态流」一体筛选带。
    草稿 / 待签署 / 已签署 / 已终止 + 全部，带**本页**条数（F-29：明确是本页，不冒充全量）；
    点一下筛到对应状态，再点回到全部。
    数据来自当前页列表（列表接口本身按状态筛，这里只做「一键切状态」的入口与提示）。
  -->
  <div class="cflow">
    <button
      v-for="item in items"
      :key="item.value"
      type="button"
      class="cflow__item"
      :class="[`is-${item.tone}`, { 'is-active': status === item.value }]"
      :title="item.hint"
      @click="emit('pick', status === item.value ? '' : item.value)"
    >
      {{ item.label }}
      <span class="cflow__count" :title="`本页 ${item.count} 份（只数当前这一页，不是全量）`">{{
        item.count
      }}</span>
    </button>
  </div>
</template>

<script setup lang="ts">
defineOptions({ name: 'ContractStatusFlow' })

const props = defineProps<{
  /** 当前筛选状态（空 = 全部） */
  status?: string
  /** 当前页各状态条数 */
  counts?: Record<string, number>
}>()

const emit = defineEmits<{ (e: 'pick', status: string): void }>()

const items = computed(() => [
  // F-29：条数只数当前这一页，hint 里写明「本页」，避免被当成全量
  {
    value: '',
    label: '全部',
    tone: 'all',
    hint: '本页条数，不按状态筛',
    count: Object.values(props.counts ?? {}).reduce((a, b) => a + Number(b || 0), 0)
  },
  {
    value: 'draft',
    label: '草稿',
    tone: 'info',
    hint: '本页草稿：还没发出去签的合同',
    count: props.counts?.draft ?? 0
  },
  {
    value: 'pending_sign',
    label: '待签署',
    tone: 'warning',
    hint: '本页待签署：已发出、对方还没签',
    count: props.counts?.pending_sign ?? 0
  },
  {
    value: 'signed',
    label: '已签署',
    tone: 'success',
    hint: '本页已签署：已签并且已填签署日',
    count: props.counts?.signed ?? 0
  },
  {
    value: 'terminated',
    label: '已终止',
    tone: 'danger',
    hint: '本页已终止：签了但对方终止',
    count: props.counts?.terminated ?? 0
  }
])
</script>

<style scoped lang="scss">
.cflow {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px;
  border-bottom: 1px solid var(--el-border-color-lighter);
  margin-bottom: 10px;
}

.cflow__item {
  height: 34px;
  padding: 0 10px;
  font-size: 13px;
  color: var(--el-text-color-regular);
  background: transparent;
  border: none;
  border-bottom: 2px solid transparent;
  cursor: pointer;

  &:hover {
    color: var(--el-color-primary);
  }

  &.is-active {
    color: var(--el-color-primary);
    font-weight: 600;
    border-bottom-color: var(--el-color-primary);
  }
}

.cflow__count {
  margin-left: 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}

.cflow__item.is-active .cflow__count {
  color: var(--el-color-primary);
}
</style>
