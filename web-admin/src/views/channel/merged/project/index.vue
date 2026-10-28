<template>
  <MergedTabsPage :tabs="tabs" default-tab="project" />
</template>

<script setup lang="ts">
import MergedTabsPage from '../../components/MergedTabsPage.vue'
import { loadChannelPage as load } from '../../components/mergedPage'

/**
 * 交付项目：按改版样稿把「项目 / 范围 / 变更 / 工时 / 风险 / 验收」合在这一页。
 */
defineOptions({ name: 'ChannelProjectMerge' })

const tabs = [
  { key: 'project', label: '交付项目', comp: load('project') },
  { key: 'project-scope', label: '交付范围', comp: load('projectscope') },
  { key: 'change', label: '需求变更', comp: load('change') },
  { key: 'time-entry', label: '工时投入', comp: load('timeentry') },
  { key: 'project-risk', label: '项目风险', comp: load('projectrisk') },
  { key: 'acceptance', label: '项目验收', comp: load('acceptance') }
]
</script>
