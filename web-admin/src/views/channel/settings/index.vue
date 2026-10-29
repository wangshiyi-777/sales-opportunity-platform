<template>
  <MergedTabsPage :tabs="tabs" default-tab="import-backup" />
</template>

<script setup lang="ts">
import MergedTabsPage from '../components/MergedTabsPage.vue'
import { loadChannelPage as load } from '../components/mergedPage'

/**
 * 设置（新方案最后一项主菜单）。
 *
 * 把原来的「工具箱」和「设置与其他」收成一页：
 *   导入与备份（原来在设置里，也接了工具箱的「导出中心」）
 *   AI 设置 / 提醒规则 / 税率口径 / 数据自检 / 分享链接 / 系统日志
 *   发票照片识别 / 合同归档核对（原来在工具箱；以后接上看图模型会挪到项目页 › 收 / 签）
 */
defineOptions({ name: 'ChannelSettings' })

const tabs = [
  { key: 'import-backup', label: '导入与备份', comp: load('importbackup') },
  { key: 'ai-setting', label: 'AI 设置', comp: load('merged/aisetting') },
  { key: 'reminder', label: '提醒规则', comp: load('merged/reminder') },
  { key: 'tax-rate', label: '税率口径', comp: load('tax') },
  { key: 'data-check', label: '数据自检', comp: load('datacheck') },
  { key: 'share-link', label: '分享链接', comp: load('sharelink') },
  { key: 'export', label: '导出中心', comp: load('export') },
  { key: 'invoice-recognition', label: '发票照片识别', comp: load('invoicerecognition') },
  { key: 'contract-archive', label: '合同归档核对', comp: load('contractarchive') },
  { key: 'system-log', label: '系统日志', comp: load('event') }
]
</script>
