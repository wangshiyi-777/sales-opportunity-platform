import { sumAmounts } from '../components/useChannelFormat'
import type { DebtProject, DebtSummary } from '@/api/channel/debt'

/** 只有还款、没有在账项目的渠道行（未分配还款 / 代还渠道）：还欠显示「—」，旁边说明「已还未分配」 */
export const isRepaymentOnly = (row?: DebtSummary) =>
  !!row && Number(row.projectCount ?? 0) === 0 && Number(row.repaidAmount ?? 0) > 0

/** 项目费用：合同费用 + 到账费用 */
export const projectFee = (row: DebtProject) =>
  Number(row.contractFeeAmount ?? 0) + Number(row.receiptFeeAmount ?? 0)

/**
 * 客户已付 vs 我们已收的差距（百分点）：客户付得比我们收得多，说明钱卡在我们这一侧（或渠道截留），
 * 催收时这就是最该先追的那笔。数字小或合同额缺失时不显示。
 */
export const paidGap = (row: DebtProject) => {
  const contract = Number(row.contractAmount ?? 0)
  if (!(contract > 0)) return 0
  const paid = (Number(row.endCustomerPaid ?? 0) / contract) * 100
  const got = (Number(row.receivedAmount ?? 0) / contract) * 100
  const gap = Math.round(paid - got)
  return gap >= 10 ? gap : 0
}

/** 毛利率只在有成本时才有意义：没有成本记录时返回 null，展示层写「未录成本」而不是假装 100% */
export const grossProfit = (row: DebtProject) => {
  if (!(Number(row.actualCost ?? 0) > 0)) return null
  const base =
    Number(row.receivedAmount ?? 0) > 0
      ? Number(row.receivedAmount)
      : Number(row.contractAmount ?? 0)
  return sumAmounts([base, -Number(row.actualCost ?? 0)])
}

export const positiveGap = (row: DebtProject) => {
  const cost = Number(row.costGap ?? 0) > 0 ? Number(row.costGap) : 0
  const collection = Number(row.collectionGap ?? 0) > 0 ? Number(row.collectionGap) : 0
  return cost + collection
}
