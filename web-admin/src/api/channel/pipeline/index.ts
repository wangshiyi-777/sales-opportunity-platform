import request from '@/config/axios'

/** 业务链路查询类型 */
export type PipelineType =
  | 'unsigned_contract'
  | 'signed_not_invoiced'
  | 'invoiced_not_received'
  | 'overdue_receivable'
  | 'stale_opportunity'
  | 'pending_sign'
  | 'unplanned_receivable'

export interface PipelineQuery {
  type: PipelineType
  mine?: boolean
  ownerUserId?: number
  keyword?: string
  channelPartyId?: number
  days?: number
  limit?: number
}

export interface PipelineResult {
  type: PipelineType
  title: string
  definition: string
  count: number
  totalAmount: number
  amountLabel: string
  rows: Record<string, any>[]
  /** 字段 key -> 中文表头，按顺序展示 */
  columns: Record<string, string>
}

export const PIPELINE_TYPES: { value: PipelineType; label: string }[] = [
  { value: 'unsigned_contract', label: '未签合同' },
  { value: 'pending_sign', label: '待签合同' },
  { value: 'signed_not_invoiced', label: '签了未开票' },
  { value: 'invoiced_not_received', label: '开票未收款' },
  { value: 'overdue_receivable', label: '逾期回款' },
  { value: 'unplanned_receivable', label: '未排应收' },
  { value: 'stale_opportunity', label: '停滞商机' }
]

export const PipelineApi = {
  query: async (params: PipelineQuery): Promise<PipelineResult> => {
    return await request.get({ url: `/channel/pipeline/query`, params })
  }
}
