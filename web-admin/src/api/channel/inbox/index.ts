import request from '@/config/axios'

/** 随手丢投递后 AI 拆出的候选卡片 */
export interface InboxCard {
  kind: 'follow_up' | 'delivery_item' | 'finance_check' | 'finance_invoice'
  title: string
  content?: string
  amount?: number | null
  checked?: boolean
}

export interface InboxSubmitResult {
  id: number
  matchedOpportunityId?: number | null
  matchedOpportunityName?: string | null
  confidence?: number | null
  cards: InboxCard[]
  degraded: boolean
}

export interface InboxItem {
  id: number
  /** 前端在加载时解析 parsed_payload 后挂上，渲染与勾选都用它 */
  cards?: InboxCard[]
  source_channel: string
  submitter_user_id: number
  raw_text?: string | null
  matched_opportunity_id?: number | null
  opportunity_name?: string | null
  ai_confidence?: number | null
  parsed_payload?: InboxCard[] | string | null
  status: string
  create_time?: string
  /** 处理时间（入库/忽略那一刻；待确认时为空） */
  update_time?: string
}

export const INBOX_KIND_LABELS: Record<InboxCard['kind'], string> = {
  follow_up: '记一笔',
  delivery_item: '交付修改',
  finance_check: '查账',
  finance_invoice: '开票'
}

export const InboxApi = {
  submit: async (data: {
    rawText?: string
    fileIds?: string
    sourceChannel?: string
  }): Promise<InboxSubmitResult> =>
    await request.post({ url: '/channel/inbox/submit', data }),
  list: async (status?: string): Promise<InboxItem[]> =>
    await request.get({ url: '/channel/inbox/list', params: { status } }),
  /** 最近处理过的（只列自己入库/忽略过的），只读留痕 */
  handled: async (limit = 10): Promise<InboxItem[]> =>
    await request.get({ url: '/channel/inbox/handled', params: { limit } }),
  ignore: async (id: number): Promise<boolean> =>
    await request.put({ url: '/channel/inbox/ignore', params: { id } }),
  /** 确认入库：把勾选的卡片写进对应业务表 */
  adopt: async (data: {
    id: number
    opportunityId: number
    cards: InboxCard[]
  }): Promise<number> =>
    await request.put({ url: '/channel/inbox/adopt', data })
}
