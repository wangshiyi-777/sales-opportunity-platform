import { computed, ref } from 'vue'
import { readUiEditionRaw, writeUiEditionRaw } from '@/hooks/web/useCache'
import type { UiEdition } from '@/hooks/web/useCache'

/**
 * 九期 Phase 0：新老版本视图切换引擎（LiquidGlass ⇄ 经典老版）
 *
 * 约定：
 *   1. 挂载点永远是 <html data-ui-edition="liquid" | "classic">，全部新版样式包裹在
 *      html[data-ui-edition="liquid"] 下（既有 Apple 皮肤已扩展为同时匹配 liquid），
 *      切回 classic 立即无损还原老版深蓝侧栏与原生表格框线。
 *   2. 持久化键 CHANNEL_UI_EDITION（原生 localStorage，index.html 首屏内联脚本同口径），默认 'liquid'。
 *   3. 历史缓存里的 'apple' 一律归一化为 'liquid'（同一个新版视图），不产生第三种模式。
 *
 * 暗黑态归属：liquid 模式下由 useLiquidAppearance（键 qd_lg_ui_v6）统一管理；
 * 切到 classic 时保留当时的日/夜状态，绝不强行改回暗黑或日间。
 */
export type { UiEdition }

export const UI_EDITION_KEY = 'CHANNEL_UI_EDITION'

/** 内存态：多个组件（侧栏 / 顶栏 / 切换按钮）共享同一份，改动即时联动 */
const edition = ref<UiEdition>(readUiEditionRaw())

const normalize = (value: unknown): UiEdition => (value === 'classic' ? 'classic' : 'liquid')

/** 把模式写到 <html> 上，不强改暗黑模式状态（日/夜与新/老版正交） */
const applyEdition = (next: UiEdition) => {
  if (typeof document === 'undefined') return
  document.documentElement.setAttribute('data-ui-edition', next)
}

/** 读一次持久化值（登录后 / 首屏补救用） */
export const readUiEdition = (): UiEdition => normalize(readUiEditionRaw())

export const useUiEdition = () => {
  const isLiquid = computed(() => edition.value === 'liquid')
  /** 兼容别名：全站 60+ 处仍在用 isApple 判断「是不是新版」，语义与 isLiquid 完全一致 */
  const isApple = isLiquid
  const isClassic = computed(() => edition.value === 'classic')

  const setEdition = (next: UiEdition) => {
    const value = normalize(next)
    edition.value = value
    writeUiEditionRaw(value)
    applyEdition(value)
  }

  const toggleEdition = () => setEdition(isLiquid.value ? 'classic' : 'liquid')

  return {
    edition: computed(() => edition.value),
    isLiquid,
    isApple,
    isClassic,
    setEdition,
    toggleEdition
  }
}

/**
 * App 启动时调一次：把内存态与 <html> 对齐，老标签页（直接刷新）也能拿到正确模式。
 * 注意不要在这里动暗色主题——liquid 模式由 useLiquidAppearance 负责，
 * classic 模式保留当时日/夜状态，两处不打架。
 */
export const initUiEdition = () => {
  const stored = readUiEdition()
  edition.value = stored
  applyEdition(stored)
  return stored
}
