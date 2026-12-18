import request from '@/config/axios'

/** 财务指令池（二期 §2.5）：商务发起「通知开票 / 请查到账」，财务在双队列里处理 */
export type InstructionType = 'issue_invoice' | 'check_receipt'

export interface FinanceInstruction {
  id: number
  instruction_type: InstructionType
  opportunity_id: number
  contract_id: number
  receivable_plan_id?: number | null
  requester_user_id: number
  requested_amount: number
  invoice_type?: string | null
  tax_rate?: number | null
  buyer_snapshot_json?: string | null
  requester_note?: string | null
  requester_file_ids?: string | null
  status: 'pending' | 'completed' | 'not_arrived' | 'rejected'
  result_invoice_id?: number | null
  result_receipt_id?: number | null
  reply_note?: string | null
  reply_file_ids?: string | null
  opportunity_name?: string | null
  contract_name?: string | null
  contract_code?: string | null
  /** 核实到账前的上下文（后端只读计算）：合同额/已收/本期名称/本期还差 */
  contract_amount?: number | string | null
  contract_received?: number | string | null
  plan_name?: string | null
  plan_amount?: number | string | null
  plan_outstanding?: number | string | null
  /** E-69：所属渠道名（后端 pending 一并下发，按可见范围） */
  channel_name?: string | null
  channel_party_id?: number | null
  create_time?: string
}

export interface InstructionCreateRequest {
  instructionType: InstructionType
  opportunityId: number
  contractId: number
  receivablePlanId?: number | null
  requestedAmount: number
  invoiceType?: string | null
  taxRate?: number | null
  buyerSnapshotJson?: string | null
  requesterNote?: string | null
  requesterFileIds?: string | null
  /** 幂等键：重试或连点不会生成重复指令 */
  requestKey?: string | null
}

export interface ReceiptConfirmRequest {
  receivedAmount: number
  /** 核销到哪一期；不传按「最早未收清」自动选 */
  planId?: number | null
  receivedDate?: string | null
  payerPartyId?: number | null
  note?: string | null
  /** 四期：勾选「差额记为银行手续费」时必须附的凭证（平账申请必填附件） */
  withBankFee?: boolean
  deductionFileIds?: string | null
}

export interface InvoiceIssuedRequest {
  amount: number
  invoiceNo?: string | null
  issuedDate?: string | null
  invoiceType?: string | null
  replyFileIds?: string | null
  note?: string | null
}

export const INSTRUCTION_TYPE_LABELS: Record<InstructionType, string> = {
  issue_invoice: '通知开票',
  check_receipt: '请查到账'
}

/** 发票识别结果（识票接口；无看图模型时 recognized=false，由人工填写） */
export interface InvoiceRecognition {
  recognized: boolean
  message?: string | null
  invoiceNo?: string | null
  issuedDate?: string | null
  amount?: number | null
  taxRate?: number | null
}

export const FinanceInstructionApi = {
  create: async (data: InstructionCreateRequest): Promise<number> =>
    await request.post({ url: '/channel/finance-instruction/create', data }),
  /** 财务待办队列；不传类型则两类都返回 */
  /** E-85：本周 / 上周处理量（开票数、查账数、平均处理小时数） */
  weeklyThroughput: async (): Promise<{
    weekStart: string
    current: { invoiceCount: number; receiptCount: number; avgHours: number }
    previous: { invoiceCount: number; receiptCount: number; avgHours: number }
  }> => await request.get({ url: '/channel/finance-instruction/weekly-throughput' }),
  pending: async (instructionType?: InstructionType): Promise<FinanceInstruction[]> =>
    await request.get({ url: '/channel/finance-instruction/pending', params: { instructionType } }),
  /** 我发起的指令与回执（商务看） */
  mine: async (): Promise<FinanceInstruction[]> =>
    await request.get({ url: '/channel/finance-instruction/mine' }),
  /** 确认已到账：一步完成到账 + 核销 */
  confirmReceipt: async (id: number, data: ReceiptConfirmRequest): Promise<{ receiptId: number; bankFee: string }> =>
    await request.put({ url: '/channel/finance-instruction/confirm-receipt', params: { id }, data }),
  notArrived: async (id: number, note?: string): Promise<boolean> =>
    await request.put({ url: '/channel/finance-instruction/not-arrived', params: { id, note } }),
  /** 已开出并回传：创建并签发发票 */
  issueInvoice: async (id: number, data: InvoiceIssuedRequest): Promise<number> =>
    await request.put({ url: '/channel/finance-instruction/issue-invoice', params: { id }, data }),
  /** 拖入电子发票 PDF/图片后识票，自动预填票号、日期、金额 */
  recognize: async (fileId: number): Promise<InvoiceRecognition> =>
    await request.post({ url: '/channel/invoice-recognition/recognize', params: { fileId } })
}
