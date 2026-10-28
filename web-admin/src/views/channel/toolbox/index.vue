<template>
  <MergedTabsPage :tabs="tabs" default-tab="export" />
</template>

<script setup lang="ts">
import { defineAsyncComponent } from 'vue'
import MergedTabsPage from '../components/MergedTabsPage.vue'

// 必须用 glob 静态收集：import(`../${path}.vue`) 这种带变量的路径 Vite 打不进产物，运行时会加载失败
const PAGES = import.meta.glob('../*/index.vue')

/** 工具箱：把原来散在「工具与设置」「省心与对外」里、且被隐藏起来的低频页面收成一页 */
defineOptions({ name: 'ChannelToolbox' })

const load = (path: string) =>
  defineAsyncComponent(PAGES[`../${path}.vue`] as () => Promise<{ default: any }>)

const tabs = [
  { key: 'export', label: '导出中心', comp: load('export/index') },
  { key: 'handover', label: '交接包', comp: load('handover/index') },
  { key: 'data-check', label: '数据自检', comp: load('datacheck/index') },
  { key: 'nl-query', label: '一句话问数据', comp: load('nlquery/index') },
  { key: 'invoice-recognition', label: '发票照片识别', comp: load('invoicerecognition/index') },
  { key: 'daily-brief', label: '每日简报', comp: load('dailybrief/index') },
  { key: 'monthly-review', label: '月度复盘', comp: load('monthlyreview/index') },
  { key: 'contract-archive', label: '合同归档核对', comp: load('contractarchive/index') },
  { key: 'bid-notice', label: '中标公告', comp: load('bidnotice/index') },
  { key: 'bid-calendar', label: '招投标日历', comp: load('bidcalendar/index') },
  { key: 'qa-log', label: '问答留痕', comp: load('qalog/index') },
  { key: 'share-link', label: '分享链接', comp: load('sharelink/index') },
  { key: 'readonly', label: '老板只读视图', comp: load('readonly/index') }
]
</script>
