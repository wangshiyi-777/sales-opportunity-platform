<template>
  <MergedTabsPage :tabs="tabs" default-tab="export" />
</template>

<script setup lang="ts">
import MergedTabsPage from '../components/MergedTabsPage.vue'
import { loadChannelPage as load } from '../components/mergedPage'

/**
 * 工具箱：把原来散在「工具与设置」「省心与对外」里、且被隐藏起来的低频页面收成一页。
 *
 * 「老板只读视图」按样稿（13-每日简报）改成了「分享给别人看」的模式：
 * 从每日简报的「分享只读链接」进，不再单列一个页签。
 */
defineOptions({ name: 'ChannelToolbox' })

const tabs = [
  { key: 'export', label: '导出中心', comp: load('export') },
  { key: 'handover', label: '交接包', comp: load('handover') },
  { key: 'data-check', label: '数据自检', comp: load('datacheck') },
  { key: 'nl-query', label: '一句话问数据', comp: load('nlquery') },
  { key: 'invoice-recognition', label: '发票照片识别', comp: load('invoicerecognition') },
  { key: 'daily-brief', label: '每日简报', comp: load('dailybrief') },
  { key: 'monthly-review', label: '月度复盘', comp: load('monthlyreview') },
  { key: 'contract-archive', label: '合同归档核对', comp: load('contractarchive') },
  { key: 'bid-notice', label: '中标公告', comp: load('bidnotice') },
  { key: 'bid-calendar', label: '招投标日历', comp: load('bidcalendar') },
  { key: 'qa-log', label: '问答留痕', comp: load('qalog') },
  { key: 'share-link', label: '分享链接', comp: load('sharelink') }
]
</script>
