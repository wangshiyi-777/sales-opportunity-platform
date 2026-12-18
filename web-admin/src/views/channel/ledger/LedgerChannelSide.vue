<template>
  <aside
    v-if="hasMultipleChannels"
    class="ledger__side"
    :class="{ cd: isLiquid }"
    :data-glass="isLiquid ? 'card' : undefined"
  >
    <div class="side-head">
      <b>渠道</b>
      <span class="side-head__total">共欠 {{ formatWan(total?.outstandingAmount) }}</span>
    </div>
    <el-input v-model="keyword" placeholder="搜渠道" clearable size="small" class="side-search">
      <template #prefix><Icon icon="ep:search" /></template>
    </el-input>

    <el-skeleton v-if="firstLoading" :rows="6" animated />
    <div v-else class="side-list">
      <div v-for="group in channelGroups" :key="group.key">
        <div class="side-group">
          <span>{{ group.parentName }}</span>
          <span v-if="group.owed > 0" class="side-group__owed">欠 {{ formatWan(group.owed) }}</span>
        </div>
        <button
          v-for="item in group.items"
          :key="item.channelPartyId ?? 0"
          class="side-item"
          :class="{ 'is-active': selectedId === item.channelPartyId }"
          @click="emit('select', item.channelPartyId ?? undefined)"
        >
          <div class="side-item__row">
            <span class="side-item__name">{{ item.channelName }}</span>
            <b class="side-item__amount">{{ sideAmount(item) }}</b>
          </div>
          <div class="side-item__row side-item__meta">
            <span>{{ sideMeta(item) }}</span>
            <span
              v-if="healthOf(item.channelPartyId)"
              :class="'is-' + healthOf(item.channelPartyId)!.type"
            >
              健康度{{ healthOf(item.channelPartyId)!.label }}
            </span>
          </div>
        </button>
      </div>
      <el-empty v-if="channelGroups.length === 0" description="没有渠道" :image-size="60" />
    </div>
  </aside>
</template>

<script setup lang="ts">
import { Icon } from '@/components/Icon'
import { formatWan } from '../components/useChannelFormat'

/**
 * 渠道账左侧渠道列表（从 ledger/index.vue 机械抽出，结构与类名原样搬）：
 * 按上级分组的渠道、还欠与健康度；只有一个渠道时整块收起（由 hasMultipleChannels 控制）。
 */
defineOptions({ name: 'LedgerChannelSide' })

const model = defineModel<{ keyword: string }>({ default: () => ({ keyword: '' }) })
defineProps<{
  hasMultipleChannels: boolean
  isLiquid: boolean
  total?: { outstandingAmount?: number }
  firstLoading: boolean
  selectedId?: number
  channelGroups: { key: string; parentName: string; owed: number; items: any[] }[]
  healthOf: (channelPartyId?: number | null) => { type: string; label: string } | undefined
}>()
const emit = defineEmits<{ select: [channelPartyId?: number] }>()

const keyword = computed({
  get: () => model.value.keyword,
  set: (v: string) => (model.value = { keyword: v })
})

/**
 * 只还款、没有在账项目的渠道（如「未分配到渠道的还款」）：
 * 还欠不能显示负值，金额位写「—」，说明位写「已还未分配 xx」，
 * 与右侧 NetBand 的 currentRepaymentOnly 口径保持一致。
 */
const repaymentOnly = (item: any) =>
  Number(item?.projectCount ?? 0) === 0 && Number(item?.repaidAmount ?? 0) > 0
const sideAmount = (item: any) =>
  repaymentOnly(item) ? '—' : formatWan(item?.outstandingAmount)
const sideMeta = (item: any) =>
  repaymentOnly(item)
    ? `已还未分配 ${formatWan(item.repaidAmount)}`
    : `${item?.projectCount ?? 0} 个项目`
</script>

<style scoped lang="scss">
.ledger__side {
  position: sticky;
  top: 0;
}

.side-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 8px;

  &__total {
    font-size: 12px;
    color: var(--el-color-danger);
  }
}

.side-search {
  margin-bottom: 8px;
}

.side-list {
  max-height: 620px;
  overflow-y: auto;
}

.side-group {
  display: flex;
  justify-content: space-between;
  padding: 8px 4px 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);

  &__owed {
    color: var(--el-color-danger);
  }
}

.side-item {
  display: block;
  width: 100%;
  padding: 8px 10px;
  margin-bottom: 4px;
  text-align: left;
  background: var(--el-fill-color-lighter);
  border: 1px solid transparent;
  border-radius: 8px;
  cursor: pointer;

  &:hover {
    border-color: var(--el-color-primary-light-7);
  }

  &.is-active {
    background: var(--el-color-primary-light-9);
    border-color: var(--el-color-primary-light-5);
  }

  &__row {
    display: flex;
    align-items: baseline;
    justify-content: space-between;
    gap: 8px;
  }

  &__name {
    font-weight: 600;
  }

  &__amount {
    font-variant-numeric: tabular-nums;
    color: var(--el-color-danger);
  }

  &__meta {
    margin-top: 2px;
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }
}

html[data-ui-edition='liquid'] .side-head b {
  color: var(--tx);
}

html[data-ui-edition='liquid'] .side-head__total,
html[data-ui-edition='liquid'] .side-group__owed,
html[data-ui-edition='liquid'] .side-item__amount {
  color: var(--bad);
}

html[data-ui-edition='liquid'] .side-group,
html[data-ui-edition='liquid'] .side-item__meta {
  color: var(--tx3);
}

html[data-ui-edition='liquid'] .side-item {
  background: transparent;
  border: 1px solid transparent;
  border-radius: var(--rc);
}

html[data-ui-edition='liquid'] .side-item:hover {
  background: var(--hov);
  border-color: var(--line2);
}

html[data-ui-edition='liquid'] .side-item__name {
  color: var(--tx);
}

.ledger__side,
.ledger__rail {
  position: sticky;
  top: 0;
}

html[data-ui-edition='liquid'] .side-item.is-active {
  background: var(--ink-ctl-s);
  border-color: var(--ink-ctl);
}

html[data-ui-edition='liquid'] .ledger__side,
html[data-ui-edition='liquid'] .ledger__main,
html[data-ui-edition='liquid'] .ledger__rail {
  background: transparent;
  border-radius: var(--r);
}

html[data-ui-edition='liquid'] .ledger__side.cd,
html[data-ui-edition='liquid'] .ledger__main.cd,
html[data-ui-edition='liquid'] .ledger__rail.cd {
  padding: 14px 16px;
}
</style>
