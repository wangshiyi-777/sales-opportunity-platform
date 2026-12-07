import { ReceivablePlanApi } from '@/api/channel/receivableplan'
import type { InstallmentRow } from './useInstallmentTemplate'

/**
 * 录合同时「同步生成回款分期」的落库入口。
 *
 * 为什么单独做一个后端接口，而不是前端循环调 createReceivablePlan：
 * 逐条调接口时中途失败会留下一半分期（账本里最难对的那种半成品），
 * 而且每期都会记一条「创建应收计划」事件，一股脑冒出三条。
 */
export type InstallmentDraft = Pick<
  InstallmentRow,
  'installmentNo' | 'name' | 'amount' | 'triggerType' | 'triggerDescription'
>

/**
 * 新建合同成功后再排分期：合同要先拿到编号。失败不回滚合同——合同是主单据，
 * 分期没排上可以稍后在应收计划里补，不能让用户以为合同没建成。
 */
export const ContractApplyApi = {
  createWithInstallments: async (
    create: () => Promise<unknown>,
    pickContractId: (result: unknown) => number | undefined,
    rows: InstallmentDraft[]
  ) => {
    const result = await create()
    const contractId = pickContractId(result)
    if (!contractId || !rows.length) {
      return { contractId, installments: 0, error: null as string | null }
    }
    try {
      const count = await ReceivablePlanApi.applyTemplate({ contractId, rows })
      return { contractId, installments: count, error: null as string | null }
    } catch {
      return { contractId, installments: 0, error: '合同已保存，但分期没排上（可能在别处已经排过应收计划）' }
    }
  }
}
