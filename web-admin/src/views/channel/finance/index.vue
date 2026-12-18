<template>
  <div>
    <!--
      R-02：压在台账头顶的两层大横幅（E-46 待补票号条 + E-25 今日待办看板）已撤。
      待开票 / 待查账条数改由左侧子导航角标承担；待补票号收成「开票台账」导航项旁一小行提示（见 tabs 的 hint）。
      F-37：「合同归档」角标改为归档金额对不上的份数（见 tabs 的 badge），不再复用缺发票号张数。
    -->
    <!-- E-12：财务容器页带左侧子导航 + 待处理角标（待开票 / 待查账 / 归档待核对） -->
    <SideNavPage :tabs="tabs" default-tab="receivable-ledger" />
  </div>
</template>

<script setup lang="ts">
import SideNavPage from '../components/SideNavPage.vue'
import { loadChannelPage as load } from '../components/mergedPage'
import { FinanceInstructionApi } from '@/api/channel/financeinstruction'
import { ReceivableLedgerApi } from '@/api/channel/receivableledger'
import { ContractArchiveApi } from '@/api/channel/contractarchive'
import { checkPermi } from '@/utils/permission'

/**
 * R2-25：待补票号改走回款台账的 invoiceNoMissing 单一数据源。
 * 原来前端自己拉 200 条开票记录后过滤空票号，与后端 invoiceNoMissingCount（只算「原表未记录」占位）口径不一致，
 * 导航旁的小字数量会和回款台账页里看到的待补清单对不上。这里只取后端同一口径的条数。
 */
const missingInvoiceNoCount = ref(0)
const loadMissingInvoiceNos = async () => {
  if (!checkPermi(['channel:receivable-plan:query'])) return
  try {
    const rows = await ReceivableLedgerApi.invoiceNoMissing()
    missingInvoiceNoCount.value = (rows ?? []).length
  } catch {
    missingInvoiceNoCount.value = 0
  }
}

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
/** F-37：「合同归档」角标应该是归档里「金额对不上 / 待核对」的份数，不再绑成缺发票号张数 */
const archiveUnmatched = ref(0)

const refreshBadges = async () => {
  if (!checkPermi(['channel:finance:instruction:handle'])) return
  try {
    const [pending, archives] = await Promise.all([
      FinanceInstructionApi.pending(),
      ContractArchiveApi.list().catch(() => [] as any[])
    ])
    invoicePending.value = (pending ?? []).filter(
      (row) => row.instruction_type === 'issue_invoice'
    ).length
    receiptPending.value = (pending ?? []).filter(
      (row) => row.instruction_type === 'check_receipt'
    ).length
    // 归档核对：识别过金额但不一致的算待核对；识别不出金额（matched 为空）也算要人看一眼
    archiveUnmatched.value = (archives ?? []).filter((row) => row.matched === false).length
  } catch {
    // 角标拿不到不影响进页面
  }
}
refreshBadges()
loadMissingInvoiceNos()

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
    badge: () => invoicePending.value,
    hint: () => (missingInvoiceNoCount.value ? `${missingInvoiceNoCount.value} 张待补票号` : '')
  },
  { key: 'payable', label: '应付台账', comp: load('payable'), perm: ['channel:payable:query'] },
  {
    key: 'contract-archive',
    label: '合同归档',
    comp: load('contractarchive'),
    perm: ['channel:contract:query'],
    badge: () => archiveUnmatched.value,
    hint: () => (archiveUnmatched.value ? `${archiveUnmatched.value} 份金额对不上` : '')
  }
]
</script>

<style scoped lang="scss">
/* R-02：待补票号改成左侧导航旁的小字提示，不再占整页头顶 */
</style>
