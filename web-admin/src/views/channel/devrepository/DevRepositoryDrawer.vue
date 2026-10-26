<template>
  <el-drawer v-model="visible" :title="repository?.name || '仓库详情'" size="60%">
    <div v-loading="loading" class="dev-detail">
      <div class="dev-detail__meta">
        <el-link v-if="repository?.webUrl" type="primary" :href="repository.webUrl" target="_blank">{{
          repository?.pathWithNamespace
        }}</el-link>
        <el-tag v-if="repository?.archived" size="small" type="info">已归档</el-tag>
        <el-tag v-if="repository?.remoteDeleted" size="small" type="danger">Codeup 已删除</el-tag>
      </div>
      <div class="dev-detail__desc">{{ repository?.description || '（无描述）' }}</div>

      <div class="dev-detail__actions">
        <el-button size="small" :loading="analyzing" @click="analyze">重新分析</el-button>
        <el-button size="small" :loading="suggesting" @click="suggest">重新推荐项目</el-button>
        <el-button size="small" @click="mark('shelved')">搁置</el-button>
        <el-button size="small" @click="mark('ignored')">忽略</el-button>
        <el-button size="small" @click="setInternal">设为内部项目</el-button>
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
          <el-tag v-if="report.maturity" size="small" type="warning">{{ report.maturity }}</el-tag>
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
        <div v-for="(feature, index) in report.features || []" :key="index" class="dev-detail__feature">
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
            >{{ item.authorName || item.authorEmail }} · {{ formatDate(item.committedAt) }}</span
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
          <span class="dev-detail__muted">{{ item.sourceBranch }} → {{ item.targetBranch }}</span>
        </div>
      </div>

      <el-divider content-position="left">匹配推荐（需人工确认）</el-divider>
      <el-table :data="suggestions" size="small">
        <el-table-column label="候选" min-width="200">
          <template #default="{ row }">
            <el-tag size="small" :type="row.candidateType === 'opportunity' ? 'warning' : 'info'">{{
              row.candidateType === 'opportunity' ? '商机' : '项目'
            }}</el-tag>
            <span class="ml-5px">{{ row.candidateId }}</span>
          </template>
        </el-table-column>
        <el-table-column label="规则分" align="right" width="90" prop="ruleScore" />
        <el-table-column label="AI 置信度" align="right" width="110">
          <template #default="{ row }">
            <span v-if="row.aiConfidence != null"
              >{{ (Number(row.aiConfidence) * 100).toFixed(0) }}%</span
            >
            <span v-else class="dev-detail__muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="理由" min-width="200" show-overflow-tooltip prop="reason" />
        <el-table-column label="操作" align="center" width="160">
          <template #default="{ row }">
            <el-button
              link
              type="primary"
              :disabled="row.status === 'confirmed'"
              @click="confirm(row)"
              >{{ row.status === 'confirmed' ? '已确认' : '确认匹配' }}</el-button
            >
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!suggestions.length" class="dev-detail__muted">还没有推荐，点「重新推荐项目」。</div>
    </div>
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
import { formatDate } from '@/utils/formatTime'

defineOptions({ name: 'DevRepositoryDrawer' })

const emit = defineEmits(['changed'])
const message = useMessage()
const visible = ref(false)
const loading = ref(false)
const analyzing = ref(false)
const suggesting = ref(false)
const repository = ref<DevRepository>()
const analysis = ref<any>()
const suggestions = ref<DevRepoMatch[]>([])
const commits = ref<DevCommit[]>([])
const changeRequests = ref<DevChangeRequest[]>([])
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
const fileUrl = (path: string) => {
  const base = repository.value?.webUrl
  if (!base) return '#'
  return `${base}/blob/${repository.value?.defaultBranch ?? 'master'}/${path}`
}
const analyze = async () => {
  analyzing.value = true
  try {
    await DevRepositoryApi.analyze(repository.value!.id)
    message.success('分析完成')
    await load(repository.value!.id)
    emit('changed')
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
const confirm = async (row: DevRepoMatch) => {
  await DevRepositoryApi.confirm(repository.value!.id, row.candidateType, row.candidateId)
  message.success('已确认匹配')
  await load(repository.value!.id)
  emit('changed')
}
const mark = async (status: string) => {
  await DevRepositoryApi.mark(repository.value!.id, status)
  message.success('已更新')
  emit('changed')
  visible.value = false
}
const setInternal = async () => {
  await mark('internal')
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
