<template>
  <MergedTabsPage :tabs="tabs" default-tab="performance" />
</template>

<script setup lang="ts">
import MergedTabsPage from '../components/MergedTabsPage.vue'
import { loadChannelPage as load } from '../components/mergedPage'

/**
 * 目标与复盘。
 *
 * 按新方案（5 项主菜单）只留「一份报告 + 年度目标」要用的页面：
 * 业绩、年度目标、月度复盘、年度合作复盘报告、年终总结、年度结账快照。
 *
 * 已摘掉的（方案里删掉 / 别处已有）：
 *   情景推演、按日期回看、客户预算节奏、付款条款对比 —— 很少用，删
 *   时间投入 —— 只留在「交付项目 › 工时投入」
 *   背靠背应付 —— 只留在「应付与成本」（以后是项目页 › 收）
 *   渠道上级汇总 —— 只留在渠道列表按上级分组
 */
defineOptions({ name: 'ChannelReview' })

const tabs = [
  { key: 'performance', label: '个人业绩与提成', comp: load('performance') },
  {
    key: 'annual-target',
    label: '年度目标',
    comp: load('annualtarget'),
    perm: ['channel:annual-target:query']
  },
  {
    key: 'monthly-review',
    label: '月度复盘',
    comp: load('monthlyreview'),
    perm: ['channel:debt:query'],
    secret: true
  },
  {
    key: 'annual-review',
    label: '年度合作复盘报告',
    comp: load('annualreview'),
    perm: ['channel:annual-review:query'],
    secret: true
  },
  {
    key: 'year-summary',
    label: '年终总结',
    comp: load('yearsummary'),
    perm: ['channel:year-summary:query'],
    secret: true
  },
  {
    key: 'year-snapshot',
    label: '年度结账快照',
    comp: load('yearsnapshot'),
    perm: ['channel:year-snapshot:query'],
    secret: true
  }
]
</script>
