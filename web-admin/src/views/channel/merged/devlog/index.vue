<template>
  <MergedTabsPage :tabs="tabs" default-tab="dev-run-log" />
</template>

<script setup lang="ts">
import MergedTabsPage from '../../components/MergedTabsPage.vue'
import { loadChannelPage as load } from '../../components/mergedPage'

/**
 * 研发日志：人工操作 / 系统任务 / AI 调用放一页看。
 *
 * 「AI 工具调用」按新方案只留在「设置 › AI」（工具调用记录重复），这里摘掉。
 */
defineOptions({ name: 'ChannelDevLog' })

const tabs = [
  { key: 'dev-run-log', label: '研发日志', comp: load('devrunlog'), perm: ['channel:ai-run:query'] },
  { key: 'ai-run', label: 'AI 运行记录', comp: load('airun'), perm: ['channel:ai-run:query'] }
]
</script>
