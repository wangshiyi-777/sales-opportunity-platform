<template>
  <div class="dev-code">
    <!-- 文件 -->
    <template v-if="mode === 'file'">
      <div class="dev-code__body">
        <div class="dev-code__tree">
          <el-input
            v-model="treeFilter"
            size="small"
            placeholder="定位文件"
            clearable
            class="mb-8px"
          />
          <el-tree
            :key="currentRef"
            ref="treeRef"
            :props="{ label: 'name', isLeaf: 'leaf' }"
            :load="loadNode"
            :filter-node-method="filterNode"
            lazy
            node-key="path"
            highlight-current
            @node-click="openFile"
          />
        </div>
        <div class="dev-code__preview">
          <div v-if="!fileInfo" class="dev-code__muted">左侧选一个文件预览；默认显示 README。</div>
          <template v-else>
            <div class="dev-code__crumb">
              <el-link
                v-for="(part, index) in breadcrumb"
                :key="part.path"
                type="primary"
                class="mr-5px"
                @click="
                  openFile({ path: part.path, directory: Number(index) < breadcrumb.length - 1 })
                "
                >{{ part.name }}</el-link
              >
              <span v-if="breadcrumb.length" class="dev-code__muted">/</span>
            </div>
            <div class="dev-code__file-head">
              <span>{{ fileInfo.path }}</span>
              <span v-if="fileInfo.size" class="dev-code__muted">{{
                formatBytes(fileInfo.size)
              }}</span>
              <span v-if="fileInfo.lines" class="dev-code__muted">{{ fileInfo.lines }} 行</span>
              <el-tag v-if="fileInfo.sensitive" size="small" type="warning"
                >含敏感信息（已打码 {{ fileInfo.redacted }} 处）</el-tag
              >
              <el-button
                v-if="fileInfo.sensitive"
                link
                type="primary"
                v-hasPermi="['channel:dev-code:secret']"
                @click="showRaw"
                >查看原文（会留痕）</el-button
              >
              <el-button link type="primary" @click="copyPath">复制路径</el-button>
              <el-link type="primary" :href="codeupUrl(fileInfo.path)" target="_blank"
                >在 Codeup 打开 ↗</el-link
              >
            </div>
            <div v-if="fileInfo.tooLarge" class="dev-code__muted">
              文件较大，仅显示前 {{ MAX_LINES }} 行 ·
              <el-link type="primary" :href="codeupUrl(fileInfo.path)" target="_blank"
                >在 Codeup 打开完整文件</el-link
              >
            </div>
            <img
              v-else-if="fileInfo.image && fileInfo.dataUrl"
              :src="fileInfo.dataUrl"
              class="dev-code__image"
            />
            <div v-else-if="fileInfo.binary" class="dev-code__muted">
              不支持预览（二进制文件）·
              <el-link type="primary" :href="codeupUrl(fileInfo.path)" target="_blank"
                >在 Codeup 打开</el-link
              >
            </div>
            <MarkdownView
              v-else-if="isMarkdown(fileInfo.path)"
              :content="fileInfo.content"
              class="dev-code__md"
            />
            <div v-else class="dev-code__code">
              <div class="dev-code__gutter">
                <div v-for="n in lineCount" :key="n">{{ n }}</div>
              </div>
              <pre class="dev-code__src"><code v-html="highlighted"></code></pre>
            </div>
          </template>
        </div>
      </div>
    </template>

    <!-- 提交 -->
    <template v-else-if="mode === 'commit'">
      <el-table v-loading="loadingCommits" :data="commits" size="small" @row-click="openCommit">
        <el-table-column label="说明" min-width="300">
          <template #default="{ row }">
            <div>{{ (row.message || '').split('\n')[0] }}</div>
            <div class="dev-code__muted">{{ row.authorName }}</div>
          </template>
        </el-table-column>
        <el-table-column label="时间" width="140">
          <template #default="{ row }">
            <el-tooltip :content="fullTime(row.committedAt)" placement="top">
              <span>{{ relativeTime(row.committedAt) }}</span>
            </el-tooltip>
          </template>
        </el-table-column>
        <el-table-column label="SHA" width="100">
          <template #default="{ row }">
            <el-link type="primary" @click.stop="copySha(row.sha)">{{
              (row.sha || '').slice(0, 8)
            }}</el-link>
          </template>
        </el-table-column>
        <el-table-column label="增删" align="right" width="120">
          <template #default="{ row }"
            >+{{ row.additions ?? 0 }} / -{{ row.deletions ?? 0 }}</template
          >
        </el-table-column>
      </el-table>
      <div class="mt-8px flex justify-end">
        <el-button size="small" :disabled="commitPage <= 1" @click="changeCommitPage(-1)"
          >上一页</el-button
        >
        <span class="dev-code__muted mx-8px">第 {{ commitPage }} 页</span>
        <el-button size="small" :disabled="commits.length < 20" @click="changeCommitPage(1)"
          >下一页</el-button
        >
      </div>

      <div v-if="commitDetail" class="dev-code__commit-detail">
        <!-- 0.5px 切线替代原生分隔线，SHA 走等宽字体 -->
        <div class="dev-code__detail-rule"></div>
        <div class="dev-code__file-head">
          <b class="dev-code__sha">{{ commitDetail.commit?.sha?.slice(0, 8) }}</b>
          {{ commitDetail.commit?.message }}
          <el-button link type="primary" @click="commitDetail = undefined">收起</el-button>
        </div>
        <div class="dev-code__muted">
          {{ commitDetail.commit?.authorName }} · {{ fullTime(commitDetail.commit?.committedAt) }} ·
          +{{ commitDetail.commit?.additions }} / -{{ commitDetail.commit?.deletions }}
        </div>
        <div class="dev-code__commit-body">
          <div class="dev-code__commit-files">
            <div
              v-for="file in commitDetail.files || []"
              :key="file.path"
              class="dev-code__commit-file"
              :class="{ 'is-active': file.path === diffPath }"
              @click="openDiff(file)"
            >
              <span>{{ file.path }}</span>
              <span class="dev-code__muted">+{{ file.additions }} / -{{ file.deletions }}</span>
            </div>
          </div>
          <div class="dev-code__commit-diff">
            <pre v-if="diffPatch !== null" class="dev-code__diff" v-html="diffHtml"></pre>
            <div v-else class="dev-code__muted">左侧选一个文件看差异</div>
          </div>
        </div>
      </div>
    </template>

    <!-- 分支 -->
    <template v-else>
      <el-input
        v-model="branchSearch"
        size="small"
        placeholder="搜索分支"
        clearable
        class="!w-240px mb-8px"
        @keyup.enter="loadBranches"
        @clear="loadBranches"
      />
      <el-table :data="sortedBranches" size="small">
        <el-table-column label="分支" min-width="220">
          <template #default="{ row }">
            <span :class="{ 'dev-code__inactive': isInactive(row) }">{{ row.name }}</span>
            <el-tag v-if="row.defaultBranch" size="small" type="success" class="ml-5px"
              >默认</el-tag
            >
            <el-tag v-if="row.protect" size="small" type="warning" class="ml-5px">保护</el-tag>
            <el-tag v-if="isInactive(row)" size="small" type="info" class="ml-5px">不活跃</el-tag>
          </template>
        </el-table-column>
        <el-table-column
          label="最近提交"
          min-width="220"
          prop="commitMessage"
          show-overflow-tooltip
        />
        <el-table-column label="提交人" width="110" prop="commitAuthor" />
        <el-table-column label="时间" width="130">
          <template #default="{ row }">{{ relativeTime(row.committedDate) }}</template>
        </el-table-column>
        <el-table-column label="操作" align="center" width="150">
          <template #default="{ row }">
            <el-button link type="primary" @click="switchBranch(row, 'file')">看文件</el-button>
            <el-button link type="primary" @click="switchBranch(row, 'commit')">看提交</el-button>
          </template>
        </el-table-column>
      </el-table>
    </template>
  </div>
</template>

<script setup lang="ts">
import hljs from 'highlight.js/lib/core'
import java from 'highlight.js/lib/languages/java'
import typescript from 'highlight.js/lib/languages/typescript'
import javascript from 'highlight.js/lib/languages/javascript'
import xml from 'highlight.js/lib/languages/xml'
import sql from 'highlight.js/lib/languages/sql'
import json from 'highlight.js/lib/languages/json'
import yaml from 'highlight.js/lib/languages/yaml'
import css from 'highlight.js/lib/languages/css'
import scss from 'highlight.js/lib/languages/scss'
import python from 'highlight.js/lib/languages/python'
import go from 'highlight.js/lib/languages/go'
import bash from 'highlight.js/lib/languages/bash'
import markdown from 'highlight.js/lib/languages/markdown'
import MarkdownView from '@/components/MarkdownView/index.vue'
import { DevRepositoryApi } from '@/api/channel/devrepository'
import { fullTime, relativeTime, formatBytes } from '../dev/devLabels'
import { copyPlainText } from '../components/useChannelFormat'

defineOptions({ name: 'DevCodeTabs' })

const props = defineProps<{
  repositoryId: number
  mode: 'file' | 'commit' | 'branch'
  currentRef?: string
  branches?: any[]
  webUrl?: string | null
  /** 从别处跳过来时要打开的文件 */
  openPath?: string
}>()
const emit = defineEmits(['switch-ref', 'switch-mode'])

// 只注册常用语言：全量 import 会把一百多种语言打进包里
hljs.registerLanguage('java', java)
hljs.registerLanguage('typescript', typescript)
hljs.registerLanguage('javascript', javascript)
hljs.registerLanguage('xml', xml)
hljs.registerLanguage('sql', sql)
hljs.registerLanguage('json', json)
hljs.registerLanguage('yaml', yaml)
hljs.registerLanguage('css', css)
hljs.registerLanguage('scss', scss)
hljs.registerLanguage('python', python)
hljs.registerLanguage('go', go)
hljs.registerLanguage('bash', bash)
hljs.registerLanguage('markdown', markdown)

const message = useMessage()
const MAX_LINES = 3000

const treeRef = ref()
const treeFilter = ref('')
const commits = ref<any[]>([])
const commitPage = ref(1)
const loadingCommits = ref(false)
const fileInfo = ref<any>()
const commitDetail = ref<any>()
const diffPatch = ref<string | null>(null)
const diffPath = ref('')
const branchSearch = ref('')

const currentRef = computed(() => props.currentRef)
const branches = computed(() => props.branches ?? [])

const sortedBranches = computed(() => {
  const list = [...branches.value]
  return list.sort((a, b) => (a.defaultBranch === b.defaultBranch ? 0 : a.defaultBranch ? -1 : 1))
})
const isInactive = (row: any) => {
  if (!row.committedDate) return false
  return Date.now() - new Date(row.committedDate).getTime() > 90 * 24 * 3600 * 1000
}

const lineCount = computed(() => {
  const content = fileInfo.value?.content ?? ''
  return Math.min(content.split('\n').length, MAX_LINES)
})
const isMarkdown = (path: string) => /\.(md|markdown)$/i.test(path || '')
const breadcrumb = computed(() => {
  const path = fileInfo.value?.path ?? ''
  const parts = path.split('/').filter(Boolean)
  return parts.map((name: string, index: number) => ({
    name,
    path: parts.slice(0, index + 1).join('/')
  }))
})
const highlighted = computed(() => {
  const content = fileInfo.value?.content ?? ''
  const lines = content.split('\n').slice(0, MAX_LINES).join('\n')
  const ext = (fileInfo.value?.path ?? '').split('.').pop()?.toLowerCase() ?? ''
  const langMap: Record<string, string> = {
    java: 'java',
    ts: 'typescript',
    vue: 'xml',
    js: 'javascript',
    sql: 'sql',
    xml: 'xml',
    json: 'json',
    yml: 'yaml',
    yaml: 'yaml',
    html: 'xml',
    css: 'css',
    scss: 'scss',
    py: 'python',
    go: 'go',
    sh: 'bash',
    md: 'markdown'
  }
  const lang = langMap[ext]
  // 认不出的扩展名就不高亮，别用 highlightAuto 逐个语言去试（3000 行会卡）
  try {
    if (lang && hljs.getLanguage(lang)) {
      return hljs.highlight(lines, { language: lang }).value
    }
  } catch {
    /* 落到转义 */
  }
  return lines.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
})

watch(treeFilter, (value) => treeRef.value?.filter(value))
const filterNode = (value: string, data: any) =>
  !value || (data.name ?? '').toLowerCase().includes(value.toLowerCase())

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
  } catch {
    resolve([])
  }
}

const openFile = async (node: any) => {
  if (node.directory) return
  fileInfo.value = await DevRepositoryApi.file(props.repositoryId, currentRef.value, node.path)
}
/** 打开 README（概览/进入文件页签时默认显示） */
const openReadme = async () => {
  for (const name of ['README.md', 'readme.md', 'README.MD', 'README']) {
    try {
      const info = await DevRepositoryApi.file(props.repositoryId, currentRef.value, name)
      if (info && !info.error) {
        fileInfo.value = info
        return
      }
    } catch {
      /* 试下一个 */
    }
  }
}
const showRaw = async () => {
  await message.confirm('查看未打码原文会记录一条访问事件，确认继续？')
  fileInfo.value = await DevRepositoryApi.fileRaw(
    props.repositoryId,
    currentRef.value,
    fileInfo.value.path
  )
  message.success('已显示原文（已留痕）')
}
const copyPath = async () => {
  const ok = await copyPlainText(fileInfo.value.path)
  if (ok) message.success('已复制路径')
  else message.warning('浏览器不允许复制，请手动选择文字')
}
const codeupUrl = (path: string) =>
  props.webUrl ? `${props.webUrl}/blob/${currentRef.value ?? 'master'}/${path}` : '#'

const loadCommits = async () => {
  if (!currentRef.value) return
  loadingCommits.value = true
  try {
    commits.value =
      (await DevRepositoryApi.commitPage(props.repositoryId, currentRef.value, commitPage.value)) ??
      []
  } finally {
    loadingCommits.value = false
  }
}
const changeCommitPage = async (delta: number) => {
  commitPage.value += delta
  await loadCommits()
}
const copySha = async (sha: string) => {
  const ok = await copyPlainText(sha)
  if (ok) message.success('已复制 SHA')
  else message.warning('浏览器不允许复制，请手动选择文字')
}
const openCommit = async (row: any) => {
  commitDetail.value = await DevRepositoryApi.commitDetail(props.repositoryId, row.sha)
  diffPatch.value = null
  diffPath.value = ''
  const first = commitDetail.value?.files?.[0]
  if (first) await openDiff(first)
}
const openDiff = async (row: any) => {
  const result = await DevRepositoryApi.commitDiff(
    props.repositoryId,
    commitDetail.value.commit.sha,
    row.path
  )
  diffPath.value = row.path
  diffPatch.value = result.patch ?? ''
}
const diffHtml = computed(() => {
  if (diffPatch.value === null) return ''
  return (diffPatch.value || '')
    .split('\n')
    .map((line) => {
      const escaped = line.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
      if (line.startsWith('+') && !line.startsWith('+++'))
        return `<span class="dev-code__add">${escaped}</span>`
      if (line.startsWith('-') && !line.startsWith('---'))
        return `<span class="dev-code__del">${escaped}</span>`
      if (line.startsWith('@@')) return `<span class="dev-code__hunk">${escaped}</span>`
      return escaped
    })
    .join('\n')
})

const loadBranches = async () => {
  emit('switch-ref', currentRef.value)
}
const switchBranch = (row: any, mode: string) => {
  emit('switch-ref', row.name)
  emit('switch-mode', mode)
}

const init = async () => {
  if (props.mode === 'commit') {
    await loadCommits()
  } else if (props.mode === 'file') {
    await openReadme()
  }
}
watch(() => props.mode, init)
// 从审查问题 / 功能清单跳过来：打开指定文件
watch(
  () => props.openPath,
  async (path) => {
    if (path && props.mode === 'file') {
      await openFile({ path })
    }
  },
  { immediate: true }
)
watch(
  () => [props.repositoryId, props.currentRef] as const,
  async ([id, ref2], old) => {
    if (!id) return
    if (old && old[1] !== ref2) {
      // 切分支：树重建（:key），文件重新按新分支取
      const path = fileInfo.value?.path
      fileInfo.value = undefined
      commitPage.value = 1
      await loadCommits()
      if (props.mode === 'file') {
        if (path) {
          fileInfo.value = await DevRepositoryApi.file(
            props.repositoryId,
            currentRef.value,
            path
          ).catch(() => undefined)
        }
        if (!fileInfo.value) await openReadme()
      }
    } else if (old && old[0] !== id) {
      fileInfo.value = undefined
      commitPage.value = 1
      await init()
    }
  },
  { immediate: true }
)

defineExpose({ openFile, openReadme })
</script>

<style lang="scss" scoped>
/* 提交详情：0.5px 切线 + 等宽 SHA，夜间随令牌 */
.dev-code__detail-rule {
  height: 0;
  margin: 10px 0;
  border-top: 0.5px solid var(--ap-line, var(--el-border-color-lighter));
}

.dev-code__sha {
  font-family: var(--ap-font-num, ui-monospace, monospace);
  font-weight: 500;
  color: var(--ap-cobalt, var(--el-color-primary));
}

.dev-code__body {
  display: flex;
  gap: 12px;
  height: 520px;
}

.dev-code__tree {
  width: 280px;
  overflow: auto;
  border-right: 1px solid var(--el-border-color-lighter);
  padding-right: 8px;
}

.dev-code__preview {
  flex: 1;
  overflow: auto;
}

.dev-code__crumb {
  margin-bottom: 4px;
  font-size: 12px;
}

.dev-code__file-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
  font-weight: 500;
  flex-wrap: wrap;
}

.dev-code__muted {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.dev-code__code {
  display: flex;
  background: var(--el-fill-color-light);
  border-radius: 4px;
  font-size: 12px;
  font-family: var(--el-font-family-monospace, monospace);
  max-height: 460px;
  overflow: auto;
}

.dev-code__gutter {
  padding: 8px 6px;
  text-align: right;
  color: var(--el-text-color-placeholder);
  user-select: none;
  border-right: 1px solid var(--el-border-color-lighter);
  position: sticky;
  left: 0;
  background: var(--el-fill-color-light);
}

.dev-code__src {
  margin: 0;
  padding: 8px;
  flex: 1;
  overflow: visible;
}

.dev-code__image {
  max-width: 100%;
}

.dev-code__md {
  max-height: 460px;
  overflow: auto;
}

.dev-code__commit-body {
  display: flex;
  gap: 12px;
  margin-top: 8px;
  max-height: 460px;
}

.dev-code__commit-files {
  width: 300px;
  overflow: auto;
  border-right: 1px solid var(--el-border-color-lighter);
}

.dev-code__commit-file {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  padding: 6px 8px;
  cursor: pointer;
  font-size: 12px;
}

.dev-code__commit-file.is-active {
  background: var(--el-fill-color-light);
}

.dev-code__commit-diff {
  flex: 1;
  overflow: auto;
}

.dev-code__diff {
  margin: 0;
  font-size: 12px;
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

.dev-code__hunk {
  background: var(--el-fill-color);
  color: var(--el-text-color-secondary);
  display: block;
}

.dev-code__inactive {
  color: var(--el-text-color-placeholder);
}
</style>
