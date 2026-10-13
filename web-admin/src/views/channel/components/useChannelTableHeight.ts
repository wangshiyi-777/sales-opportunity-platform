import { onBeforeUnmount, onMounted, ref } from 'vue'

/**
 * 列表表格高度自适应：让 el-table 表头固定、内容区滚动。
 * 返回的 tableMaxHeight 会随窗口尺寸变化重新计算。
 *
 * 用法：<el-table :max-height="tableMaxHeight" ...>
 *
 * @param offset 表格顶部到视口顶部的预留高度（搜索区 + 工具栏 + 分页 + 边距），默认 300
 */
export const useChannelTableHeight = (offset = 300) => {
  const tableMaxHeight = ref(600)

  const update = () => {
    const height = typeof window === 'undefined' ? 900 : window.innerHeight
    tableMaxHeight.value = Math.max(360, height - offset)
  }

  onMounted(() => {
    update()
    window.addEventListener('resize', update)
  })
  onBeforeUnmount(() => {
    window.removeEventListener('resize', update)
  })

  return { tableMaxHeight }
}
