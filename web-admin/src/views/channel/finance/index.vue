<template>
  <SideNavPage :tabs="tabs" default-tab="receivable-ledger" />
</template>

<script setup lang="ts">
import SideNavPage from '../components/SideNavPage.vue'
import { loadChannelPage as load } from '../components/mergedPage'

/**
 * 四期：财务合并页（容器页，不物理合并）。
 *
 * 依 docs/product/四期界面减法降噪与双维权限细化方案.md §1.2：
 * 把外层散落的「回款台账 / 开票台账 / 应付台账 / 合同归档」收进一个入口，
 * 四个原页面组件原样挂载，各自仍带自己的 perm，旧路由与旧链接 100% 保留。
 */
defineOptions({ name: 'ChannelFinanceGroup' })

const tabs = [
  { key: 'receivable-ledger', label: '回款台账', comp: load('receivableledger'), perm: ['channel:receivable-plan:query'] },
  { key: 'invoice', label: '开票台账', comp: load('invoice'), perm: ['channel:invoice:query'] },
  { key: 'payable', label: '应付台账', comp: load('payable'), perm: ['channel:payable:query'] },
  { key: 'contract-archive', label: '合同归档', comp: load('contractarchive'), perm: ['channel:contract:query'] }
]
</script>
