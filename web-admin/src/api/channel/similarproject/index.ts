import request from '@/config/axios'

/** 相似项目参考 */
export interface SimilarProject {
  opportunityId: number
  name: string
  stage: string
  channelPartyId?: number | null
  channelName?: string | null
  contractAmount?: number | null
  costPrice?: number | null
  agreedPrice?: number | null
  closedTime?: string | null
  sameChannel?: boolean
  matchedTokens?: number
  matchReason?: string
}

export const SimilarProjectApi = {
  list: async (opportunityId: number): Promise<SimilarProject[]> =>
    await request.get({ url: `/channel/similar-projects`, params: { opportunityId } })
}
