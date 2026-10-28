<template>
  <MergedTabsPage :tabs="tabs" default-tab="model" />
</template>

<script setup lang="ts">
import MergedTabsPage from '../../components/MergedTabsPage.vue'
import { loadChannelPage as load } from '../../components/mergedPage'

/**
 * AI 设置：按改版样稿把「模型配置 / 运行记录 / 工具调用 / 问答记录」合在这一页。
 */
defineOptions({ name: 'ChannelAiSetting' })

const tabs = [
  { key: 'model', label: '模型配置', comp: load('aiprovider') },
  { key: 'ai-run', label: '调用监控', comp: load('airun') },
  { key: 'ai-tool-call', label: '工具调用', comp: load('aitoolcall') },
  { key: 'qa-log', label: '问答记录', comp: load('qalog') }
]
</script>
