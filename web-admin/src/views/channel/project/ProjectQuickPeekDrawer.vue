<template>
  <!--
    右侧无遮罩速览分栏：不挡列表，点列表下一行就能换单。
    只在宽度够的时候占位，窄屏（手机 / 竖屏平板）由看板直接跳详情页。
  -->
  <aside class="peek" aria-label="项目速览">
    <div class="peek__head">
      <div class="peek__title">
        <span class="peek__name" :title="row?.name ?? ''">{{ row?.name || '—' }}</span>
        <span class="peek__meta">
          <template v-if="row?.code">{{ row.code }}</template>
          <template v-if="peek?.stageLabel">
            <span v-if="row?.code" class="peek__dot">·</span>{{ peek.stageLabel }}
          </template>
        </span>
      </div>
      <div class="peek__ops">
        <el-tooltip :content="`上一单（K 或 ↑）`" placement="bottom">
          <button type="button" class="peek__op" :disabled="!canPrev" @click="emit('step', -1)">
            <Icon icon="ep:arrow-up" :size="13" />
          </button>
        </el-tooltip>
        <el-tooltip :content="`下一单（J 或 ↓）`" placement="bottom">
          <button type="button" class="peek__op" :disabled="!canNext" @click="emit('step', 1)">
            <Icon icon="ep:arrow-down" :size="13" />
          </button>
        </el-tooltip>
        <span class="peek__pos">{{ positionLabel }}</span>
        <el-tooltip content="整页打开" placement="bottom">
          <button type="button" class="peek__op" @click="emit('open', row?.opportunityId)">
            <Icon icon="ep:full-screen" :size="13" />
          </button>
        </el-tooltip>
        <el-tooltip content="关闭（Esc）" placement="bottom">
          <button type="button" class="peek__op" @click="emit('close')">
            <Icon icon="ep:close" :size="13" />
          </button>
        </el-tooltip>
      </div>
    </div>

    <div v-if="loading && !peek" class="peek__loading">
      <el-skeleton :rows="6" animated />
    </div>

    <div v-else class="peek__body">
      <!-- 阶段进度：四格与看板列表同一份状态 -->
      <section class="peek__block">
        <div class="peek__segments">
          <div
            v-for="step in segments"
            :key="step.key"
            class="peek__segment"
            :class="'is-' + (peek?.segments?.[step.key] ?? 'todo')"
          >
            <span class="peek__segment-bar"></span>
            <span class="peek__segment-label">{{ step.label }}</span>
          </div>
        </div>
        <div v-if="peek?.currentMilestone" class="peek__milestone">
          当前：{{ peek.currentMilestone }}
          <span v-if="Number(peek.milestoneOverdueDays) > 0" class="is-danger">
            · 超期 {{ peek.milestoneOverdueDays }} 天
          </span>
          <span v-if="Number(peek?.milestoneTotal) > 0" class="peek__milestone-count">
            · 验收 {{ peek?.milestoneDone ?? 0 }}/{{ peek?.milestoneTotal }}
          </span>
        </div>
      </section>

      <!-- 关键金额：整块取决于后端是否下了脱敏后的值，null 一律显示「—」而不是 0 -->
      <section class="peek__block">
        <div class="peek__label">钱</div>
        <div v-if="showMoney" class="peek__money">
          <div class="peek__money-item">
            <span class="peek__money-label">本方合同</span>
            <span class="peek__money-value">{{ money(row?.contractAmount) }}</span>
          </div>
          <div class="peek__money-item">
            <span class="peek__money-label">已开票</span>
            <span class="peek__money-value">{{ money(row?.invoicedAmount) }}</span>
          </div>
          <div class="peek__money-item">
            <span class="peek__money-label">已收</span>
            <span class="peek__money-value is-ok">{{ money(row?.receivedAmount) }}</span>
          </div>
          <div class="peek__money-item">
            <span class="peek__money-label">还欠</span>
            <span class="peek__money-value" :class="{ 'is-danger': Number(row?.owedAmount) > 0 }">
              {{ money(row?.owedAmount) }}
            </span>
          </div>
        </div>
        <div v-else class="peek__muted">这单你只参与交付，金额不外露</div>
      </section>

      <!-- 下一步 + 最近跟进 -->
      <section class="peek__block">
        <div class="peek__label">最近跟进</div>
        <div v-if="peek?.followUps?.length" class="peek__timeline">
          <div v-for="item in peek.followUps" :key="item.id" class="peek__follow">
            <div class="peek__follow-head">
              <span>{{ item.authorName || '同事' }}</span>
              <span class="peek__muted">{{ formatDateTime(item.occurredTime) }}</span>
            </div>
            <div class="peek__follow-text">{{ item.content || '（无正文）' }}</div>
            <div v-if="item.nextAction" class="peek__follow-next">下一步：{{ item.nextAction }}</div>
          </div>
        </div>
        <div v-else class="peek__muted">{{ canWriteCommercial ? '还没有跟进记录' : '跟进内容只给商务看' }}</div>

        <!-- 快捷记一句：纯交付不显示这个框，避免点下去 403 -->
        <div v-if="canWriteCommercial" class="peek__compose">
          <input
            v-model="note"
            class="peek__input"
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

      <!-- 未完成待办 -->
      <section class="peek__block">
        <div class="peek__label">没做完的事</div>
        <div v-if="peek?.tasks?.length" class="peek__tasks">
          <div v-for="task in peek.tasks" :key="`${task.kind}-${task.id}`" class="peek__task">
            <span class="peek__task-tag" :class="task.kind === 'risk' ? 'is-risk' : 'is-delivery'">
              {{ task.kind === 'risk' ? '提醒' : '交付' }}
            </span>
            <span class="peek__task-title">{{ task.title }}</span>
            <span v-if="task.overdueDays" class="peek__task-due is-danger">逾期 {{ task.overdueDays }} 天</span>
            <span v-else-if="task.dueDate" class="peek__task-due">{{ dayjs(task.dueDate).format('MM-DD') }}</span>
            <span v-if="task.ownerName" class="peek__task-owner">{{ task.ownerName }}</span>
          </div>
        </div>
        <div v-else class="peek__muted">没有压着的交付事项</div>
      </section>
    </div>
  </aside>
</template>

<script setup lang="ts">
import dayjs from 'dayjs'
import { Icon } from '@/components/Icon'
import { Message } from '@/layout/components/Message'
import { formatDateTime, formatWan } from '../components/useChannelFormat'
import { ProjectApi, ProjectBoardRow, ProjectPeekResult } from '@/api/channel/project'

defineOptions({ name: 'ProjectQuickPeekDrawer' })

const props = defineProps<{
  row?: ProjectBoardRow | null
  /** 当前在第几单 / 共几单，给 J、K 切单时心里有数 */
  position?: { index: number; total: number } | null
  canPrev?: boolean
  canNext?: boolean
}>()

const emit = defineEmits<{
  (e: 'close'): void
  (e: 'open', id?: number): void
  (e: 'step', delta: number): void
  (e: 'saved', payload: { opportunityId: number; content: string }): void
}>()

const peek = ref<ProjectPeekResult | null>(null)
const loading = ref(false)
const saving = ref(false)
const note = ref('')
const composing = ref(false)

const segments = [
  { key: 'talk', label: '谈' },
  { key: 'sign', label: '签' },
  { key: 'deliver', label: '交付' },
  { key: 'collect', label: '收' }
]

const canWriteCommercial = computed(() => props.row?.canWriteCommercial === true)
/** 金额块：任一份额有值就显示；全 null 表示后端按关系抹掉了 */
const showMoney = computed(
  () =>
    props.row?.contractAmount != null ||
    props.row?.invoicedAmount != null ||
    props.row?.receivedAmount != null ||
    props.row?.owedAmount != null
)

const money = (value?: number | null) => (value == null ? '—' : formatWan(value))

const positionLabel = computed(() => {
  if (!props.position || props.position.total <= 0) return ''
  return `${props.position.index + 1}/${props.position.total}`
})

let seq = 0
const load = async (id?: number) => {
  note.value = ''
  if (!id) {
    peek.value = null
    return
  }
  const requestSeq = ++seq
  loading.value = true
  try {
    const data = await ProjectApi.getPeek(id)
    if (requestSeq === seq) peek.value = data
  } catch {
    if (requestSeq === seq) peek.value = null
  } finally {
    if (requestSeq === seq) loading.value = false
  }
}

watch(
  () => props.row?.opportunityId,
  (id) => load(id),
  { immediate: true }
)

const submit = async () => {
  if (saving.value || composing.value) return
  const content = note.value.trim()
  if (!content || !props.row) return
  saving.value = true
  try {
    // 只记这一句：不把看板上的「下一步 / 计划日」一起回写，否则会和用户在别处刚改的值打架
    await ProjectApi.quickFollow({ opportunityId: props.row.opportunityId, note: content })
    emit('saved', { opportunityId: props.row.opportunityId, content })
    note.value = ''
    Message.success('已记下')
    load(props.row.opportunityId)
  } catch {
    Message.error('没记上，稍后再试（内容还留着）')
  } finally {
    saving.value = false
  }
}

defineExpose({ reload: () => load(props.row?.opportunityId) })
</script>

<style scoped lang="scss">
.peek {
  width: 460px;
  flex: none;
  display: flex;
  flex-direction: column;
  height: calc(100vh - 200px);
  min-height: 360px;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  overflow: hidden;

  &__head {
    display: flex;
    align-items: flex-start;
    justify-content: space-between;
    gap: 8px;
    padding: 12px 14px 10px;
    border-bottom: 1px solid var(--el-border-color-lighter);
  }

  &__title {
    min-width: 0;
  }

  &__name {
    display: block;
    font-size: 15px;
    font-weight: 600;
    color: var(--el-text-color-primary);
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &__meta {
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }

  &__dot {
    margin: 0 4px;
  }

  &__ops {
    display: flex;
    align-items: center;
    gap: 2px;
    flex: none;
  }

  &__op {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 22px;
    height: 22px;
    color: var(--el-text-color-secondary);
    background: transparent;
    border: 1px solid transparent;
    border-radius: 4px;
    cursor: pointer;

    &:hover:not(:disabled) {
      color: var(--el-color-primary);
      border-color: var(--el-border-color-lighter);
    }

    &:disabled {
      opacity: 0.35;
      cursor: default;
    }
  }

  &__pos {
    margin: 0 4px;
    font-size: 12px;
    font-variant-numeric: tabular-nums;
    color: var(--el-text-color-secondary);
  }

  &__body {
    flex: 1;
    overflow-y: auto;
    padding: 4px 14px 16px;
  }

  &__loading {
    padding: 16px;
  }

  &__block {
    padding: 12px 0;
    border-bottom: 1px solid var(--el-border-color-lighter);

    &:last-child {
      border-bottom: none;
    }
  }

  &__label {
    margin-bottom: 8px;
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }

  &__segments {
    display: flex;
    gap: 6px;
  }

  &__segment {
    flex: 1;
    display: flex;
    flex-direction: column;
    gap: 4px;

    &-bar {
      height: 5px;
      border-radius: 3px;
      background: var(--el-fill-color-dark);
    }

    &-label {
      font-size: 11px;
      color: var(--el-text-color-secondary);
      text-align: center;
    }

    &.is-done &-bar {
      background: var(--el-color-success);
    }

    &.is-doing &-bar {
      background: var(--el-color-primary);
    }

    &.is-stuck &-bar {
      background: var(--el-color-danger);
    }
  }

  &__milestone {
    margin-top: 8px;
    font-size: 12px;
    color: var(--el-text-color-regular);
  }

  &__milestone-count {
    color: var(--el-text-color-secondary);
  }

  &__money {
    display: grid;
    grid-template-columns: repeat(4, 1fr);
    gap: 8px;
  }

  &__money-item {
    display: flex;
    flex-direction: column;
    gap: 2px;
    min-width: 0;
  }

  &__money-label {
    font-size: 11px;
    color: var(--el-text-color-secondary);
  }

  &__money-value {
    font-size: 13px;
    font-variant-numeric: tabular-nums;
    color: var(--el-text-color-primary);
    text-align: right;

    &.is-ok {
      color: var(--el-color-success);
    }

    &.is-danger {
      color: var(--el-color-danger);
    }
  }

  &__muted {
    font-size: 12px;
    color: var(--el-text-color-placeholder);
  }

  &__timeline {
    display: flex;
    flex-direction: column;
    gap: 8px;
  }

  &__follow {
    padding-left: 8px;
    border-left: 2px solid var(--el-border-color-lighter);
  }

  &__follow-head {
    display: flex;
    justify-content: space-between;
    font-size: 12px;
    color: var(--el-text-color-regular);
  }

  &__follow-text {
    margin-top: 2px;
    font-size: 13px;
    color: var(--el-text-color-primary);
    white-space: pre-wrap;
    word-break: break-word;
  }

  &__follow-next {
    margin-top: 2px;
    font-size: 12px;
    color: var(--el-color-primary);
  }

  &__compose {
    display: flex;
    gap: 6px;
    margin-top: 10px;
  }

  &__input {
    flex: 1;
    height: 28px;
    padding: 0 8px;
    font-size: 13px;
    color: var(--el-text-color-primary);
    background: var(--el-bg-color);
    border: 1px solid var(--el-border-color);
    border-radius: 4px;
    outline: none;

    &:focus {
      border-color: var(--el-color-primary);
    }
  }

  &__tasks {
    display: flex;
    flex-direction: column;
    gap: 6px;
  }

  &__task {
    display: flex;
    align-items: center;
    gap: 6px;
    font-size: 13px;
  }

  &__task-tag {
    flex: none;
    padding: 0 5px;
    font-size: 11px;
    line-height: 17px;
    border-radius: 3px;

    &.is-delivery {
      color: var(--el-color-primary);
      background: var(--el-color-primary-light-9);
    }

    &.is-risk {
      color: var(--el-color-warning-dark-2);
      background: var(--el-color-warning-light-9);
    }
  }

  &__task-title {
    flex: 1;
    min-width: 0;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &__task-due {
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }

  &__task-owner {
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }
}

.is-danger {
  color: var(--el-color-danger);
}
</style>
