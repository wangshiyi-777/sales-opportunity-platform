<template>
  <div>
    <!--
      R-02：压在台账头顶的两层大横幅（E-46 待补票号条 + E-25 今日待办看板）已撤。
      待开票 / 待查账条数改由左侧子导航角标承担；待补票号收成导航项旁一小行提示（见 tabs 的 hint）。
    -->
    <!-- E-12：财务容器页带左侧子导航 + 待处理角标（待开票 / 待查账 / 待补票号） -->
    <SideNavPage :tabs="tabs" default-tab="receivable-ledger" />

  </div>
</template>

<script setup lang="ts">
import SideNavPage from '../components/SideNavPage.vue'
import { loadChannelPage as load } from '../components/mergedPage'
import { FinanceInstructionApi } from '@/api/channel/financeinstruction'
import { ReceivableLedgerApi } from '@/api/channel/receivableledger'
import { InvoiceApi } from '@/api/channel/invoice'
import { checkPermi } from '@/utils/permission'

/** E-46：开票台账里已开票但票号空着的发票（与台账自身同一次 pending 数据） */
const missingInvoiceNos = ref<{ id: number; code?: string | null }[]>([])
const loadMissingInvoiceNos = async () => {
  if (!checkPermi(['channel:invoice:query'])) return
  try {
    const page = await InvoiceApi.getInvoicePage({ pageNo: 1, pageSize: 200, status: 'issued' })
    missingInvoiceNos.value = (page?.list ?? []).filter((row) => !String(row.invoiceNo ?? '').trim())
  } catch {
    missingInvoiceNos.value = []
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
    hint: () =>
      missingInvoiceNos.value.length ? `${missingInvoiceNos.value.length} 张未填票号` : ''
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

<style scoped lang="scss">
/* R-02：待补票号改成左侧导航旁的小字提示，不再占整页头顶 */
</style>
