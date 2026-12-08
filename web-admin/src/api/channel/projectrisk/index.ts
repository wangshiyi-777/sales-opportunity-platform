import request from '@/config/axios'

/** 项目风险评分 */
export interface ProjectRisk {
  opportunityId: number
  opportunityName: string
  stage: string
  channelPartyId?: number | null
  channelName?: string | null
  score: number
  /** E-84：人工登记的概率 / 影响（1~5），为空表示按自动分 */
  riskProbability?: number | null
  riskImpact?: number | null
  level: 'high' | 'medium' | 'low'
  reason?: string
  staleDays?: number
  owed?: number | null
  promiseFulfillRate?: number | null
  avgPriceCut?: number | null
  avgCollectionDays?: number | null
}

export const PROJECT_RISK_LEVELS: {
  value: ProjectRisk['level']
  label: string
  type: 'danger' | 'warning' | 'info'
}[] = [
  { value: 'high', label: '高', type: 'danger' },
  { value: 'medium', label: '中', type: 'warning' },
  { value: 'low', label: '低', type: 'info' }
]

export const projectRiskLevel = (level?: string) =>
  PROJECT_RISK_LEVELS.find((item) => item.value === level) ?? {
    value: 'low',
    label: level ?? '-',
    type: 'info' as const
  }

export const ProjectRiskApi = {
  /** E-84：风险登记人工打分（0 或空 = 清掉，回到自动分） */
  score: async (opportunityId: number, probability?: number | null, impact?: number | null): Promise<boolean> =>
    await request.post({
      url: '/channel/project-risk/score',
      params: { opportunityId, probability, impact }
    }),

  list: async (topN?: number): Promise<ProjectRisk[]> =>
    await request.get({ url: `/channel/project-risk/list`, params: { topN } }),
  /** 单个项目的风险分；已丢单或豁免的项目返回空 */
  get: async (opportunityId: number): Promise<ProjectRisk | null> =>
    await request.get({ url: `/channel/project-risk/get`, params: { opportunityId } })
}
