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
  { key: 'opportunity', label: '商机列表', comp: load('opportunity') },
  { key: 'follow-up', label: '跟进记录', comp: load('followup') },
  { key: 'requirement', label: '需求问题', comp: load('requirement') },
  { key: 'solution-version', label: '方案版本', comp: load('solutionversion') },
  { key: 'quote-version', label: '报价版本', comp: load('quoteversion') }
]
</script>
