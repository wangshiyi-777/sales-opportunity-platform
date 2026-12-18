import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Contract } from '@/api/channel/contract'
import { ContractQuickSignApi } from './useQuickSign'

/**
 * E-27：已签 / 待签署的本方合同，行内补签署日并转已签。
 * 状态与动作从 contract/index.vue 机械抽出，硬校验仍走后端状态机（缺附件 / 缺主体会弹原因）。
 */
export const useContractQuickSign = (reload: () => Promise<void> | void) => {
  const quickSignVisible = ref(false)
  const quickSignSaving = ref(false)
  const quickSignTarget = ref<Contract>()
  const quickSignDate = ref<string>()

  const openQuickSign = (row: Contract) => {
    quickSignTarget.value = row
    const today = new Date()
    quickSignDate.value = `${today.getFullYear()}-${String(today.getMonth() + 1).padStart(2, '0')}-${String(today.getDate()).padStart(2, '0')}`
    quickSignVisible.value = true
  }

  const submitQuickSign = async () => {
    if (!quickSignTarget.value?.id || !quickSignDate.value) return
    quickSignSaving.value = true
    try {
      await ContractQuickSignApi.signNow({
        id: quickSignTarget.value.id,
        lockVersion: quickSignTarget.value.lockVersion ?? 0,
        signedDate: quickSignDate.value
      })
      ElMessage.success('已转为已签')
      quickSignVisible.value = false
      await reload()
    } catch {
      // 缺附件 / 缺主体时请求层会弹后端原因，这里不再覆盖
    } finally {
      quickSignSaving.value = false
    }
  }

  return {
    quickSignVisible,
    quickSignSaving,
    quickSignTarget,
    quickSignDate,
    openQuickSign,
    submitQuickSign
  }
}
