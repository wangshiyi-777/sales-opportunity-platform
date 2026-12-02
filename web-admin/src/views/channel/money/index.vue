<template>
  <MergedTabsPage :tabs="tabs" default-tab="debt" />
</template>

<script setup lang="ts">
import MergedTabsPage from '../components/MergedTabsPage.vue'
import { loadChannelPage as load } from '../components/mergedPage'

/**
 * 回款与欠款：按改版样稿把「应收计划 / 到账 / 核销 / 回款台账 / 电信欠款 / 还款承诺 / 诉讼时效」
 * 收成一页（7 合 1）。原来这 7 个页面要么散在「开票回款」分组里、要么在菜单里根本看不到。
 */
defineOptions({ name: 'ChannelMoney' })

const tabs = [
  { key: 'debt', label: '电信欠款', comp: load('debt'), perm: ['channel:debt:query'], secret: true },
  { key: 'receivable-plan', label: '应收计划', comp: load('receivableplan'), perm: ['channel:receivable-plan:query'] },
  { key: 'receipt', label: '到账流水', comp: load('receipt'), perm: ['channel:receipt:query'] },
  { key: 'receipt-allocation', label: '核销记录', comp: load('receiptallocation'), perm: ['channel:receipt-allocation:query'] },
  { key: 'debt-promise', label: '还款承诺', comp: load('debtpromise'), perm: ['channel:debt:query'], secret: true },
  { key: 'receivable-ledger', label: '回款台账', comp: load('receivableledger'), perm: ['channel:receivable-plan:query'] },
  { key: 'debt-limitation', label: '诉讼时效', comp: load('debtlimitation'), perm: ['channel:debt:query'], secret: true }
]
</script>
