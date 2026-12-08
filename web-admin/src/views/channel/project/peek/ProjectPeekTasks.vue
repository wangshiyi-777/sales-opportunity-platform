<!--
  速览·没做完的事（七期 A-13 从 ProjectQuickPeekDrawer 拆出）

  提醒 / 交付两类事项按行平铺：类型胶囊 + 标题 + 截止（逾期用微时钟胶囊）+ 责任人。
  空态一句话，不画空卡片。
-->
<template>
  <section class="peek-block">
    <div class="peek-block__head">
      <span class="peek-block__label"><ChIcon name="inbox" :size="13" />没做完的事</span>
      <span v-if="tasks.length" class="peek-block__hint">{{ tasks.length }} 项</span>
    </div>
    <div v-if="tasks.length" class="peek-tasks">
      <div v-for="task in tasks" :key="`${task.kind}-${task.id}`" class="peek-tasks__row">
        <ChBadge
          :tone="task.kind === 'risk' ? 'amber' : 'cobalt'"
          :icon="task.kind === 'risk' ? 'alert' : 'dot'"
          dense
        >
          {{ task.kind === 'risk' ? '提醒' : '交付' }}
        </ChBadge>
        <span class="peek-tasks__title" :title="task.title">{{ task.title }}</span>
        <ChBadge v-if="task.overdueDays" tone="ruby" icon="clock" dense>
          超 {{ task.overdueDays }} 天
        </ChBadge>
        <span v-else-if="task.dueDate" class="peek-tasks__due">
          {{ dayjs(task.dueDate).format('MM-DD') }}
        </span>
        <span v-if="task.ownerName" class="peek-tasks__owner">{{ task.ownerName }}</span>
      </div>
    </div>
    <div v-else class="peek-block__muted">
      <ChIcon name="check" :size="12" />
      没有压着的交付事项
    </div>
  </section>
</template>

<script setup lang="ts">
import dayjs from 'dayjs'
import ChIcon from '../../components/ChIcon.vue'
import ChBadge from '../../components/ChBadge.vue'
import type { ProjectPeekResult } from '@/api/channel/project'

defineOptions({ name: 'ProjectPeekTasks' })

defineProps<{ tasks: NonNullable<ProjectPeekResult['tasks']> }>()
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

.peek-tasks {
  display: flex;
  flex-direction: column;

  &__row {
    display: flex;
    gap: 7px;
    align-items: center;
    min-height: 32px;
    font-size: 13px;
    border-top: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));

    &:first-child {
      border-top: 0;
    }
  }

  &__title {
    flex: 1;
    min-width: 0;
    overflow: hidden;
    color: var(--ap-ink-1, var(--el-text-color-primary));
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &__due {
    font-size: 11.5px;
    color: var(--ap-ink-3, var(--el-text-color-secondary));
    font-variant-numeric: tabular-nums;
  }

  &__owner {
    flex: none;
    font-size: 11.5px;
    color: var(--ap-ink-3, var(--el-text-color-secondary));
  }
}
</style>
