<script lang="ts" setup>
/**
 * 表单抽屉公共件（界面优化方案 规则 6、7）。
 *
 * 统一「新建 / 登记 / 编辑 / 调整」类表单的交互：
 *   - 右侧抽屉（不用弹窗），打开时后面的列表还在，不刷新、不丢筛选；
 *   - 标题规范为「动作 · 对象」，如 `title="新建 · 商机"`；
 *   - 底部固定「保存 / 取消」，保存按钮带 loading，回车不误提交。
 *
 * 用法：
 *   <FormDrawer v-model="visible" title="新建 · 商机" :loading="saving"
 *     confirm-text="保存" @confirm="onSave" @closed="onClosed">
 *     ...表单内容...
 *   </FormDrawer>
 */
import { propTypes } from '@/utils/propTypes'

defineOptions({ name: 'FormDrawer' })

const props = defineProps({
  modelValue: propTypes.bool.def(false),
  /** 「动作 · 对象」，如「编辑 · 合同」 */
  title: propTypes.string.def(''),
  /** 抽屉宽度，与 Drawer 对齐：数字、'560'、'560px'、'60%' */
  width: propTypes.oneOfType([String, Number]).def('600'),
  /** 保存中：按钮转圈并禁用关闭 */
  loading: propTypes.bool.def(false),
  /** 保存按钮文字 */
  confirmText: propTypes.string.def('保存'),
  /** 取消按钮文字 */
  cancelText: propTypes.string.def('取消'),
  /** 点遮罩是否关闭，表单默认不关 */
  closeOnClickModal: propTypes.bool.def(false),
  /** 是否隐藏底部按钮区（只读查看用） */
  hideFooter: propTypes.bool.def(false)
})

const emits = defineEmits<{
  (e: 'update:modelValue', value: boolean): void
  (e: 'confirm'): void
  (e: 'cancel'): void
  (e: 'closed'): void
}>()

const size = computed(() => {
  const width = props.width
  if (typeof width === 'number') return `${width}px`
  return /^\d+$/.test(String(width)) ? `${width}px` : String(width)
})

const setVisible = (value: boolean) => emits('update:modelValue', value)

const onCancel = () => {
  emits('cancel')
  setVisible(false)
}

const onConfirm = () => emits('confirm')
</script>

<template>
  <ElDrawer
    :model-value="modelValue"
    :title="title"
    :size="size"
    :close-on-click-modal="closeOnClickModal"
    :destroy-on-close="true"
    :show-close="!loading"
    :close-on-press-escape="!loading"
    append-to-body
    class="form-drawer"
    @update:model-value="setVisible"
    @closed="emits('closed')"
  >
    <div class="form-drawer__body">
      <slot></slot>
    </div>
    <template v-if="!hideFooter" #footer>
      <div class="form-drawer__footer">
        <slot name="footer">
          <el-button :disabled="loading" @click="onCancel">{{ cancelText }}</el-button>
          <el-button type="primary" :loading="loading" @click="onConfirm">{{ confirmText }}</el-button>
        </slot>
      </div>
    </template>
  </ElDrawer>
</template>

<style lang="scss" scoped>
.form-drawer :deep(.el-drawer__header) {
  margin-bottom: 8px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.form-drawer__footer {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}
</style>
