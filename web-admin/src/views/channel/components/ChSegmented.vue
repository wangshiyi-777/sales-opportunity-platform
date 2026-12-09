<script lang="ts">
export interface ChSegmentedOption {
  /** 选中后回传的值（字符串或数字，统一按 String 比较） */
  value: string | number
  /** 段上显示的文字，人话，不超过 6 个字 */
  label: string
  /** 可选前置线性图标（ChIcon 名字），只在 md 尺寸下显示 */
  icon?: string
  /** 可选右侧等宽数字计数徽标（0 或不传不显示） */
  count?: number | null
  /** 禁用该段 */
  disabled?: boolean
  /** 悬停一句话提示 */
  title?: string
}
</script>

<script lang="ts" setup>
/**
 * 八期 B-01：全站唯一凹槽分段器（对齐 ref-1a 工作台「全部 / 跑单 / 交付 / 核账」）
 *
 * 为什么要有它：
 *   老站里同一屏混着三套筛选——`el-radio-button` 灰槽、`el-tabs` 下划线、
 *   手写圆形药丸，激活态互相打架。这里收成一套：灰底凹槽 `--ap-bg-well` +
 *   白色滑块 `--ap-bg-knob` + `7px` 圆角，左边可选一枚 1.65px 线性图标，
 *   右边可选等宽数字计数。
 *
 * 用法：
 *   <ChSegmented v-model="scope" :options="[{ value: 'all', label: '全部' }, { value: 'mine', label: '只看我负责', icon: 'user' }]" />
 *   <ChSegmented v-model="sort" size="sm" :options="list" />
 *
 * 双向绑定：`v-model` 直接绑定 `value`；老版（classic）退回普通文字页签，不抢老版配色。
 */
import { computed } from 'vue'
import ChIcon from './ChIcon.vue'
import type { ChIconName } from './ChIcon.vue'

defineOptions({ name: 'ChSegmented' })

const props = withDefaults(
  defineProps<{
    modelValue: string | number | null | undefined
    options: ChSegmentedOption[]
    /** sm：24px 高、11.5px 字（表格工具栏）；md：28px 高、12.5px 字（页头视角） */
    size?: 'sm' | 'md'
    /** 铺满父容器宽度 */
    block?: boolean
    /** 无障碍名称 */
    ariaLabel?: string
  }>(),
  { size: 'md', block: false, ariaLabel: '分段筛选' }
)

const emit = defineEmits<{
  (e: 'update:modelValue', value: string | number): void
  (e: 'change', value: string | number): void
}>()

const pick = (opt: ChSegmentedOption) => {
  if (opt.disabled) return
  emit('update:modelValue', opt.value)
  emit('change', opt.value)
}

const isActive = (opt: ChSegmentedOption) => String(props.modelValue) === String(opt.value)

const iconOf = (opt: ChSegmentedOption): ChIconName =>
  (opt.icon || 'grid') as ChIconName

const showIcon = computed(() => props.size === 'md' && props.options.some((o) => o.icon))
</script>

<template>
  <div
    class="ch-seg"
    :class="[`is-${size}`, { 'is-block': block }]"
    role="radiogroup"
    :aria-label="ariaLabel"
  >
    <button
      v-for="opt in options"
      :key="String(opt.value)"
      type="button"
      role="radio"
      class="ch-seg__item"
      :class="{ 'is-on': isActive(opt) }"
      :aria-checked="isActive(opt)"
      :disabled="opt.disabled"
      :title="opt.title || opt.label"
      @click="pick(opt)"
    >
      <ChIcon v-if="showIcon && opt.icon" :name="iconOf(opt)" :size="12.5" class="ch-seg__ico" />
      <span class="ch-seg__label">{{ opt.label }}</span>
      <span v-if="opt.count != null && opt.count > 0" class="ch-seg__count">{{ opt.count }}</span>
    </button>
  </div>
</template>

<style scoped>
.ch-seg {
  display: inline-flex;
  flex-wrap: wrap;
  gap: 2px;
  padding: 2px;
  background: var(--ap-bg-well);
  border-radius: var(--ap-r-ctrl, 8px);
  box-shadow: var(--ap-shadow-well, none);
}

.ch-seg.is-block {
  display: flex;
  width: 100%;
}

.ch-seg.is-block .ch-seg__item {
  flex: 1;
  justify-content: center;
}

.ch-seg__item {
  display: inline-flex;
  gap: 5px;
  align-items: center;
  height: 24px;
  padding: 0 10px;
  font-family: inherit;
  font-size: 11.5px;
  font-weight: 400;
  line-height: 24px;
  color: var(--ap-ink-2);
  cursor: pointer;
  background: transparent;
  border: 0;
  border-radius: var(--ap-r-knob, 6px);
  outline: none;
  transition:
    background-color 0.16s ease,
    color 0.16s ease,
    box-shadow 0.16s ease;
}

.ch-seg.is-md .ch-seg__item {
  height: 26px;
  padding: 0 11px;
  font-size: 12.5px;
  line-height: 26px;
}

.ch-seg__item:hover {
  color: var(--ap-ink-1);
}

.ch-seg__item:focus-visible {
  box-shadow: 0 0 0 2px var(--ap-cobalt-bd);
}

.ch-seg__item.is-on {
  font-weight: 500;
  color: var(--ap-ink-1);
  background: var(--ap-bg-knob);
  box-shadow: var(--ap-shadow-knob, 0 1px 2px rgb(15 23 42 / 9%));
}

.ch-seg__item:disabled {
  color: var(--ap-ink-3);
  cursor: not-allowed;
  opacity: 0.55;
}

.ch-seg__ico {
  flex: none;
  color: currentcolor;
  opacity: 0.8;
}

.ch-seg__item.is-on .ch-seg__ico {
  opacity: 1;
}

.ch-seg__count {
  min-width: 15px;
  padding: 0 4px;
  font-family: var(--ap-font-num, ui-monospace, 'SFMono-Regular', monospace);
  font-size: 10.5px;
  font-variant-numeric: tabular-nums;
  line-height: 15px;
  color: var(--ap-ink-3);
  text-align: center;
  background: var(--ap-bg-subtle);
  border-radius: 999px;
}

.ch-seg__item.is-on .ch-seg__count {
  color: var(--ap-cobalt);
  background: var(--ap-cobalt-bg);
}

/* 老版：禁止 .ap-* 外溢；分段器退成朴素文字页签 */
html[data-ui-edition='classic'] .ch-seg {
  background: transparent;
  border-radius: 0;
}

html[data-ui-edition='classic'] .ch-seg__item.is-on {
  color: var(--el-color-primary);
  background: transparent;
  box-shadow: none;
}
</style>
