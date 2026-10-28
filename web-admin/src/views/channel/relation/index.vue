<template>
  <MergedTabsPage :tabs="tabs" default-tab="party-overview" />
</template>

<script setup lang="ts">
import MergedTabsPage from '../components/MergedTabsPage.vue'
import { loadChannelPage as load } from '../components/mergedPage'

/**
 * 渠道与客户：按改版样稿把「主体 / 联系人 / 渠道与客户 / 健康度 / 上级汇总 / 合作底线规则」
 * 收成一页（6 合 1）。除了「渠道与客户」，其余 5 个原来在菜单里都点不到。
 */
defineOptions({ name: 'ChannelRelation' })

const tabs = [
  { key: 'party-overview', label: '渠道与客户', comp: load('partyoverview') },
  { key: 'party', label: '参与主体', comp: load('party') },
  { key: 'party-contact', label: '主体联系人', comp: load('partycontact') },
  { key: 'party-health', label: '渠道健康度', comp: load('partyhealth') },
  { key: 'party-hierarchy', label: '渠道上级汇总', comp: load('partyhierarchy') },
  { key: 'party-rule', label: '合作底线规则', comp: load('partyrule') }
]
</script>
