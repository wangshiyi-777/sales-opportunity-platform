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

// 保存中不再派发：防止连点重复提交（调用方仍应在异步校验前自行上锁）
const onConfirm = () => {
  if (props.loading) return
  emits('confirm')
}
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
        <div class="form-drawer__title">
          <slot name="title">{{ title }}</slot>
        </div>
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
            <el-button type="primary" :loading="loading" @click="onConfirm">{{
              confirmText
            }}</el-button>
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

<!--
  九期 Phase 4：liquid 模式下的独立悬浮玻璃材质与单色炭黑底栏。
  抽屉 append-to-body，scoped 的 :deep() 作用不到弹层内部，所以这一段用非 scoped 全局选择器，
  并整体包在 html[data-ui-edition='liquid'] 下 —— classic 老版零污染。
-->
<style lang="scss">
html[data-ui-edition='liquid'] .form-drawer .el-drawer__header {
  padding: 16px 20px 12px;
  margin-bottom: 0;
  border-bottom: 1px solid var(--line);
}

html[data-ui-edition='liquid'] .form-drawer .el-drawer__body {
  padding: 16px 20px 20px;
}

html[data-ui-edition='liquid'] .form-drawer .el-drawer__footer {
  padding: 12px 20px 16px;
  border-top: 1px solid var(--line);
}

html[data-ui-edition='liquid'] .form-drawer .form-drawer__head {
  gap: 10px;
  align-items: baseline;
}

html[data-ui-edition='liquid'] .form-drawer .form-drawer__title {
  font-size: 15px;
  font-weight: 600;
  color: var(--tx);
  letter-spacing: -0.015em;
}

html[data-ui-edition='liquid'] .form-drawer .form-drawer__subtitle,
html[data-ui-edition='liquid'] .form-drawer .form-drawer__hint {
  color: var(--tx3);
}

html[data-ui-edition='liquid'] .form-drawer .form-drawer__footer {
  gap: 12px;
}

/* 次操作（取消）：浅压印无描边（链接/文字按钮保持全透明，绝不能套气泡） */
html[data-ui-edition='liquid']
  .form-drawer
  .form-drawer__actions
  .el-button:not(.el-button--primary):not(.el-button--danger):not(.is-link):not(.is-text) {
  height: 34px;
  margin-left: 0;
  font-weight: 500;
  color: var(--tx);
  background: var(--ink-ctl-s);
  border-color: transparent;
  border-radius: 999px;
  box-shadow: none;
  transition:
    background-color 0.16s ease,
    transform 0.16s cubic-bezier(0.2, 0.8, 0.2, 1);
}

html[data-ui-edition='liquid']
  .form-drawer
  .form-drawer__actions
  .el-button:not(.el-button--primary):not(.el-button--danger):not(.is-link):not(.is-text):hover {
  color: var(--tx);
  background: var(--ink-ctl-s2);
  border-color: transparent;
}

/* 主操作（保存）：单色炭黑实心 */
html[data-ui-edition='liquid'] .form-drawer .form-drawer__actions .el-button--primary {
  height: 34px;
  margin-left: 0;
  font-weight: 500;
  color: var(--ink-ctl-tx);
  background: var(--ink-ctl);
  border-color: var(--ink-ctl);
  border-radius: 999px;
  box-shadow: 0 4px 12px -4px rgba(var(--sh), 0.28);
  transition:
    background-color 0.16s ease,
    transform 0.16s cubic-bezier(0.2, 0.8, 0.2, 1);
}

html[data-ui-edition='liquid'] .form-drawer .form-drawer__actions .el-button--primary:hover {
  color: var(--ink-ctl-tx);
  background: var(--ink-ctl-h);
  border-color: var(--ink-ctl-h);
}

html[data-ui-edition='liquid'] .form-drawer .form-drawer__actions .el-button:active {
  transform: scale(0.97);
}

html[data-ui-edition='liquid'] .form-drawer .form-drawer__actions .el-button--primary.is-disabled {
  color: var(--tx-dis);
  background: var(--ink-ctl-s);
  border-color: transparent;
  box-shadow: none;
}

/* 抽屉内的表单分组：组标题 + 1px 细分割线，不再套描边白卡 */
html[data-ui-edition='liquid'] .form-drawer .ap-form-group {
  padding: 2px 0;
  margin-bottom: 14px;
  background: transparent;
  border: 0;
  border-radius: 0;
  box-shadow: none;
}

html[data-ui-edition='liquid'] .form-drawer .ap-form-group__title {
  padding: 10px 0 8px;
  color: var(--tx3);
  border-bottom: 1px solid var(--line);
}

html[data-ui-edition='liquid'] .form-drawer .ap-form-group + .ap-form-group {
  margin-top: 0;
}

html[data-ui-edition='liquid'] .form-drawer .ap-form-grid-2 > * + *,
html[data-ui-edition='liquid'] .form-drawer .ap-form-grid-3 > * + * {
  padding-left: 14px;
  border-left: 1px solid var(--line);
}

html[data-ui-edition='liquid'] .form-drawer .ap-form-row {
  border-top: 1px solid var(--line);
}
</style>
