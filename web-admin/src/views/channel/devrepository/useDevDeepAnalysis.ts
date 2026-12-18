import { computed, ref } from 'vue'
import { DevRepositoryApi, type DevRepository } from '@/api/channel/devrepository'
import type { DevStatusBar } from '@/api/channel/devrunlog'

/**
 * 代码仓库的 AI 分析队列（从 devrepository/index.vue 机械抽出，口径与提示文案保持一致）：
 * 单条分析、批量速览、全量深度分析（先给预估再确认）、暂停 / 继续 / 取消、进度刷新。
 * 列表、状态条与刷新函数由外部传入。
 */
export const useDevDeepAnalysis = (deps: {
  message: ReturnType<typeof useMessage>
  canWrite: { value: boolean }
  statusBar: { value?: DevStatusBar }
  refresh: () => Promise<void>
  refreshProgress: () => Promise<void>
}) => {
  const { message, canWrite, statusBar, refresh, refreshProgress } = deps
  const analyzingAll = ref(false)
  const analyzeProgress = ref<Record<string, number>>()
  const deepAllRunning = ref(false)
  const deepProgress = ref<Record<string, number>>()
  /** 深度分析队列里还有任务（排队 / 进行中）时，顶部状态条才出现 */
  const deepTaskActive = computed(
    () =>
      Number(deepProgress.value?.queued ?? 0) > 0 || Number(deepProgress.value?.running ?? 0) > 0
  )

  /** 分析：入队后立即轮询状态 */
  const analyze = async (row: DevRepository) => {
    if (!canWrite.value) return
    await DevRepositoryApi.analyze(row.id)
    message.success('已加入分析队列')
    await refresh()
  }

  /** 批量分析（速览）：所有未分析/分析失败的仓库一次性入队 */
  const analyzeAll = async () => {
    analyzingAll.value = true
    try {
      const queued = await DevRepositoryApi.analyzeAll()
      message.success(`已入队 ${queued} 个仓库，后台正在跑`)
      await refreshProgress()
    } finally {
      analyzingAll.value = false
    }
  }

  const deepAnalyzeAll = async () => {
    deepAllRunning.value = true
    try {
      // 先给预估，确认后再排（评审 P3：别一上来就烧钱）
      const pending = (statusBar.value as any)?.deepPending ?? null
      if (pending) {
        await message.confirm(
          `将把 ${pending} 个还没深度分析的仓库排进队列。\n单仓库上限 ${
            (await DevRepositoryApi.deepEstimate(1)
              .then((e) => e.tokenLimit)
              .catch(() => 300000)) / 10000
          } 万 token，并发 ${await DevRepositoryApi.deepBackfillProgress()
            .then((p: any) => p.concurrency)
            .catch(() => 2)}。\n确认开始？`
        )
      }
      const result = await DevRepositoryApi.deepAnalyzeAll()
      message.success(`已排入 ${result.queued} 个仓库（4 并发），可在「业务」页签看结果`)
      await refreshProgress()
    } finally {
      deepAllRunning.value = false
    }
  }

  const deepPause = async () => {
    const n = await DevRepositoryApi.deepQueuePause()
    message.success(`已暂停 ${n} 个待跑任务`)
    await refreshProgress()
  }
  const deepResume = async () => {
    const n = await DevRepositoryApi.deepQueueResume()
    message.success(`已继续 ${n} 个任务`)
    await refreshProgress()
  }
  const deepCancel = async () => {
    await message.confirm('取消所有还没跑的深度分析任务？')
    const n = await DevRepositoryApi.deepQueueCancel()
    message.success(`已取消 ${n} 个任务`)
    await refreshProgress()
  }

  return {
    analyzingAll,
    analyzeProgress,
    deepAllRunning,
    deepProgress,
    deepTaskActive,
    analyze,
    analyzeAll,
    deepAnalyzeAll,
    deepPause,
    deepResume,
    deepCancel
  }
}
