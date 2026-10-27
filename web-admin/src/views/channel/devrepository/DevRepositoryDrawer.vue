<template>
  <el-drawer v-model="visible" :title="repository?.name || '仓库详情'" size="60%">
    <div v-loading="loading" class="dev-detail">
      <el-tabs v-model="tab">
        <el-tab-pane label="概览" name="overview">
          <div class="dev-detail__meta">
            <el-link
              v-if="repository?.webUrl"
              type="primary"
              :href="repository.webUrl"
              target="_blank"
              >{{ repository?.pathWithNamespace }}</el-link
            >
            <el-tag v-if="repository?.archived" size="small" type="info">已归档</el-tag>
            <el-tag v-if="repository?.remoteDeleted" size="small" type="danger"
              >Codeup 已删除</el-tag
            >
          </div>
          <div class="dev-detail__desc">{{ repository?.description || '（无描述）' }}</div>

          <div class="dev-detail__actions">
            <el-button size="small" :loading="analyzing" @click="analyze">重新分析</el-button>
            <el-button size="small" :loading="suggesting" @click="suggest">重新推荐项目</el-button>
            <el-button size="small" @click="mark('shelved')">搁置</el-button>
            <el-button size="small" @click="mark('ignored')">忽略</el-button>
            <el-button size="small" @click="openInternal">设为内部项目</el-button>
          </div>

          <el-alert
            v-if="analysis?.status === 'failed'"
            type="error"
            :closable="false"
            show-icon
            :title="`分析失败：${analysis.error ?? '未知原因'}`"
            class="mb-12px"
          />
          <template v-if="report">
            <el-divider content-position="left">AI 分析</el-divider>
            <div class="dev-detail__one-line">{{ report.oneLine }}</div>
            <div class="dev-detail__tags">
              <el-tag v-if="report.projectType" size="small">{{ report.projectType }}</el-tag>
              <el-tag v-if="report.businessDomain" size="small" type="info">{{
                report.businessDomain
              }}</el-tag>
              <el-tag v-if="report.maturity" size="small" type="warning">{{
                report.maturity
              }}</el-tag>
              <el-tag v-if="report.confidence != null" size="small" type="success"
                >置信度 {{ (report.confidence * 100).toFixed(0) }}%</el-tag
              >
            </div>
            <div v-if="report.customerHints?.length" class="dev-detail__line"
              >客户线索：{{ report.customerHints.join('、') }}</div
            >
            <div v-if="report.techStack?.length" class="dev-detail__line"
              >技术栈：{{ report.techStack.join('、') }}</div
            >
            <div
              v-for="(feature, index) in report.features || []"
              :key="index"
              class="dev-detail__feature"
            >
              <div class="dev-detail__feature-name">{{ feature.module }}</div>
              <div class="dev-detail__line">{{ (feature.items || []).join('、') }}</div>
              <div class="dev-detail__evidence">
                依据：
                <el-link
                  v-for="path in feature.evidence || []"
                  :key="path"
                  type="primary"
                  :href="fileUrl(path)"
                  target="_blank"
                  class="mr-8px"
                  >{{ path }}</el-link
                >
              </div>
            </div>
            <div v-if="report.uncertain?.length" class="dev-detail__line dev-detail__muted"
              >不确定：{{ report.uncertain.join('；') }}</div
            >
          </template>

          <el-divider content-position="left">运行记录</el-divider>
          <div v-if="!runLogs.length" class="dev-detail__muted">还没有运行记录。</div>
          <el-table v-else :data="runLogs" size="small" max-height="240">
            <el-table-column label="时间" width="150">
              <template #default="{ row }">{{ formatDate(row.startedTime) }}</template>
            </el-table-column>
            <el-table-column label="类型" align="center" width="100" prop="type" />
            <el-table-column label="状态" align="center" width="90" prop="status" />
            <el-table-column label="结果" min-width="220" show-overflow-tooltip>
              <template #default="{ row }">{{ row.error || row.summary || '—' }}</template>
            </el-table-column>
          </el-table>

          <el-divider content-position="left">提交与合并请求</el-divider>
          <div v-if="!commits.length && !changeRequests.length" class="dev-detail__muted"
            >还没有同步到提交；确认匹配后点「同步提交」。</div
          >
          <div v-else>
            <div class="dev-detail__sub">最近提交（{{ commits.length }}）</div>
            <div v-for="item in commits.slice(0, 8)" :key="item.id" class="dev-detail__line">
              <el-link v-if="item.url" type="primary" :href="item.url" target="_blank">{{
                item.sha.slice(0, 8)
              }}</el-link>
              <span v-else>{{ item.sha.slice(0, 8) }}</span>
              <span class="ml-5px">{{ item.message }}</span>
              <span class="dev-detail__muted ml-5px"
                >{{ item.authorName || item.authorEmail }} ·
                {{ formatDate(item.committedAt) }}</span
              >
            </div>
            <div class="dev-detail__sub">合并请求（{{ changeRequests.length }}）</div>
            <div v-for="item in changeRequests" :key="item.id" class="dev-detail__line">
              <el-tag size="small" :type="item.state === 'merged' ? 'success' : 'info'">{{
                item.state
              }}</el-tag>
              <el-link v-if="item.url" type="primary" :href="item.url" target="_blank"
                >!{{ item.crId }}</el-link
              >
              <span>{{ item.title }}</span>
              <span class="dev-detail__muted"
                >{{ item.sourceBranch }} → {{ item.targetBranch }}</span
              >
              <el-button link type="primary" :loading="reviewing === item.id" @click="review(item)"
                >AI 审查</el-button
              >
            </div>
            <template v-if="reviewTask">
              <div class="dev-detail__sub">
                AI Review：
                <el-tag
                  size="small"
                  :type="reviewTask.status === 'completed' ? 'success' : 'info'"
                  >{{ reviewTask.status }}</el-tag
                >
                <span class="dev-detail__muted ml-8px"
                  >blocker {{ reviewTask.blockerCount }} / major {{ reviewTask.majorCount }} / minor
                  {{ reviewTask.minorCount }}</span
                >
              </div>
              <div class="dev-detail__line">{{ reviewTask.summary || reviewTask.error }}</div>
              <div v-for="issue in reviewIssues" :key="issue.id" class="dev-detail__line">
                <el-tag size="small" :type="severityTag(issue.severity)">{{
                  issue.severity
                }}</el-tag>
                <span class="ml-5px">{{ issue.filePath }}:{{ issue.lineStart ?? '?' }}</span>
                <span class="ml-5px">{{ issue.title }}</span>
                <el-tag
                  size="small"
                  :type="issue.status === 'maybe_fixed' ? 'warning' : 'info'"
                  class="ml-5px"
                  >{{ issue.status === 'maybe_fixed' ? '可能已修复' : issue.status }}</el-tag
                >
                <el-button link type="primary" @click="handle(issue, 'adopted')">采纳</el-button>
                <el-button link type="danger" @click="dismiss(issue)">驳回</el-button>
                <el-button
                  link
                  type="success"
                  @click="handle(issue, issue.status === 'maybe_fixed' ? 'fixed' : 'fixed')"
                  >确认已修复</el-button
                >
              </div>
            </template>
          </div>

          <el-divider content-position="left">匹配推荐（需人工确认）</el-divider>
          <el-alert
            v-if="aiSaidNo"
            type="warning"
            :closable="false"
            show-icon
            :title="`AI 认为这些候选都不对${aiNoReason ? '：' + aiNoReason : ''}`"
            class="mb-8px"
          />
          <el-table :data="suggestions" size="small">
            <el-table-column label="候选" min-width="220">
              <template #default="{ row }">
                <el-tag v-if="row.aiPicked" size="small" type="success" class="mr-5px"
                  >AI 推荐</el-tag
                >
                <el-tag
                  size="small"
                  :type="row.candidateType === 'opportunity' ? 'warning' : 'info'"
                  >{{ row.candidateType === 'opportunity' ? '商机' : '项目' }}</el-tag
                >
                <el-button link type="primary" class="ml-5px" @click="openCandidate(row)">{{
                  row.candidateName || row.candidateId
                }}</el-button>
              </template>
            </el-table-column>
            <el-table-column label="客户 / 渠道" min-width="150">
              <template #default="{ row }">
                <span>{{ row.customer || '—' }}</span>
                <span v-if="row.channel" class="dev-detail__muted"> / {{ row.channel }}</span>
              </template>
            </el-table-column>
            <el-table-column label="阶段" align="center" width="100" prop="stage" />
            <el-table-column label="合同额" align="right" width="110">
              <template #default="{ row }">
                {{ row.amount == null ? '—' : formatWan(row.amount) }}
              </template>
            </el-table-column>
            <el-table-column
              label="已挂仓库"
              min-width="150"
              show-overflow-tooltip
              prop="attachedRepos"
            />
            <el-table-column label="规则分" align="right" width="80" prop="ruleScore" />
            <el-table-column label="AI 置信度" align="right" width="100">
              <template #default="{ row }">
                <span v-if="row.aiConfidence != null"
                  >{{ (Number(row.aiConfidence) * 100).toFixed(0) }}%</span
                >
                <span v-else class="dev-detail__muted">—</span>
              </template>
            </el-table-column>
            <el-table-column label="理由" min-width="200" show-overflow-tooltip prop="reason" />
            <el-table-column label="操作" align="center" width="150">
              <template #default="{ row }">
                <el-button link type="primary" :disabled="row.confirmed" @click="confirm(row)">{{
                  row.confirmed ? '已确认' : '确认匹配'
                }}</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div v-if="!suggestions.length" class="dev-detail__muted"
            >还没有推荐，点「重新推荐项目」。</div
          >

          <el-divider content-position="left">同组仓库（一套前端 + 后端）</el-divider>
          <div v-if="!groupMembers.length" class="dev-detail__muted">没有识别到同组仓库。</div>
          <div v-for="item in groupMembers" :key="item.id" class="dev-detail__line">
            <span>{{ item.name }}</span>
            <el-tag size="small" type="info" class="ml-5px">{{ item.pathWithNamespace }}</el-tag>
            <el-tag v-if="item.role" size="small" class="ml-5px">{{ item.role }}</el-tag>
            <span v-if="item.projectId" class="dev-detail__muted ml-5px">已挂项目</span>
            <el-button v-else link type="primary" @click="attachGroup(item)"
              >一起挂到同一项目</el-button
            >
          </div>

          <div class="dev-detail__actions">
            <el-button size="small" type="primary" plain @click="openAttach">挂到项目…</el-button>
            <el-button v-if="repository?.projectId" size="small" type="danger" plain @click="detach"
              >解除关联</el-button
            >
          </div>

          <el-dialog v-model="confirmVisible" title="确认匹配" width="520px" append-to-body>
            <div>
              挂到
              <b>{{ confirmTarget?.candidateName || confirmTarget?.candidateId }}</b>
              <el-tag
                size="small"
                :type="confirmTarget?.candidateType === 'opportunity' ? 'warning' : 'info'"
                >{{
                  confirmTarget?.candidateType === 'opportunity' ? '商机（会自动转项目）' : '项目'
                }}</el-tag
              >
            </div>
            <div v-if="confirmGroupIds.length" class="mt-8px">
              <div class="dev-detail__muted">同组仓库默认一起挂（取消勾选可排除）：</div>
              <el-checkbox-group v-model="confirmGroupIds">
                <el-checkbox
                  v-for="item in groupMembers"
                  :key="item.id"
                  :value="item.id"
                  :disabled="!!item.projectId"
                >
                  {{ item.name
                  }}<span v-if="item.projectId" class="dev-detail__muted">（已挂到别的项目）</span>
                </el-checkbox>
              </el-checkbox-group>
            </div>
            <template #footer>
              <el-button @click="confirmVisible = false">取消</el-button>
              <el-button type="primary" @click="doConfirm">确认</el-button>
            </template>
          </el-dialog>

          <el-dialog v-model="internalVisible" title="设为内部项目" width="480px" append-to-body>
            <div class="dev-detail__muted"
              >内部项目不参与经营统计，需要先建好（如本平台自身）。</div
            >
            <el-table :data="internalOptions" size="small" max-height="300" class="mt-8px">
              <el-table-column label="项目" min-width="200" prop="name" />
              <el-table-column label="操作" align="center" width="90">
                <template #default="{ row }">
                  <el-button link type="primary" @click="doSetInternal(row)">设为内部</el-button>
                </template>
              </el-table-column>
            </el-table>
            <div class="mt-8px">
              <el-input v-model="newInternalName" placeholder="新建内部项目名称，如「本平台自身」">
                <template #append>
                  <el-button :disabled="!newInternalName" @click="createInternal">新建</el-button>
                </template>
              </el-input>
            </div>
            <div v-if="!internalOptions.length" class="dev-detail__muted">
              还没有内部项目，可以直接在上面新建一个。
            </div>
            <template #footer>
              <el-button @click="internalVisible = false">关闭</el-button>
            </template>
          </el-dialog>

          <el-dialog v-model="attachVisible" title="挂到项目" width="520px" append-to-body>
            <el-input
              v-model="attachKeyword"
              placeholder="搜项目名 / 商机名"
              @keyup.enter="searchAttach"
            />
            <el-table :data="attachOptions" size="small" max-height="300" class="mt-8px">
              <el-table-column label="候选" min-width="200">
                <template #default="{ row }">
                  <el-tag
                    size="small"
                    :type="row.candidateType === 'opportunity' ? 'warning' : 'info'"
                    >{{
                      row.candidateType === 'opportunity' ? '商机（会自动转项目）' : '项目'
                    }}</el-tag
                  >
                  <span class="ml-5px">{{ row.candidateName }}</span>
                </template>
              </el-table-column>
              <el-table-column label="操作" align="center" width="90">
                <template #default="{ row }">
                  <el-button link type="primary" @click="doAttach(row)">挂上</el-button>
                </template>
              </el-table-column>
            </el-table>
            <div v-if="!attachOptions.length" class="dev-detail__muted"
              >没搜到，换个关键词试试。</div
            >
            <template #footer>
              <el-button @click="attachVisible = false">关闭</el-button>
            </template>
          </el-dialog>
        </el-tab-pane>
        <el-tab-pane label="代码（文件/提交/分支）" name="code">
          <DevCodeTabs
            v-if="visible && repository"
            :repository-id="repository.id"
            :default-ref="repository.defaultBranch"
            :web-url="repository.webUrl"
          />
        </el-tab-pane>
      </el-tabs>
    </div>
    <el-dialog v-model="projectDetail" title="项目详情" width="520px" append-to-body>
      <el-descriptions v-if="projectDetail" :column="1" border>
        <el-descriptions-item label="项目名称">{{ projectDetail.name }}</el-descriptions-item>
        <el-descriptions-item label="阶段">{{ projectStageText }}</el-descriptions-item>
        <el-descriptions-item label="合同额">{{ projectDetail.contractAmount ?? '-' }}</el-descriptions-item>
        <el-descriptions-item label="签约日">{{ projectDetail.signDate ?? '-' }}</el-descriptions-item>
        <el-descriptions-item label="负责人">{{ projectDetail.ownerUserName ?? '-' }}</el-descriptions-item>
      </el-descriptions>
      <template #footer>
        <el-button @click="projectDetail = undefined">关闭</el-button>
        <el-button type="primary" @click="goProjectList">去项目列表</el-button>
      </template>
    </el-dialog>
  </el-drawer>
</template>

<script setup lang="ts">
import {
  DevRepositoryApi,
  type DevChangeRequest,
  type DevCommit,
  type DevRepoMatch,
  type DevRepository
} from '@/api/channel/devrepository'
import { AiReviewApi, type AiReviewIssue, type AiReviewTask } from '@/api/channel/aireview'
import DevCodeTabs from './DevCodeTabs.vue'
import { DevRunLogApi } from '@/api/channel/devrunlog'
import { OpportunityApi } from '@/api/channel/opportunity'
import { ProjectApi } from '@/api/channel/project'
import { useUserStore } from '@/store/modules/user'
import { useRouter } from 'vue-router'
import { formatDate } from '@/utils/formatTime'
import { formatWan } from '../components/useChannelFormat'
import { ElMessageBox } from 'element-plus'

defineOptions({ name: 'DevRepositoryDrawer' })

const emit = defineEmits(['changed', 'openOpportunity'])
const router = useRouter()
const projectStageMap: Record<string, string> = {
  won: '已签约',
  delivering: '交付中',
  delivered: '已交付',
  accepted: '已验收',
  invoiced: '已开票',
  paid: '已回款',
  internal: '内部项目'
}
const message = useMessage()
const visible = ref(false)
const tab = ref('overview')
const loading = ref(false)
const analyzing = ref(false)
const suggesting = ref(false)
const repository = ref<DevRepository>()
const analysis = ref<any>()
const suggestions = ref<DevRepoMatch[]>([])
const groupMembers = ref<DevRepository[]>([])
const runLogs = ref<any[]>([])
const attachVisible = ref(false)
const attachKeyword = ref('')
const attachOptions = ref<any[]>([])
const aiSaidNo = computed(
  () => repository.value?.aiJudged === true && !suggestions.value.some((item) => item.aiPicked)
)
const aiNoReason = computed(() => suggestions.value.find((item) => item.reason)?.reason ?? '')
const commits = ref<DevCommit[]>([])
const changeRequests = ref<DevChangeRequest[]>([])
const reviewing = ref<number>()
const reviewTask = ref<AiReviewTask>()
const reviewIssues = ref<AiReviewIssue[]>([])
const report = computed(() => {
  const json = analysis.value?.report
  if (!json) return null
  try {
    return typeof json === 'string' ? JSON.parse(json) : json
  } catch {
    return null
  }
})

const open = async (row: DevRepository) => {
  visible.value = true
  await load(row.id)
}
const load = async (id: number) => {
  loading.value = true
  try {
    const data = await DevRepositoryApi.detail(id)
    repository.value = data.repository
    analysis.value = data.analysis
    suggestions.value = data.suggestions ?? []
    const runLogPage = await DevRunLogApi.page({ pageNo: 1, pageSize: 10, repositoryId: id }).catch(
      () => null
    )
    runLogs.value = runLogPage?.list ?? []
    const groupList = await DevRepositoryApi.group(id).catch((): DevRepository[] => [])
    groupMembers.value = (groupList ?? []).filter((item) => item.id !== id)
    const [commitList, crList] = await Promise.all([
      DevRepositoryApi.commits(id, 20),
      DevRepositoryApi.changeRequests(id)
    ])
    commits.value = commitList ?? []
    changeRequests.value = crList ?? []
  } finally {
    loading.value = false
  }
}
const severityTag = (severity: string): 'danger' | 'warning' | 'info' | undefined =>
  severity === 'blocker' ? 'danger' : severity === 'major' ? 'warning' : 'info'

/** 建任务（同一 head_sha 只审一次）并跑一次 */
const review = async (row: DevChangeRequest) => {
  reviewing.value = row.id
  try {
    const taskId = await AiReviewApi.create({
      repositoryId: repository.value!.id,
      changeRequestId: row.id,
      headSha: row.headSha ?? undefined
    })
    if (!taskId) {
      message.warning('这个仓库还没匹配到项目，不审')
      return
    }
    reviewTask.value = await AiReviewApi.run(taskId)
    reviewIssues.value = await AiReviewApi.issues(taskId)
  } finally {
    reviewing.value = undefined
  }
}
const handle = async (issue: AiReviewIssue, status: string) => {
  await AiReviewApi.handle(issue.id, status)
  reviewIssues.value = await AiReviewApi.issues(reviewTask.value!.id)
}
const dismiss = async (issue: AiReviewIssue) => {
  const { value } = await ElMessageBox.prompt('驳回要填原因，会作为后续提示词的例子', '驳回问题', {
    inputPlaceholder: '为什么不是问题'
  })
  await AiReviewApi.handle(issue.id, 'dismissed', value)
  reviewIssues.value = await AiReviewApi.issues(reviewTask.value!.id)
}

const fileUrl = (path: string) => {
  const base = repository.value?.webUrl
  if (!base) return '#'
  return `${base}/blob/${repository.value?.defaultBranch ?? 'master'}/${path}`
}
/** 分析是异步的：入队后轮询状态，完成后刷新报告 */
const analyze = async () => {
  analyzing.value = true
  try {
    await DevRepositoryApi.analyze(repository.value!.id)
    message.success('已加入分析队列，稍候…')
    const started = Date.now()
    // 最多等 5 分钟
    while (Date.now() - started < 300000) {
      await new Promise((resolve) => setTimeout(resolve, 3000))
      const state = await DevRepositoryApi.analysisStatus(repository.value!.id)
      if (state.status === 'done' || state.status === 'failed') {
        if (state.status === 'failed') {
          message.warning(`分析失败：${state.error ?? '未知原因'}`)
        } else {
          message.success('分析完成')
        }
        await load(repository.value!.id)
        emit('changed')
        return
      }
    }
    message.warning('分析还在进行，稍后回来看结果')
  } finally {
    analyzing.value = false
  }
}
const suggest = async () => {
  suggesting.value = true
  try {
    const count = await DevRepositoryApi.suggest(repository.value!.id)
    message.success(`已生成 ${count} 条推荐`)
    await load(repository.value!.id)
    emit('changed')
  } finally {
    suggesting.value = false
  }
}
/** 打开候选（商机/项目）详情 */
const openCandidate = async (row: DevRepoMatch) => {
  if (row.candidateType === 'opportunity') {
    const opportunity = await OpportunityApi.getOpportunity(row.candidateId)
    visible.value = false
    emit('openOpportunity', opportunity)
    return
  }
  // 项目候选：弹出项目详情（原来点了没反应）
  projectDetail.value = await ProjectApi.getProject(row.candidateId)
}
const projectDetail = ref<any>()
const goProjectList = () => router.push({ name: 'ChannelProject', query: { keyword: projectDetail.value?.name } })
const projectStageText = computed(() => {
  const stage = projectDetail.value?.stage
  return projectStageMap[stage as string] ?? stage ?? '-'
})
/** 同组仓库一起挂到当前项目 */
const attachGroup = async (item: DevRepository) => {
  if (!repository.value?.projectId) {
    message.warning('先把这个仓库挂到项目，再一起挂同组仓库')
    return
  }
  await DevRepositoryApi.attach({
    repositoryIds: [item.id],
    candidateType: 'project',
    candidateId: repository.value.projectId
  })
  message.success('已挂上')
  await load(repository.value!.id)
  emit('changed')
}
const openAttach = () => {
  attachVisible.value = true
  attachKeyword.value = ''
  attachOptions.value = []
}
const searchAttach = async () => {
  const page = await ProjectApi.getProjectPage({
    pageNo: 1,
    pageSize: 20,
    name: attachKeyword.value
  })
  const projects = (page?.list ?? []).map((item: any) => ({
    candidateType: 'project',
    candidateId: item.id,
    candidateName: item.name
  }))
  const opportunities = await OpportunityApi.getOpportunityPage({
    pageNo: 1,
    pageSize: 20,
    name: attachKeyword.value,
    stage: 'won'
  })
  const opps = (opportunities?.list ?? []).map((item: any) => ({
    candidateType: 'opportunity',
    candidateId: item.id,
    candidateName: item.name
  }))
  attachOptions.value = [...projects, ...opps]
}
const doAttach = async (row: any) => {
  await DevRepositoryApi.attach({
    repositoryIds: [repository.value!.id],
    candidateType: row.candidateType,
    candidateId: row.candidateId
  })
  message.success('已挂上')
  attachVisible.value = false
  await load(repository.value!.id)
  emit('changed')
}
const detach = async () => {
  await DevRepositoryApi.detach(repository.value!.id)
  message.success('已解除')
  await load(repository.value!.id)
  emit('changed')
}
const confirmVisible = ref(false)
const confirmTarget = ref<DevRepoMatch>()
const confirmGroupIds = ref<number[]>([])
const confirm = async (row: DevRepoMatch) => {
  confirmTarget.value = row
  // 同组里还没挂项目的，默认一起挂
  confirmGroupIds.value = groupMembers.value
    .filter((item) => !item.projectId)
    .map((item) => item.id)
  confirmVisible.value = true
}
const doConfirm = async () => {
  const ids = [repository.value!.id, ...confirmGroupIds.value]
  await DevRepositoryApi.attach({
    repositoryIds: ids,
    candidateType: confirmTarget.value!.candidateType,
    candidateId: confirmTarget.value!.candidateId
  })
  message.success(`已确认匹配（一起挂了 ${ids.length} 个仓库）`)
  confirmVisible.value = false
  await load(repository.value!.id)
  emit('changed')
}
const mark = async (status: string) => {
  await DevRepositoryApi.mark(repository.value!.id, status)
  message.success('已更新')
  emit('changed')
  visible.value = false
}
/** 设为内部项目：必须挂到一个具体的内部项目上 */
const internalVisible = ref(false)
const internalOptions = ref<any[]>([])
const openInternal = async () => {
  const page = await ProjectApi.getProjectPage({ pageNo: 1, pageSize: 50 })
  internalOptions.value = (page?.list ?? []).filter((item: any) => item.internal)
  internalVisible.value = true
}
const newInternalName = ref('')
const createInternal = async () => {
  const userStore = useUserStore()
  await ProjectApi.createInternalProject(newInternalName.value, Number(userStore.getUser.id))
  message.success('已新建内部项目')
  newInternalName.value = ''
  await openInternal()
}
const doSetInternal = async (row: any) => {
  await DevRepositoryApi.mark(repository.value!.id, 'internal', row.id)
  message.success(`已设为内部项目（${row.name}）`)
  internalVisible.value = false
  emit('changed')
  visible.value = false
}

defineExpose({ open })
</script>

<style lang="scss" scoped>
.dev-detail__meta {
  display: flex;
  align-items: center;
  gap: 8px;
}

.dev-detail__desc,
.dev-detail__muted {
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.dev-detail__actions {
  margin: 12px 0;
}

.dev-detail__one-line {
  font-weight: 500;
  margin-bottom: 6px;
}

.dev-detail__tags {
  display: flex;
  gap: 6px;
  margin-bottom: 8px;
}

.dev-detail__line {
  font-size: 13px;
  margin-bottom: 4px;
}

.dev-detail__feature {
  border-left: 2px solid var(--el-border-color-lighter);
  padding-left: 10px;
  margin: 8px 0;
}

.dev-detail__feature-name {
  font-weight: 500;
}

.dev-detail__sub {
  font-weight: 500;
  margin: 8px 0 4px;
}

.dev-detail__evidence {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
