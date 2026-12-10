<script lang="ts" setup>
/**
 * 八期 B-01：无框内嵌整行（对齐 ref-1b 表单整行质感）
 *
 * - 左侧：可选 1.65px 线性图标 + 字段名（石板灰 12.5px，不抢数值）；
 * - 右侧：插槽值（默认右对齐、等宽数字、石板黑）；
 * - 行与行之间：从文字轴左对齐内缩 `0.5px` 切线（不割裂左侧图标列）；
 * - `inset-mode`：内部 el-input / el-select 去外框、去底色、右对齐，聚焦时整行底线亮钴蓝。
 *
 * 用法：
 *   <ChInsetRow label="开票金额" icon="receipt">
 *     <el-input v-model="amount" placeholder="0.00" />
 *   </ChInsetRow>
 */
import { computed } from 'vue'
import ChIcon from './ChIcon.vue'
import type { ChIconName } from './ChIcon.vue'

defineOptions({ name: 'ChInsetRow' })

interface ChInsetRowProps {
  /** 字段名（人话） */
  label?: string
  /** 左侧 1.65px 线性图标 */
  icon?: ChIconName | ''
  /** 值是否走等宽数字（金额 / 数量） */
  isNumeric?: boolean
  /** 值左对齐（长文本、说明段落用，默认右对齐） */
  align?: 'left' | 'right'
  /** 内部控件无框内嵌（去外框 + 聚焦下划线），配合 ChInsetGroup 用 */
  insetMode?: boolean
  /** 值区最少宽度，长输入框传 '100%' 或像素值 */
  valueWidth?: string
}

const props = withDefaults(defineProps<ChInsetRowProps>(), {
  label: '',
  icon: '',
  isNumeric: false,
  align: 'right',
  insetMode: false,
  valueWidth: ''
})

const bodyClass = computed(() => ({
  'is-numeric': props.isNumeric,
  'is-left': props.align === 'left',
  'is-inset': props.insetMode
}))

const valueStyle = computed(() => (props.valueWidth ? { minWidth: props.valueWidth } : undefined))
</script>

<template>
  <div class="ch-inset-row">
    <div v-if="label || icon || $slots.label" class="ch-inset-row__label">
      <ChIcon v-if="icon" :name="icon" :size="13.5" class="ch-inset-row__ico" />
      <span v-if="label" class="ch-inset-row__text">{{ label }}</span>
      <slot name="label"></slot>
    </div>
    <div class="ch-inset-row__value" :class="bodyClass" :style="valueStyle">
      <slot></slot>
    </div>
    <slot name="after"></slot>
  </div>
</template>

<style scoped>
.ch-inset-row {
  position: relative;
  display: flex;
  gap: 12px;
  align-items: center;
  min-height: 44px;
  padding: 3px 0;
}

/* 聚焦底部钴蓝指示线（仅无框内嵌行生效） */
.ch-inset-row::after {
  position: absolute;
  right: 0;
  bottom: 0;
  left: 0;
  height: 1px;
  pointer-events: none;
  content: '';
  background: transparent;
  transition: background-color 0.16s ease;
}

.ch-inset-row:has(.is-inset):focus-within::after {
  background: var(--ap-cobalt);
}

/* 行间内缩切线：从文字轴起，左侧图标列不断线 */
.ch-inset-row + .ch-inset-row {
  border-top: 0.5px solid var(--ap-line-soft);
}

.ch-inset-row__label {
  display: flex;
  flex: none;
  gap: 7px;
  align-items: center;
  max-width: 46%;
  font-size: 12.5px;
  font-weight: 400;
  color: var(--ap-ink-2);
}

.ch-inset-row__ico {
  flex: none;
  color: var(--ap-ink-3);
  opacity: 0.9;
}

.ch-inset-row__text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ch-inset-row__value {
  display: flex;
  flex: 1;
  justify-content: flex-end;
  align-items: center;
  min-width: 0;
  overflow: hidden;
  font-size: 13px;
  font-weight: 500;
  color: var(--ap-ink-1);
  text-align: right;
}

.ch-inset-row__value.is-numeric {
  font-family: var(--ap-font-num, ui-monospace, 'SFMono-Regular', monospace);
  font-variant-numeric: tabular-nums;
}

.ch-inset-row__value.is-left {
  justify-content: flex-start;
  text-align: left;
}

/* 无框内嵌：去输入框外框与底色，输入靠右；聚焦时整行底线亮钴蓝 */
.ch-inset-row__value.is-inset :slotted(.el-input),
.ch-inset-row__value.is-inset :slotted(.el-select),
.ch-inset-row__value.is-inset :slotted(.el-date-editor) {
  width: 100%;
}

.ch-inset-row__value.is-inset :slotted(.el-input__wrapper),
.ch-inset-row__value.is-inset :slotted(.el-select__wrapper),
.ch-inset-row__value.is-inset :slotted(.el-date-editor .el-input__wrapper),
.ch-inset-row__value.is-inset :slotted(.el-textarea__inner) {
  padding-right: 0;
  padding-left: 0;
  background: transparent;
  border: 0;
  border-radius: 0;
  box-shadow: none;
}

/* 金额/数量这类带「万」后缀的输入：后缀也去框去底，只留文字 */
.ch-inset-row__value.is-inset :slotted(.el-input-group__append),
.ch-inset-row__value.is-inset :slotted(.el-input-group__prepend) {
  padding: 0 0 0 8px;
  background: transparent;
  border: 0;
  border-radius: 0;
  box-shadow: none;
}

.ch-inset-row__value.is-inset :slotted(.el-input-group--append > .el-input__wrapper) {
  box-shadow: none;
}

/* 日期选择器：去掉内部那圈假输入框，只留一个靠右的日历图标 */
.ch-inset-row__value.is-inset :slotted(.el-date-editor),
.ch-inset-row__value.is-inset :slotted(.el-date-editor.el-input__wrapper) {
  background: transparent;
  border: 0;
  border-radius: 0;
  box-shadow: none;
}

/* 内嵌整行里的多行文本不要浏览器原生 resize 斜纹握把（破坏整行质感） */
.ch-inset-row__value.is-inset :slotted(.el-textarea__inner) {
  resize: none;
}

.ch-inset-row__value.is-inset :slotted(.el-input__inner),
.ch-inset-row__value.is-inset :slotted(.el-textarea__inner) {
  font-size: 13px;
  color: var(--ap-ink-1);
  text-align: right;
}

.ch-inset-row__value.is-inset.is-left :slotted(.el-input__inner),
.ch-inset-row__value.is-inset.is-left :slotted(.el-textarea__inner),
.ch-inset-row__value.is-inset.is-left :slotted(.el-select__wrapper) {
  text-align: left;
}

.ch-inset-row__value.is-inset :slotted(.el-input__inner::placeholder),
.ch-inset-row__value.is-inset :slotted(.el-textarea__inner::placeholder) {
  font-size: 12.5px;
  color: var(--ap-ink-3);
}

.ch-inset-row__value.is-inset :slotted(.el-select__selected-item),
.ch-inset-row__value.is-inset.is-left :slotted(.el-select__selected-item) {
  font-size: 13px;
}
</style>
