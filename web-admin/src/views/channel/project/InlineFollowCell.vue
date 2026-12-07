<template>
  <!--
    一行两个格子：下一步动作 + 计划跟进日。
    静止时就是普通文字（悬停才浮出细铅笔）；点任何一格整行进入直改，改完回车写库。
    没有 canWriteCommercial（跨单 DELIVERY_ONLY）时只读，连铅笔都不出。
  -->
  <div
    ref="rootRef"
    class="if-cell"
    :class="{ 'is-editing': editing, 'is-readonly': !writable }"
    @click.stop
  >
    <template v-if="!editing">
      <div class="if-cell__view" :class="{ 'is-clickable': writable }" @click="startEdit">
        <div class="if-cell__action">
          <span v-if="row.nextAction" class="if-cell__action-text" :title="row.nextAction">
            {{ row.nextAction }}
          </span>
          <span v-else class="if-cell__muted">未填下一步</span>
          <Icon v-if="writable" icon="ep:edit-pen" class="if-cell__pencil" />
        </div>
        <div class="if-cell__date" :class="{ 'is-overdue': overdue }">
          <template v-if="row.nextFollowUpTime">
            {{ planText }}
          </template>
          <span v-else class="if-cell__muted">未定跟进日</span>
        </div>
      </div>
    </template>

    <div v-else class="if-cell__edit" @click.stop>
      <input
        ref="actionRef"
        v-model="draftAction"
        class="if-cell__input"
        maxlength="1000"
        placeholder="下一步要做什么"
        @keydown.enter.prevent="commit"
        @keydown.esc.prevent="cancel"
        @focus="composing = false"
        @compositionstart="composing = true"
        @compositionend="composing = false"
      />
      <div class="if-cell__pills">
        <button
          v-for="pill in pills"
          :key="pill.key"
          type="button"
          class="if-cell__pill"
          :class="{ 'is-active': draftDate === pill.value && pill.value }"
          @mousedown.prevent
          @click="pickPill(pill)"
        >
          {{ pill.label }}
        </button>
        <el-date-picker
          v-model="customDate"
          type="date"
          size="small"
          value-format="YYYY-MM-DD"
          placeholder="选日期"
          class="if-cell__picker"
          :clearable="true"
          @change="onCustomDate"
        />
        <button
          v-if="draftDate"
          type="button"
          class="if-cell__pill is-clear"
          @mousedown.prevent
          @click="draftDate = ''"
        >
          清除日期
        </button>
      </div>
      <div class="if-cell__hint">
        <span>回车保存 · Esc 取消</span>
        <span v-if="saving" class="if-cell__saving">保存中…</span>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import dayjs from 'dayjs'
import { Icon } from '@/components/Icon'
import { ProjectApi, ProjectBoardRow } from '@/api/channel/project'
import { ElMessage } from 'element-plus'
import { datePills, describePlanDate, DatePill } from './useInlineFollow'

defineOptions({ name: 'InlineFollowCell' })

const props = defineProps<{
  row: ProjectBoardRow
  /** 行级许可位：只有 canWriteCommercial === true 才允许进入编辑态 */
  writable: boolean
}>()

const emit = defineEmits<{
  (e: 'saved', payload: { opportunityId: number; nextAction: string | null; nextFollowUpDate: string | null }): void
}>()

const rootRef = ref<HTMLElement>()
const actionRef = ref<HTMLInputElement>()
const editing = ref(false)
const saving = ref(false)
const composing = ref(false)
const draftAction = ref('')
const draftDate = ref('')
const customDate = ref('')
const pills = ref<DatePill[]>(datePills())

const planText = computed(() => {
  if (!props.row.nextFollowUpTime) return ''
  return describePlanDate(dayjs(props.row.nextFollowUpTime).format('YYYY-MM-DD'))
})

const overdue = computed(() => {
  if (!props.row.nextFollowUpTime) return false
  return dayjs(props.row.nextFollowUpTime).startOf('day').isBefore(dayjs().startOf('day'))
})

const startEdit = () => {
  if (!props.writable || editing.value || saving.value) return
  draftAction.value = props.row.nextAction ?? ''
  draftDate.value = props.row.nextFollowUpTime
    ? dayjs(props.row.nextFollowUpTime).format('YYYY-MM-DD')
    : ''
  customDate.value = draftDate.value
  pills.value = datePills()
  editing.value = true
  nextTick(() => {
    actionRef.value?.focus()
    actionRef.value?.select()
  })
}

const cancel = () => {
  if (saving.value) return
  editing.value = false
}

const pickPill = (pill: DatePill) => {
  if (!pill.value) {
    // 自选：把焦点交给日期选择器，用户选完再回车
    customDate.value = draftDate.value
    return
  }
  draftDate.value = draftDate.value === pill.value ? '' : pill.value
  customDate.value = draftDate.value
}

const onCustomDate = (value: string | null) => {
  draftDate.value = value || ''
}

const commit = async () => {
  if (saving.value) return
  const nextAction = draftAction.value.trim()
  const originalAction = (props.row.nextAction ?? '').trim()
  const originalDate = props.row.nextFollowUpTime
    ? dayjs(props.row.nextFollowUpTime).format('YYYY-MM-DD')
    : ''
  if (nextAction === originalAction && draftDate.value === originalDate) {
    editing.value = false
    return
  }
  saving.value = true
  try {
    await ProjectApi.quickFollow({
      opportunityId: props.row.opportunityId,
      nextAction,
      nextFollowUpDate: draftDate.value || null
    })
    emit('saved', {
      opportunityId: props.row.opportunityId,
      nextAction: nextAction || null,
      nextFollowUpDate: draftDate.value || null
    })
    editing.value = false
  } catch {
    ElMessage.error('没保存成功，稍后再试（已保留你输入的内容）')
  } finally {
    saving.value = false
  }
}

/** 丢失焦点按保存处理，但要排除「点日期胶囊 / 点日期选择器」这类内部元素，否则选日期时先被存掉了 */
const onDocumentMousedown = (event: MouseEvent) => {
  if (!editing.value || saving.value) return
  const target = event.target as Node | null
  if (!target) return
  if (rootRef.value?.contains(target)) return
  // 日期面板挂在 body 上，给它留个口子
  const panel = (target as HTMLElement).closest?.('.el-picker-panel, .el-picker-popper')
  if (panel) return
  commit()
}

onMounted(() => document.addEventListener('mousedown', onDocumentMousedown))
onUnmounted(() => document.removeEventListener('mousedown', onDocumentMousedown))

defineExpose({ startEdit })
</script>

<style scoped lang="scss">
.if-cell {
  position: relative;
  margin: -4px -6px;
  padding: 4px 6px;
  border-radius: 6px;
  border: 1px solid transparent;

  &__view {
    display: flex;
    flex-direction: column;
    gap: 2px;
    min-height: 36px;
    justify-content: center;

    &.is-clickable {
      cursor: text;

      &:hover {
        .if-cell__pencil {
          opacity: 1;
        }
      }
    }
  }

  &__action {
    display: flex;
    align-items: center;
    gap: 4px;
    font-size: 13px;
    color: var(--el-text-color-primary);
    min-width: 0;
  }

  &__action-text {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &__pencil {
    flex: none;
    opacity: 0;
    color: var(--el-text-color-placeholder);
    transition: opacity 0.12s ease;
  }

  &__date {
    font-size: 12px;
    color: var(--el-text-color-secondary);

    &.is-overdue {
      color: var(--el-color-danger);
    }
  }

  &__muted {
    color: var(--el-text-color-placeholder);
  }

  &__edit {
    display: flex;
    flex-direction: column;
    gap: 6px;
    padding: 2px 0;
  }

  &__input {
    width: 100%;
    height: 26px;
    padding: 0 8px;
    font-size: 13px;
    color: var(--el-text-color-primary);
    background: var(--el-bg-color);
    border: 1px solid var(--el-color-primary);
    border-radius: 4px;
    outline: none;

    &::placeholder {
      color: var(--el-text-color-placeholder);
    }
  }

  &__pills {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    gap: 4px;
  }

  &__pill {
    height: 22px;
    padding: 0 8px;
    font-size: 12px;
    color: var(--el-text-color-regular);
    background: var(--el-fill-color-light);
    border: 1px solid transparent;
    border-radius: 11px;
    cursor: pointer;
    white-space: nowrap;

    &:hover {
      color: var(--el-color-primary);
    }

    &.is-active {
      color: var(--el-color-primary);
      background: var(--el-color-primary-light-9);
      border-color: var(--el-color-primary-light-5);
    }

    &.is-clear {
      color: var(--el-text-color-secondary);
    }
  }

  &__picker {
    width: 118px !important;
    height: 22px;

    :deep(.el-input__wrapper) {
      height: 22px;
      padding: 0 6px;
    }

    :deep(.el-input__inner) {
      font-size: 12px;
    }
  }

  &__hint {
    display: flex;
    justify-content: space-between;
    font-size: 11px;
    color: var(--el-text-color-placeholder);
  }

  &__saving {
    color: var(--el-color-primary);
  }
}
</style>
