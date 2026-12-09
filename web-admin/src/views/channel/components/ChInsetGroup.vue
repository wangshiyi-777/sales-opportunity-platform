<script lang="ts">
export type ChInsetColumn = 1 | 2 | 3
</script>

<script lang="ts" setup>
/**
 * 八期 B-01：无框内嵌分组表单底座（对齐 ref-1b `Inset Grouped Form Sheet`）
 *
 * 结构：
 *   [组头] 1.65px 线性图标 + 12px 石板灰标题 ........ 右侧提示 / ChBadge
 *   ┌ 13px 圆角白卡（夜 #1D222B）────────────────┐
 *   │ <ChInsetRow>  左字段名，右对齐插槽值，行间内缩 0.5px 切线  │
 *   └────────────────────────────────────────────┘
 *
 * 用法：
 *   <ChInsetGroup title="合同" icon="file-text" hint="22 万">
 *     <template #actions><ChBadge tone="cobalt">已签</ChBadge></template>
 *     <ChInsetRow label="本方合同" icon="shield">{{ formatWan(amount) }}</ChInsetRow>
 *   </ChInsetGroup>
 *
 * 多列：`columns="2"` 时子级自动按 `.ap-inset-grid` 两列排布（竖切线由 CSS 出）。
 */
import { computed } from 'vue'
import ChIcon from './ChIcon.vue'
import type { ChIconName } from './ChIcon.vue'

defineOptions({ name: 'ChInsetGroup' })

const props = withDefaults(
  defineProps<{
    /** 组头标题（人话，4~8 个字） */
    title?: string
    /** 组头左侧 1.65px 线性图标 */
    icon?: ChIconName | ''
    /** 组头右侧浅灰提示文字（金额 / 计数 / 一句话状态） */
    hint?: string
    columns?: ChInsetColumn
    /** 去掉白卡边框与底色，仅保留组头与行切线（用于嵌在已有白卡里） */
    plain?: boolean
    /** 去掉组头，仅出卡片（标题在外面自己写时用） */
    noHeader?: boolean
  }>(),
  { title: '', icon: '', hint: '', columns: 1, plain: false, noHeader: false }
)

const hasHeader = computed(() => !props.noHeader && (!!props.title || !!props.icon || !!props.hint))
</script>

<template>
  <section class="ch-inset" :class="{ 'is-plain': plain }">
    <header v-if="hasHeader" class="ch-inset__head">
      <ChIcon v-if="icon" :name="icon" :size="13.5" class="ch-inset__ico" />
      <span v-if="title" class="ch-inset__title">{{ title }}</span>
      <span class="ch-inset__spacer"></span>
      <slot name="actions"></slot>
      <span v-if="hint" class="ch-inset__hint">{{ hint }}</span>
    </header>
    <div class="ch-inset__body" :class="[`cols-${columns}`]">
      <slot></slot>
    </div>
    <footer v-if="$slots.footer" class="ch-inset__foot">
      <slot name="footer"></slot>
    </footer>
  </section>
</template>

<style scoped>
.ch-inset {
  margin-bottom: 12px;
}

.ch-inset:last-child {
  margin-bottom: 0;
}

.ch-inset__head {
  display: flex;
  gap: 6px;
  align-items: center;
  padding: 0 4px 7px;
}

.ch-inset__ico {
  flex: none;
  color: var(--ap-ink-3);
  opacity: 0.9;
}

.ch-inset__title {
  font-size: 11.5px;
  font-weight: 500;
  color: var(--ap-ink-3);
  letter-spacing: 0.02em;
}

.ch-inset__spacer {
  flex: 1;
}

.ch-inset__hint {
  font-family: var(--ap-font-num, ui-monospace, 'SFMono-Regular', monospace);
  font-size: 11.5px;
  font-variant-numeric: tabular-nums;
  color: var(--ap-ink-3);
}

.ch-inset__body {
  padding: 2px 15px;
  background: var(--ap-bg-card);
  border: 0;
  border-radius: var(--ap-r-group, 12px);
  box-shadow: var(--ap-shadow-card, 0 0 0 0.5px var(--ap-line));
}

.ch-inset.is-plain .ch-inset__body {
  padding: 0;
  background: transparent;
  border: 0;
  border-radius: 0;
}

/* 两 / 三列：内部子级自动排布，列间 0.5px 竖切线 */
.ch-inset__body.cols-2 {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  column-gap: 13px;
  align-items: stretch;
}

.ch-inset__body.cols-3 {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  column-gap: 13px;
  align-items: stretch;
}

.ch-inset__body.cols-2 :slotted(*),
.ch-inset__body.cols-3 :slotted(*) {
  min-width: 0;
}

.ch-inset__body.cols-2 :slotted(*:nth-child(2n)),
.ch-inset__body.cols-3 :slotted(*:not(:nth-child(3n + 1))) {
  padding-left: 13px;
  border-left: 0.5px solid var(--ap-line-soft);
}

.ch-inset__body.cols-2 :slotted(*:nth-child(n + 3)),
.ch-inset__body.cols-3 :slotted(*:nth-child(n + 4)) {
  border-top: 0.5px solid var(--ap-line-soft);
}

.ch-inset__foot {
  padding: 8px 3px 0;
  text-align: right;
}
</style>
