<template>
  <!-- 概况：4 张数字卡 + 1 张运行状态卡 -->
  <div class="dev-overview">
    <div class="dev-card dev-stat">
      <span class="dev-stat__label">待确认归属</span>
      <span class="dev-stat__value">{{ counts.pending ?? 0 }}</span>
      <span class="dev-stat__extra"
        >其中 {{ statusBar?.confidentCount ?? 0 }} 个 AI 有把握，可批量确认</span
      >
    </div>
    <div class="dev-card dev-stat">
      <span class="dev-stat__label">已挂项目</span>
      <span class="dev-stat__value">{{ counts.matched ?? 0 }}</span>
      <span class="dev-stat__extra">仓库总数 {{ counts.total ?? 0 }}</span>
    </div>
    <div class="dev-card dev-stat">
      <span class="dev-stat__label">分析队列</span>
      <span class="dev-stat__value dev-stat__queue"
        ><span>{{ statusBar?.queued ?? 0 }}<small>排队</small></span
        ><span>{{ statusBar?.analyzing ?? 0 }}<small>进行中</small></span></span
      >
      <span class="dev-stat__extra">{{
        statusBar?.queueEta ? `预计 ${statusBar.queueEta} 分析完` : '队列空闲'
      }}</span>
    </div>
    <div class="dev-card dev-stat">
      <span class="dev-stat__label">今日 AI 用量</span>
      <span class="dev-stat__value">{{ tokenUsedText }}<small>token</small></span>
      <span class="dev-stat__extra">{{ tokenBudgetText }}</span>
      <el-progress
        v-if="hasTokenBudget"
        :percentage="tokenPercent"
        :stroke-width="4"
        :show-text="false"
      />
    </div>
    <div class="dev-card dev-stat">
      <span class="dev-stat__label">仓库同步</span>
      <span class="dev-stat__value" style="font-size: 14px">
        <template v-if="statusBar?.runningSync"
          >同步中 {{ statusBar.runningSync.done }} / {{ statusBar.runningSync.total }} 页</template
        >
        <template v-else>{{ statusBar?.lastSync?.summary || '还没同步过' }}</template>
      </span>
      <span class="dev-stat__extra"
        ><span class="dev-link" @click="emit('openRunLog')">查看运行记录</span></span
      >
    </div>
  </div>
</template>

<script setup lang="ts">
import type { DevStatusBar } from '@/api/channel/devrunlog'

/** 代码仓库顶部 5 张概况卡（从 devrepository/index.vue 机械抽出，模板与样式零改动）。 */
defineOptions({ name: 'DevOverview' })

defineProps<{
  counts: Record<string, number>
  statusBar?: DevStatusBar
  tokenUsedText: string
  tokenPercent: number
  hasTokenBudget: boolean
  tokenBudgetText: string
  deepProgress?: Record<string, number>
}>()
const emit = defineEmits<{ openRunLog: [] }>()
</script>

<style scoped lang="scss">
.dev-overview {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 16px;
  margin-bottom: 16px;
}

.dev-overview .dev-card {
  min-height: 88px;
}

/* 「排队 / 进行中」两组计数各自成块，中间留 10px，避免读成「排队0」 */
.dev-overview .dev-stat__queue {
  display: inline-flex;
  gap: 10px;
  align-items: baseline;
}
</style>
