<template>
  <div class="dev-cr">
    <div class="dev-cr__list">
      <el-empty v-if="!changeRequests.length" description="还没有合并请求" :image-size="60" />
      <div
        v-for="item in changeRequests"
        :key="item.id"
        class="dev-cr__item"
        :class="{ 'is-active': item.id === current?.id }"
        @click="select(item)"
      >
        <div class="dev-cr__title">
          <el-tag size="small" :type="changeRequestStateTag(item.state)">{{
            changeRequestStateLabel(item.state)
          }}</el-tag>
          <span class="ml-5px">!{{ item.crId }} {{ item.title }}</span>
        </div>
        <div class="dev-code__muted">
          {{ item.sourceBranch }} → {{ item.targetBranch }} · {{ item.authorName }} ·
          {{ relativeTime(item.updatedAt) }}
        </div>
        <div class="dev-cr__badge">
          <template v-if="item.reviewStatus === 'running'">审查中 ◌</template>
          <template v-else-if="item.issueCount && item.issueCount > 0">
            <span class="dev-cr__bad">{{ item.issueCount }} 个问题</span>
            <span v-if="item.blockerCount">（严重 {{ item.blockerCount }}）</span>
          </template>
          <template v-else-if="item.reviewStatus === 'completed'">无问题</template>
          <template v-else-if="item.reviewStatus">审查失败</template>
          <template v-else>未审</template>
        </div>
      </div>
    </div>

    <div class="dev-cr__detail">
      <el-empty v-if="!current" description="左侧选一个合并请求" :image-size="60" />
      <template v-else>
        <div class="dev-cr__head">
          <b>!{{ current.crId }} {{ current.title }}</b>
          <div class="dev-code__muted">
            {{ current.sourceBranch }} → {{ current.targetBranch }} · {{ current.authorName }} ·
            {{ relativeTime(current.updatedAt) }}
          </div>
          <div v-if="reviewTask" class="mt-5px">
            AI 审查：发现 {{ issueTotal }} 个问题<template v-if="reviewTask.blockerCount"
              >（严重 {{ reviewTask.blockerCount }}）</template
            >
            <span class="dev-code__muted"> · 审于 {{ relativeTime(reviewTask.createTime) }}</span>
            <el-button
              class="ml-5px"
              size="small"
              :loading="running"
              :disabled="!canWrite"
              @click="runReview"
              >重新审查</el-button
            >
          </div>
          <div v-else class="mt-5px dev-code__muted">还没有审查结果</div>
        </div>

        <div v-for="group in groupedIssues" :key="group.severity" class="dev-cr__group">
          <div class="dev-cr__group-title">—— {{ severityLabel(group.severity) }} ——</div>
          <div v-for="issue in group.items" :key="issue.id" class="dev-cr__issue">
            <div class="dev-cr__issue-title">
              <el-tag size="small" :type="severityTag(issue.severity)">{{
                severityLabel(issue.severity)
              }}</el-tag>
              <span class="ml-5px">{{ issue.title }}</span>
              <el-tag size="small" type="info" class="ml-5px">{{
                issueStatusLabel(issue.status)
              }}</el-tag>
            </div>
            <el-link
              v-if="issue.filePath"
              type="primary"
              class="dev-cr__file"
              @click="openIssueFile(issue)"
              >{{ issue.filePath
              }}<template v-if="issue.lineStart">:{{ issue.lineStart }}</template></el-link
            >
            <div v-if="issue.detail" class="dev-cr__text">{{ issue.detail }}</div>
            <div v-if="issue.suggestion" class="dev-cr__suggest">建议：{{ issue.suggestion }}</div>
            <div v-if="issue.feedback" class="dev-code__muted">反馈：{{ issue.feedback }}</div>
            <div class="dev-cr__actions">
              <el-button v-if="canFeedback" size="small" @click="handle(issue, 'adopted')"
                >采纳</el-button
              >
              <el-button v-if="canFeedback" size="small" @click="handle(issue, 'dismissed')"
                >驳回</el-button
              >
              <template v-if="issue.status === 'maybe_fixed'">
                <el-button
                  v-if="canFeedback"
                  size="small"
                  type="primary"
                  @click="handle(issue, 'fixed')"
                  >确认已修复</el-button
                >
                <el-button v-if="canFeedback" size="small" @click="handle(issue, 'open')"
                  >其实没修</el-button
                >
              </template>
              <el-button
                v-else-if="canFeedback"
                size="small"
                type="primary"
                @click="handle(issue, 'fixed')"
                >已修复</el-button
              >
            </div>
          </div>
          <el-empty v-if="!group.items.length" description="无" :image-size="40" />
        </div>
        <el-empty v-if="!issues.length" description="没有问题" :image-size="60" />
      </template>
    </div>
  </div>
</template>

<script setup lang="ts">
import { AiReviewApi, type AiReviewIssue, type AiReviewTask } from '@/api/channel/aireview'
import { DevRepositoryApi, type DevChangeRequest } from '@/api/channel/devrepository'
import { checkPermi } from '@/utils/permission'
import { ElMessageBox } from 'element-plus'
import {
  changeRequestStateLabel,
  changeRequestStateTag,
  issueStatusLabel,
  relativeTime,
  severityLabel,
  severityTag
} from '../dev/devLabels'

defineOptions({ name: 'DevChangeReview' })

const props = defineProps<{ repositoryId: number; reviewPending?: number }>()
const emit = defineEmits(['open-file'])

const message = useMessage()
const changeRequests = ref<DevChangeRequest[]>([])
const current = ref<DevChangeRequest>()
const reviewTask = ref<AiReviewTask>()
const issues = ref<AiReviewIssue[]>([])
const running = ref(false)
const canWrite = computed(() => checkPermi(['channel:project-dev:update']))
const canFeedback = computed(() => checkPermi(['channel:ai-review:feedback']))

const issueTotal = computed(() =>
  reviewTask.value
    ? (reviewTask.value.blockerCount ?? 0) +
      (reviewTask.value.majorCount ?? 0) +
      (reviewTask.value.minorCount ?? 0)
    : 0
)
const groupedIssues = computed(() =>
  ['blocker', 'major', 'minor', 'info'].map((severity) => ({
    severity,
    items: issues.value.filter((item) => item.severity === severity)
  }))
)

const load = async () => {
  changeRequests.value = (await DevRepositoryApi.changeRequests(props.repositoryId)) ?? []
  if (changeRequests.value.length && !current.value) {
    await select(changeRequests.value[0])
  }
}
const select = async (item: DevChangeRequest) => {
  current.value = item
  reviewTask.value = undefined
  issues.value = []
  const tasks = (await AiReviewApi.tasks(props.repositoryId, item.id)) ?? []
  if (tasks.length) {
    reviewTask.value = tasks[0]
    issues.value = (await AiReviewApi.issues(tasks[0].id)) ?? []
  }
}
const runReview = async () => {
  if (!current.value) return
  running.value = true
  try {
    const taskId =
      reviewTask.value?.id ??
      (await AiReviewApi.create({
        repositoryId: props.repositoryId,
        changeRequestId: current.value.id,
        headSha: current.value.headSha ?? undefined
      }))
    await AiReviewApi.run(taskId)
    message.success('审查完成')
    await select(current.value)
  } catch (error: any) {
    message.warning(error?.msg ?? '审查失败')
  } finally {
    running.value = false
  }
}
const handle = async (issue: AiReviewIssue, status: string) => {
  let feedback: string | undefined
  if (status === 'dismissed') {
    const res = await ElMessageBox.prompt('请填写驳回原因', '驳回', {
      inputPlaceholder: '原因'
    }).catch(() => null)
    feedback = res?.value
    if (!feedback) return
  }
  await AiReviewApi.handle(issue.id, status, feedback)
  message.success('已处理')
  if (current.value) await select(current.value)
}
const openIssueFile = (issue: AiReviewIssue) =>
  emit('open-file', { ...issue, sourceBranch: current.value?.sourceBranch })

watch(() => props.repositoryId, load, { immediate: true })
defineExpose({ load })
</script>

<style lang="scss" scoped>
.dev-cr {
  display: flex;
  gap: 12px;
  min-height: 420px;
}

.dev-cr__list {
  width: 300px;
  overflow: auto;
  border-right: 1px solid var(--el-border-color-lighter);
  padding-right: 8px;
}

.dev-cr__item {
  padding: 8px;
  border-radius: 4px;
  cursor: pointer;
}

.dev-cr__item.is-active {
  background: var(--el-fill-color-light);
}

.dev-cr__title {
  font-size: 13px;
  margin-bottom: 2px;
}

.dev-cr__badge {
  margin-top: 2px;
  font-size: 12px;
}

.dev-cr__bad {
  color: var(--el-color-danger);
}

.dev-cr__detail {
  flex: 1;
  overflow: auto;
}

.dev-cr__head {
  padding-bottom: 8px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.dev-cr__group {
  margin-top: 12px;
}

.dev-cr__group-title {
  color: var(--el-text-color-secondary);
  font-size: 12px;
  margin-bottom: 6px;
}

.dev-cr__issue {
  padding: 8px 0;
  border-bottom: 1px dashed var(--el-border-color-lighter);
}

.dev-cr__issue-title {
  font-size: 13px;
}

.dev-cr__file {
  font-size: 12px;
}

.dev-cr__text {
  font-size: 12px;
  margin-top: 4px;
}

.dev-cr__suggest {
  font-size: 12px;
  color: var(--el-color-primary);
  margin-top: 2px;
}

.dev-cr__actions {
  margin-top: 6px;
}

.dev-code__muted {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
</style>
