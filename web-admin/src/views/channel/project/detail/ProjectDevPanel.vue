<template>
  <section v-if="isGroupTab('dev')" id="opp-section-dev" class="opp-section">
    <div class="opp-section__head">
      <span class="opp-section__title">研发 {{ devRepos.length }}</span>
      <span class="opp-section__actions">
        <el-button
          link
          type="primary"
          size="small"
          v-hasPermi="['channel:project-dev:update']"
          @click="emit('attach')"
        >
          挂仓库
        </el-button>
      </span>
    </div>
    <template v-if="devRepos.length">
      <div class="dev-tab__summary">
        <span>{{ devRepos.length }} 个仓库</span>
        <span
          >本周提交 <b>{{ devSummary.weekCommits ?? 0 }}</b> 次</span
        >
        <span
          >打开的合并请求 <b>{{ devSummary.openChangeRequests ?? 0 }}</b></span
        >
        <span
          >待处理问题 <b>{{ devSummary.openIssues ?? 0 }}</b
          ><template v-if="devSummary.blockerIssues"
            >（严重 {{ devSummary.blockerIssues }}）</template
          ></span
        >
      </div>

      <div v-for="group in devRepoGroups" :key="group.role" class="dev-group">
        <div class="dev-group__title">
          {{ group.role }}
          <el-tag size="small" type="info">{{ group.items.length }}</el-tag>
        </div>
        <div v-for="repo in group.items" :key="repo.id" class="dev-repo">
          <div class="dev-repo__head">
            <el-link type="primary" @click="emit('repo', repo)">{{ repo.name }}</el-link>
            <el-tag v-if="repo.role" size="small">{{ repo.role }}</el-tag>
            <el-tag size="small" :type="matchStatusTag(repo.matchStatus)">{{
              matchStatusLabel(repo.matchStatus)
            }}</el-tag>
            <span class="text-[var(--el-text-color-secondary)]">{{
              repo.oneLine || repo.pathWithNamespace
            }}</span>
            <span class="dev-tab__spacer"></span>
            <el-button size="small" link type="primary" @click="emit('repo', repo)">详情</el-button>
          </div>
          <div class="text-[var(--el-text-color-secondary)]">
            最近活动 {{ relativeTime(repo.lastActivityAt) }}
            <template v-if="repo.lastCommitter"> · {{ repo.lastCommitter }}</template>
          </div>
        </div>
      </div>

      <div v-if="devRecentCommits.length" class="dev-tab__block">
        <div class="dev-tab__block-title">最近提交</div>
        <div v-for="commit in devRecentCommits" :key="commit.sha" class="dev-tab__commit">
          <el-tag size="small" type="info">{{ commit.repositoryName }}</el-tag>
          <span class="dev-repo__sha">{{ (commit.sha || '').slice(0, 8) }}</span>
          {{ commit.message }}
          <span class="text-[var(--el-text-color-secondary)]"
            >{{ commit.author_name }} · {{ relativeTime(commit.committed_at) }}</span
          >
        </div>
      </div>

      <div v-if="scopeSummary" class="dev-tab__block">
        <div class="dev-tab__block-title">交付对照（对照合同范围）</div>
        <div>
          已实现 <b>{{ scopeSummary.implemented ?? 0 }}</b> / 部分
          <b>{{ scopeSummary.partial ?? 0 }}</b> / 没看到 <b>{{ scopeSummary.missing ?? 0 }}</b> /
          超范围 <b>{{ scopeSummary.extra ?? 0 }}</b>
          <el-link type="primary" class="ml-8px" @click="emit('scope')">逐条看</el-link>
        </div>
      </div>

      <div v-if="recentActions.length" class="dev-tab__block">
        <div class="dev-tab__block-title">最近动作</div>
        <div v-for="item in recentActions" :key="item.id" class="dev-tab__action">
          <el-tag size="small" :type="item.category === 'operation' ? 'warning' : 'info'">{{
            actionLabel(item.action || item.type)
          }}</el-tag>
          <span>{{ item.summary || item.error || '—' }}</span>
          <span class="dev-tab__muted">{{ relativeTime(item.startedTime) }}</span>
        </div>
      </div>

      <div v-if="devIssues.length" class="dev-tab__block">
        <div class="dev-tab__block-title">待处理问题</div>
        <div v-for="issue in devIssues" :key="issue.id" class="dev-tab__issue">
          <el-tag size="small" :type="severityTag(issue.severity)">{{
            severityLabel(issue.severity)
          }}</el-tag>
          <el-tag size="small" type="info">{{ issue.repositoryName }}</el-tag>
          <span>{{ issue.title }}</span>
          <el-link
            type="primary"
            @click="emit('repo', { id: issue.repository_id, name: issue.repositoryName })"
            >{{ issue.file_path
            }}<template v-if="issue.line_start">:{{ issue.line_start }}</template></el-link
          >
        </div>
      </div>
    </template>
  </section>
</template>

<script setup lang="ts">
import {
  actionLabel,
  matchStatusLabel,
  matchStatusTag,
  relativeTime,
  severityLabel,
  severityTag
} from '../../dev/devLabels'

/** 记录组「研发」段：仓库分组、最近提交、交付对照、最近动作、待处理问题。数据加载在父组件。 */
defineOptions({ name: 'ProjectDevPanel' })

const props = defineProps<{
  isGroupTab: (tab: string) => boolean
  devRepos: any[]
  devSummary: Record<string, any>
  devRecentCommits: any[]
  devIssues: any[]
  recentActions: any[]
  scopeSummary?: Record<string, number>
}>()
const emit = defineEmits<{
  attach: []
  repo: [repo: any]
  scope: []
}>()

/** 研发页签按角色分组 */
const devRepoGroups = computed(() => {
  const groups = new Map<string, any[]>()
  for (const repo of props.devRepos) {
    const role = repo.role || '未分类'
    if (!groups.has(role)) {
      groups.set(role, [])
    }
    groups.get(role)!.push(repo)
  }
  return Array.from(groups.entries()).map(([role, items]) => ({ role, items }))
})
</script>

<style scoped src="./section.css"></style>
