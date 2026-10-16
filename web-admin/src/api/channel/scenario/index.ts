import request from '@/config/axios'

/** 情景推演：单个项目输入 */
export interface ScenarioProjectInput {
  channelPartyId?: number | null
  costPrice?: number | string | null
  agreedPrice?: number | string | null
  expectedContractAmount?: number | string | null
  /** 编辑已有项目时传入，排除该项目现有欠款 */
  opportunityId?: number | null
}

/** 情景推演：单个项目结果 */
export interface ScenarioProjectResult {
  opportunityId?: number | null
  channelPartyId?: number | null
  channelName?: string | null
  costGap?: number | null
  collectionGap?: number | null
  projectGap?: number
  currentChannelDebt?: number
  afterChannelDebt?: number
}

/** 情景推演：分渠道欠款 */
export interface ScenarioChannelDebt {
  channelPartyId?: number | null
  channelName?: string | null
  currentDebt?: number
  newGap?: number
  afterDebt?: number
}

export interface ScenarioSimulate {
  projects: ScenarioProjectResult[]
  channels: ScenarioChannelDebt[]
  totalCurrentDebt: number
  totalNewGap: number
  totalAfterDebt: number
}

export const ScenarioApi = {
  simulate: async (projects: ScenarioProjectInput[]): Promise<ScenarioSimulate> =>
    await request.post({ url: `/channel/scenario/simulate`, data: { projects } })
}
