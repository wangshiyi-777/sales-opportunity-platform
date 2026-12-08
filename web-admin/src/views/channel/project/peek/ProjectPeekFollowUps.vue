<!--
  速览·最近跟进 + 记一句（七期 A-13 从 ProjectQuickPeekDrawer 拆出）

  时间轴用左侧 0.5px 文字轴，不再画 2px 粗竖条。
  「记一句」框只在 canWriteCommercial === true 时出现：跨单交付成员看到的是
  「跟进内容只给商务看」，点下去不会 403。
-->
<template>
  <section class="peek-block">
    <div class="peek-block__head">
      <span class="peek-block__label"><ChIcon name="clock" :size="13" />最近跟进</span>
      <span v-if="followUps.length" class="peek-block__hint">{{ followUps.length }} 条</span>
    </div>
    <div v-if="followUps.length" class="peek-follow">
      <div v-for="item in followUps" :key="item.id" class="peek-follow__item">
        <div class="peek-follow__head">
          <span class="peek-follow__author">{{ item.authorName || '同事' }}</span>
          <span class="peek-follow__time">{{ formatDateTime(item.occurredTime) }}</span>
        </div>
        <div class="peek-follow__text">{{ item.content || '（无正文）' }}</div>
        <div v-if="item.nextAction" class="peek-follow__next">
          <ChIcon name="arrow-right" :size="11" />下一步：{{ item.nextAction }}
        </div>
      </div>
    </div>
    <div v-else class="peek-block__muted">
      {{ canWriteCommercial ? '还没有跟进记录，下面写一句就成' : '跟进内容只给商务看' }}
    </div>

    <div v-if="canWriteCommercial" class="peek-compose">
      <input
        v-model="note"
        class="peek-compose__input"
        maxlength="500"
        placeholder="记一句跟进，回车即存（自动带上这一单）"
        @keydown.enter.prevent="submit"
        @compositionstart="composing = true"
        @compositionend="composing = false"
      />
      <el-button size="small" type="primary" :loading="saving" :disabled="!note.trim()" @click="submit">
        记下
      </el-button>
    </div>
  </section>
</template>

<script setup lang="ts">
import { Message } from '@/layout/components/Message'
import ChIcon from '../../components/ChIcon.vue'
import { formatDateTime } from '../../components/useChannelFormat'
import { ProjectApi, type ProjectPeekResult } from '@/api/channel/project'

defineOptions({ name: 'ProjectPeekFollowUps' })

const props = defineProps<{
  opportunityId?: number
  followUps: NonNullable<ProjectPeekResult['followUps']>
  canWriteCommercial: boolean
}>()

const emit = defineEmits<{
  (e: 'saved', payload: { opportunityId: number; content: string }): void
}>()

const saving = ref(false)
const note = ref('')
const composing = ref(false)

const submit = async () => {
  if (saving.value || composing.value) return
  const content = note.value.trim()
  if (!content || !props.opportunityId) return
  saving.value = true
  try {
    // 只记这一句：不把看板上的「下一步 / 计划日」一起回写，否则会和用户在别处刚改的值打架
    await ProjectApi.quickFollow({ opportunityId: props.opportunityId, note: content })
    emit('saved', { opportunityId: props.opportunityId, content })
    note.value = ''
    Message.success('已记下')
  } catch {
    Message.error('没记上，稍后再试（内容还留着）')
  } finally {
    saving.value = false
  }
}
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

.peek-follow {
  display: flex;
  flex-direction: column;

  &__item {
    padding: 8px 0 8px 11px;
    border-left: 0.5px solid var(--ap-line, var(--el-border-color-lighter));
    border-top: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));

    &:first-child {
      border-top: 0;
    }
  }

  &__head {
    display: flex;
    gap: 8px;
    align-items: baseline;
    font-size: 12px;
  }

  &__author {
    color: var(--ap-ink-2, var(--el-text-color-regular));
  }

  &__time {
    font-size: 11.5px;
    color: var(--ap-ink-3, var(--el-text-color-secondary));
    font-variant-numeric: tabular-nums;
  }

  &__text {
    margin-top: 3px;
    font-size: 13px;
    line-height: 1.6;
    color: var(--ap-ink-1, var(--el-text-color-primary));
    white-space: pre-wrap;
    word-break: break-word;
  }

  &__next {
    display: inline-flex;
    gap: 4px;
    align-items: center;
    margin-top: 3px;
    font-size: 11.5px;
    color: var(--ap-cobalt, var(--el-color-primary));
  }
}

.peek-compose {
  display: flex;
  gap: 6px;
  margin-top: 10px;

  &__input {
    flex: 1;
    min-width: 0;
    height: 28px;
    padding: 0 10px;
    font-size: 13px;
    color: var(--ap-ink-1, var(--el-text-color-primary));
    background: var(--ap-bg-subtle, var(--el-bg-color));
    border: 0.5px solid var(--ap-line, var(--el-border-color));
    border-radius: var(--ap-r-ctrl, 4px);
    outline: none;

    &:focus {
      border-color: var(--ap-cobalt-bd, var(--el-color-primary));
    }
  }
}
</style>
