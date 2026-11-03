<template>
  <SideNavPage :tabs="tabs" default-tab="import-backup" />
</template>

<script setup lang="ts">
import SideNavPage from '../components/SideNavPage.vue'
import { loadChannelPage as load } from '../components/mergedPage'

/**
 * 设置（新方案最后一项主菜单）。
 *
 * 原来是一个页面套三层页签（设置 10 项 → AI 设置 4 项 → 提醒规则 2 项），
 * 按《界面优化方案》改成左侧二级导航，一层到底：
 *   导入与备份（含原「导出中心」）/ AI / 提醒规则 / 税率口径 / 数据自检 / 分享链接 / 上传与识别 / 系统日志
 *
 * 「上传与识别」（发票照片识别、合同归档核对）只是暂放这里，
 * 批 3 会挪到项目详情的「收 / 签」里，从项目发起、自动带上项目。
 */
defineOptions({ name: 'ChannelSettings' })

const tabs = [
  { key: 'import-backup', label: '导入与备份', comp: [load('importbackup'), load('export')] },
  { key: 'ai', label: 'AI', comp: load('merged/aisetting') },
  { key: 'reminder', label: '提醒规则', comp: load('merged/reminder') },
  { key: 'tax-rate', label: '税率口径', comp: load('tax') },
  { key: 'data-check', label: '数据自检', comp: load('datacheck') },
  { key: 'share-link', label: '分享链接', comp: load('sharelink') },
  { key: 'upload', label: '上传与识别', comp: [load('invoicerecognition'), load('contractarchive')] },
  { key: 'system-log', label: '系统日志', comp: load('event') }
]
</script>
