<template>
  <!-- 文件 / 提交（分支选择已并入文件、提交页签；合并请求与审查并入提交页签） -->
  <el-tab-pane label="文件" name="file">
    <DevCodeTabs
      v-if="canViewCode"
      ref="codeRef"
      :repository-id="repository.id"
      mode="file"
      :current-ref="currentRef"
      :branches="branches"
      :web-url="repository.webUrl"
      :open-path="pendingFile"
      @switch-ref="(r) => emit('switchRef', r)"
      @switch-mode="(m) => emit('switchMode', m)"
    />
    <el-empty v-else description="需要源码查看权限" :image-size="60" />
  </el-tab-pane>
  <el-tab-pane label="提交" name="commit">
    <DevCodeTabs
      v-if="canViewCode"
      :repository-id="repository.id"
      mode="commit"
      :current-ref="currentRef"
      :branches="branches"
      :web-url="repository.webUrl"
      @switch-ref="(r) => emit('switchRef', r)"
    />
    <el-empty v-else description="需要源码查看权限" :image-size="60" />
    <div class="dev-detail__section">
      <div class="dev-detail__block-title">合并请求与审查</div>
      <DevChangeReview
        :repository-id="repository.id"
        @open-file="(i) => emit('openIssueFile', i)"
      />
    </div>
  </el-tab-pane>
</template>

<script setup lang="ts">
import type { DevRepository } from '@/api/channel/devrepository'
import DevCodeTabs from './DevCodeTabs.vue'
import DevChangeReview from './DevChangeReview.vue'

/**
 * 仓库抽屉「文件 / 提交」两个页签（从 DevRepositoryDrawer.vue 机械抽出，结构与类名原样搬）：
 * 文件浏览、提交与合并请求审查。分支与待打开文件由父组件传入，切换动作通过 emit 交回。
 */
defineOptions({ name: 'DevRepositoryFileTabs' })

defineProps<{
  repository: DevRepository
  canViewCode: boolean
  currentRef?: string
  branches?: any[]
  pendingFile?: string
  codeRef?: any
}>()
const emit = defineEmits<{
  switchRef: [ref: string]
  switchMode: [mode: string]
  openIssueFile: [issue: any]
}>()
</script>

<style scoped lang="scss">
@use './drawer.scss';
</style>
