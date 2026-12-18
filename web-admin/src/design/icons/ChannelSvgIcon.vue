<!--
  九期 Phase 0 · 渠道业务线统一线性 SVG 图标集

  规范（对齐原型 §2.5）：24×24 viewBox、显示尺寸 18–20px、stroke-width=1.6、
  圆端圆角、fill=none、全部使用 currentColor 自动适配日/夜；零 Emoji。
  图表专用 <svg> 请加 .viz-svg 以清除全局描边覆盖（见 liquid-tokens.scss）。
-->
<script lang="ts" setup>
import { computed } from 'vue'
import { PATHS, type ChannelSvgIconName } from './channelSvgIcon'

defineOptions({ name: 'ChannelSvgIcon' })

const props = withDefaults(
  defineProps<{
    name: ChannelSvgIconName
    /** 像素尺寸，默认 18（规范区间 18–20；行内紧凑处可传 13–16） */
    size?: number | string
    /** 线色；不传走 currentColor，跟随文字色 */
    color?: string
  }>(),
  { size: 18, color: '' }
)

const px = computed(() => (typeof props.size === 'number' ? `${props.size}px` : props.size))
/** 路径为项目自绘常量（非用户输入），用 v-html 安全渲染 */
const markup = computed(() => PATHS[props.name] ?? PATHS.empty)
</script>

<template>
  <svg
    class="lg-icon"
    :width="px"
    :height="px"
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    stroke-width="1.6"
    stroke-linecap="round"
    stroke-linejoin="round"
    :style="color ? { color } : undefined"
    aria-hidden="true"
    focusable="false"
    v-html="markup"
  />
</template>

<style scoped>
.lg-icon {
  flex: none;
  display: block;
}
</style>
