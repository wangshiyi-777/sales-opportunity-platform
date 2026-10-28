<template>
  <MergedTabsPage :tabs="tabs" default-tab="performance" />
</template>

<script setup lang="ts">
import MergedTabsPage from '../components/MergedTabsPage.vue'
import { loadChannelPage as load } from '../components/mergedPage'

/**
 * 复盘：把「经营分析」「经营复盘」里被隐藏的页面收成一页
 * （业绩/目标/时间/应付/推演/回看/上级汇总/预算节奏/结账/年结/付款条款/年终总结）。
 */
defineOptions({ name: 'ChannelReview' })

const tabs = [
  { key: 'performance', label: '个人业绩与提成', comp: load('performance') },
  { key: 'annual-target', label: '年度目标', comp: load('annualtarget') },
  { key: 'time-entry', label: '时间投入', comp: load('timeentry') },
  { key: 'payable', label: '背靠背应付', comp: load('payable') },
  { key: 'scenario', label: '情景推演', comp: load('scenario') },
  { key: 'state-at', label: '按日期回看', comp: load('stateat') },
  { key: 'party-hierarchy', label: '渠道上级汇总', comp: load('partyhierarchy') },
  { key: 'budget-rhythm', label: '客户预算节奏', comp: load('budgetrhythm') },
  { key: 'year-snapshot', label: '年度结账快照', comp: load('yearsnapshot') },
  { key: 'annual-review', label: '年度合作复盘报告', comp: load('annualreview') },
  { key: 'payment-term', label: '付款条款对比', comp: load('paymentterm') },
  { key: 'year-summary', label: '年终总结', comp: load('yearsummary') }
]
</script>
