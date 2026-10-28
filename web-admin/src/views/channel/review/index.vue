<template>
  <MergedTabsPage :tabs="tabs" default-tab="performance" />
</template>

<script setup lang="ts">
import { defineAsyncComponent } from 'vue'
import MergedTabsPage from '../components/MergedTabsPage.vue'

// 必须用 glob 静态收集：import(`../${path}.vue`) 这种带变量的路径 Vite 打不进产物，运行时会加载失败
const PAGES = import.meta.glob('../*/index.vue')

/** 复盘：把「经营分析」「经营复盘」里被隐藏的页面收成一页（业绩/目标/时间/应付/推演/回看/上级汇总/预算节奏/结账/年结/付款条款/年终总结） */
defineOptions({ name: 'ChannelReview' })

const load = (path: string) =>
  defineAsyncComponent(PAGES[`../${path}.vue`] as () => Promise<{ default: any }>)

const tabs = [
  { key: 'performance', label: '个人业绩与提成', comp: load('performance/index') },
  { key: 'annual-target', label: '年度目标', comp: load('annualtarget/index') },
  { key: 'time-entry', label: '时间投入', comp: load('timeentry/index') },
  { key: 'payable', label: '背靠背应付', comp: load('payable/index') },
  { key: 'scenario', label: '情景推演', comp: load('scenario/index') },
  { key: 'state-at', label: '按日期回看', comp: load('stateat/index') },
  { key: 'party-hierarchy', label: '渠道上级汇总', comp: load('partyhierarchy/index') },
  { key: 'budget-rhythm', label: '客户预算节奏', comp: load('budgetrhythm/index') },
  { key: 'year-snapshot', label: '年度结账快照', comp: load('yearsnapshot/index') },
  { key: 'annual-review', label: '年度合作复盘报告', comp: load('annualreview/index') },
  { key: 'payment-term', label: '付款条款对比', comp: load('paymentterm/index') },
  { key: 'year-summary', label: '年终总结', comp: load('yearsummary/index') }
]
</script>
