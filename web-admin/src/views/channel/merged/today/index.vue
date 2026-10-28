<template>
  <MergedTabsPage :tabs="tabs" default-tab="todo" />
</template>

<script setup lang="ts">
import MergedTabsPage from '../../components/MergedTabsPage.vue'
import { loadChannelPage as load } from '../../components/mergedPage'

/**
 * 今天要做的：按改版样稿把「待办 / 任务」合成一张清单。
 */
defineOptions({ name: 'ChannelToday' })

const tabs = [
  { key: 'todo', label: '待办', comp: load('todo') },
  { key: 'task', label: '任务', comp: load('task') }
]
</script>
