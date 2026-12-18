<template>
  <SideNavPage :tabs="tabs" default-tab="import-backup" />
</template>

<script setup lang="ts">
import SideNavPage from '../components/SideNavPage.vue'
import { loadChannelPage as load } from '../components/mergedPage'
import AppearanceLabView from '@/design/components/AppearanceLabView.vue'
import { useUiEdition } from '@/hooks/web/useUiEdition'

/**
 * 设置（新方案最后一项主菜单）。
 *
 * 原来是一个页面套三层页签（设置 10 项 → AI 设置 4 项 → 提醒规则 2 项），
 * 按《界面优化方案》改成左侧二级导航，一层到底：
 *   导入与备份（含原「导出中心」）/ 里程碑模板 / AI / 提醒规则 / 税率口径 / 数据自检 / 分享链接 / 系统日志
 *
 * 「上传与识别」（发票照片识别、合同归档核对）不属于设置，
 * 已挪到项目详情的「收 / 签」里，从项目发起、自动带上项目。
 *
 * 九期 Phase 3：新增「外观与光学材质」二级导航项（不新增一级菜单），
 * 挂载 AppearanceLabView；不写 perm —— 所有登录用户都能调自己的界面外观，
 * 也不改变原有系统设置各页签的权限位。
 */
defineOptions({ name: 'ChannelSettings' })

/**
 * 三期 §3.4：每个页签补 `perm`，按能力显示；不满足的人根本看不到这一项。
 * 注意这里用的都是库里真实存在的权限码（方案里写的几个在本项目并不存在）。
 */
const { isLiquid } = useUiEdition()

const baseTabs = [
  // 导入会写库，用商机导入权限
  {
    key: 'import-backup',
    label: '导入与备份',
    comp: [load('importbackup'), load('export')],
    perm: ['channel:opportunity:import']
  },
  // 里程碑模板：交付管理（PM/总控）才有
  {
    key: 'milestone-template',
    label: '里程碑模板',
    comp: load('milestonetemplate'),
    perm: ['channel:acceptance:create', 'channel:project:update']
  },
  // AI 设置：研发设置权限（总控 / PM）
  // 全局大模型配置只给总控（PM 只该管自己项目的 Codeup 连接，不该改全局模型）
  { key: 'ai', label: 'AI', comp: load('merged/aisetting'), perm: ['channel:finance:secret'] },
  {
    key: 'reminder',
    label: '提醒规则',
    comp: load('merged/reminder'),
    perm: ['channel:reminder-rule:query']
  },
  { key: 'tax-rate', label: '税率口径', comp: load('tax'), perm: ['channel:tax:query'] },
  // 二期：员工日成本（仅总控）
  {
    key: 'member-cost',
    label: '内部人力成本',
    comp: load('membercost'),
    perm: ['channel:member-cost:manage']
  },
  { key: 'data-check', label: '数据自检', comp: load('datacheck'), perm: ['channel:debt:query'] },
  { key: 'system-log', label: '系统日志', comp: load('event'), perm: ['channel:finance:secret'] },
  // 九期 Phase 3：外观与光学材质（所有登录用户可见，不写 perm）
  { key: 'appearance', label: '外观与光学材质', comp: AppearanceLabView }
]

// 「外观与光学材质」只在新版（liquid）出现；经典老版隐藏该项，恢复 HEAD 的页签集合
const tabs = computed(() =>
  isLiquid.value ? baseTabs : baseTabs.filter((t) => t.key !== 'appearance')
)
</script>
