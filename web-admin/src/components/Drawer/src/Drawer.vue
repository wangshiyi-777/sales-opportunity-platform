<script lang="ts" setup>
import { propTypes } from '@/utils/propTypes'

/**
 * 右侧抽屉（和 Dialog 的用法对齐，把标签名从 Dialog 换成 Drawer 即可）。
 *
 * 表单规范（样稿 25）：新建 / 登记 / 编辑一律用右侧抽屉，不用弹窗——
 * 抽屉打开时后面的列表还在，不刷新、不丢筛选。
 */
defineOptions({ name: 'Drawer' })

const slots = useSlots()
const emits = defineEmits(['update:modelValue'])

const props = defineProps({
  modelValue: propTypes.bool.def(false),
  title: propTypes.string.def(''),
  /** 和 Dialog 的 width 对齐：数字、'560'、'560px'、'60%' 都行 */
  width: propTypes.oneOfType([String, Number]).def('560'),
  loading: propTypes.bool.def(false),
  direction: {
    type: String as PropType<'rtl' | 'ltr' | 'ttb' | 'btt'>,
    default: 'rtl'
  },
  /** 点遮罩是否关闭：表单默认不关，避免填了一半误触 */
  closeOnClickModal: propTypes.bool.def(false)
})

/** el-drawer 只认 size，纯数字按 px 处理 */
const size = computed(() => {
  const width = props.width
  if (typeof width === 'number') {
    return `${width}px`
  }
  return /^\d+$/.test(String(width)) ? `${width}px` : String(width)
})
</script>

<template>
  <ElDrawer
    :model-value="modelValue"
    :title="title"
    :size="size"
    :direction="direction"
    :close-on-click-modal="closeOnClickModal"
    :destroy-on-close="true"
    append-to-body
    class="com-drawer"
    @update:model-value="(value: boolean) => emits('update:modelValue', value)"
  >
    <div v-loading="loading" :style="loading ? { minHeight: '120px' } : undefined">
      <slot></slot>
    </div>
    <template v-if="slots.footer" #footer>
      <slot name="footer"></slot>
    </template>
  </ElDrawer>
</template>

<style lang="scss" scoped>
.com-drawer :deep(.el-drawer__header) {
  margin-bottom: 8px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
</style>
