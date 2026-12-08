<template>
  <div>
    <!--
      E-46：开票台账里「已开票但没填票号」的发票常驻一行快捷条。
      票号是跟客户和税务对账的唯一凭据，漏填会让后续核销对不上；
      点「逐张补票号」直接跳到开票台账，那里可以就地补（见 InvoiceNoQuickFix）。
    -->
    <div v-if="missingInvoiceNos.length" class="fin-invoice-no">
      <span class="fin-invoice-no__dot"></span>
      <span class="fin-invoice-no__text">
        <b>{{ missingInvoiceNos.length }}</b> 张票已开未填票号
        <span class="fin-invoice-no__hint">票号是跟客户和税务对账的唯一凭据，补上才能核销对平</span>
      </span>
      <el-button size="small" @click="openInvoiceNoFix">逐张补票号</el-button>
    </div>

    <!-- E-25：先看今天要处理什么，再进台账 -->
    <FinanceQueueBoard @open="onQueueOpen" @peek="onQueuePeek" />
    <!-- E-12：财务容器页带左侧子导航 + 待处理角标（待开票 / 待查账 / 待补票号） -->
    <SideNavPage ref="navRef" :tabs="tabs" default-tab="receivable-ledger" />

    <!-- E-58：指令详情（点看板卡内某条） -->
    <FinanceInstructionPeek ref="peekRef" @go="onQueueOpen" />
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import SideNavPage from '../components/SideNavPage.vue'
import { loadChannelPage as load } from '../components/mergedPage'
import { FinanceInstructionApi } from '@/api/channel/financeinstruction'
import { ReceivableLedgerApi } from '@/api/channel/receivableledger'
import { InvoiceApi } from '@/api/channel/invoice'
import { checkPermi } from '@/utils/permission'
import FinanceQueueBoard from './FinanceQueueBoard.vue'
import FinanceInstructionPeek from './FinanceInstructionPeek.vue'
import type { FinanceInstruction } from '@/api/channel/financeinstruction'

const navRef = ref()
const peekRef = ref()
const queueRows = ref<FinanceInstruction[]>([])
/** E-58：点卡内某条 → 打开详情（数据用看板同一次 pending，不再请求） */
const onQueuePeek = async (_key: 'invoice' | 'receivable-ledger', id: number) => {
  const row = queueRows.value.find((item) => item.id === id) ?? (await findInstruction(id))
  if (row) peekRef.value?.open?.(row)
}
const findInstruction = async (id: number): Promise<FinanceInstruction | undefined> => {
  try {
    const list = await FinanceInstructionApi.pending()
    queueRows.value = list ?? []
    return queueRows.value.find((item) => item.id === id)
  } catch {
    return undefined
  }
}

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
/** 点「逐张补票号」：切到开票台账（那里顶部有一行可展开的补票号清单） */
const openInvoiceNoFix = () => navRef.value?.select?.('invoice')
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

<style scoped lang="scss">
/* E-46：待补票号提示条 */
.fin-invoice-no {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
  padding: 8px 12px;
  font-size: 13px;
  border: 1px solid var(--el-color-warning-light-5);
  border-radius: 8px;
  background: var(--el-color-warning-light-9);
}

.fin-invoice-no__dot {
  flex: none;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--el-color-warning);
}

.fin-invoice-no__text {
  flex: 1;
  min-width: 0;
  color: var(--el-color-warning-dark-2);

  b {
    font-variant-numeric: tabular-nums;
  }
}

.fin-invoice-no__hint {
  margin-left: 6px;
  color: var(--el-text-color-secondary);
}
</style>
