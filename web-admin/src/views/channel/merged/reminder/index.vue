<template>
  <MergedTabsPage :tabs="tabs" default-tab="rule" />
</template>

<script setup lang="ts">
import MergedTabsPage from '../../components/MergedTabsPage.vue'
import { loadChannelPage as load } from '../../components/mergedPage'

/**
 * 提醒规则：按改版样稿把「提醒规则 / 待发通知」合在这一页。
 */
defineOptions({ name: 'ChannelReminderSetting' })

const tabs = [
  { key: 'rule', label: '提醒规则', comp: load('reminderrule') },
  { key: 'draft', label: '待发通知', comp: load('notificationdraft') }
]
</script>
