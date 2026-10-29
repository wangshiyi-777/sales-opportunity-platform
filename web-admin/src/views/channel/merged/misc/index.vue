<template>
  <MergedTabsPage :tabs="tabs" default-tab="tax" />
</template>

<script setup lang="ts">
import MergedTabsPage from '../../components/MergedTabsPage.vue'
import { loadChannelPage as load } from '../../components/mergedPage'

/**
 * 零散页面（过渡态）。
 *
 * 新方案里这个入口整个取消：税率口径去「设置」，约定价确认函去「项目页 › 谈」。
 * 凭证存证按方案删掉，这里先摘掉；等第 3、6 步两个页面各有新家，这个入口再撤。
 */
defineOptions({ name: 'ChannelMisc' })

const tabs = [
  { key: 'tax', label: '税率口径', comp: load('tax') },
  { key: 'price-confirm', label: '约定价确认函', comp: load('priceconfirm') }
]
</script>
