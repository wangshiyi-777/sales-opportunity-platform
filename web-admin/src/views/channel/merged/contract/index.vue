<template>
  <MergedTabsPage :tabs="tabs" default-tab="contract" />
</template>

<script setup lang="ts">
import MergedTabsPage from '../../components/MergedTabsPage.vue'
import { loadChannelPage as load } from '../../components/mergedPage'

/**
 * 合同：按改版样稿把「合同 / 合同调整 / 合同归档」合在这一页。
 */
defineOptions({ name: 'ChannelContractMerge' })

const tabs = [
  { key: 'contract', label: '合同列表', comp: load('contract') },
  { key: 'contract-adjustment', label: '合同调整', comp: load('contractadjustment') },
  { key: 'contract-archive', label: '合同归档核对', comp: load('contractarchive') }
]
</script>
