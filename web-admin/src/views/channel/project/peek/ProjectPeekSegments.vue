<!--
  速览·四段进度（七期 A-13 从 ProjectQuickPeekDrawer 拆出）

  左侧「谈 / 签 / 交付 / 收」四段，每段一根 5px 微轨 + 段名。
  段状态与看板列表同一份口径（done / doing / stuck / todo），
  所以看板上颜色变了，这里不用再改一遍。
-->
<template>
  <section class="peek-block">
    <div class="peek-block__head">
      <span class="peek-block__label"><ChIcon name="layers" :size="13" />走到哪了</span>
      <ChBadge v-if="peek?.stageLabel" tone="cobalt" icon="ring" :progress="progress">
        {{ peek.stageLabel }}
      </ChBadge>
    </div>
    <div class="peek-segments">
      <div
        v-for="step in segments"
        :key="step.key"
        class="peek-segments__item"
        :class="'is-' + (peek?.segments?.[step.key] ?? 'todo')"
      >
        <span class="peek-segments__bar"></span>
        <span class="peek-segments__label">{{ step.label }}</span>
      </div>
    </div>
    <div v-if="peek?.currentMilestone" class="peek-segments__milestone">
      <span class="peek-segments__milestone-name">当前：{{ peek.currentMilestone }}</span>
      <ChBadge v-if="Number(peek.milestoneOverdueDays) > 0" tone="ruby" icon="clock">
        超 {{ peek.milestoneOverdueDays }} 天
      </ChBadge>
      <span v-if="Number(peek?.milestoneTotal) > 0" class="peek-segments__milestone-count">
        验收 {{ peek?.milestoneDone ?? 0 }}/{{ peek?.milestoneTotal }}
      </span>
    </div>
  </section>
</template>

<script setup lang="ts">
import ChIcon from '../../components/ChIcon.vue'
import ChBadge from '../../components/ChBadge.vue'
import type { ProjectPeekResult } from '@/api/channel/project'

defineOptions({ name: 'ProjectPeekSegments' })

const props = defineProps<{ peek?: ProjectPeekResult | null }>()

const segments = [
  { key: 'talk', label: '谈' },
  { key: 'sign', label: '签' },
  { key: 'deliver', label: '交付' },
  { key: 'collect', label: '收' }
]

/** 微环进度：走完的段数 + 正在走的那段算半格，给 0/25/50/75/100 五档 */
const progress = computed(() => {
  const state = props.peek?.segments ?? {}
  const done = segments.filter((step) => state[step.key] === 'done').length
  const doing = segments.some((step) => state[step.key] === 'doing')
  return Math.min(100, Math.round(((done + (doing ? 0.5 : 0)) / segments.length) * 100))
})
</script>

<style lang="scss" scoped>
/* 速览四个子件共用的块头：小标题 + 右侧微标/计数，块与块之间 0.5px 切线 */
.peek-block {
  padding: 12px 0;
  border-bottom: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));

  &:last-child {
    border-bottom: 0;
  }
}

.peek-block__head {
  display: flex;
  gap: 8px;
  align-items: center;
  margin-bottom: 8px;
}

.peek-block__label {
  display: flex;
  gap: 6px;
  align-items: center;
  font-size: 12px;
  font-weight: 500;
  color: var(--ap-ink-2, var(--el-text-color-regular));
}

.peek-block__hint {
  margin-left: auto;
  font-size: 11.5px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
  font-variant-numeric: tabular-nums;
}

.peek-block__head .ch-badge {
  margin-left: auto;
}

.peek-block__muted {
  display: flex;
  gap: 6px;
  align-items: center;
  font-size: 12px;
  color: var(--ap-ink-3, var(--el-text-color-placeholder));
}

.peek-segments {
  display: flex;
  gap: 6px;

  &__item {
    display: flex;
    flex: 1;
    flex-direction: column;
    gap: 5px;
    min-width: 0;

    &-bar,
    .peek-segments__bar {
      height: 5px;
      border-radius: 3px;
      background: var(--ap-bg-well, var(--el-fill-color-dark));
    }

    &.is-done .peek-segments__bar {
      background: var(--ap-emerald, var(--el-color-success));
    }

    &.is-doing .peek-segments__bar {
      background: var(--ap-cobalt, var(--el-color-primary));
    }

    &.is-stuck .peek-segments__bar {
      background: var(--ap-ruby, var(--el-color-danger));
    }
  }

  &__label {
    font-size: 11px;
    line-height: 1.5;
    color: var(--ap-ink-3, var(--el-text-color-secondary));
    text-align: center;
  }

  &__milestone {
    display: flex;
    flex-wrap: wrap;
    gap: 8px;
    align-items: center;
    margin-top: 10px;
    font-size: 12.5px;
    color: var(--ap-ink-2, var(--el-text-color-regular));
  }

  &__milestone-name {
    min-width: 0;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &__milestone-count {
    font-size: 11.5px;
    color: var(--ap-ink-3, var(--el-text-color-secondary));
    font-variant-numeric: tabular-nums;
  }
}
</style>
