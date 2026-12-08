<template>
  <!--
    E-26：欠款页「渠道主从」。
    左列渠道（含欠款额与三段账龄小条），右侧显示选中渠道的项目明细与最近一次催款；
    ↑/↓ 在渠道间切换，Enter 打开该渠道第一个项目。
  -->
  <div class="master">
    <div class="master__list" ref="listRef">
      <button
        v-for="(item, index) in items"
        :key="item.key"
        type="button"
        class="mchan"
        :class="{ 'is-active': item.key === activeKey }"
        :data-key="item.key"
        @click="emit('pick', index)"
      >
        <span class="mchan__top">
          <span class="mchan__name">{{ item.name }}</span>
          <b class="mchan__amount">{{ formatWan(item.amount) }}</b>
        </span>
        <span class="mchan__bar" :title="`30 天内 ${formatWan(item.under30)} · 31–90 天 ${formatWan(item.mid)} · 90 天以上 ${formatWan(item.over90)}`">
          <i class="is-ok" :style="{ width: percent(item, item.under30) + '%' }"></i>
          <i class="is-warn" :style="{ width: percent(item, item.mid) + '%' }"></i>
          <i class="is-bad" :style="{ width: percent(item, item.over90) + '%' }"></i>
        </span>
        <span class="mchan__foot">
          {{ item.projectCount }} 个项目<span v-if="item.over90 > 0" class="is-bad"> · 90 天以上 {{ formatWan(item.over90) }}</span>
          <!-- E-54：多久没再签过合同——渠道合作是热还是凉，一眼看得出 -->
          <span v-if="item.lastWonText" class="mchan__won"> · {{ item.lastWonText }}</span>
        </span>
      </button>
    </div>
    <div class="master__detail">
      <div class="master__detail-head">
        <b>{{ detailTitle }}</b>
        <span v-if="detail" class="master__detail-sum">欠款 {{ formatWan(detail.amount) }}</span>
      </div>
      <div v-if="!detail || !detail.rows.length" class="master__empty">这个渠道眼下没有欠款项目</div>
      <div v-for="row in detail?.rows ?? []" :key="row.opportunityId" class="mproj" @click="emit('open', row.opportunityId)">
        <span class="mproj__name">{{ row.opportunityName }}</span>
        <span class="mproj__amount">{{ formatWan(row.outstanding) }}</span>
      </div>
      <div v-if="detail?.lastLog" class="master__last">最近一次催款：{{ detail.lastLog }}</div>
      <div v-if="detail" class="master__hint">↑ / ↓ 切渠道 · Enter 打开第一个项目</div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { formatWan } from '../components/useChannelFormat'

defineOptions({ name: 'DebtChannelMasterDetail' })

export interface MasterChannel {
  key: string
  name: string
  amount: number
  projectCount: number
  under30: number
  mid: number
  over90: number
  rows: { opportunityId: number; opportunityName: string; outstanding: number }[]
  lastLog?: string | null
  /** E-54：最近一次成交（已签本方合同签署日）的说话方式 */
  lastWonText?: string | null
}

const props = defineProps<{
  items: MasterChannel[]
  activeKey?: string
}>()

const emit = defineEmits<{
  (e: 'pick', index: number): void
  (e: 'open', opportunityId: number): void
  (e: 'step', delta: number): void
}>()

const detail = computed(() => props.items.find((item) => item.key === props.activeKey) ?? props.items[0] ?? null)
const detailTitle = computed(() => detail.value?.name ?? '选取一个渠道')
const listRef = ref<HTMLElement>()

/** 三段条：以这个渠道自己的欠款为 100%，把老账占比画出来 */
const percent = (item: MasterChannel, part: number) => {
  const total = Number(item.amount ?? 0)
  if (!(total > 0)) return 0
  return Math.max(0, Math.min(100, Math.round((part / total) * 100)))
}

/** 键盘：↑/↓ 切渠道，Enter 打开当前渠道第一个项目 */
const onKeydown = (event: KeyboardEvent) => {
  const target = event.target as HTMLElement | null
  if (target && ['INPUT', 'TEXTAREA'].includes(target.tagName)) return
  if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
    event.preventDefault()
    emit('step', event.key === 'ArrowDown' ? 1 : -1)
  } else if (event.key === 'Enter' && detail.value?.rows.length) {
    event.preventDefault()
    emit('open', detail.value.rows[0].opportunityId)
  }
}

onMounted(() => window.addEventListener('keydown', onKeydown))
onBeforeUnmount(() => window.removeEventListener('keydown', onKeydown))

watch(
  () => props.activeKey,
  async () => {
    await nextTick()
    const el = listRef.value?.querySelector<HTMLElement>(`[data-key="${props.activeKey}"]`)
    el?.scrollIntoView({ block: 'nearest' })
  }
)
</script>

<style scoped lang="scss">
.master {
  display: grid;
  grid-template-columns: minmax(220px, 300px) minmax(0, 1fr);
  gap: 14px;
  margin-top: 12px;
  align-items: start;
}

.master__list {
  display: flex;
  flex-direction: column;
  gap: 6px;
  max-height: 520px;
  overflow-y: auto;
}

.mchan {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 10px 12px;
  text-align: left;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  cursor: pointer;

  &:hover {
    border-color: var(--el-color-primary-light-5);
  }

  &.is-active {
    border-color: var(--el-color-primary);
    background: var(--el-color-primary-light-9);
  }
}

.mchan__top {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
}

.mchan__name {
  font-size: 13px;
  color: var(--el-text-color-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.mchan__amount {
  font-variant-numeric: tabular-nums;
  font-size: 14px;
  color: var(--el-color-danger);
}

.mchan__bar {
  display: flex;
  height: 4px;
  border-radius: 2px;
  background: var(--el-fill-color-dark);
  overflow: hidden;

  i {
    height: 100%;

    &.is-ok {
      background: var(--el-color-success);
    }

    &.is-warn {
      background: var(--el-color-warning);
    }

    &.is-bad {
      background: var(--el-color-danger);
    }
  }
}

.mchan__foot {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.is-bad {
  color: var(--el-color-danger);
}

.mchan__won {
  color: var(--el-text-color-placeholder);
}

.master__detail {
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  padding: 12px 14px;
  background: var(--el-bg-color);
}

.master__detail-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 8px;
}

.master__detail-sum {
  font-size: 13px;
  color: var(--el-color-danger);
  font-variant-numeric: tabular-nums;
}

.mproj {
  display: flex;
  justify-content: space-between;
  gap: 10px;
  padding: 6px 2px;
  font-size: 13px;
  border-top: 1px solid var(--el-border-color-lighter);
  cursor: pointer;

  &:hover .mproj__name {
    color: var(--el-color-primary);
  }
}

.mproj__amount {
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-regular);
}

.master__empty {
  font-size: 12px;
  color: var(--el-text-color-placeholder);
  padding: 8px 0;
}

.master__last {
  margin-top: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.master__hint {
  margin-top: 6px;
  font-size: 11px;
  color: var(--el-text-color-placeholder);
}
</style>
