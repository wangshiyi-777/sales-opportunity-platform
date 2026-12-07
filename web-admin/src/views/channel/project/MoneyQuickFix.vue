<template>
  <!--
    金额卡里「缺值就地补」：数字位上显示一个蓝色小按钮，
    点开就地变成输入框，回车即存（不弹整页表单）；Esc 取消。
    只有能看到这张卡的人才看得到按钮（外层按 canSecret / canContract 控制）。
  -->
  <div class="quick-fix" @click.stop>
    <template v-if="editing">
      <div class="quick-fix__edit">
        <el-input
          ref="inputRef"
          v-model="draft"
          size="small"
          class="quick-fix__input"
          :placeholder="placeholder"
          @keydown.enter.prevent="save"
          @keydown.esc.prevent="cancel"
        >
          <template #append>元</template>
        </el-input>
        <el-button size="small" type="primary" :loading="saving" @click="save">保存</el-button>
      </div>
    </template>
    <button
      v-else
      type="button"
      class="quick-fix__btn"
      :class="{ 'is-compact': compact }"
      :title="`${label}还没填，点这里直接补`"
      @click="start"
    >
      {{ compact ? '+ 补齐' : `去补齐${label}` }}
    </button>
  </div>
</template>

<script setup lang="ts">
defineOptions({ name: 'MoneyQuickFix' })

const props = defineProps<{
  label: string
  placeholder?: string
  /** 已有值（点开时预填） */
  current?: number | string | null
  saving?: boolean
  /** 指标带里用：只显示一枚「+ 补齐」淡蓝虚线小按钮 */
  compact?: boolean
}>()

const emit = defineEmits<{ (e: 'save', value: number): void }>()

const editing = ref(false)
const draft = ref('')
const inputRef = ref()

const start = () => {
  draft.value = props.current == null ? '' : String(props.current)
  editing.value = true
  nextTick(() => inputRef.value?.focus?.())
}

const cancel = () => {
  editing.value = false
}

const save = () => {
  const value = Number(String(draft.value).replace(/,/g, ''))
  if (Number.isNaN(value) || value < 0) return
  emit('save', value)
  editing.value = false
}
</script>

<style scoped lang="scss">
.quick-fix {
  display: inline-flex;
  align-items: center;
}

.quick-fix__btn {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  padding: 0 6px;
  height: 20px;
  font-size: 12px;
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  border: 1px solid var(--el-color-primary-light-7);
  border-radius: 4px;
  cursor: pointer;
  white-space: nowrap;

  &:hover {
    border-color: var(--el-color-primary-light-5);
  }
}

.quick-fix__btn.is-compact {
  height: 22px;
  padding: 0 8px;
  font-size: 12px;
  color: var(--el-color-primary);
  background: transparent;
  border: 1px dashed var(--el-color-primary-light-5);
}

.quick-fix__edit {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.quick-fix__input {
  width: 140px;
}
</style>
