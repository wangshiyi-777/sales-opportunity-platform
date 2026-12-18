import { computed, type Ref } from 'vue'
import type { Opportunity, OpportunityAmountSummary } from '@/api/channel/opportunity'
import { formatWan } from '../components/useChannelFormat'

/**
 * 项目详情金额带（从 project/detail.vue 机械抽出）：F-27 未签 / 缺金额时统一显示「—」、
 * E-41 钱对不齐时一句话说清差在哪一类钱、E-21 金额体检输入。口径零改动。
 */
export const useProjectMoneyStrip = (deps: {
  amounts: Ref<OpportunityAmountSummary | undefined>
  opp: Ref<Opportunity | undefined>
  ownContractSigned: Ref<boolean>
  ownContractAmountKnown: Ref<boolean>
}) => {
  const { amounts, opp, ownContractSigned, ownContractAmountKnown } = deps

  /**
   * E-41：钱对不齐时一句话说清——开票比合同多出来的、已收比开票多出来的、逾期占比过高，
   * 直接在金额带下面点明「差在哪一类钱」，比让人自己拿计算器比三列数字可信。
   */
  const moneyBalance = computed(() => {
    const contract = Number(amounts.value?.ownContractAmount ?? 0)
    const invoiced = Number(amounts.value?.invoicedAmount ?? 0)
    const received = Number(amounts.value?.receivedAmount ?? 0)
    const overdue = Number(amounts.value?.overdueAmount ?? 0)
    if (contract <= 0) return null
    if (invoiced > contract + 0.01) {
      return {
        tone: 'warn',
        label: '开票超合同',
        text: `已开票比合同多 ${formatWan(invoiced - contract)}：要么红冲，要么补合同金额`
      }
    }
    if (received > invoiced + 0.01) {
      return {
        tone: 'info',
        label: '先收后票',
        text: `已收比已开票多 ${formatWan(received - invoiced)}：有到账还没开发票，报税前记得补票`
      }
    }
    if (overdue > 0 && overdue / contract > 0.3) {
      return {
        tone: 'danger',
        label: '逾期偏重',
        text: `逾期 ${formatWan(overdue)}，占合同 ${Math.round((overdue / contract) * 100)}%：优先级提上来`
      }
    }
    return null
  })

  /**
   * 体检输入：只用详情页已经拉到的金额与商机字段，不另打接口。
   * 没有合同查看能力的人 ownContractAmount 等字段本来就不会给，胶囊自动不出现。
   */
  const anomalyInput = computed(() => ({
    ownContractAmount:
      amounts.value?.ownContractAmount == null ? null : Number(amounts.value.ownContractAmount),
    receivedAmount:
      amounts.value?.receivedAmount == null ? null : Number(amounts.value.receivedAmount),
    unpaidAmount: amounts.value?.unpaidAmount == null ? null : Number(amounts.value.unpaidAmount),
    overdueAmount:
      amounts.value?.overdueAmount == null ? null : Number(amounts.value.overdueAmount),
    unplannedAmount:
      amounts.value?.unplannedAmount == null ? null : Number(amounts.value.unplannedAmount),
    invoicedUnreceivedAmount:
      amounts.value?.invoicedUnreceivedAmount == null
        ? null
        : Number(amounts.value.invoicedUnreceivedAmount),
    invoicedAmount:
      amounts.value?.invoicedAmount == null ? null : Number(amounts.value.invoicedAmount),
    agreedPrice: opp.value?.agreedPrice == null ? null : Number(opp.value.agreedPrice),
    costPrice: opp.value?.costPrice == null ? null : Number(opp.value.costPrice),
    hasSignedContract: Number(amounts.value?.ownContractAmount ?? 0) > 0
  }))

  void ownContractSigned
  void ownContractAmountKnown

  return { moneyBalance, anomalyInput }
}
