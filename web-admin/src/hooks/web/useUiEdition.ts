import { computed } from 'vue'
import { readUiEditionRaw, writeUiEditionRaw } from '@/hooks/web/useCache'

/**
 * 七期 A-01：新老版本视图切换引擎（Apple 1A+1B ⇄ 经典老版）
 *
 * 约定：
 *   1. 挂载点永远是 <html data-ui-edition="apple" | "classic">，全部新版样式包裹在
 *      html[data-ui-edition="apple"] 下，切回 classic 立即无损还原老版深蓝侧栏与原生表格框线。
 *   2. 持久化键 CHANNEL_UI_EDITION（原生 localStorage，index.html 首屏内联脚本同口径），默认 'apple'。
 */
export type UiEdition = 'apple' | 'classic'

export const UI_EDITION_KEY = 'CHANNEL_UI_EDITION'

/** 内存态：多个组件（侧栏 / 顶栏 / 切换按钮）共享同一份，改动即时联动 */
const edition = ref<UiEdition>(readUiEditionRaw())

const normalize = (value: unknown): UiEdition => (value === 'classic' ? 'classic' : 'apple')

/** 把模式写到 <html> 上；老版默认是深蓝侧栏，新老切换时一起把主题带过去 */
const applyEdition = (next: UiEdition, opts?: { syncTheme?: boolean }) => {
  if (typeof document === 'undefined') return
  const html = document.documentElement
  html.setAttribute('data-ui-edition', next)
  if (opts?.syncTheme) {
    // Apple 新版走亮色银雾为主；经典老版走深蓝侧栏。跟着切一下，省得用户手动再点太阳月亮
    if (next === 'classic') {
      html.classList.add('dark')
    } else {
      html.classList.remove('dark')
    }
  }
}

/** 读一次持久化值（登录后 / 首屏补救用） */
export const readUiEdition = (): UiEdition => normalize(readUiEditionRaw())

export const useUiEdition = () => {
  const isApple = computed(() => edition.value === 'apple')
  const isClassic = computed(() => edition.value === 'classic')

  const setEdition = (next: UiEdition) => {
    const value = normalize(next)
    edition.value = value
    writeUiEditionRaw(value)
    applyEdition(value, { syncTheme: true })
  }

  const toggleEdition = () => setEdition(isApple.value ? 'classic' : 'apple')

  return {
    edition: computed(() => edition.value),
    isApple,
    isClassic,
    setEdition,
    toggleEdition
  }
}

/**
 * App 启动时调一次：把内存态与 <html> 对齐，老标签页（直接刷新）也能拿到正确模式。
 * 注意不要在这里动暗色主题——暗色由 appStore.setIsDark 统一负责，避免两处打架。
 */
export const initUiEdition = () => {
  const stored = readUiEdition()
  edition.value = stored
  applyEdition(stored)
  return stored
}
