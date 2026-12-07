import { ref } from 'vue'

/**
 * 整页文件拖入（防止 `dragenter` / `dragleave` 在子元素间来回闪）。
 *
 * 为什么用计数器而不是布尔值：真实浏览器里鼠标经过目标内每一个子元素都会各发一次
 * enter / leave，布尔值会在「进入面板」时亮、跨到 texarea 时灭、再亮，浮层闪成鬼影。
 * 计数器只在累计归零时才收起浮层。
 *
 * 只认「文件」拖动：页内选文字拖动会带 `text/plain`，永远不带 `Files`，
 * 用 `dataTransfer.types` 里的 `Files` 挡一道，选文字不会误触发上传浮层。
 */
export interface UseGlobalDropzoneOptions {
  /** 是否启用（没有收件权限时直接不挂） */
  enabled: () => boolean
  /** 一次最多接几个文件，超出部分在浮层里提示 */
  maxFiles?: number
  /** 松手：拿到文件列表，由调用方上传 */
  onDrop: (files: File[]) => void | Promise<void>
}

export const useGlobalDropzone = (options: UseGlobalDropzoneOptions) => {
  const dragging = ref(false)
  const fileCount = ref(0)
  /** 文件太多时的提示；onDrop 里自行决定要不要用 */
  const maxFiles = options.maxFiles ?? 5
  let depth = 0

  const isFileDrag = (event: DragEvent) => {
    const types = event.dataTransfer?.types
    if (!types) return false
    // types 在不同浏览器里是 DOMStringList 或 string[]，统一成数组判断
    return Array.from(types as ArrayLike<string>).includes('Files')
  }

  const reset = () => {
    depth = 0
    dragging.value = false
    fileCount.value = 0
  }

  const onDragEnter = (event: DragEvent) => {
    if (!options.enabled() || !isFileDrag(event)) return
    event.preventDefault()
    depth += 1
    dragging.value = true
    fileCount.value = event.dataTransfer?.items?.length ?? 0
  }

  const onDragOver = (event: DragEvent) => {
    if (!options.enabled() || !isFileDrag(event)) return
    // WebKit 在 dragover 不 preventDefault 时会吞掉后面的 drop，这里必须再挡一次
    event.preventDefault()
    if (event.dataTransfer) event.dataTransfer.dropEffect = 'copy'
  }

  const onDragLeave = () => {
    // 这里故意不判 isFileDrag：跨出窗口时部分浏览器会先清掉 types，
    // 判了就会让计数器卡住、浮层一直挂着。
    if (depth === 0) return
    depth -= 1
    if (depth <= 0) reset()
  }

  const onDrop = async (event: DragEvent) => {
    if (!options.enabled() || !isFileDrag(event)) return
    event.preventDefault()
    const files = Array.from(event.dataTransfer?.files ?? [])
    reset()
    if (!files.length) return
    await options.onDrop(files.slice(0, maxFiles))
  }

  return { dragging, fileCount, maxFiles, onDragEnter, onDragOver, onDragLeave, onDrop, reset }
}
