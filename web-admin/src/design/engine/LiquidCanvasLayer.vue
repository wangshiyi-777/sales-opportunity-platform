<script lang="ts" setup>
/**
 * 九期 Phase 0 · 全局唯一 WebGL 光场画布层
 *
 * - 仅在 edition === 'liquid' 时创建单实例 #gl-canvas 并跑渲染循环；
 * - 每帧收集 [data-glass] 节点与 #main-scroll 裁剪区（引擎内部按 data-glass 取 TIERS 权重）；
 * - document.hidden 时停帧，恢复可见再续；prefers-reduced-motion 只冻结光场时钟，仍然照常出帧；
 * - <html> 的日/夜属性变化（class / data-theme / data-ap-theme）由 MutationObserver 即时触发重绘；
 * - 切回 classic 立即 destroy() 并隐藏画布，经典老版零污染。
 */
import { nextTick, onMounted, onUnmounted, watch } from 'vue'
import {
  createGlassEngine,
  observeDomTheme,
  shouldPause,
  type GlassEngine
} from './webglGlassEngine'
import { useLiquidAppearance } from './useLiquidAppearance'

defineOptions({ name: 'LiquidCanvasLayer' })

const { state, theme, params, isLiquid } = useLiquidAppearance()

const canvas = ref<HTMLCanvasElement | null>(null)
/** 画布键：destroy 后 +1 换一枚全新 <canvas>，避免复用已 loseContext 的旧节点 */
const canvasKey = ref(0)
const engineMode = ref<string>('css')

let engine: GlassEngine | null = null
let raf = 0
let running = false
let stopThemeObserver: (() => void) | null = null

const scrollEl = () => document.getElementById('main-scroll')

const frame = (ts: number) => {
  if (!running) return
  if (shouldPause()) {
    raf = 0
    return
  }
  engine?.drawFrame(ts)
  raf = requestAnimationFrame(frame)
}

/** 立刻补画一帧（主题突变 / 从隐藏恢复 / reduced-motion 下滚动错位时用） */
const redrawOnce = () => {
  if (!engine) return
  // 渲染循环正常跑着时不必额外补帧，避免滚动时重复绘制
  if (running && raf) return
  engine.drawFrame(typeof performance !== 'undefined' ? performance.now() : Date.now())
}

const start = () => {
  if (running || !engine) return
  running = true
  raf = requestAnimationFrame(frame)
}

const stop = () => {
  running = false
  if (raf) cancelAnimationFrame(raf)
  raf = 0
}

const boot = (retries = 5) => {
  if (engine) return
  // 画布可能刚被换新，等 DOM 落好再取（仅在切版本这种低频路径触发，最多等 5 帧）
  if (!canvas.value) {
    if (retries > 0) nextTick(() => boot(retries - 1))
    return
  }
  engine = createGlassEngine({
    canvas: canvas.value,
    theme: () => theme.value,
    params: () => params.value,
    state: () => ({
      backdrop: state.backdrop,
      motion: state.motion,
      animSpeed: state.animSpeed,
      radius: state.radius
    }),
    scrollEl
  })
  engineMode.value = engine.mode
  const root = document.documentElement
  root.setAttribute('data-lg-engine', engine.mode)
  if (engine.mode === 'webgl2') {
    // 首帧绘制后声明 WebGL 就绪：CSS 据此让卡片透明，交由引擎原生折射绘制
    root.classList.remove('lg-fallback')
    root.classList.add('lg-webgl-ready')
  } else {
    root.classList.remove('lg-webgl-ready')
    root.classList.add('lg-fallback')
  }
  if (!stopThemeObserver) {
    stopThemeObserver = observeDomTheme(() => redrawOnce())
  }
  start()
  redrawOnce()
}

const teardown = () => {
  stop()
  engine?.destroy()
  engine = null
  engineMode.value = 'css'
  document.documentElement.classList.remove('lg-fallback')
  document.documentElement.classList.remove('lg-webgl-ready')
  document.documentElement.removeAttribute('data-lg-engine')
  // 彻底卸载画布：换一枚全新 <canvas>，保证下次进 liquid 时是一个干净的单实例 Context
  canvasKey.value += 1
}

const onVisibility = () => {
  if (!engine) return
  if (document.hidden) {
    stop()
  } else {
    start()
    redrawOnce()
  }
}

/** scroll / resize 时补画一帧：reduced-motion 下时钟虽冻结，卡片与玻璃层也不会错位 */
const onReflow = () => redrawOnce()

onMounted(() => {
  // 无条件注册：先在 classic 挂载、后切 liquid 时也不会漏注册
  document.addEventListener('visibilitychange', onVisibility)
  window.addEventListener('resize', onReflow)
  window.addEventListener('scroll', onReflow, { capture: true, passive: true })
  if (!isLiquid.value) return
  boot()
})

watch(isLiquid, (liquid) => {
  if (liquid) {
    boot()
  } else {
    teardown()
  }
})

onUnmounted(() => {
  document.removeEventListener('visibilitychange', onVisibility)
  window.removeEventListener('resize', onReflow)
  window.removeEventListener('scroll', onReflow, { capture: true })
  stopThemeObserver?.()
  stopThemeObserver = null
  teardown()
})

defineExpose({ engineMode })
</script>

<template>
  <canvas
    v-show="isLiquid"
    :key="canvasKey"
    id="gl-canvas"
    ref="canvas"
    class="lg-canvas"
    aria-hidden="true"
  ></canvas>
</template>

<style scoped>
.lg-canvas {
  position: fixed;
  inset: 0;
  z-index: 0;
  width: 100%;
  height: 100%;
  pointer-events: none;
}
</style>
