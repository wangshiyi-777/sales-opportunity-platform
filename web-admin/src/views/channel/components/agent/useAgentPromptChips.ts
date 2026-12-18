/** 空对话示例、底部快捷词、一句话记账句式：全部按当前登录人的能力并集生成 */
import { useChannelPerm } from '../useChannelPerm'

type CurrentOpportunity = { value: { id: number; name?: string } | null }

export const useAgentPromptChips = (current: CurrentOpportunity) => {
  const agentPerm = useChannelPerm()

  /**
   * 三期 §3.4：快捷示例按能力生成。
   * 之前写死了「电信欠我们多少 / 约定价」这类老板词，非总控角色会看到自己无权问的内容。
   */
  const examples = computed(() => {
    const list: string[] = []
    if (agentPerm.capSecret.value) {
      list.push('电信一共欠我们多少？开发成本差额和实际收款差额分别多少？')
      list.push('哪些项目电信签了，还没跟我们签合同？')
    }
    if (agentPerm.capPresales.value) {
      list.push('我有哪些超过 14 天没推进的商机？')
    }
    if (agentPerm.capContractView.value) {
      list.push('哪些签了合同还没收完款？')
      list.push('所有合同总额多少，已收多少，未收多少？')
    }
    if (agentPerm.capDeliveryExec.value) {
      list.push('我名下还有哪些没做完的交付事项？')
    }
    if (agentPerm.capFinanceOps.value) {
      list.push('今天有哪些待处理的开票和查账指令？')
    }
    return list
  })

  const chips = computed(() => {
    const list: string[] = []
    if (current.value) {
      if (agentPerm.capPresales.value) list.push('记跟进：')
      list.push('这个项目现在什么情况？')
      // 底价 / 约定价只有总控能问
      if (agentPerm.capSecret.value) list.push('这个项目成本价、约定价：')
      if (agentPerm.capContractView.value) list.push('这个项目开了多少票、收了多少款？')
      if (agentPerm.capDeliveryExec.value) list.push('我这个项目还有哪些没做完的事项？')
      return list
    }
    // 全局快捷问题
    if (agentPerm.capSecret.value) {
      list.push('电信欠我们多少', '电信签了我们没签', '签了没收完款', '合同总额已收未收')
    }
    if (agentPerm.capPresales.value) {
      list.push('我有哪些超过 14 天没推进的商机？', '哪些签了合同还没回完款？')
    }
    if (agentPerm.capDeliveryManage.value || agentPerm.capDeliveryExec.value) {
      list.push('查我负责项目的超期里程碑')
    }
    if (agentPerm.capFinanceOps.value) {
      list.push('今天有哪些待处理的开票和查账指令？', '列出本月已开票未回款项目')
    }
    return list
  })

  /** 一句话记账的快捷句式：同样是能力并集，不写死老板词 */
  const quickPhrases = computed(() => {
    const list: { label: string; text: string }[] = []
    if (agentPerm.capSecret.value) {
      list.push({ label: '还款', text: '登记电信还款：' })
      list.push({ label: '承诺', text: '记录还款承诺：' })
      list.push({ label: '成本', text: '登记实际成本：' })
    }
    if (agentPerm.capPresales.value || agentPerm.capDeliveryExec.value) {
      list.push({ label: '跟进', text: '记跟进：' })
    }
    if (agentPerm.capFinanceOps.value) {
      list.push({ label: '回款', text: '登记回款：' })
    }
    if (agentPerm.capDeliveryExec.value) {
      list.push({ label: '现场反馈', text: '记客户现场反馈：' })
    }
    return list
  })

  return { examples, chips, quickPhrases }
}
