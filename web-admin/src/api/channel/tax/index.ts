import request from '@/config/axios'

/** 税率口径配置 */
export interface TaxConfig {
  /** 增值税率（百分数），例如 6 表示 6% */
  taxRate: number
  remark?: string | null
}

/** 含税/不含税换算结果 */
export interface TaxConvertResult {
  /** incl 输入含税价、excl 输入不含税价 */
  mode: 'incl' | 'excl'
  taxRate: number
  amount: number
  exclusiveAmount: number
  inclusiveAmount: number
  taxAmount: number
}

export const TaxApi = {
  getConfig: async (): Promise<TaxConfig> => await request.get({ url: '/channel/tax/config' }),
  updateConfig: async (data: TaxConfig) => await request.put({ url: '/channel/tax/config', data }),
  convert: async (amount: number, mode: 'incl' | 'excl'): Promise<TaxConvertResult> =>
    await request.get({ url: '/channel/tax/convert', params: { amount, mode } })
}
