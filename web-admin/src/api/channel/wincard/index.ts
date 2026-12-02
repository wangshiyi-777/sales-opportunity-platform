import request from '@/config/axios'

/** 商机「拿单作战卡」：把握度 / 卡点 / 决策人 / 竞品（售前情报，财务、PM、研发不可见） */
export interface WinCard {
  winProbability?: number | null
  blockerTags?: string[] | null
  decisionMaker?: string | null
  competitorInfo?: string | null
  lostReasonCode?: string | null
  /** 红灯（后端统一口径：把握度≥50% 且 7 天未跟进，或近 7 天把握度下调） */
  redFlag?: boolean
}

export interface WinCardSaveRequest extends WinCard {
  opportunityId: number
}

/** 把握度四档（赢单 100 / 丢单 0 由阶段机写入） */
export const WIN_PROBABILITY_OPTIONS = [
  { value: 20, label: '20% 初步接触' },
  { value: 50, label: '50% 方案比拼' },
  { value: 80, label: '80% 口头敲定' },
  { value: 95, label: '95% 走签章流程' }
]

export const WinCardApi = {
  get: async (id: number): Promise<WinCard> =>
    await request.get({ url: '/channel/opportunity/win-card', params: { id } }),
  save: async (data: WinCardSaveRequest): Promise<boolean> =>
    await request.put({ url: '/channel/opportunity/win-card', data })
}
