<template>
  <el-drawer
    v-model="visible"
    :with-header="false"
    :size="drawerSize"
    append-to-body
    @closed="onClosed"
  >
    <div v-if="repository" class="dev-detail dev-page">
      <!-- 头部：固定 -->
      <DevRepositoryDrawerHeader
        :repository="repository"
        :nav-list="navList"
        :nav-index="navIndex"
        :has-prev="hasPrev"
        :has-next="hasNext"
        :can-write="canWrite"
        :can-setting="canSetting"
        :top-suggestion="topSuggestion"
        @close="visible = false"
        @go-prev="goPrev"
        @go-next="goNext"
        @reclone="reclone"
        @switch-tab="(n) => (tab = n)"
        @detach="detach"
        @confirm-suggestion="confirmSuggestion"
        @more="onMore"
      />

      <el-tabs v-model="tab" class="dev-detail__tabs">
        <!-- 概览 -->
        <DevRepositoryOverviewPane
          v-model="overviewModel"
          :repository="repository"
          :can-view-code="canViewCode"
          :can-write="canWrite"
          :analysis-progress="analysisProgress"
          :run-logs="runLogs"
          :analysis="analysis"
          :activity="activity"
          :scan="scan"
          :scanning="scanning"
          :trace="trace"
          :report="report"
          :tech-stack="techStack"
          :customer-hints="customerHints"
          :suggest-trace="suggestTrace"
          :suggestions="suggestions"
          :candidates="candidates"
          :deep-report="deepReport"
          :deep-running="deepRunning"
          :deep-summary="deepSummary"
          :deep-concerns="deepConcerns"
          :module-parsed="moduleParsed"
          :concern-status-label="concernStatusLabel"
          :has-failed-run="hasFailedRun"
          :group-list="groupList"
          @confirm-suggestion="confirmSuggestion"
          @confirm-candidate="confirmCandidate"
          @more="onMore"
          @open-file="openFile"
          @open-opportunity="openOpportunity"
          @switch-tab="(t) => (tab = t)"
          @run-scan="runScan"
          @show-ai-input="showAiInput"
          @run-deep="runDeep"
          @handle-concern="handleConcern"
          @open="open"
          @open-run-log-page="openRunLogPage"
          @search-candidates="searchCandidates"
        />

        <!-- 业务：深度分析结果 -->
        <!-- 业务：深度分析结果 -->
        <DevRepositoryBusinessPane
          :can-write="canWrite"
          :deep-running="deepRunning"
          :deep-summary="deepSummary"
          :deep-concerns="deepConcerns"
          @run-deep="runDeep"
          @open-evidence="openEvidence"
          @handle-concern="handleConcern"
        />

        <!-- 文件 / 提交（分支选择已并入文件、提交页签；合并请求与审查并入提交页签） -->
        <DevRepositoryFileTabs
          :repository="repository"
          :can-view-code="canViewCode"
          :current-ref="currentRef"
          :branches="branches"
          :pending-file="pendingFile"
          @switch-ref="setRef"
          @switch-mode="(m) => (tab = m === 'commit' ? 'commit' : 'file')"
          @open-issue-file="openIssueFile"
        />
      </el-tabs>
    </div>
  </el-drawer>

  <DevAttachConfirm
    :ref="(el: any) => (drawer.attachConfirm.value = el)"
    @confirmed="onAttachConfirmed"
  />

  <!-- 发给模型的完整内容（已打码） / 设为内部项目 -->
  <DevRepositoryDialogs
    v-model:ai-input-visible="aiInputVisible"
    :ai-input-content="aiInputContent"
    v-model:internal-visible="internalVisible"
    :internal-projects="internalProjects"
    v-model:internal-selected="internalSelected"
    v-model:internal-new-name="internalNewName"
    @submit-internal="submitInternal"
  />
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { DevRepositoryApi, type DevRepository } from '@/api/channel/devrepository'
import DevAttachConfirm from './DevAttachConfirm.vue'
import DevRepositoryDialogs from './DevRepositoryDialogs.vue'
import DevRepositoryDrawerHeader from './DevRepositoryDrawerHeader.vue'
import DevRepositoryFileTabs from './DevRepositoryFileTabs.vue'
import DevRepositoryBusinessPane from './DevRepositoryBusinessPane.vue'
import DevRepositoryOverviewPane from './DevRepositoryOverviewPane.vue'
import { useDevRepositoryDrawer } from './useDevRepositoryDrawer'
import { useDevRepositoryInsights } from './useDevRepositoryInsights'

interface Props {
  navList?: DevRepository[]
}
const props = defineProps<Props>()
const emit = defineEmits(['changed', 'openOpportunity', 'next'])

const drawer = useDevRepositoryDrawer({ navList: () => props.navList, emit })
const {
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
  navIndex,
  hasPrev,
  hasNext,
  goPrev,
  goNext,
  open,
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
  pendingFile,
  openFile,
  openOpportunity,
  setRef
} = drawer

const {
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
} = useDevRepositoryInsights({
  repository,
  analysis,
  message,
  onReload: () => open(repository.value!)
})

const techStack = computed<any[]>(() => report.value.techStack ?? [])
const customerHints = computed<any[]>(() => report.value.customerHints ?? [])
const hasFailedRun = computed(() => runLogs.value.some((log: any) => log.status === 'failed'))
const pendingSuggestions = computed(() => suggestions.value.filter((item: any) => !item.confirmed))
const topSuggestion = computed(
  () => pendingSuggestions.value.find((item: any) => item.aiPicked) ?? pendingSuggestions.value[0]
)
const evidencePath = (evidence?: string): string => {
  const value = evidence ?? ''
  const index = value.lastIndexOf(':')
  return index > 0 ? value.slice(0, index) : value
}
const openEvidence = (evidence?: string) => {
  const path = evidencePath(evidence)
  if (path) openFile(path)
}

const overviewModel = computed({
  get: () => ({ searchKeyword: searchKeyword.value }),
  set: (v: { searchKeyword: string }) => (searchKeyword.value = v.searchKeyword)
})

const agentStatus = ref<Record<string, any>>({})
const agentRuns = ref<Record<string, any>[]>([])

const loadAgentDeep = async () => {
  if (!repository.value) return
  agentStatus.value =
    (await DevRepositoryApi.deepAgentStatus(repository.value.id).catch(() => ({}))) ?? {}
  agentRuns.value =
    (await DevRepositoryApi.deepAgentRuns(repository.value.id).catch(() => [])) ?? []
}

// 打开抽屉后自动拉取深度分析与智能体版
drawer.registerOpenHook(() => {
  loadDeep()
  loadAgentDeep()
})

defineExpose({ open, close: () => (visible.value = false) })
</script>

<style scoped lang="scss" src="./drawer.scss"></style>
