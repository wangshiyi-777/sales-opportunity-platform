<template>
  <div class="dev-code">
    <div class="dev-code__bar">
      <el-select v-model="currentRef" placeholder="分支" class="!w-220px" @change="onRefChange">
        <el-option
          v-for="item in branches"
          :key="item.name"
          :label="item.defaultBranch ? `${item.name}（默认）` : item.name"
          :value="item.name"
        />
      </el-select>
      <span class="dev-code__muted">共 {{ branches.length }} 个分支</span>
    </div>

    <el-tabs v-model="tab">
      <!-- 文件 -->
      <el-tab-pane label="文件" name="file">
        <div class="dev-code__body">
          <div class="dev-code__tree">
            <el-tree
              :props="{ label: 'name', isLeaf: 'leaf' }"
              :load="loadNode"
              lazy
              node-key="path"
              @node-click="openFile"
            />
          </div>
          <div class="dev-code__preview">
            <div v-if="!fileInfo" class="dev-code__muted">左侧选一个文件预览。</div>
            <template v-else>
              <div class="dev-code__file-head">
                <span>{{ fileInfo.path }}</span>
                <el-tag v-if="fileInfo.sensitive" size="small" type="warning">含敏感信息（已打码）</el-tag>
                <el-button
                  v-if="fileInfo.sensitive"
                  link
                  type="primary"
                  v-hasPermi="['channel:dev-code:secret']"
                  @click="showRaw"
                  >显示原文</el-button
                >
                <el-button link type="primary" @click="copyPath">复制路径</el-button>
                <el-link type="primary" :href="codeupUrl(fileInfo.path)" target="_blank"
                  >在 Codeup 中打开</el-link
                >
              </div>
              <div v-if="fileInfo.tooLarge" class="dev-code__muted">文件过大，请在 Codeup 中查看。</div>
              <img
                v-else-if="fileInfo.image && fileInfo.dataUrl"
                :src="fileInfo.dataUrl"
                class="dev-code__image"
              />
              <div v-else-if="fileInfo.binary" class="dev-code__muted">不支持预览（二进制文件）。</div>
              <pre v-else class="dev-code__code"><code>{{ withLineNumbers(fileInfo.content) }}</code></pre>
            </template>
          </div>
        </div>
      </el-tab-pane>

      <!-- 提交 -->
      <el-tab-pane label="提交" name="commit">
        <el-table v-loading="loadingCommits" :data="commits" size="small">
          <el-table-column label="SHA" width="100">
            <template #default="{ row }">
              <el-link type="primary" @click="openCommit(row)">{{ (row.sha || '').slice(0, 8) }}</el-link>
            </template>
          </el-table-column>
          <el-table-column label="说明" min-width="240" prop="message" show-overflow-tooltip />
          <el-table-column label="作者" width="140" prop="authorName" />
          <el-table-column label="时间" width="160">
            <template #default="{ row }">{{ formatDate(row.committedAt) }}</template>
          </el-table-column>
        </el-table>
        <div class="mt-8px flex justify-end">
          <el-button size="small" :disabled="commitPage <= 1" @click="changeCommitPage(-1)">上一页</el-button>
          <span class="dev-code__muted mx-8px">第 {{ commitPage }} 页</span>
          <el-button size="small" :disabled="commits.length < 20" @click="changeCommitPage(1)">下一页</el-button>
        </div>
      </el-tab-pane>

      <!-- 分支 -->
      <el-tab-pane label="分支" name="branch">
        <el-table :data="branches" size="small">
          <el-table-column label="分支" min-width="200">
            <template #default="{ row }">
              <span>{{ row.name }}</span>
              <el-tag v-if="row.defaultBranch" size="small" type="success" class="ml-5px">默认</el-tag>
              <el-tag v-if="row.protect" size="small" type="warning" class="ml-5px">保护</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="最近提交" min-width="240" prop="commitMessage" show-overflow-tooltip />
          <el-table-column label="提交人" width="120" prop="commitAuthor" />
          <el-table-column label="时间" width="160">
            <template #default="{ row }">{{ formatDate(row.committedDate) }}</template>
          </el-table-column>
          <el-table-column label="操作" align="center" width="90">
            <template #default="{ row }">
              <el-button link type="primary" @click="switchBranch(row)">查看</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <!-- 提交详情 -->
    <el-drawer v-model="commitVisible" :title="commitDetail?.commit?.sha?.slice(0, 8)" size="60%" append-to-body>
      <div v-if="commitDetail">
        <div class="dev-code__file-head">{{ commitDetail.commit.message }}</div>
        <div class="dev-code__muted">
          {{ commitDetail.commit.authorName }} · {{ formatDate(commitDetail.commit.committedAt) }} ·
          +{{ commitDetail.commit.additions }} / -{{ commitDetail.commit.deletions }}
        </div>
        <div v-if="commitDetail.message" class="dev-code__muted">{{ commitDetail.message }}</div>
        <el-table :data="commitDetail.files || []" size="small" class="mt-8px">
          <el-table-column label="文件" min-width="260">
            <template #default="{ row }">
              <el-link type="primary" @click="openDiff(row)">{{ row.path }}</el-link>
              <el-tag v-if="row.sensitive" size="small" type="warning" class="ml-5px">敏感</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="增删" align="right" width="120">
            <template #default="{ row }">+{{ row.additions }} / -{{ row.deletions }}</template>
          </el-table-column>
        </el-table>
        <div v-if="diffPatch !== null" class="mt-12px">
          <div class="dev-code__muted">{{ diffPath }}</div>
          <pre class="dev-code__code dev-code__diff"><code v-html="diffHtml"></code></pre>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { DevRepositoryApi } from '@/api/channel/devrepository'
import { formatDate } from '@/utils/formatTime'

defineOptions({ name: 'DevCodeTabs' })

const props = defineProps<{ repositoryId: number; defaultRef?: string | null; webUrl?: string | null }>()
const message = useMessage()

const tab = ref('file')
const currentRef = ref<string>()
const branches = ref<any[]>([])
const commits = ref<any[]>([])
const commitPage = ref(1)
const loadingCommits = ref(false)
const fileInfo = ref<any>()
const commitVisible = ref(false)
const commitDetail = ref<any>()
const diffPatch = ref<string | null>(null)
const diffPath = ref('')

const loadBranches = async () => {
  const list = (await DevRepositoryApi.branches(props.repositoryId)) ?? []
  branches.value = list
  currentRef.value =
    props.defaultRef || list.find((item: any) => item.defaultBranch)?.name || list[0]?.name
}
const onRefChange = async () => {
  fileInfo.value = undefined
  await loadCommits()
}
const loadCommits = async () => {
  if (!currentRef.value) return
  loadingCommits.value = true
  try {
    commits.value = (await DevRepositoryApi.commitPage(props.repositoryId, currentRef.value, commitPage.value)) ?? []
  } finally {
    loadingCommits.value = false
  }
}
const changeCommitPage = async (delta: number) => {
  commitPage.value += delta
  await loadCommits()
}
/** 目录懒加载：目录在前、文件在后 */
const loadNode = async (node: any, resolve: (rows: any[]) => void) => {
  const path = node.level === 0 ? '' : node.data.path
  try {
    const entries = (await DevRepositoryApi.tree(props.repositoryId, currentRef.value, path)) ?? []
    resolve(
      entries
        .map((item: any) => ({ ...item, leaf: !item.directory }))
        .sort((a: any, b: any) =>
          a.directory === b.directory ? a.name.localeCompare(b.name) : a.directory ? -1 : 1
        )
    )
  } catch (error) {
    resolve([])
  }
}
const openFile = async (node: any) => {
  if (node.directory) return
  fileInfo.value = await DevRepositoryApi.file(props.repositoryId, currentRef.value, node.path)
}
const showRaw = async () => {
  fileInfo.value = await DevRepositoryApi.fileRaw(props.repositoryId, currentRef.value, fileInfo.value.path)
  message.success('已显示原文（已留痕）')
}
const copyPath = async () => {
  await navigator.clipboard.writeText(fileInfo.value.path)
  message.success('已复制路径')
}
const codeupUrl = (path: string) =>
  props.webUrl ? `${props.webUrl}/blob/${currentRef.value ?? 'master'}/${path}` : '#'
const withLineNumbers = (content: string) =>
  (content ?? '')
    .split('\n')
    .map((line: string, index: number) => `${String(index + 1).padStart(5, ' ')}  ${line}`)
    .join('\n')
const openCommit = async (row: any) => {
  commitDetail.value = await DevRepositoryApi.commitDetail(props.repositoryId, row.sha)
  diffPatch.value = null
  commitVisible.value = true
}
const openDiff = async (row: any) => {
  const result = await DevRepositoryApi.commitDiff(props.repositoryId, commitDetail.value.commit.sha, row.path)
  diffPath.value = row.path
  diffPatch.value = result.patch ?? ''
}
const diffHtml = computed(() => {
  if (diffPatch.value === null) return ''
  return (diffPatch.value || '')
    .split('\n')
    .map((line) => {
      const escaped = line.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
      if (line.startsWith('+') && !line.startsWith('+++')) return `<span class="dev-code__add">${escaped}</span>`
      if (line.startsWith('-') && !line.startsWith('---')) return `<span class="dev-code__del">${escaped}</span>`
      return escaped
    })
    .join('\n')
})
const switchBranch = async (row: any) => {
  currentRef.value = row.name
  tab.value = 'file'
  fileInfo.value = undefined
  await loadCommits()
}

watch(
  () => props.repositoryId,
  async (id) => {
    if (!id) return
    fileInfo.value = undefined
    commitPage.value = 1
    await loadBranches()
    await loadCommits()
  },
  { immediate: true }
)
</script>

<style lang="scss" scoped>
.dev-code__bar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 8px;
}

.dev-code__muted {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.dev-code__body {
  display: flex;
  gap: 12px;
  height: 460px;
}

.dev-code__tree {
  width: 280px;
  overflow: auto;
  border-right: 1px solid var(--el-border-color-lighter);
}

.dev-code__preview {
  flex: 1;
  overflow: auto;
}

.dev-code__file-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
  font-weight: 500;
}

.dev-code__code {
  background: var(--el-fill-color-light);
  padding: 8px;
  border-radius: 4px;
  font-size: 12px;
  overflow: auto;
  max-height: 420px;
}

.dev-code__image {
  max-width: 100%;
}

.dev-code__diff {
  line-height: 1.4;
}

.dev-code__add {
  background: #e6ffed;
  display: block;
}

.dev-code__del {
  background: #ffeef0;
  display: block;
}
</style>
