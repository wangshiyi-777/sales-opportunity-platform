import { ref, watch } from 'vue'
import { ReceivablePlanApi, type ReceivablePlan } from '@/api/channel/receivableplan'

/**
 * 财务确认到账前，先把这一单还没收清的期次拉下来，供「核销到哪一期」的选择与自动配对用。
 *
 * 数据源是应收计划分页（与「收」面板同一份），按合同查，不另开接口。
 */
export const useContractPlans = () => {
  const plans = ref<ReceivablePlan[]>([])
  const loading = ref(false)
  let seq = 0

  const load = async (contractId?: number | null) => {
    plans.value = []
    if (!contractId) return
    const current = ++seq
    loading.value = true
    try {
      const page = await ReceivablePlanApi.getReceivablePlanPage({ pageNo: 1, pageSize: 100, contractId })
      if (current === seq) {
        plans.value = (page?.list ?? []).filter((row) => row.status === 'active')
      }
    } catch {
      if (current === seq) plans.value = []
    } finally {
      if (current === seq) loading.value = false
    }
  }

  return { plans, loading, load }
}

/** v-model 里的期次编号：父组件传 contractId，子组件负责在合同切换时重拉 */
export const useMatcherPlans = (contractIdGetter: () => number | null | undefined) => {
  const { plans, loading, load } = useContractPlans()
  watch(contractIdGetter, (id) => load(id), { immediate: true })
  return { plans, loading, reload: () => load(contractIdGetter()) }
}
