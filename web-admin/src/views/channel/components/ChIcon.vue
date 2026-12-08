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
      <circle cx="12" cy="12" :r="RING_R" stroke="currentColor" stroke-opacity="0.22" stroke-width="1.65" />
      <circle
        cx="12"
        cy="12"
        :r="RING_R"
        stroke="currentColor"
        stroke-width="1.65"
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
  stroke-width: 1.65;
  stroke-linecap: round;
  stroke-linejoin: round;
}
</style>
