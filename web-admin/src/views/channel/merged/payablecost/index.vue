<template>
  <MergedTabsPage :tabs="tabs" default-tab="payable" />
</template>

<script setup lang="ts">
import MergedTabsPage from '../../components/MergedTabsPage.vue'
import { loadChannelPage as load } from '../../components/mergedPage'

/**
 * 应付与成本：按改版样稿把「应付 / 税费」合在这一页。
 */
defineOptions({ name: 'ChannelPayableCost' })

const tabs = [
  { key: 'payable', label: '应付明细', comp: load('payable') },
  { key: 'tax', label: '税费口径', comp: load('tax') }
]
</script>
