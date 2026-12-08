<script lang="ts" setup>
/**
 * 表单抽屉公共件（界面优化方案 规则 6、7；七期 A-03 升级为 Apple 内嵌分组表单）
 *
 * 统一「新建 / 登记 / 编辑 / 调整」类表单的交互：
 *   - 右侧抽屉（不用弹窗），打开时后面的列表还在，不刷新、不丢筛选；
 *   - 标题规范为「动作 · 对象」，如 `title="新建 · 商机"`；
 *   - 底部固定「保存 / 取消」，保存按钮带 loading，回车不误提交。
 *
 * 七期新增（全部默认关闭，老用法一行不改）：
 *   - subtitle：标题下方一行浅灰说明（如「支持拖入文件自动拆填」）；
 *   - footerHint：底部左侧辅助提示（如「支持拖入文件自动拆填」）。
 *   抽屉底舱、分组白盒、竖切分格统一用全局 .ap-form-group / .ap-form-grid-2 类，
 *   页面只需把字段按业务含义分 2~3 个盒摆进去，日/夜双模自动生效。
 *
 * 用法：
 *   <FormDrawer v-model="visible" title="新建 · 商机" subtitle="就绪度 3/4"
 *     :loading="saving" footer-hint="支持拖入文件自动拆填"
 *     confirm-text="保存" @confirm="onSave" @closed="onClosed">
 *     <div class="ap-form-group">...</div>
 *   </FormDrawer>
 */
import { propTypes } from '@/utils/propTypes'

defineOptions({ name: 'FormDrawer' })

const props = defineProps({
  modelValue: propTypes.bool.def(false),
  /** 「动作 · 对象」，如「编辑 · 合同」 */
  title: propTypes.string.def(''),
  /** 标题下的一行说明（可放就绪度、当前阶段等） */
  subtitle: propTypes.string.def(''),
  /** 抽屉宽度，与 Drawer 对齐：数字、'560'、'560px'、'60%' */
  width: propTypes.oneOfType([String, Number]).def('600'),
  /** 保存中：按钮转圈并禁用关闭 */
  loading: propTypes.bool.def(false),
  /** 保存按钮文字 */
  confirmText: propTypes.string.def('保存'),
  /** 取消按钮文字 */
  cancelText: propTypes.string.def('取消'),
  /** 底部左侧辅助提示，如「支持拖入文件自动拆填」 */
  footerHint: propTypes.string.def(''),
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
    <template v-if="subtitle || $slots.title" #header>
      <div class="form-drawer__head">
        <slot name="title">{{ title }}</slot>
        <span v-if="subtitle" class="form-drawer__subtitle">{{ subtitle }}</span>
      </div>
    </template>
    <div class="form-drawer__body">
      <slot></slot>
    </div>
    <template v-if="!hideFooter" #footer>
      <div class="form-drawer__footer">
        <slot name="footer">
          <span v-if="footerHint" class="form-drawer__hint">{{ footerHint }}</span>
          <span class="form-drawer__actions">
            <el-button :disabled="loading" @click="onCancel">{{ cancelText }}</el-button>
            <el-button type="primary" :loading="loading" @click="onConfirm">{{ confirmText }}</el-button>
          </span>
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

.form-drawer__head {
  display: flex;
  gap: 8px;
  align-items: center;
}

.form-drawer__subtitle {
  font-size: 11.5px;
  font-weight: 400;
  color: var(--el-text-color-secondary);
}

.form-drawer__footer {
  display: flex;
  gap: 8px;
  align-items: center;
  justify-content: space-between;
}

.form-drawer__actions {
  display: flex;
  gap: 8px;
  margin-left: auto;
}

.form-drawer__hint {
  font-size: 11.5px;
  color: var(--el-text-color-secondary);
}
</style>
