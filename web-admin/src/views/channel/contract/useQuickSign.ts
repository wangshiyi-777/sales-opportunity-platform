import request from '@/config/axios'

/**
 * E-27：合同列表行内「补签日期并转已签」。
 *
 * 只动两格：状态改为 signed、签署日填上；其余字段一律不回传，
 * 避免列表行的旧数据覆盖别处刚改的金额或附件。后端仍按合同状态机校验。
 */
export const ContractQuickSignApi = {
  signNow: async (data: { id: number; lockVersion?: number | null; signedDate: string }): Promise<boolean> =>
    await request.put({ url: '/channel/contract/quick-sign', data })
}
