<template>
  <!--
    待办行尾「原地办结坞」：悬停或键盘聚焦时才浮出来。
    宽度预留好了（flex 尾部固定 168px），出现时不挤动左边正文，鼠标不会「跑掉」。
  -->
  <div v-show="visible" class="dock" @click.stop>
    <!-- 主色轻量「去处理」：交给原来的 handleRisk（按风险类型决定进哪一块） -->
    <button v-if="handlable" type="button" class="dock__btn is-primary" :disabled="busy" title="按这条待办的类型去处理" @click="emit('handle')">
      <Icon icon="ep:right" :size="13" /><span>去处理</span>
    </button>
    <el-dropdown trigger="click" placement="bottom-end" popper-class="todo-dock-menu" @command="onSnooze">
      <button type="button" class="dock__btn" :disabled="busy" title="往后挪一挪，提醒会暂时消失">
        <Icon icon="ep:alarm-clock" :size="13" /><span>顺延</span>
      </button>
      <template #dropdown>
        <el-dropdown-menu>
          <el-dropdown-item v-for="choice in choices" :key="choice.days" :command="choice">
            {{ choice.label }}
          </el-dropdown-item>
        </el-dropdown-menu>
      </template>
    </el-dropdown>

    <div class="dock__done-wrap">
      <input
        v-if="doneOpen"
        ref="doneRef"
        v-model="doneText"
        class="dock__input"
        placeholder="一句话交代办成了什么，回车销项"
        maxlength="200"
        @keydown.enter.prevent="commitDone"
        @keydown.esc.prevent="closeDone"
        @blur="onDoneBlur"
        @compositionstart="composing = true"
        @compositionend="composing = false"
      />
      <button v-else type="button" class="dock__btn" :disabled="busy" @click="openDone">
        <Icon icon="ep:check" :size="13" /><span>完成</span>
      </button>
    </div>

    <button
      v-if="chaseable"
      type="button"
      class="dock__btn"
      :disabled="busy"
      title="生成微信催款话术并复制"
      @click="emit('chase')"
    >
      <Icon icon="ep:copy-document" :size="13" /><span>催办</span>
    </button>
  </div>
</template>

<script setup lang="ts">
import { Icon } from '@/components/Icon'
import { snoozeChoices, type RiskRowLike, type SnoozeChoice } from './useRiskRowActions'

defineOptions({ name: 'TodoRowActionDock' })

const props = defineProps<{
  row: RiskRowLike
  visible: boolean
  /** 有合同号且具台账权限才出「催办」 */
  chaseable?: boolean
  /** 有对应的处理动作（handleRisk 认得这条的类型）才出「去处理」 */
  handlable?: boolean
  busy?: boolean
}>()

const emit = defineEmits<{
  (e: 'handle'): void
  (e: 'snooze', choice: SnoozeChoice): void
  (e: 'done', text: string): void
  (e: 'chase'): void
}>()

const choices = snoozeChoices()
const doneOpen = ref(false)
const doneText = ref('')
const doneRef = ref<HTMLInputElement>()
const composing = ref(false)
let blurTimer: ReturnType<typeof setTimeout> | undefined

const openDone = () => {
  doneOpen.value = true
  nextTick(() => doneRef.value?.focus())
}

const closeDone = () => {
  doneOpen.value = false
  doneText.value = ''
}

/**
 * 失焦时不要立刻关：用户可能是在点「完成」按钮把输入框收起。
 * 给 150ms 缓冲，期间 blur 后如果焦点还在坞里就不关。
 */
const onDoneBlur = () => {
  if (blurTimer) clearTimeout(blurTimer)
  blurTimer = setTimeout(() => {
    if (doneOpen.value && !doneText.value.trim()) closeDone()
  }, 150)
}

const commitDone = () => {
  if (composing.value || props.busy) return
  const text = doneText.value.trim()
  // 一句话回执是必填：空着回车等于「什么都不说就关掉了」，那就不会真关
  if (!text) {
    doneRef.value?.focus()
    return
  }
  emit('done', text)
  closeDone()
}

const onSnooze = (choice: SnoozeChoice) => {
  if (props.busy) return
  emit('snooze', choice)
}

onBeforeUnmount(() => {
  if (blurTimer) clearTimeout(blurTimer)
})
</script>

<style scoped lang="scss">
.dock {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 4px;
  flex: none;
  /* 位置永远预留：行尾出现按钮时左侧正文不挪窝，鼠标不会「掉下去」 */
  min-height: 24px;
}

.dock__btn {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  height: 24px;
  padding: 0 7px;
  font-size: 12px;
  color: var(--el-text-color-regular);
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 4px;
  cursor: pointer;
  white-space: nowrap;

  &:hover:not(:disabled) {
    color: var(--el-color-primary);
    border-color: var(--el-color-primary-light-5);
  }

  &:disabled {
    opacity: 0.5;
    cursor: default;
  }

  &.is-primary {
    color: var(--el-color-primary);
    background: var(--el-color-primary-light-9);
    border-color: var(--el-color-primary-light-7);

    &:hover:not(:disabled) {
      border-color: var(--el-color-primary-light-5);
    }
  }
}

.dock__done-wrap {
  display: inline-flex;
  align-items: center;
}

.dock__input {
  width: 210px;
  height: 24px;
  padding: 0 8px;
  font-size: 12px;
  color: var(--el-text-color-primary);
  background: var(--el-bg-color);
  border: 1px solid var(--el-color-primary);
  border-radius: 4px;
  outline: none;

  &::placeholder {
    color: var(--el-text-color-placeholder);
  }
}
</style>
