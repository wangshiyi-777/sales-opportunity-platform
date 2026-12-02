<template>
  <MergedTabsPage :tabs="tabs" default-tab="opportunity" />
</template>

<script setup lang="ts">
import MergedTabsPage from '../../components/MergedTabsPage.vue'
import { loadChannelPage as load } from '../../components/mergedPage'

/**
 * 商机：按改版样稿把商机全流程收成一页
 * （商机列表 / 跟进记录 / 需求问题 / 方案版本 / 报价版本）。
 */
defineOptions({ name: 'ChannelDeal' })

const tabs = [
  { key: 'opportunity', label: '商机列表', comp: load('opportunity'), perm: ['channel:opportunity:query'] },
  { key: 'follow-up', label: '跟进记录', comp: load('followup'), perm: ['channel:follow-up:query'] },
  { key: 'requirement', label: '需求问题', comp: load('requirement'), perm: ['channel:requirement:query'] },
  { key: 'solution-version', label: '方案版本', comp: load('solutionversion'), perm: ['channel:solution-version:query'] },
  { key: 'quote-version', label: '报价版本', comp: load('quoteversion'), perm: ['channel:quote-version:query'] }
]
</script>
