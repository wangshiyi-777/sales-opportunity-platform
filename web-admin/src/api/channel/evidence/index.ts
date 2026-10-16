import request from '@/config/axios'

/** 价格凭证：约定价等是怎么谈定的 */
export interface PriceEvidence {
  id: number
  opportunityId: number
  opportunityName?: string
  /** cost 成本价、agreed 约定价、contract 合同价 */
  priceType: 'cost' | 'agreed' | 'contract'
  amount: number
  /** document 文件、email 邮件、chat 聊天、minutes 会议纪要、verbal 口头 */
  evidenceType: 'document' | 'email' | 'chat' | 'minutes' | 'verbal'
  occurredDate: string
  counterpart?: string | null
  content?: string | null
  /** infra_file 编号 JSON 数组 */
  fileIds?: string | null
  contentHash: string
  remark?: string | null
  creator?: string
  createTime?: number
  /** 与商机当前价格不一致 */
  mismatch?: boolean
  /** 最近一次存证时间，未存证为空 */
  stampedTime?: string | null
}

export const EVIDENCE_TYPES = [
  { value: 'chat', label: '聊天' },
  { value: 'email', label: '邮件' },
  { value: 'document', label: '文件' },
  { value: 'minutes', label: '会议纪要' },
  { value: 'verbal', label: '口头' }
] as const

export const PRICE_TYPES = [
  { value: 'agreed', label: '约定价' },
  { value: 'cost', label: '成本价' },
  { value: 'contract', label: '合同价' }
] as const

export const evidenceLabel = (value?: string | null) =>
  EVIDENCE_TYPES.find((item) => item.value === value)?.label ?? ''

export const priceLabel = (value?: string | null) =>
  PRICE_TYPES.find((item) => item.value === value)?.label ?? ''

export const EvidenceApi = {
  list: async (opportunityId: number): Promise<PriceEvidence[]> =>
    await request.get({ url: `/channel/evidence/list`, params: { opportunityId } }),
  create: async (data: {
    opportunityId: number
    priceType: string
    amount: number
    evidenceType: string
    occurredDate?: string
    counterpart?: string
    content?: string
    fileIds?: string
    remark?: string
    updatePrice?: boolean
    requestKey?: string
  }) => await request.post({ url: `/channel/evidence/create`, data }),
  delete: async (id: number) => await request.delete({ url: `/channel/evidence/delete?id=` + id })
}
