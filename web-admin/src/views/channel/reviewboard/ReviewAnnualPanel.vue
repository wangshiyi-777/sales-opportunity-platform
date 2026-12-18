<template>
  <section class="card">
    <div class="card-head"><b>年度目标</b></div>
    <div v-if="annualRows.length === 0" class="muted-line">还没设目标，去「年度目标」设一下。</div>
    <div v-for="row in annualRows" :key="row.userId ?? row.channelPartyId ?? 0" class="line">
      <span class="line__main">{{ row.userName || row.channelName || '全公司' }}</span>
      <span class="line__side">
        签 {{ formatWan(row.signedAmount) }} / 收 {{ formatWan(row.receivedAmount) }}
      </span>
    </div>
    <el-button
      link
      type="primary"
      size="small"
      class="mt-6px"
      @click="router.push({ path: '/channel/review-detail', query: { tab: 'annual-target' } })"
    >
      设置年度目标
    </el-button>
  </section>
</template>

<script setup lang="ts">
import { useRouter } from 'vue-router'
import { formatWan } from '../components/useChannelFormat'
import type { AnnualTargetProgress } from '@/api/channel/annualtarget'

/** 复盘右侧「年度目标」卡（从 reviewboard/index.vue 机械抽出，结构与类名原样搬）。 */
defineOptions({ name: 'ReviewAnnualPanel' })

defineProps<{ annualRows: AnnualTargetProgress[] }>()
const router = useRouter()
</script>

<style scoped lang="scss">
.card {
  padding: 12px;
  margin-bottom: 12px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
}

.card-head {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 8px;
}

.line {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
  padding: 4px 0;
  font-size: 13px;

  &__side {
    flex-shrink: 0;
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }
}

.muted-line {
  padding: 6px 0;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

html[data-ui-edition='liquid'] .card {
  padding: 12px 0 0;
  margin-bottom: 12px;
  border: 0;
  border-top: 1px solid var(--line);
  border-radius: 0;
}

html[data-ui-edition='liquid'] .card-head b {
  font-size: 15px;
  font-weight: 600;
  color: var(--tx);
}

html[data-ui-edition='liquid'] .muted-line,
html[data-ui-edition='liquid'] .line__side {
  color: var(--tx3);
}
</style>
