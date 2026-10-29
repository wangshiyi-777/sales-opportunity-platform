<template>
  <MergedTabsPage :tabs="tabs" default-tab="party-overview" />
</template>

<script setup lang="ts">
import MergedTabsPage from '../components/MergedTabsPage.vue'
import { loadChannelPage as load } from '../components/mergedPage'

/**
 * 渠道与客户。
 *
 * 「渠道上级汇总」按新方案只留在渠道列表按上级分组（第 4 步做），这里先摘掉。
 */
defineOptions({ name: 'ChannelRelation' })

const tabs = [
  { key: 'party-overview', label: '渠道与客户', comp: load('partyoverview') },
  { key: 'party', label: '参与主体', comp: load('party') },
  { key: 'party-contact', label: '主体联系人', comp: load('partycontact') },
  { key: 'party-health', label: '渠道健康度', comp: load('partyhealth') },
  { key: 'party-rule', label: '合作底线规则', comp: load('partyrule') }
]
</script>
