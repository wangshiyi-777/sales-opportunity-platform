<template>
  <MergedTabsPage :tabs="tabs" default-tab="performance" />
</template>

<script setup lang="ts">
import MergedTabsPage from '../components/MergedTabsPage.vue'
import { loadChannelPage as load } from '../components/mergedPage'

/**
 * 目标与复盘：按改版样稿，样稿里的 6 个（年度目标 / 月度复盘 / 年度复盘 / 年终总结 /
 * 年度快照 / 业绩）排在最前；原来「经营分析」「经营复盘」里其余的页面接在后面，
 * 不丢功能，也不再多占菜单。
 */
defineOptions({ name: 'ChannelReview' })

const tabs = [
  { key: 'performance', label: '个人业绩与提成', comp: load('performance') },
  { key: 'annual-target', label: '年度目标', comp: load('annualtarget') },
  { key: 'monthly-review', label: '月度复盘', comp: load('monthlyreview') },
  { key: 'annual-review', label: '年度合作复盘报告', comp: load('annualreview') },
  { key: 'year-summary', label: '年终总结', comp: load('yearsummary') },
  { key: 'year-snapshot', label: '年度结账快照', comp: load('yearsnapshot') },
  { key: 'time-entry', label: '时间投入', comp: load('timeentry') },
  { key: 'payable', label: '背靠背应付', comp: load('payable') },
  { key: 'scenario', label: '情景推演', comp: load('scenario') },
  { key: 'state-at', label: '按日期回看', comp: load('stateat') },
  { key: 'party-hierarchy', label: '渠道上级汇总', comp: load('partyhierarchy') },
  { key: 'budget-rhythm', label: '客户预算节奏', comp: load('budgetrhythm') },
  { key: 'payment-term', label: '付款条款对比', comp: load('paymentterm') }
]
</script>
