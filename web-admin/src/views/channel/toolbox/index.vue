<template>
  <MergedTabsPage :tabs="tabs" default-tab="export" />
</template>

<script setup lang="ts">
import MergedTabsPage from '../components/MergedTabsPage.vue'
import { loadChannelPage as load } from '../components/mergedPage'

/**
 * 工具箱（过渡态）。
 *
 * 新方案里这个入口整个取消：里面的东西要么删了、要么换到设置或项目页。
 * 分享链接已经收进「设置与其他」；剩下这三个等第 3 步有了新家再撤：
 *   导出中心 → 设置 › 导入与备份
 *   发票照片识别 → 项目页 › 收（待接看图模型）
 *   合同归档核对 → 项目页 › 签
 */
defineOptions({ name: 'ChannelToolbox' })

const tabs = [
  { key: 'export', label: '导出中心', comp: load('export'), perm: ['channel:export:debt'] },
  {
    key: 'invoice-recognition',
    label: '发票照片识别',
    comp: load('invoicerecognition'),
    perm: ['channel:invoice:create']
  },
  {
    key: 'contract-archive',
    label: '合同归档核对',
    comp: load('contractarchive'),
    perm: ['channel:contract:query']
  }
]
</script>
