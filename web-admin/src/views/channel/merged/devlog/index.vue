<template>
  <MergedTabsPage :tabs="tabs" default-tab="dev-run-log" />
</template>

<script setup lang="ts">
import MergedTabsPage from '../../components/MergedTabsPage.vue'
import { loadChannelPage as load } from '../../components/mergedPage'

/**
 * 研发日志：人工操作 / 系统任务 / AI 调用放在一页看
 * （研发日志 / AI 运行记录 / AI 工具调用）。
 */
defineOptions({ name: 'ChannelDevLog' })

const tabs = [
  { key: 'dev-run-log', label: '研发日志', comp: load('devrunlog') },
  { key: 'ai-run', label: 'AI 运行记录', comp: load('airun') },
  { key: 'ai-tool-call', label: 'AI 工具调用', comp: load('aitoolcall') }
]
</script>
