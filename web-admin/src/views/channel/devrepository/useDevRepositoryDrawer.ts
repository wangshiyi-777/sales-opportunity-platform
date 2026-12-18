import { computed, nextTick, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  DevRepositoryApi,
  type DevRepository,
  type DevRepoMatch,
  type DevCandidate
} from '@/api/channel/devrepository'
import { DevRunLogApi, type DevRunLog } from '@/api/channel/devrunlog'
import { ProjectApi } from '@/api/channel/project'
import { checkPermi } from '@/utils/permission'
import { useUserStore } from '@/store/modules/user'
import { usePoll } from '../dev/usePoll'

/**
 * 代码仓库抽屉的状态与动作（从 DevRepositoryDrawer.vue 机械抽出）：详情 / 推荐 / 运行记录 / 分析轮询 /
 * 深度分析 / 归属动作 / 分支切换 / 上一下单。UI 拆成 Header、Overview/Suggest、Business、FileTabs、Dialogs
 * 五个子组件，它们共用这里的同一份状态。
 */
export const useDevRepositoryDrawer = (deps: {
  navList: () => DevRepository[] | undefined
  emit: (event: any, ...args: any[]) => void
}) => {
  const { emit } = deps
  const getNavList = () => deps.navList()
  const message = useMessage()
  const router = useRouter()

  const visible = ref(false)
  const repository = ref<DevRepository>()
  const analysis = ref<any>()
  const suggestions = ref<DevRepoMatch[]>([])
  const activity = ref<Record<string, any> | undefined>()
  const suggestTrace = ref<Record<string, any> | undefined>()
  const analysisProgress = ref('')
  const groupList = ref<DevRepository[]>([])
  const runLogs = ref<DevRunLog[]>([])
  const tab = ref('overview')
  const candidates = ref<DevCandidate[]>([])
  const searchKeyword = ref('')
  const analysisPoll = usePoll()
  const internalVisible = ref(false)
  const internalProjects = ref<{ id: number; name: string }[]>([])
  const internalSelected = ref<number>()
  const internalNewName = ref('')

  /** 抽屉至少 960px，避免右侧内容被裁掉；上限 1280px */
  const drawerSize = 'min(1280px, max(960px, 85vw))'
  const canWrite = computed(() => checkPermi(['channel:project-dev:update']))
  const canViewCode = computed(() => checkPermi(['channel:dev-code:view']))
  const canSetting = computed(() => checkPermi(['channel:dev-setting:update']))

  /** 分支共享状态 */
  const currentRef = ref<string>()
  const branches = ref<any[]>([])
  const loadRefs = async (id: number) => {
    branches.value = (await DevRepositoryApi.branches(id)) ?? []
    currentRef.value =
      repository.value?.defaultBranch ||
      branches.value.find((item) => item.defaultBranch)?.name ||
      branches.value[0]?.name
  }
  const setRef = async (value: string) => {
    currentRef.value = value
  }

  const navIndex = computed(
    () => getNavList()?.findIndex((item) => item.id === repository.value?.id) ?? -1
  )
  const hasPrev = computed(() => navIndex.value > 0)
  const hasNext = computed(
    () => navIndex.value >= 0 && navIndex.value < (getNavList()?.length ?? 0) - 1
  )
  const goPrev = () => {
    const list = getNavList()
    return list && open(list[navIndex.value - 1])
  }
  const goNext = () => {
    if (hasNext.value) {
      open(getNavList()![navIndex.value + 1])
    } else {
      emit('next', repository.value?.id)
    }
  }

  const open = async (row: DevRepository) => {
    visible.value = true
    repository.value = row
    analysis.value = undefined
    suggestions.value = []
    activity.value = undefined
    groupList.value = []
    runLogs.value = []
    candidates.value = []
    const id = row.id
    // 待确认默认打开「归属与推荐」
    tab.value = row.matchStatus === 'pending' ? 'suggest' : 'overview'
    const [detail, group, logs] = await Promise.all([
      DevRepositoryApi.detail(id).catch(() => undefined),
      DevRepositoryApi.group(id).catch(() => []),
      DevRunLogApi.page({ pageNo: 1, pageSize: 20, repositoryId: id }).catch(() => undefined)
    ])
    if (detail) {
      repository.value = detail.repository ?? row
      analysis.value = detail.analysis
      suggestions.value = detail.suggestions ?? []
      activity.value = detail.activity ?? undefined
      suggestTrace.value = detail.suggestTrace ?? undefined
    }
    analysisProgress.value = (row as any).analysisProgress ?? ''
    groupList.value = ((group ?? []) as DevRepository[]).filter((item) => item.id !== id)
    runLogs.value = logs?.list ?? []
    await loadRefs(id)
    onOpenHooks.forEach((fn) => fn())
    pollAnalysis(id)
  }

  /** 打开抽屉后需要额外拉取的模块（深度分析 / 智能体版）由子模块注册 */
  const onOpenHooks: (() => void)[] = []
  const registerOpenHook = (fn: () => void) => onOpenHooks.push(fn)

  /** 分析排队/进行中时轮询状态，完成后自动刷新（不用关了再开） */
  const pollAnalysis = (id: number) => {
    const status = repository.value?.analysisStatus
    if (status !== 'queued' && status !== 'running') {
      analysisPoll.stop()
      return
    }
    analysisPoll.start({
      interval: 3000,
      run: async () => {
        const state = await DevRepositoryApi.analysisStatus(id).catch(() => undefined)
        if (!state) return false
        analysisProgress.value = state.progress ?? ''
        if (state.status === 'done' || state.status === 'failed') {
          const detail = await DevRepositoryApi.detail(id).catch(() => undefined)
          if (detail) {
            repository.value = detail.repository
            analysis.value = detail.analysis
            activity.value = detail.activity ?? undefined
          }
          emit('changed')
          return false
        }
        return true
      }
    })
  }

  /** 设为内部项目：选已有的，或就地新建 */
  const submitInternal = async () => {
    const id = repository.value?.id
    if (!id) return
    let projectId = internalSelected.value
    if (!projectId) {
      if (!internalNewName.value) {
        message.warning('请选择已有内部项目，或填写新名称')
        return
      }
      const userStore = useUserStore()
      projectId = await ProjectApi.createInternalProject(
        internalNewName.value,
        Number(userStore.getUser.id)
      )
    }
    await DevRepositoryApi.mark(id, 'internal', projectId)
    message.success('已设为内部项目')
    internalVisible.value = false
    emit('changed')
    await open(repository.value!)
  }
  const onClosed = () => {
    repository.value = undefined
    analysisPoll.stop()
  }

  const onMore = async (command: string) => {
    const id = repository.value?.id
    if (!id) return
    if (command === 'analyze') {
      await DevRepositoryApi.analyze(id)
      message.success('已加入分析队列')
    } else if (command === 'suggest') {
      await DevRepositoryApi.suggest(id)
      message.success('已重新推荐')
    } else if (command === 'shelved' || command === 'ignored') {
      await DevRepositoryApi.mark(id, command)
      message.success(command === 'shelved' ? '已搁置' : '已忽略')
      visible.value = false
    } else if (command === 'internal') {
      internalProjects.value = (await DevRepositoryApi.internalProjects().catch(() => [])) ?? []
      internalSelected.value = undefined
      internalNewName.value = ''
      internalVisible.value = true
      return
    }
    emit('changed')
    if (command === 'analyze' || command === 'suggest') {
      await open(repository.value!)
    }
  }

  const detach = async () => {
    await message.dangerConfirm(
      '解除后这个仓库会回到「待匹配」，与项目的关联被清空。这个操作会记进系统日志。',
      {
        title: '解除这个仓库与项目的关联？',
        action: '解除'
      }
    )
    await DevRepositoryApi.detach(repository.value!.id)
    message.success('已解除')
    emit('changed')
    await open(repository.value!)
  }

  /** 走「确认挂载」弹窗（父组件注入 ref） */
  const attachConfirm = ref<any>()
  const confirmSuggestion = (item: any) => {
    attachConfirm.value?.open(repository.value, {
      type: item.candidateType,
      id: item.candidateId,
      name: item.candidateName ?? '',
      desc: item.customer ? `客户 ${item.customer}` : undefined
    })
  }

  const confirmCandidate = (item: DevCandidate) => {
    attachConfirm.value?.open(repository.value, {
      type: item.candidateType,
      id: item.candidateId,
      name: item.candidateName ?? '',
      desc: item.customer ? `客户 ${item.customer}` : undefined
    })
  }

  const onAttachConfirmed = async () => {
    message.success('已挂上')
    emit('changed')
    goNext()
  }

  const searchCandidates = async () => {
    candidates.value = (await DevRepositoryApi.candidateSearch(searchKeyword.value)) ?? []
  }
  const pendingFile = ref<string>()
  const openFile = (path: string) => {
    pendingFile.value = undefined
    tab.value = 'file'
    nextTick(() => {
      pendingFile.value = path
    })
  }
  const openIssueFile = async (issue: any) => {
    // 用合并请求的源分支，否则行号可能对不上
    if (issue.sourceBranch) {
      await setRef(issue.sourceBranch)
    }
    openFile(issue.filePath)
  }
  const openOpportunity = async (id: number) => {
    const opportunity = await (
      await import('@/api/channel/opportunity')
    ).OpportunityApi.getOpportunity(id)
    visible.value = false
    emit('openOpportunity', opportunity)
  }
  const reclone = async () => {
    await message.dangerConfirm(
      '会先删掉现有的本地代码副本，再重新克隆一份（只拉最近 6 个月）。克隆在后台进行，稍后刷新查看。',
      {
        title: '重新克隆这个仓库？',
        action: '重新克隆'
      }
    )
    await DevRepositoryApi.mirrorClone(repository.value!.id)
    message.success('已开始克隆，稍后刷新查看')
    await open(repository.value!)
  }
  const openRunLogPage = () => {
    visible.value = false
    router.push({
      path: '/dev-space/dev-run-log',
      query: { repositoryId: String(repository.value?.id) }
    })
  }

  const close = () => (visible.value = false)

  return {
    message,
    visible,
    repository,
    analysis,
    suggestions,
    activity,
    suggestTrace,
    analysisProgress,
    groupList,
    runLogs,
    tab,
    candidates,
    searchKeyword,
    analysisPoll,
    internalVisible,
    internalProjects,
    internalSelected,
    internalNewName,
    drawerSize,
    canWrite,
    canViewCode,
    canSetting,
    currentRef,
    branches,
    setRef,
    navIndex,
    hasPrev,
    hasNext,
    goPrev,
    goNext,
    open,
    pollAnalysis,
    submitInternal,
    onClosed,
    onMore,
    detach,
    confirmSuggestion,
    confirmCandidate,
    onAttachConfirmed,
    searchCandidates,
    openIssueFile,
    reclone,
    openRunLogPage,
    registerOpenHook,
    pendingFile,
    openFile,
    openOpportunity,
    attachConfirm,
    close
  }
}
