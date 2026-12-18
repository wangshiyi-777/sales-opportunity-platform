import request from '@/config/axios'

/** 随手丢投递后 AI 拆出的候选卡片 */
export interface InboxCard {
  kind:
    | 'follow_up'
    | 'delivery_item'
    | 'finance_check'
    | 'finance_invoice'
    | 'new_opportunity'
    | 'debt_promise'
  title: string
  content?: string
  amount?: number | null
  /** 约定还款日（debt_promise 用，yyyy-MM-dd） */
  dueDate?: string | null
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
  /** 行级财务许可位：后端按「本人与本单关系」算出，false 时财务 / 承诺类卡片金额已脱敏 */
  canAdoptFinance?: boolean
  create_time?: string
  /** 处理时间（入库/忽略那一刻；待确认时为空） */
  update_time?: string
}

export const INBOX_KIND_LABELS: Record<InboxCard['kind'], string> = {
  follow_up: '记一笔',
  delivery_item: '交付修改',
  finance_check: '查账',
  finance_invoice: '开票',
  new_opportunity: '建成新项目',
  debt_promise: '记还款承诺'
}

/** 手机快捷指令令牌现状（令牌本身永不明文回传，只给脱敏 hint） */
export interface InboxTokenView {
  exists: boolean
  enabled: boolean
  /** 脱敏提示，如 ch_in_••••••4f2a */
  hint?: string
  lastUsedTime?: string
  useCount: number
  lockVersion: number
}

/** 生成 / 重置当次才回传的明文令牌与引导信息，关掉浮层即作废 */
export interface InboxTokenIssued {
  token: string
  hint: string
  endpointUrl: string
  curlSample: string
  shortcutSteps: string[]
  lockVersion: number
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

/** 手机快捷指令投递令牌（每人一份，明文只在生成当次回传） */
export const InboxTokenApi = {
  /** 我的令牌现状（不存在时 exists=false） */
  mine: async (): Promise<InboxTokenView> =>
    await request.get({ url: '/channel/inbox/token/mine' }),
  /** 生成 / 重置：旧令牌立即失效，明文只在本次响应里出现 */
  reset: async (data: { lockVersion?: number }): Promise<InboxTokenIssued> =>
    await request.post({ url: '/channel/inbox/token/reset', data }),
  /** 停用：保留记录但拒绝投递 */
  disable: async (data: { lockVersion: number }): Promise<boolean> =>
    await request.put({ url: '/channel/inbox/token/disable', data })
}
