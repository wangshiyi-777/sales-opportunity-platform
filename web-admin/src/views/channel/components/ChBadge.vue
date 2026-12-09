<script lang="ts">
export type ChBadgeTone = 'cobalt' | 'ruby' | 'amber' | 'emerald' | 'neutral'
export type ChBadgeIcon =
  | 'clock'
  | 'dot'
  | 'ring'
  | 'check'
  | 'calendar'
  | 'alert'
  | 'coin'
  | 'file'
  | 'receipt'
  | 'shield'
  | 'tag'
  | 'user'
  | 'wallet'
  | 'building'
  | 'lock'
  | 'spark'
  | 'phone'
  | 'none'
</script>

<script lang="ts" setup>
/**
 * 七期 A-01：细描边丝绒胶囊微标（999px / 22px 高 / 0.5px 描边 / 11px 字）
 *
 * 统一替掉全站直角粉底、黄底粗方块标签。三种内置形态：
 *   clock  —— 微时钟细线 + 等宽天数（「超 81 天」），超期/耗时签
 *   ring   —— 微进度圆环 + 阶段名（「交付 · 初验完」），项目阶段签
 *   dot    —— 呼吸圆点 + 文字（「待补签」「高敞口」），状态提醒签
 *
 * 用法：
 *   <ChBadge tone="ruby" icon="clock">超 81 天</ChBadge>
 *   <ChBadge tone="amber" icon="ring" :progress="50">已定待补合同</ChBadge>
 *   <ChBadge tone="emerald" icon="dot">已收齐</ChBadge>
 */
import ChIcon from './ChIcon.vue'
import type { ChIconName } from './ChIcon.vue'

defineOptions({ name: 'ChBadge' })

const props = withDefaults(
  defineProps<{
    tone?: ChBadgeTone
    icon?: ChBadgeIcon
    /** 微进度环的进度 0~100（仅 icon="ring" 生效） */
    progress?: number
    /** 呼吸圆点是否走静态（默认呼吸动画，列表里大量标签时建议关掉更省电） */
    pulse?: boolean
    /** 紧凑模式：18px 高、10.5px 字，用于表格行内 */
    dense?: boolean
  }>(),
  { tone: 'neutral', icon: 'none', progress: 100, pulse: true, dense: false }
)

const iconName = computed<ChIconName | ''>(() => {
  switch (props.icon) {
    case 'clock':
      return 'clock'
    case 'check':
      return 'check'
    case 'calendar':
      return 'calendar'
    case 'alert':
      return 'alert-circle'
    case 'coin':
      return 'coin'
    case 'file':
      return 'file-text'
    case 'receipt':
      return 'receipt'
    case 'shield':
      return 'shield'
    case 'tag':
      return 'tag'
    case 'user':
      return 'user'
    case 'wallet':
      return 'wallet'
    case 'building':
      return 'building'
    case 'lock':
      return 'lock'
    case 'spark':
      return 'spark'
    case 'phone':
      return 'phone'
    default:
      return ''
  }
})
</script>

<template>
  <span class="ch-badge" :class="[`is-${tone}`, { 'is-dense': dense }]">
    <span v-if="icon === 'dot'" class="ch-badge__dot" :class="{ 'is-pulse': pulse }"></span>
    <ChIcon
      v-else-if="icon === 'ring'"
      name="ring-100"
      :progress="progress"
      :size="12"
      class="ch-badge__ring"
    />
    <ChIcon v-else-if="iconName" :name="iconName" :size="11.5" class="ch-badge__ico" />
    <span class="ch-badge__text"><slot></slot></span>
  </span>
</template>

<style scoped>
.ch-badge {
  display: inline-flex;
  gap: 5px;
  align-items: center;
  max-width: 100%;
  height: 22px;
  padding: 0 8.5px;
  font-size: 11px;
  font-weight: 500;
  line-height: 1;
  white-space: nowrap;
  border: 0.5px solid transparent;
  border-radius: 999px;
}

.ch-badge.is-dense {
  height: 18px;
  padding: 0 6.5px;
  font-size: 10.5px;
}

.ch-badge__text {
  overflow: hidden;
  text-overflow: ellipsis;
}

/* 呼吸圆点：5.5px 实心圆 + 极淡外扩光晕，状态签专用 */
.ch-badge__dot {
  flex: none;
  width: 5.5px;
  height: 5.5px;
  background: currentcolor;
  border-radius: 50%;
}

.ch-badge__dot.is-pulse {
  animation: ch-badge-pulse 2.4s ease-in-out infinite;
}

@keyframes ch-badge-pulse {
  0%,
  100% {
    opacity: 1;
  }

  55% {
    opacity: 0.55;
  }
}

.ch-badge__ring,
.ch-badge__ico {
  flex: none;
  opacity: 0.92;
}

.is-cobalt {
  color: var(--ap-cobalt);
  background: var(--ap-cobalt-bg);
  border-color: var(--ap-cobalt-bd);
}

.is-ruby {
  color: var(--ap-ruby);
  background: var(--ap-ruby-bg);
  border-color: var(--ap-ruby-bd);
}

.is-amber {
  color: var(--ap-amber);
  background: var(--ap-amber-bg);
  border-color: var(--ap-amber-bd);
}

.is-emerald {
  color: var(--ap-emerald);
  background: var(--ap-emerald-bg);
  border-color: var(--ap-emerald-bd);
}

.is-neutral {
  color: var(--ap-ink-2);
  background: var(--ap-bg-subtle);
  border-color: var(--ap-line);
}

/* 老版视图里这枚胶囊退回中性小标签，不抢老版配色 */
html[data-ui-edition='classic'] .ch-badge {
  animation: none;
  border-radius: 4px;
}
</style>
