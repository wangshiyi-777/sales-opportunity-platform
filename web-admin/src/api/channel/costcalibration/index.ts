import request from '@/config/axios'

/** 成本价校准单项 */
export interface CostCalibrationItem {
  opportunityId: number
  opportunityName?: string | null
  quotedCost?: number | null
  quotedCostSource?: 'opportunity' | 'quote' | null
  actualCost?: number | null
  deviation?: number | null
  deviationRate?: number | null
}

/** 成本价校准结果 */
export interface CostCalibration {
  channelPartyId?: number | null
  channelName?: string | null
  sampleCount: number
  totalQuoted: number
  totalActual: number
  avgDeviationRate?: number | null
  items: CostCalibrationItem[]
}

export const CostCalibrationApi = {
  get: async (channelPartyId: number): Promise<CostCalibration> =>
    await request.get({ url: `/channel/cost-calibration`, params: { channelPartyId } })
}
