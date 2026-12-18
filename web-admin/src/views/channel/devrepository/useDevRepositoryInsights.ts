import { computed, ref, type Ref } from 'vue'
import { DevRepositoryApi } from '@/api/channel/devrepository'

/**
 * 仓库抽屉的「分析 / 侦察 / 深度分析」数据（从 DevRepositoryDrawer.vue 机械抽出）：
 * 系统分析报告、侦察硬事实、AI 原文预览、深度报告与疑点、模块报告解析。UI 只负责渲染，口径零改动。
 */
export const useDevRepositoryInsights = (deps: {
  repository: Ref<any>
  analysis: Ref<any>
  message: ReturnType<typeof useMessage>
  onReload?: () => Promise<void>
}) => {
  const { repository, analysis, message } = deps

  const report = computed<any>(() => {
    if (!analysis.value?.report) return {}
    try {
      return JSON.parse(analysis.value.report)
    } catch {
      return {}
    }
  })
  const trace = computed<any>(() => {
    if (!analysis.value?.trace) return {}
    try {
      return JSON.parse(analysis.value.trace)
    } catch {
      return {}
    }
  })

  /** 打码占位符不给人看：换成中文说明 */
  const sanitizeText = (text?: string | null) =>
    String(text ?? '').replace(/\[FILE_PATH_REDACTED\]/g, '（路径已打码）')

  const aiInputVisible = ref(false)
  const aiInputContent = ref('')
  const showAiInput = async () => {
    const result = await DevRepositoryApi.aiInput(analysis.value.aiRunId!).catch(() => undefined)
    aiInputContent.value = result?.content ? sanitizeText(result.content) : '（没有记录）'
    aiInputVisible.value = true
  }

  const scanning = ref(false)
  const scan = computed<any>(() => {
    if (!analysis.value?.scanJson) return undefined
    try {
      return JSON.parse(analysis.value.scanJson)
    } catch {
      return undefined
    }
  })
  const runScan = async () => {
    if (!deps.onReload) return
    scanning.value = true
    try {
      const result = await DevRepositoryApi.scan(repository.value!.id)
      if (result) {
        message.success('侦察完成')
        await deps.onReload()
      } else {
        message.warning('还没有本地副本，先等副本克隆完成')
      }
    } finally {
      scanning.value = false
    }
  }

  const deepReport = ref<Record<string, any>>({})
  const deepRunning = ref(false)
  const deepSummary = computed<any>(() => deepReport.value.summary ?? {})
  const deepConcerns = computed<any[]>(() => deepReport.value.concerns ?? [])
  const loadDeep = async () => {
    if (!repository.value) return
    deepReport.value =
      (await DevRepositoryApi.deepReport(repository.value.id).catch(() => ({}))) ?? {}
  }
  const runDeep = async (dryRun: boolean) => {
    if (!repository.value) return
    deepRunning.value = true
    try {
      if (dryRun) {
        const estimate = await DevRepositoryApi.deepEstimate(repository.value.id)
        const names = (estimate.moduleNames ?? []).join('、')
        await message.alert(
          `约 ${estimate.modules} 个模块、${estimate.estimatedTokens} token、${estimate.estimatedMinutes} 分钟（单仓库上限 ${estimate.tokenLimit}）\n` +
            (names ? `模块：${names}` : '还没划过模块，这里按经验值估；实际以跑完的用量为准。')
        )
      } else {
        await DevRepositoryApi.deepAnalyze(repository.value.id)
        message.success('已入队，按「研发设置」里的并发跑，完成后点刷新查看')
      }
    } finally {
      deepRunning.value = false
    }
  }
  const handleConcern = async (concern: any, status: string) => {
    await DevRepositoryApi.handleConcern(concern.id, status)
    message.success('已处理')
    await loadDeep()
  }
  const moduleParsed = (module: any) => {
    if (!module.report) return null
    try {
      return JSON.parse(module.report)
    } catch {
      return null
    }
  }
  const concernStatusLabel = (status: string) =>
    ({ open: '待处理', confirmed: '确认是问题', dismissed: '不是问题', converted: '已转待办' })[
      status
    ] ?? status

  return {
    report,
    trace,
    aiInputVisible,
    aiInputContent,
    showAiInput,
    scanning,
    scan,
    runScan,
    deepReport,
    deepRunning,
    deepSummary,
    deepConcerns,
    loadDeep,
    runDeep,
    handleConcern,
    moduleParsed,
    concernStatusLabel
  }
}
