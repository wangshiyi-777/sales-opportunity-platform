import request from '@/config/axios'

/** 回款台账一行（一份已签本方合同） */
export interface ReceivableLedger {
  contractId: number
  /** 本方合同编号（code） */
  contractCode?: string | null
  /** 渠道主联系人（有才返回） */
  contactName?: string | null
  contactPhone?: string | null
  opportunityId?: number | null
  opportunityName?: string | null
  channelPartyId?: number | null
  channelName?: string | null
  contractAmount?: number | string | null
  invoiced?: number | string | null
  received?: number | string | null
  uninvoiced?: number | string | null
  invoicedUnreceived?: number | string | null
  overdue?: number | string | null
  /** signed_not_invoiced / invoiced_not_received / overdue / settled */
  stuckWhere?: string | null
  stuckDays?: number | null
  /** invoice / receipt / allocation */
  nextAction?: string | null
  /** 卡住起算日：逾期=最早到期日，开票未收=最早开票日，未开票=签署日 */
  stuckSince?: string | null
  /** 距上次催款（催款日志或跟进）多少天；null 表示从没催过 */
  daysSinceLastTouch?: number | null
  /** 两件事撞在一起时先催哪个：overdue 逾期 / due_soon 快到期 / invoiced_not_received 开票未收 / signed_not_invoiced 签了未开票 */
  primaryAction?: string | null
  /** 先催的那件事从哪天算起 */
  primarySince?: string | null
}

export interface ReceivableLedgerSummary {
  /** 交付中：按验收付款、项目还没验收的应收金额 */
  delivering?: number | string | null
  deliveringProjects?: number | null
  contractAmount?: number | string | null
  received?: number | string | null
  invoicedUnreceived?: number | string | null
  overdue?: number | string | null
  /** 逾期里超过 90 天仍未收的部分 */
  overdueOver90?: number | string | null
  counts?: Record<string, number>
  /** 逾期金额最高的前几个渠道 */
  overdueByChannel?: { channelPartyId?: number | null; channelName?: string | null; overdue?: number | string | null; contractCount?: number | null }[]
}

/** F-25：应收计划真实逾期 vs 没定收款日（如实区分，不改业务口径） */
export interface ReceivableLedgerPlanStats {
  overdueAmount?: number | string | null
  overdueCount?: number | null
  noDueAmount?: number | string | null
  noDueCount?: number | null
  planCount?: number | null
}

export interface ReceivableLedgerUnallocated {
  receiptId: number
  opportunityId?: number | null
  opportunityName?: string | null
  amount?: number | string | null
  unallocated?: number | string | null
  /** 到账时间：后端 LocalDateTime 序列化为 epoch 毫秒（F-24），显示走 formatDateTime */
  receivedTime?: number | string | null
  /** 这个项目还有几期没收清（可核销目标）；0 表示还没排应收计划 */
  openPlanCount?: number | null
}

export interface ReceivableLedgerInvoiceNo {
  invoiceId: number
  opportunityId?: number | null
  opportunityName?: string | null
  amount?: number | string | null
  issuedDate?: string | null
  lockVersion?: number | null
  channelName?: string | null
  contractCode?: string | null
}

/** 合同的应收计划（开票前选择/锁定） */
export interface ReceivableLedgerInvoicePlan {
  id: number
  installmentNo?: number | null
  name?: string | null
  amount?: number | string | null
  dueDate?: string | null
  status?: string | null
}

/** 单行「一键催办」草稿（只读，不落库） */
export interface ReceivableLedgerChase {
  contractId: number
  opportunityId?: number | null
  opportunityName?: string | null
  channelName?: string | null
  contactName?: string | null
  /** 对接人电话，发话术前核对找对人 */
  contactPhone?: string | null
  /** 本方合同编号（code） */
  contractCode?: string | null
  /** 距合同签署天数 */
  signedDays?: number | null
  /** 合同总额 / 已收 / 还差 */
  contractAmount?: number | string | null
  receivedAmount?: number | string | null
  remainingAmount?: number | string | null
  /** overdue 逾期、due_soon 临期、arrears 已开票未收、signed_not_invoiced 签了未开票 */
  kind?: string | null
  amount?: number | string | null
  installments?: string[] | null
  earliestDue?: string | null
  /** 已过期天数为正；未到期为负数 */
  overdueDays?: number | null
  invoiceNos?: string[] | null
  lastPromiseDate?: string | null
  daysSinceLastLog?: number | null
  text?: string | null
}

/** 回款台账 */
export const ReceivableLedgerApi = {
  list: async (params: {
    pageNo: number
    pageSize: number
    focus?: string
    channelPartyId?: number
    keyword?: string
    /** 只看从没催过的单 */
    neverTouched?: boolean
    /** 只看 90 天以上的老逾期（与汇总「其中 90 天以上」同口径） */
    over90?: boolean
  }) => await request.get({ url: '/channel/receivable-ledger/list', params }),
  summary: async (): Promise<ReceivableLedgerSummary> =>
    await request.get({ url: '/channel/receivable-ledger/summary' }),
  planStats: async (): Promise<ReceivableLedgerPlanStats> =>
    await request.get({ url: '/channel/receivable-ledger/plan-stats' }),
  unallocated: async (channelPartyId?: number): Promise<ReceivableLedgerUnallocated[]> =>
    await request.get({
      url: '/channel/receivable-ledger/unallocated',
      params: { channelPartyId }
    }),
  invoiceNoMissing: async (channelPartyId?: number): Promise<ReceivableLedgerInvoiceNo[]> =>
    await request.get({
      url: '/channel/receivable-ledger/invoice-no-missing',
      params: { channelPartyId }
    }),
  // 开票前：该合同生效中的应收计划
  invoicePlans: async (contractId: number): Promise<ReceivableLedgerInvoicePlan[]> =>
    await request.get({
      url: '/channel/receivable-ledger/invoice-plans',
      params: { contractId }
    }),
  // 无计划时按合同额补建一期全款应收计划，返回计划编号
  createFullPlan: async (contractId: number): Promise<number> =>
    await request.post({
      url: '/channel/receivable-ledger/full-plan',
      params: { contractId }
    }),
  // 单行「一键催办」：按真实到期期次与发票号生成催办话术（只读）
  chaseDraft: async (contractId: number): Promise<ReceivableLedgerChase> =>
    await request.get({
      url: '/channel/receivable-ledger/chase-draft',
      params: { contractId }
    })
}
