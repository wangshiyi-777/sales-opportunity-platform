<template>
  <el-tab-pane name="business">
    <!-- 业务：深度分析结果 -->
    <div class="dev-card">
      <div class="dev-card__head">
        <span class="dev-card__title">深度分析</span>
        <span class="dev-detail__spacer"></span>
        <el-button size="small" :loading="deepRunning" @click="emit('runDeep', false)"
          >深度分析</el-button
        >
      </div>
      <div v-if="deepSummary.positioning" class="dev-subtitle">{{ deepSummary.positioning }}</div>
      <div v-else class="dev-subtitle">还没做深度分析 · 点「深度分析」</div>
      <div v-if="deepConcerns.length" class="dev-card">
        <div class="dev-card__title">疑点（{{ deepConcerns.length }}）</div>
        <div v-for="concern in deepConcerns" :key="concern.id" class="dev-concern">
          <div>
            <el-tag
              size="small"
              :type="
                concern.level === '高' ? 'danger' : concern.level === '中' ? 'warning' : 'info'
              "
              >{{ concern.level }}</el-tag
            >
            <span class="ml-5px">{{ concern.title }}</span>
            <el-link
              v-if="concern.evidence"
              type="primary"
              class="ml-5px"
              @click="emit('openEvidence', concern.evidence)"
              >{{ concern.evidence }}</el-link
            >
            <el-tag size="small" class="ml-5px" type="info">{{
              concernStatusLabel(concern.status)
            }}</el-tag>
          </div>
          <pre v-if="concern.snippet" class="dev-concern__code">{{ concern.snippet }}</pre>
          <div v-if="canWrite" class="mt-5px">
            <el-button size="small" @click="emit('handleConcern', concern, 'confirmed')"
              >确认是问题</el-button
            >
            <el-button size="small" @click="emit('handleConcern', concern, 'dismissed')"
              >不是问题</el-button
            >
            <el-button size="small" @click="emit('handleConcern', concern, 'converted')"
              >转待办</el-button
            >
          </div>
        </div>
      </div>
    </div>
  </el-tab-pane>
</template>

<script setup lang="ts">
/**
 * 仓库抽屉「业务」页签的深度分析结果区（从 DevRepositoryDrawer.vue 机械抽出，结构与类名原样搬）。
 * 报告 / 疑点由父组件算好传入，深度分析触发与疑点处置通过 emit 交回。
 */
defineOptions({ name: 'DevRepositoryBusinessPane' })

defineProps<{
  canWrite: boolean
  deepRunning: boolean
  deepSummary: any
  deepConcerns: any[]
}>()
const emit = defineEmits<{
  runDeep: [dryRun: boolean]
  openEvidence: [evidence: string]
  handleConcern: [concern: any, status: string]
}>()

const concernStatusLabel = (status?: string | null) =>
  ({ confirmed: '已确认', dismissed: '已忽略', converted: '已转待办' })[status ?? ''] ?? '待确认'
</script>

<style scoped lang="scss">
@use './drawer.scss';
</style>
