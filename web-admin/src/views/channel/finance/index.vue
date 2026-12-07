<template>
  <div>
    <!-- E-25：先看今天要处理什么，再进台账 -->
    <FinanceQueueBoard @open="onQueueOpen" />
    <!-- E-12：财务容器页带左侧子导航 + 待处理角标（待开票 / 待查账 / 待补票号） -->
    <SideNavPage ref="navRef" :tabs="tabs" default-tab="receivable-ledger" />
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import SideNavPage from '../components/SideNavPage.vue'
import { loadChannelPage as load } from '../components/mergedPage'
import { FinanceInstructionApi } from '@/api/channel/financeinstruction'
import { ReceivableLedgerApi } from '@/api/channel/receivableledger'
import { checkPermi } from '@/utils/permission'
import FinanceQueueBoard from './FinanceQueueBoard.vue'

const navRef = ref()
/** 点今日待办卡：切到对应子页（开票台账 / 回款台账） */
const onQueueOpen = (key: 'invoice' | 'receivable-ledger') => navRef.value?.select?.(key)

/**
 * 四期：财务合并页（容器页，不物理合并）。
 *
 * 依 docs/product/四期界面减法降噪与双维权限细化方案.md §1.2：
 * 把外层散落的「回款台账 / 开票台账 / 应付台账 / 合同归档」收进一个入口，
 * 四个原页面组件原样挂载，各自仍带自己的 perm，旧路由与旧链接 100% 保留。
 */
defineOptions({ name: 'ChannelFinanceGroup' })

/**
 * 待处理角标：财务每天打开这个页第一件事就是看「还有几件要开票 / 查账」。
 * 只对有处理权限的账号拉，普通商务不看财务队列（也不该多打两个请求）。
 */
const invoicePending = ref(0)
const receiptPending = ref(0)
const missingInvoiceNo = ref(0)

const refreshBadges = async () => {
  if (!checkPermi(['channel:finance:instruction:handle'])) return
  try {
    const [pending, missing] = await Promise.all([
      FinanceInstructionApi.pending(),
      ReceivableLedgerApi.invoiceNoMissing().catch(() => [])
    ])
    invoicePending.value = (pending ?? []).filter((row) => row.instruction_type === 'issue_invoice').length
    receiptPending.value = (pending ?? []).filter((row) => row.instruction_type === 'check_receipt').length
    missingInvoiceNo.value = (missing ?? []).length
  } catch {
    // 角标拿不到不影响进页面
  }
}
refreshBadges()

const tabs = [
  {
    key: 'receivable-ledger',
    label: '回款台账',
    comp: load('receivableledger'),
    perm: ['channel:receivable-plan:query'],
    badge: () => receiptPending.value
  },
  {
    key: 'invoice',
    label: '开票台账',
    comp: load('invoice'),
    perm: ['channel:invoice:query'],
    badge: () => invoicePending.value
  },
  { key: 'payable', label: '应付台账', comp: load('payable'), perm: ['channel:payable:query'] },
  {
    key: 'contract-archive',
    label: '合同归档',
    comp: load('contractarchive'),
    perm: ['channel:contract:query'],
    badge: () => missingInvoiceNo.value
  }
]
</script>
