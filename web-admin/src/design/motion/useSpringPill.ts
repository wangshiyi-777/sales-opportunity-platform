/**
 * 九期 Phase 0 · 统一弹簧滑块胶囊 Hook
 *
 * 对齐原型 `slide(box)`：容器内放一枚绝对定位的 `.pill` 浮层，
 * 选中项加 `.on` 类，Hook 用 transform + width/height 把它滑到选中项位置。
 * 曲线统一 `cubic-bezier(0.3, 1.1, 0.4, 1)`（弹簧回弹），首次定位不加过渡避免飞入。
 *
 * 用法：
 *   const box = ref<HTMLElement>()
 *   useSpringPill(box)
 *   <nav ref="box" class="liquid-seg"><i class="pill" /><button class="on">…</button></nav>
 */
import { nextTick, onBeforeUnmount, onMounted, watch, type Ref } from 'vue'

export const SPRING_EASING = 'cubic-bezier(0.3, 1.1, 0.4, 1)'

/** 把容器里的 .pill 滑到当前 .on 项上；无选中项时彻底隐藏（宽/高/透明度清零，WebGL 也跳过）；首次定位关掉过渡避免飞入 */
export const slidePill = (box: HTMLElement | null | undefined) => {
  if (!box) return
  const pill = box.querySelector<HTMLElement>('.pill')
  if (!pill) return
  const active = box.querySelector<HTMLElement>('.on')
  if (!active) {
    pill.style.opacity = '0'
    pill.style.width = '0px'
    pill.style.height = '0px'
    delete pill.dataset.i
    return
  }
  const boxRect = box.getBoundingClientRect()
  const activeRect = active.getBoundingClientRect()
  const left = Math.round((activeRect.left - boxRect.left + box.scrollLeft) * 10) / 10
  const top = Math.round((activeRect.top - boxRect.top + box.scrollTop) * 10) / 10
  const first = !pill.dataset.i
  if (first) pill.style.transition = 'none'
  pill.style.opacity = '1'
  pill.style.transform = `translate(${left}px, ${top}px)`
  pill.style.width = `${activeRect.width}px`
  pill.style.height = `${activeRect.height}px`
  if (first) {
    // 强制回流后再恢复过渡，否则首帧位置与过渡会叠在一起
    void pill.offsetWidth
    pill.style.transition = ''
    pill.dataset.i = '1'
  }
}

/**
 * 绑定一个「弹簧胶囊」容器。
 * - 挂载后、activeKey 变化后各滑一次；
 * - ResizeObserver 盯着容器与选中项尺寸（侧栏折叠、字号调节、密度切换都会改尺寸）。
 */
export const useSpringPill = (
  box: Ref<HTMLElement | null | undefined>,
  activeKey?: Ref<string | number | null | undefined>
) => {
  let ro: ResizeObserver | null = null

  const update = () => slidePill(box.value)

  const bind = () => {
    ro?.disconnect()
    const el = box.value
    if (!el || typeof ResizeObserver === 'undefined') {
      ro = null
      return
    }
    ro = new ResizeObserver(() => update())
    ro.observe(el)
    const active = el.querySelector<HTMLElement>('.on')
    if (active) ro.observe(active)
  }

  onMounted(() => {
    nextTick(() => {
      update()
      bind()
    })
  })

  onBeforeUnmount(() => {
    ro?.disconnect()
    ro = null
  })

  if (activeKey) {
    watch(activeKey, () => nextTick(update))
  }

  return { update, rebind: bind }
}
