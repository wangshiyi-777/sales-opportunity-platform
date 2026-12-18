import type { Ref } from 'vue'
import type { Opportunity } from '@/api/channel/opportunity'
import { OpportunityApi } from '@/api/channel/opportunity'

/**
 * 商机列表的行级动作（单条删除 / 批量选择与批量删除）。
 * 从 opportunity/index.vue 机械抽出；selectedIds、message、getList 由父组件传入，保证与模板共用同一份状态。
 */
export const useOpportunityListActions = (deps: {
  message: ReturnType<typeof useMessage>
  getList: () => Promise<void>
  selectedIds: Ref<number[]>
}) => {
  const { message, getList, selectedIds } = deps

  const handleDelete = async (id: number) => {
    try {
      await message.dangerConfirm(
        '删除会连带删掉这条商机下的跟进、需求、方案、报价、合同、项目、里程碑、应收计划、到账、任务等全部记录，不可恢复，操作会记入系统日志。',
        { title: '删除这条商机（含其下全部关联记录）？', action: '连带删除' }
      )
      await OpportunityApi.deleteOpportunity(id, true)
      message.success('删除成功')
      await getList()
    } catch {}
  }

  /** 批量选择 */
  const handleSelectionChange = (rows: Opportunity[]) => {
    selectedIds.value = rows.map((row) => row.id!).filter(Boolean)
  }

  /** 批量删除按钮操作 */
  const handleDeleteBatch = async () => {
    if (!selectedIds.value.length) return
    try {
      await message.dangerConfirm(
        '删除会连带删掉这些商机下的跟进、需求、方案、报价、合同、项目、里程碑、应收计划、到账、任务等全部记录，不可恢复，操作会记入系统日志。',
        {
          title: `删除选中的 ${selectedIds.value.length} 条商机（含其下全部关联记录）？`,
          action: '连带删除'
        }
      )
    } catch {
      return
    }
    try {
      await Promise.all(selectedIds.value.map((id) => OpportunityApi.deleteOpportunity(id, true)))
      message.success('删除成功')
      selectedIds.value = []
      await getList()
    } catch {
      message.error('批量删除失败，请稍后重试')
    }
  }

  return { selectedIds, handleDelete, handleSelectionChange, handleDeleteBatch }
}
