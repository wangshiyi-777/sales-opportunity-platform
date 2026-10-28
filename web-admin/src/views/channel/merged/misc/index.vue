<template>
  <MergedTabsPage :tabs="tabs" default-tab="tax" />
</template>

<script setup lang="ts">
import MergedTabsPage from '../../components/MergedTabsPage.vue'
import { loadChannelPage as load } from '../../components/mergedPage'

/**
 * 零散页面：改版后没有独立入口、但又不能丢的小页面收在这里
 * （税率口径 / 约定价确认函 / 凭证存证）。
 */
defineOptions({ name: 'ChannelMisc' })

const tabs = [
  { key: 'tax', label: '税率口径', comp: load('tax') },
  { key: 'price-confirm', label: '约定价确认函', comp: load('priceconfirm') },
  { key: 'evidence-proof', label: '凭证存证', comp: load('evidenceproof') }
]
</script>
