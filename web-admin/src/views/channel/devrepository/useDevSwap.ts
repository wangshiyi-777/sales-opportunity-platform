import { computed, ref } from 'vue'
import { DevRepositoryApi, type DevRepository } from '@/api/channel/devrepository'

/**
 * 「批量确认预览」与「换一个 / 手动挂」两段浮层逻辑（从 devrepository/index.vue 机械抽出）。
 *
 * - 批量确认：先出预览（可改目标 / 取消勾选），确认后才一次提交；
 * - 换一个：搜索项目 / 商机候选，选中后交给 attach 确认弹窗。
 * 抽屉与确认弹窗由外部持有，这里只通过回调把结果抛出去。
 */
export const useDevSwap = (deps: {
  selectedIds: { value: number[] }
  onAttached: (
    row: DevRepository,
    payload: { type?: string; id?: number; name: string; desc?: string }
  ) => void
  onBatchSubmitted: () => Promise<void>
}) => {
  const message = useMessage()

  /** 换一个 / 手动挂 */
  const swapVisible = ref(false)
  const swapKeyword = ref('')
  const swapCandidates = ref<any[]>([])
  const swapRepository = ref<DevRepository>()
  const openSwap = async (row: DevRepository) => {
    swapRepository.value = row
    swapKeyword.value = ''
    swapVisible.value = true
    await searchCandidates()
  }
  const searchCandidates = async () => {
    swapCandidates.value = (await DevRepositoryApi.candidateSearch(swapKeyword.value)) ?? []
  }
  const confirmSwap = (item: any) => {
    swapVisible.value = false
    if (!swapRepository.value) return
    deps.onAttached(swapRepository.value, {
      type: item.candidateType,
      id: item.candidateId,
      name: item.candidateName ?? '',
      desc: item.customer ? `客户 ${item.customer}` : undefined
    })
  }

  /** 批量确认：先出预览，确认后才提交 */
  const previewRows = ref<any[]>([])
  const previewVisible = ref(false)
  const includedCount = computed(
    () => previewRows.value.filter((row) => !row.skip && row.included !== false).length
  )
  const confirmTopBatch = async () => {
    previewRows.value = (
      (await DevRepositoryApi.confirmBatchPreview(deps.selectedIds.value)) ?? []
    ).map((row) => ({
      ...row,
      included: !row.skip,
      picked: row.skip ? undefined : `${row.candidateType}#${row.candidateId}`
    }))
    previewVisible.value = true
  }
  const onPickChange = (row: any) => {
    const [candidateType, candidateId] = String(row.picked).split('#')
    row.candidateType = candidateType
    row.candidateId = Number(candidateId)
  }
  const submitBatch = async () => {
    const rows = previewRows.value.filter((row) => !row.skip && row.included !== false)
    previewVisible.value = false
    if (!rows.length) {
      message.warning('没有可确认的仓库')
      return
    }
    // 一次提交：后端写一条汇总日志，前端一次请求
    const result = await DevRepositoryApi.batchConfirm(
      rows.map((row) => ({
        repositoryId: row.repositoryId,
        candidateType: row.candidateType,
        candidateId: row.candidateId
      }))
    )
    if (result.failed?.length) {
      message.warning(
        `已确认 ${result.success} 个，失败 ${result.failed.length} 个：${result.failed.join('；')}`
      )
    } else {
      message.success(`已确认 ${result.success} 个仓库的匹配`)
    }
    deps.selectedIds.value = []
    await deps.onBatchSubmitted()
  }

  return {
    swapVisible,
    swapKeyword,
    swapCandidates,
    openSwap,
    searchCandidates,
    confirmSwap,
    previewRows,
    previewVisible,
    includedCount,
    confirmTopBatch,
    onPickChange,
    submitBatch
  }
}
