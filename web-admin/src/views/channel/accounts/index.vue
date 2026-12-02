<template>
  <div class="accounts">
    <!-- 有内部底账权（总控）才出现切换；否则直接渲染名录，零欠款请求 -->
    <div v-if="showSwitch" class="accounts__switch">
      <button
        v-for="view in views"
        :key="view.key"
        type="button"
        class="accounts__item"
        :class="{ 'is-active': active === view.key }"
        @click="active = view.key"
      >
        {{ view.label }}
      </button>
    </div>

    <!-- 容器页不物理合并：两个既有页面原样挂载 -->
    <component :is="current" />
  </div>
</template>

<script setup lang="ts">
import { defineAsyncComponent, computed } from 'vue'
import { useChannelPerm } from '../components/useChannelPerm'

/**
 * 四期：渠道合并页（容器页，不物理合并）。
 *
 * 依方案 §1.2：
 *  - 总控（capSecret）：两个页签「渠道欠款账 | 渠道与客户名录」；
 *  - 商务主管 / 跟单（capPresales 但无 capSecret）：不渲染欠款账页签，直接全幅名录，
 *    且后端 /channel/debt/* 本身对 secret 硬拦截，不会因为前端换了页签就漏数据。
 */
defineOptions({ name: 'ChannelAccounts' })

const { capSecret } = useChannelPerm()

const LedgerPage = defineAsyncComponent(() => import('../ledger/index.vue'))
const PartyOverviewPage = defineAsyncComponent(() => import('../partyoverview/index.vue'))

const views = computed<{ key: 'debt' | 'party'; label: string }[]>(() =>
  capSecret.value
    ? [
        { key: 'debt', label: '渠道欠款账' },
        { key: 'party', label: '渠道与客户名录' }
      ]
    : [{ key: 'party', label: '渠道与客户名录' }]
)
const showSwitch = computed(() => views.value.length > 1)
const active = ref<'debt' | 'party'>(capSecret.value ? 'debt' : 'party')

const current = computed(() => (active.value === 'debt' && capSecret.value ? LedgerPage : PartyOverviewPage))
</script>

<style scoped>
.accounts__switch {
  display: inline-flex;
  margin-bottom: 12px;
  overflow: hidden;
  border: 1px solid var(--ch-border, var(--el-border-color));
  border-radius: var(--ch-radius-btn, 6px);
}

.accounts__item {
  padding: 5px 14px;
  font-size: 13px;
  color: var(--ch-ink-2, var(--el-text-color-regular));
  cursor: pointer;
  background: transparent;
  border: none;
  border-right: 1px solid var(--ch-border, var(--el-border-color));
}

.accounts__item:last-child {
  border-right: none;
}

.accounts__item:hover {
  color: var(--ch-primary, var(--el-color-primary));
}

.accounts__item.is-active {
  color: #fff;
  background: var(--ch-primary, var(--el-color-primary));
}
</style>
