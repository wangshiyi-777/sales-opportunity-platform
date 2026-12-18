<template>
  <!-- 头部：固定 -->
  <div class="dev-detail__header">
    <div class="dev-detail__title-row">
      <span class="dev-detail__name">{{ repository.name }}</span>
      <el-tag v-if="repository.role" size="small">{{ repository.role }}</el-tag>
      <el-tag size="small" :type="matchStatusTag(repository.matchStatus)">{{
        matchStatusLabel(repository.matchStatus)
      }}</el-tag>
      <span class="dev-detail__spacer"></span>
      <el-button-group v-if="navList && navList.length">
        <el-button size="small" :disabled="!hasPrev" @click="emit('goPrev')">‹ 上一个</el-button>
        <span class="dev-detail__nav-idx">{{ navIndex + 1 }}/{{ navList.length }}</span>
        <el-button size="small" :disabled="!hasNext" @click="emit('goNext')">下一个 ›</el-button>
      </el-button-group>
      <el-button link @click="emit('close')">关闭</el-button>
    </div>
    <div class="dev-detail__sub">
      {{ repository.pathWithNamespace }} · 默认分支 {{ repository.defaultBranch || '—' }} · 最近活动
      {{ relativeTime(repository.lastActivityAt) }}
      <el-link
        v-if="repository.webUrl"
        type="primary"
        :href="repository.webUrl"
        target="_blank"
        class="ml-5px"
        >在 Codeup 打开 ↗</el-link
      >
      <span class="ml-8px">
        本地副本：<el-tag size="small" :type="mirrorStatusTag(repository.mirrorStatus)">{{
          mirrorStatusLabel(repository.mirrorStatus)
        }}</el-tag>
        <span v-if="repository.mirrorStatus === 'ready'" class="dev-detail__muted">
          · {{ formatBytes(repository.mirrorSize) }} ·
          {{ relativeTime(repository.mirrorSyncedAt) }}更新</span
        >
        <span v-else-if="repository.mirrorError" class="dev-detail__muted">
          · {{ repository.mirrorError }}</span
        >
        <el-button v-if="canSetting" link type="primary" @click="emit('reclone')"
          >重新克隆</el-button
        >
      </span>
    </div>
    <!-- 归属 -->
    <div class="dev-detail__own">
      <template v-if="repository.projectName">
        <b>归属：</b>{{ repository.projectName }}
        <el-button v-if="canWrite" link type="primary" @click="emit('switchTab', 'suggest')"
          >更换</el-button
        >
        <el-button v-if="canWrite" link type="danger" @click="emit('detach')">解除</el-button>
      </template>
      <template v-else-if="topSuggestion">
        <b>归属：</b>未挂项目 · AI 推荐 <b>{{ topSuggestion.candidateName }}</b>
        <span v-if="topSuggestion.aiConfidence" class="dev-detail__muted"
          >（{{ (Number(topSuggestion.aiConfidence) * 100).toFixed(0) }}%）</span
        >
        <el-button
          v-if="canWrite"
          link
          type="primary"
          @click="emit('confirmSuggestion', topSuggestion)"
          >确认</el-button
        >
        <el-button link type="primary" @click="emit('switchTab', 'suggest')">看全部推荐</el-button>
      </template>
      <template v-else>
        <b>归属：</b>未挂项目
        <el-button link type="primary" @click="emit('switchTab', 'suggest')">去挂项目</el-button>
      </template>
      <span class="dev-detail__spacer"></span>
      <el-dropdown v-if="canWrite" @command="(c) => emit('more', c)">
        <el-button size="small">更多 ▾</el-button>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item command="analyze">重新分析</el-dropdown-item>
            <el-dropdown-item command="suggest">重新推荐</el-dropdown-item>
            <el-dropdown-item command="shelved">搁置</el-dropdown-item>
            <el-dropdown-item command="ignored">忽略</el-dropdown-item>
            <el-dropdown-item command="internal">设为内部项目</el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </div>
  </div>
</template>

<script setup lang="ts">
import type { DevRepository } from '@/api/channel/devrepository'
import {
  matchStatusLabel,
  matchStatusTag,
  mirrorStatusLabel,
  mirrorStatusTag,
  relativeTime,
  formatBytes
} from '../dev/devLabels'

/**
 * 仓库抽屉头部（从 DevRepositoryDrawer.vue 机械抽出，结构与类名原样搬）：名称 / 状态 / 上一·下一个 /
 * 默认分支 / 本地副本 / 归属与更多操作。动作全部通过 emit 交回父组件。
 */
defineOptions({ name: 'DevRepositoryDrawerHeader' })

defineProps<{
  repository: DevRepository
  navList?: DevRepository[]
  navIndex: number
  hasPrev: boolean
  hasNext: boolean
  canWrite: boolean
  canSetting: boolean
  topSuggestion?: any
}>()
const emit = defineEmits<{
  close: []
  goPrev: []
  goNext: []
  reclone: []
  switchTab: [name: string]
  detach: []
  confirmSuggestion: [item: any]
  more: [command: string]
  noop: []
}>()
</script>

<style scoped lang="scss">
@use './drawer.scss';
</style>
