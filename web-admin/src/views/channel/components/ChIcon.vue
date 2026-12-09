<script lang="ts">
export type ChIconName =
  | 'grid'
  | 'folder'
  | 'users'
  | 'wallet'
  | 'bar-chart'
  | 'sliders'
  | 'archive'
  | 'search'
  | 'inbox'
  | 'plus'
  | 'clock'
  | 'calendar'
  | 'copy'
  | 'check'
  | 'phone'
  | 'building'
  | 'user'
  | 'file-text'
  | 'coin'
  | 'alert-circle'
  | 'sparkles'
  | 'sun'
  | 'moon'
  | 'layers'
  | 'chevron-right'
  | 'chevron-down'
  | 'arrow-right'
  | 'close'
  | 'receipt'
  | 'invoice'
  | 'shield'
  | 'target'
  | 'wallet-in'
  | 'spark'
  | 'percent'
  | 'tag'
  | 'upload'
  | 'download'
  | 'filter'
  | 'forward'
  | 'lock'
  | 'alert-ring'
  | 'refresh'
  | 'send'
  | 'eye'
  | 'more'
  | 'star'
  | 'flag'
  | 'globe'
  | 'map-pin'
  | 'link'
  | 'mail'
  | 'message'
  | 'edit'
  | 'trash'
  | 'plus-circle'
  | 'minus-circle'
  | 'check-circle'
  | 'x-circle'
  | 'info'
  | 'credit-card'
  | 'book'
  | 'trending-up'
  | 'pie'
  | 'list'
  | 'arrow-left'
  | 'arrow-up'
  | 'arrow-down'
  | 'handshake'
  | 'crosshair'
  | 'route'
  | 'brand-ledger'
  | 'ring-25'
  | 'ring-50'
  | 'ring-75'
  | 'ring-100'
</script>

<script lang="ts" setup>
/**
 * 七期 A-01：全站统一 `1.65px` 圆端线性矢量图标
 *
 * 为什么不用图标字体 / iconify：
 *   老站里同一屏幕混着 ep / radix / antd 三套图标，粗细从 1px 到 2.5px 参差，
 *   缩放后线条发毛。这里内置一套 24x24 网格、统一 stroke-width=1.65、圆角端点的
 *   自绘 SVG，任何尺寸收缩（11~18px）都保持同一股细线劲道。
 *
 * 用法：
 *   <ChIcon name="folder" :size="16" />
 *   <ChIcon name="clock" :size="11.5" color="var(--ap-ruby)" />
 *   <ChIcon name="ring-75" :size="12" />   // 微进度环，圆环剩余轨道用 22% 透明同色描边
 */
import { computed } from 'vue'

defineOptions({ name: 'ChIcon' })

const props = withDefaults(
  defineProps<{
    name: ChIconName
    /** 像素尺寸（正圆外框），默认 16 */
    size?: number | string
    /** 线色；不传走 currentColor，跟随文字色 */
    color?: string
    /** 微进度环专用：进度值 0~100，不传则按名字里的 ring-XX 推导 */
    progress?: number
  }>(),
  { size: 16, color: '', progress: undefined }
)

const RING_PROGRESS: Record<string, number> = {
  'ring-25': 25,
  'ring-50': 50,
  'ring-75': 75,
  'ring-100': 100
}

const px = computed(() => (typeof props.size === 'number' ? `${props.size}px` : props.size))

/** 微进度环：半径 7.5 的圆周 */
const RING_R = 7.5
const ringLen = computed(() => 2 * Math.PI * RING_R)
const ringValue = computed(() => {
  if (props.progress != null) return Math.max(0, Math.min(100, Number(props.progress)))
  return RING_PROGRESS[props.name] ?? 0
})
const ringOffset = computed(() => ringLen.value * (1 - ringValue.value / 100))
</script>

<template>
  <svg
    :width="px"
    :height="px"
    viewBox="0 0 24 24"
    fill="none"
    class="ch-icon"
    :style="color ? { color } : undefined"
    aria-hidden="true"
    focusable="false"
  >
    <template v-if="name.startsWith('ring-')">
      <!-- 剩余轨道：同色 22% 透明，替代死粗的灰底方块 -->
      <circle cx="12" cy="12" :r="RING_R" stroke="currentColor" stroke-opacity="0.22" stroke-width="1.6" />
      <circle
        cx="12"
        cy="12"
        :r="RING_R"
        stroke="currentColor"
        stroke-width="1.6"
        stroke-linecap="round"
        :stroke-dasharray="ringLen"
        :stroke-dashoffset="ringOffset"
        transform="rotate(-90 12 12)"
      />
    </template>
    <template v-else-if="name === 'grid'">
      <rect x="3.75" y="3.75" width="6.5" height="6.5" rx="1.9" />
      <rect x="13.75" y="3.75" width="6.5" height="6.5" rx="1.9" />
      <rect x="3.75" y="13.75" width="6.5" height="6.5" rx="1.9" />
      <rect x="13.75" y="13.75" width="6.5" height="6.5" rx="1.9" />
    </template>
    <template v-else-if="name === 'folder'">
      <path d="M3.75 7.4c0-1.05.85-1.9 1.9-1.9h3.4c.55 0 1.07.24 1.42.65l.9 1.1h7.98c1.05 0 1.9.85 1.9 1.9v8.05c0 1.05-.85 1.9-1.9 1.9H5.65c-1.05 0-1.9-.85-1.9-1.9V7.4Z" />
    </template>
    <template v-else-if="name === 'users'">
      <circle cx="9.2" cy="8.4" r="3.15" />
      <path d="M3.9 19.4c0-2.9 2.37-5.05 5.3-5.05s5.3 2.15 5.3 5.05" />
      <path d="M15.6 5.9a2.9 2.9 0 0 1 0 5.55" />
      <path d="M16.9 14.6c1.95.5 3.35 2.15 3.35 4.2" />
    </template>
    <template v-else-if="name === 'wallet'">
      <rect x="3.5" y="6.1" width="17" height="13.4" rx="3.2" />
      <path d="M3.5 10.4h17" />
      <path d="M16.1 15.05h1.9" />
    </template>
    <template v-else-if="name === 'bar-chart'">
      <path d="M5.4 19.4V13.2" />
      <path d="M11.15 19.4V6.6" />
      <path d="M16.9 19.4v-8.6" />
    </template>
    <template v-else-if="name === 'sliders'">
      <path d="M4.2 7.6h9.1" />
      <path d="M17.6 7.6h2.2" />
      <circle cx="15.35" cy="7.6" r="2.05" />
      <path d="M4.2 16.4h3.2" />
      <path d="M11.7 16.4h8.1" />
      <circle cx="9.5" cy="16.4" r="2.05" />
    </template>
    <template v-else-if="name === 'archive'">
      <rect x="3.6" y="4.4" width="16.8" height="4.1" rx="1.4" />
      <path d="M5.2 8.5v9.35c0 .9.72 1.65 1.65 1.65h10.3c.9 0 1.65-.72 1.65-1.65V8.5" />
      <path d="M10.1 12.3h3.8" />
    </template>
    <template v-else-if="name === 'search'">
      <circle cx="10.9" cy="10.9" r="6.1" />
      <path d="m15.5 15.5 3.9 3.9" />
    </template>
    <template v-else-if="name === 'inbox'">
      <path d="M3.9 13.3 6.1 6.4a1.9 1.9 0 0 1 1.8-1.3h8.2a1.9 1.9 0 0 1 1.8 1.3l2.2 6.9" />
      <path d="M3.9 13.3v4.1c0 1.05.85 1.9 1.9 1.9h12.4c1.05 0 1.9-.85 1.9-1.9v-4.1h-4.35l-1.1 1.9H9.35l-1.1-1.9H3.9Z" />
    </template>
    <template v-else-if="name === 'plus'">
      <path d="M12 5.4v13.2" />
      <path d="M5.4 12h13.2" />
    </template>
    <template v-else-if="name === 'clock'">
      <circle cx="12" cy="12" r="8.1" />
      <path d="M12 7.7V12l2.85 1.85" />
    </template>
    <template v-else-if="name === 'calendar'">
      <rect x="3.9" y="5.3" width="16.2" height="14.3" rx="2.6" />
      <path d="M3.9 9.6h16.2" />
      <path d="M8.3 3.9v2.8" />
      <path d="M15.7 3.9v2.8" />
    </template>
    <template v-else-if="name === 'copy'">
      <rect x="8.6" y="8.6" width="11.1" height="11.1" rx="2.5" />
      <path d="M15.4 5.6a2 2 0 0 0-2-1.7H7.1a3 3 0 0 0-3 3v6.3a2 2 0 0 0 1.7 2" />
    </template>
    <template v-else-if="name === 'check'">
      <path d="m5.2 12.6 4.3 4.3 9.3-9.8" />
    </template>
    <template v-else-if="name === 'phone'">
      <path d="M8.1 3.9H5.9c-1.1 0-2 .95-1.85 2.05.55 6.05 5.1 10.6 11.15 11.15 1.1.1 2.05-.75 2.05-1.85v-2.2c0-.85-.55-1.6-1.35-1.85l-2.1-.7c-.7-.25-1.5 0-1.95.6l-.75.95a12.4 12.4 0 0 1-4.9-4.9l.95-.75c.6-.45.85-1.25.6-1.95l-.7-2.1A1.95 1.95 0 0 0 8.1 3.9Z" />
    </template>
    <template v-else-if="name === 'building'">
      <path d="M4.6 20.1V5.4c0-1 .8-1.8 1.8-1.8h6.6c1 0 1.8.8 1.8 1.8v14.7" />
      <path d="M14.8 9.2h3c1 0 1.8.8 1.8 1.8v9.1" />
      <path d="M3.1 20.1h17.8" />
      <path d="M7.6 7.5h1.6" />
      <path d="M7.6 11.1h1.6" />
      <path d="M7.6 14.7h1.6" />
      <path d="M11 7.5h1.6" />
      <path d="M11 11.1h1.6" />
      <path d="M11 14.7h1.6" />
    </template>
    <template v-else-if="name === 'user'">
      <circle cx="12" cy="8.2" r="3.9" />
      <path d="M4.7 20.1c0-3.6 3.25-6.35 7.3-6.35s7.3 2.75 7.3 6.35" />
    </template>
    <template v-else-if="name === 'file-text'">
      <path d="M13.4 3.9H7.5a2.6 2.6 0 0 0-2.6 2.6v11c0 1.45 1.15 2.6 2.6 2.6h9c1.45 0 2.6-1.15 2.6-2.6V9.5l-5.7-5.6Z" />
      <path d="M13.2 3.9v4c0 1.1.9 2 2 2h3.9" />
      <path d="M8.7 13.1h6.6" />
      <path d="M8.7 16.5h4.4" />
    </template>
    <template v-else-if="name === 'coin'">
      <circle cx="12" cy="12" r="8.2" />
      <path d="M12 7.4v9.2" />
      <path d="M14.6 9.6c-.5-.85-1.45-1.4-2.6-1.4-1.6 0-2.75.85-2.75 2.05 0 1.25 1.1 1.7 2.75 2.05 1.65.35 2.75.8 2.75 2.05 0 1.2-1.15 2.05-2.75 2.05-1.15 0-2.1-.55-2.6-1.4" />
    </template>
    <template v-else-if="name === 'alert-circle'">
      <circle cx="12" cy="12" r="8.1" />
      <path d="M12 7.8v4.9" />
      <path d="M12 16.1h.01" />
    </template>
    <template v-else-if="name === 'sparkles'">
      <path d="M11 4.2 12.5 8.5 16.8 10 12.5 11.5 11 15.8 9.5 11.5 5.2 10 9.5 8.5 11 4.2Z" />
      <path d="M17.6 14.6l.8 2.3 2.3.8-2.3.8-.8 2.3-.8-2.3-2.3-.8 2.3-.8.8-2.3Z" />
    </template>
    <template v-else-if="name === 'sun'">
      <circle cx="12" cy="12" r="4.05" />
      <path d="M12 3.2v1.9" />
      <path d="M12 18.9v1.9" />
      <path d="M3.2 12h1.9" />
      <path d="M18.9 12h1.9" />
      <path d="m5.75 5.75 1.35 1.35" />
      <path d="m16.9 16.9 1.35 1.35" />
      <path d="m18.25 5.75-1.35 1.35" />
      <path d="m7.1 16.9-1.35 1.35" />
    </template>
    <template v-else-if="name === 'moon'">
      <path d="M19.8 14.7A8.1 8.1 0 0 1 9.3 4.2 8.15 8.15 0 1 0 19.8 14.7Z" />
    </template>
    <template v-else-if="name === 'layers'">
      <path d="m12 3.9 8.1 4.05L12 12 3.9 7.95 12 3.9Z" />
      <path d="m3.9 12 8.1 4.05L20.1 12" />
      <path d="m3.9 16.05 8.1 4.05 8.1-4.05" />
    </template>
    <template v-else-if="name === 'chevron-right'">
      <path d="m9.4 5.9 6.1 6.1-6.1 6.1" />
    </template>
    <template v-else-if="name === 'chevron-down'">
      <path d="m5.9 9.4 6.1 6.1 6.1-6.1" />
    </template>
    <template v-else-if="name === 'arrow-right'">
      <path d="M4.4 12h15.2" />
      <path d="m13.6 6 6 6-6 6" />
    </template>
    <template v-else-if="name === 'close'">
      <path d="m6.3 6.3 11.4 11.4" />
      <path d="m17.7 6.3-11.4 11.4" />
    </template>
    <template v-else-if="name === 'receipt'">
      <path d="M6.1 3.9h11.8v16.2l-2.36-1.5-2.36 1.5-2.36-1.5-2.36 1.5-2.36-1.5V3.9Z" />
      <path d="M9.4 8.2h5.2" />
      <path d="M9.4 11.5h5.2" />
      <path d="M9.4 14.8h3" />
    </template>
    <template v-else-if="name === 'invoice'">
      <path d="M13.4 3.9H7.4a2.5 2.5 0 0 0-2.5 2.5v11.1c0 1.4 1.1 2.5 2.5 2.5h9.2c1.4 0 2.5-1.1 2.5-2.5V9.6l-5.7-5.7Z" />
      <path d="M13.1 3.9v3.9c0 1 .8 1.8 1.8 1.8h3.7" />
      <path d="M12 17.6v-4.3" />
      <path d="M13.7 14.4c-.4-.55-1-.9-1.7-.9-1 0-1.7.5-1.7 1.15 0 .7.6.95 1.7 1.15 1.1.2 1.7.45 1.7 1.15 0 .65-.7 1.15-1.7 1.15-.7 0-1.3-.35-1.7-.9" />
    </template>
    <template v-else-if="name === 'shield'">
      <path d="M12 3.5 5.1 6v5.5c0 4.15 2.9 7.5 6.9 9 4-1.5 6.9-4.85 6.9-9V6L12 3.5Z" />
      <path d="m9.2 11.8 1.9 1.9 3.7-3.9" />
    </template>
    <template v-else-if="name === 'target'">
      <circle cx="12" cy="12" r="8.3" />
      <circle cx="12" cy="12" r="4.5" />
      <circle cx="12" cy="12" r="0.9" />
    </template>
    <template v-else-if="name === 'wallet-in'">
      <rect x="3.5" y="6.1" width="17" height="13.4" rx="3.2" />
      <path d="M3.5 10.4h17" />
      <path d="M13.1 15.05h5.4" />
      <path d="m16.4 12.9 2.2 2.15-2.2 2.15" />
    </template>
    <template v-else-if="name === 'spark'">
      <path d="M12 3.6 13.9 9 19.3 10.9 13.9 12.8 12 18.2 10.1 12.8 4.7 10.9 10.1 9 12 3.6Z" />
    </template>
    <template v-else-if="name === 'percent'">
      <path d="M18.4 5.6 5.6 18.4" />
      <circle cx="7.6" cy="7.6" r="1.9" />
      <circle cx="16.4" cy="16.4" r="1.9" />
    </template>
    <template v-else-if="name === 'tag'">
      <path d="M11.1 3.9H5.9c-1.1 0-2 .9-2 2v5.2c0 .55.22 1.05.6 1.42l7.3 7.3c.78.78 2.05.78 2.83 0l5.2-5.2c.78-.78.78-2.05 0-2.83l-7.3-7.3a2 2 0 0 0-1.42-.6Z" />
      <circle cx="8.3" cy="8.3" r="1.15" />
    </template>
    <template v-else-if="name === 'upload'">
      <path d="M12 15.6V4.2" />
      <path d="m7.9 8.3 4.1-4.1 4.1 4.1" />
      <path d="M4.2 15.4v2.6c0 1 .8 1.8 1.8 1.8h12c1 0 1.8-.8 1.8-1.8v-2.6" />
    </template>
    <template v-else-if="name === 'download'">
      <path d="M12 4.2v11.4" />
      <path d="m7.9 11.5 4.1 4.1 4.1-4.1" />
      <path d="M4.2 15.4v2.6c0 1 .8 1.8 1.8 1.8h12c1 0 1.8-.8 1.8-1.8v-2.6" />
    </template>
    <template v-else-if="name === 'filter'">
      <path d="M4 5.4h16l-6.2 7.4v5.6l-3.6-1.9v-3.7L4 5.4Z" />
    </template>
    <template v-else-if="name === 'forward'">
      <path d="M13.6 5.6 20 12l-6.4 6.4" />
      <path d="M20 12H4.2" />
    </template>
    <template v-else-if="name === 'lock'">
      <rect x="4.9" y="10.3" width="14.2" height="9.7" rx="2.6" />
      <path d="M8.2 10.3V7.8a3.8 3.8 0 0 1 7.6 0v2.5" />
      <path d="M12 14.4v1.8" />
    </template>
    <template v-else-if="name === 'alert-ring'">
      <circle cx="12" cy="12" r="8.1" />
      <path d="M12 7.6v5" />
      <path d="M12 15.9h.01" />
    </template>
    <template v-else-if="name === 'refresh'">
      <path d="M19.2 10.2a7.4 7.4 0 0 0-12.6-3.5L4.2 9" />
      <path d="M4.2 4.6V9h4.4" />
      <path d="M4.8 13.8a7.4 7.4 0 0 0 12.6 3.5l2.4-2.3" />
      <path d="M19.8 19.4V15h-4.4" />
    </template>
    <template v-else-if="name === 'send'">
      <path d="M20.2 4.2 10.4 14" />
      <path d="M20.2 4.2 14 20.1l-3.6-6.1-6.1-3.6L20.2 4.2Z" />
    </template>
    <template v-else-if="name === 'eye'">
      <path d="M2.6 12S6.1 5.9 12 5.9 21.4 12 21.4 12 17.9 18.1 12 18.1 2.6 12 2.6 12Z" />
      <circle cx="12" cy="12" r="2.9" />
    </template>
    <template v-else-if="name === 'more'">
      <circle cx="6.2" cy="12" r="1.15" />
      <circle cx="12" cy="12" r="1.15" />
      <circle cx="17.8" cy="12" r="1.15" />
    </template>
    <template v-else-if="name === 'star'">
      <path d="m12 3.9 2.55 5.2 5.7.83-4.12 4.02.97 5.68L12 16.94l-5.1 2.69.97-5.68L3.75 9.93l5.7-.83L12 3.9Z" />
    </template>
    <template v-else-if="name === 'flag'">
      <path d="M5.6 21v-16" />
      <path d="M5.6 4.2h9.1l-1.5 3.4 1.5 3.4H5.6" />
    </template>
    <template v-else-if="name === 'globe'">
      <circle cx="12" cy="12" r="8.2" />
      <path d="M3.8 12h16.4" />
      <path d="M12 3.8c2.15 2.2 3.35 5.13 3.35 8.2s-1.2 6-3.35 8.2c-2.15-2.2-3.35-5.13-3.35-8.2s1.2-6 3.35-8.2Z" />
    </template>
    <template v-else-if="name === 'map-pin'">
      <path d="M12 20.6s-6.4-5.6-6.4-10.35A6.4 6.4 0 0 1 12 3.9a6.4 6.4 0 0 1 6.4 6.35C18.4 15 12 20.6 12 20.6Z" />
      <circle cx="12" cy="10.15" r="2.35" />
    </template>
    <template v-else-if="name === 'link'">
      <path d="M10.1 13.9a3.9 3.9 0 0 0 5.6 0l3-3a3.9 3.9 0 0 0-5.5-5.5l-1.5 1.5" />
      <path d="M13.9 10.1a3.9 3.9 0 0 0-5.6 0l-3 3a3.9 3.9 0 0 0 5.5 5.5l1.5-1.5" />
    </template>
    <template v-else-if="name === 'mail'">
      <rect x="3.4" y="5.4" width="17.2" height="13.2" rx="2.6" />
      <path d="m4.4 7.2 7.6 5.5 7.6-5.5" />
    </template>
    <template v-else-if="name === 'message'">
      <path d="M20.1 11.6c0 3.65-3.62 6.6-8.1 6.6-.93 0-1.83-.13-2.66-.36L4.9 19.8l1.15-3.1a6.2 6.2 0 0 1-2.15-4.6c0-3.65 3.62-6.6 8.1-6.6s8.1 2.95 8.1 6.6Z" />
    </template>
    <template v-else-if="name === 'edit'">
      <path d="M16 4.9a2.2 2.2 0 0 1 3.1 3.1L8.7 18.4l-4.2 1.05L5.55 15.2 16 4.9Z" />
      <path d="m14.2 6.7 3.1 3.1" />
    </template>
    <template v-else-if="name === 'trash'">
      <path d="M4.6 6.9h14.8" />
      <path d="M9.4 6.9V5c0-.72.58-1.3 1.3-1.3h2.6c.72 0 1.3.58 1.3 1.3v1.9" />
      <path d="M6.4 6.9l.85 13.05c.04.6.54 1.05 1.14 1.05h7.22c.6 0 1.1-.45 1.14-1.05L17.6 6.9" />
      <path d="M10.3 10.9v5.4" />
      <path d="M13.7 10.9v5.4" />
    </template>
    <template v-else-if="name === 'plus-circle'">
      <circle cx="12" cy="12" r="8.2" />
      <path d="M12 8.3v7.4" />
      <path d="M8.3 12h7.4" />
    </template>
    <template v-else-if="name === 'minus-circle'">
      <circle cx="12" cy="12" r="8.2" />
      <path d="M8.3 12h7.4" />
    </template>
    <template v-else-if="name === 'check-circle'">
      <circle cx="12" cy="12" r="8.2" />
      <path d="m8.3 12.2 2.6 2.6 4.8-5.1" />
    </template>
    <template v-else-if="name === 'x-circle'">
      <circle cx="12" cy="12" r="8.2" />
      <path d="m9.1 9.1 5.8 5.8" />
      <path d="m14.9 9.1-5.8 5.8" />
    </template>
    <template v-else-if="name === 'info'">
      <circle cx="12" cy="12" r="8.2" />
      <path d="M12 11.1v5.2" />
      <path d="M12 8.1h.01" />
    </template>
    <template v-else-if="name === 'credit-card'">
      <rect x="3.1" y="5.8" width="17.8" height="12.4" rx="2.6" />
      <path d="M3.1 10.1h17.8" />
      <path d="M6.6 14.8h3.2" />
    </template>
    <template v-else-if="name === 'book'">
      <path d="M4.4 4.9c0-.72.58-1.3 1.3-1.3h4.1c1 0 1.85.5 2.2 1.3.35-.8 1.2-1.3 2.2-1.3h4.1c.72 0 1.3.58 1.3 1.3v13.6c0 .72-.58 1.3-1.3 1.3h-4.1c-1.1 0-2 .62-2.2 1.55-.2-.93-1.1-1.55-2.2-1.55H5.7c-.72 0-1.3-.58-1.3-1.3V4.9Z" />
      <path d="M12 6.2v13.15" />
    </template>
    <template v-else-if="name === 'trending-up'">
      <path d="m3.6 16.4 5.3-5.3 3.6 3.6 7.9-7.9" />
      <path d="M15.6 6.8h4.8v4.8" />
    </template>
    <template v-else-if="name === 'pie'">
      <path d="M11.1 3.9A8.1 8.1 0 1 0 20.1 12.9h-9v-9Z" />
      <path d="M13.9 3.9a6.2 6.2 0 0 1 6.2 6.2h-6.2V3.9Z" />
    </template>
    <template v-else-if="name === 'list'">
      <path d="M8.4 6.6h11.4" />
      <path d="M8.4 12h11.4" />
      <path d="M8.4 17.4h11.4" />
      <path d="M4.4 6.6h.01" />
      <path d="M4.4 12h.01" />
      <path d="M4.4 17.4h.01" />
    </template>
    <template v-else-if="name === 'arrow-left'">
      <path d="M19.6 12H4.4" />
      <path d="m10.4 6-6 6 6 6" />
    </template>
    <template v-else-if="name === 'arrow-up'">
      <path d="M12 19.6V4.4" />
      <path d="m6 10.4 6-6 6 6" />
    </template>
    <template v-else-if="name === 'arrow-down'">
      <path d="M12 4.4v15.2" />
      <path d="m6 13.6 6 6 6-6" />
    </template>
    <template v-else-if="name === 'handshake'">
      <path d="m3.9 11.1 3.4-3.4a1.9 1.9 0 0 1 1.35-.55h3.5c.5 0 .97.2 1.32.55l3.9 3.9" />
      <path d="m20.1 11.1-3.3 3.4a1.9 1.9 0 0 1-2.72 0l-1.05-1.05" />
      <path d="M11.4 8.75 9.3 10.9a1.5 1.5 0 0 0 2.1 2.1l1.1-1.1" />
    </template>
    <template v-else-if="name === 'crosshair'">
      <circle cx="12" cy="12" r="7.4" />
      <path d="M12 2.9v3.3" />
      <path d="M12 17.8v3.3" />
      <path d="M2.9 12h3.3" />
      <path d="M17.8 12h3.3" />
    </template>
    <template v-else-if="name === 'route'">
      <circle cx="6.4" cy="6.4" r="2.5" />
      <circle cx="17.6" cy="17.6" r="2.5" />
      <path d="M8.9 6.4h5.2a3.5 3.5 0 0 1 0 7H9.9a3.5 3.5 0 0 0 0 7h5.2" transform="translate(0 -1.5)" />
    </template>
    <template v-else-if="name === 'brand-ledger'">
      <rect x="4.2" y="3.8" width="15.6" height="16.4" rx="3" />
      <path d="M8.4 3.8v16.4" />
      <path d="M11.4 9.2h5.2" />
      <path d="M11.4 13.4h3.8" />
    </template>
  </svg>
</template>

<style scoped>
.ch-icon {
  display: inline-block;
  flex: none;
  overflow: visible;
  vertical-align: middle;
  color: currentcolor;
  stroke: currentcolor;
  stroke-width: 1.55;
  stroke-linecap: round;
  stroke-linejoin: round;
}
</style>
