<script lang="ts" setup>
/**
 * 九期 Phase 0 · 顶栏快捷外观与光学材质浮层
 *
 * 覆盖：主题（浅色 / 深色 / 跟随）、环境光场（静奢雾光 / 极光幕布）、3 档材质预设、
 * 核心光学滑块、重置。零 Emoji、零花哨渐变。
 */
import { computed, ref, watch } from 'vue'
import { useLiquidAppearance, type LiquidPresetKey } from '../engine/useLiquidAppearance'
import ChannelSvgIcon from '../icons/ChannelSvgIcon.vue'

defineOptions({ name: 'AppearancePopover' })

const props = withDefaults(defineProps<{ modelValue?: boolean }>(), { modelValue: false })
const emit = defineEmits<{ (e: 'update:modelValue', v: boolean): void }>()

const {
  state,
  theme,
  params,
  presets,
  sliders,
  setMode,
  setBackdrop,
  setPreset,
  setParam,
  setGlobal,
  setMotion,
  reset,
  audit
} = useLiquidAppearance()

const open = ref(props.modelValue)
watch(
  () => props.modelValue,
  (v) => (open.value = v)
)
const close = () => {
  open.value = false
  emit('update:modelValue', false)
}

const presetKeys = Object.keys(presets) as LiquidPresetKey[]
const report = ref(audit())
const refreshAudit = () => {
  report.value = audit()
}
watch(() => [params.value.glass, params.value.refraction, theme.value], refreshAudit)

const isDark = computed(() => theme.value === 'dark')
/** 浮层只露 4 个最常用滑块，其余在「设置 → 外观与光学材质」实验室里 */
const quickSliders = computed(() =>
  sliders.filter((s) => ['glass', 'refraction', 'blur', 'depth'].includes(s.key))
)

const pct = (v: number, min: number, max: number) =>
  `${(((v - min) / Math.max(1, max - min)) * 100).toFixed(1)}%`
</script>

<template>
  <div v-if="open" class="lg-pop" role="dialog" aria-label="外观调节">
    <div class="lg-pop__head">
      <span class="lg-pop__title">外观与光学材质</span>
      <button type="button" class="lg-pop__close" title="关闭" @click="close">
        <ChannelSvgIcon name="close" :size="16" />
      </button>
    </div>

    <section class="lg-pop__sec">
      <div class="lg-pop__row">
        <span class="lg-pop__label">主题模式</span>
        <div class="lg-seg" role="group" aria-label="主题模式">
          <button type="button" :class="{ on: state.mode === 'light' }" @click="setMode('light')">
            浅色
          </button>
          <button type="button" :class="{ on: state.mode === 'dark' }" @click="setMode('dark')">
            深色
          </button>
          <button type="button" :class="{ on: state.mode === 'auto' }" @click="setMode('auto')">
            跟随
          </button>
        </div>
      </div>
      <div class="lg-pop__row">
        <span class="lg-pop__label">环境光场</span>
        <div class="lg-seg" role="group" aria-label="环境光场">
          <button
            type="button"
            :class="{ on: state.backdrop === 'mist' }"
            @click="setBackdrop('mist')"
          >
            静奢雾光
          </button>
          <button
            type="button"
            :class="{ on: state.backdrop === 'aurora' }"
            @click="setBackdrop('aurora')"
          >
            极光幕布
          </button>
        </div>
      </div>
    </section>

    <section class="lg-pop__sec">
      <div class="lg-pop__sub">卡片材质方案（{{ isDark ? '深色组' : '浅色组' }}）</div>
      <div class="lg-pop__presets">
        <button
          v-for="key in presetKeys"
          :key="key"
          type="button"
          class="lg-pre"
          :class="{ on: params.preset === key }"
          @click="setPreset(key)"
        >
          <span class="lg-pre__n">{{ presets[key].label }}</span>
          <span class="lg-pre__d">{{ presets[key].desc }}</span>
        </button>
      </div>
    </section>

    <section class="lg-pop__sec">
      <div class="lg-pop__sub">液态玻璃与光场参数</div>
      <label v-for="s in quickSliders" :key="s.key" class="lg-sl">
        <span>{{ s.label }}</span>
        <output>{{ params[s.key] }}{{ s.unit }}</output>
        <input
          type="range"
          :min="s.min"
          :max="s.max"
          :step="s.step"
          :value="params[s.key]"
          :style="{ '--pct': pct(params[s.key], s.min, s.max) }"
          @input="setParam(s.key, Number(($event.target as HTMLInputElement).value))"
        />
      </label>
      <div class="lg-pop__row lg-pop__row--tight">
        <span class="lg-pop__label">环境光场缓慢流动</span>
        <button
          type="button"
          class="lg-sw"
          :class="{ on: state.motion }"
          aria-label="环境光场缓慢流动"
          @click="setMotion(!state.motion)"
        ></button>
      </div>
      <label class="lg-sl">
        <span>动画速度</span>
        <output>{{ state.animSpeed.toFixed(1) }}x</output>
        <input
          type="range"
          min="0.5"
          max="1.5"
          step="0.1"
          :value="state.animSpeed"
          :style="{ '--pct': pct(state.animSpeed, 0.5, 1.5) }"
          @input="setGlobal('animSpeed', Number(($event.target as HTMLInputElement).value))"
        />
      </label>
      <label class="lg-sl">
        <span>卡片圆角</span>
        <output>{{ state.radius }}px</output>
        <input
          type="range"
          min="6"
          max="20"
          step="1"
          :value="state.radius"
          :style="{ '--pct': pct(state.radius, 6, 20) }"
          @input="setGlobal('radius', Number(($event.target as HTMLInputElement).value))"
        />
      </label>
    </section>

    <div class="lg-audit">
      <span>主/次/曜石对比度</span>
      <span>
        <b>{{ report.primary.toFixed(1) }}:1</b> / <b>{{ report.secondary.toFixed(1) }}:1</b> /
        <b>{{ report.obsidian.toFixed(1) }}:1</b>
      </span>
    </div>

    <div class="lg-pop__foot">
      <button type="button" class="lg-btn" @click="reset">恢复默认</button>
      <span class="lg-pop__hint">更多参数见「设置 → 外观与光学材质」</span>
    </div>
  </div>
</template>

<style scoped>
.lg-pop {
  position: absolute;
  top: calc(100% + 8px);
  right: 0;
  z-index: 110;
  width: 356px;
  max-height: calc(100vh - 70px);
  padding: 13px 16px;
  overflow-y: auto;
  color: var(--tx);
  background: var(--pop-bg);
  border: 1px solid var(--pop-rim);
  border-radius: calc(var(--r) + 2px);
  box-shadow:
    var(--pop-sh),
    inset 0 1px 0 var(--hi);
  -webkit-backdrop-filter: blur(var(--blur-pop)) saturate(1.6);
  backdrop-filter: blur(var(--blur-pop)) saturate(1.6);
  scrollbar-width: thin;
}

.lg-pop__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.lg-pop__title {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--tx);
}

.lg-pop__close {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  color: var(--tx2);
  cursor: pointer;
  background: transparent;
  border: 0;
  border-radius: 8px;
}

.lg-pop__close:hover {
  color: var(--tx);
  background: var(--hov);
}

.lg-pop__sec {
  padding-top: 8px;
  margin-top: 8px;
  border-top: 1px solid var(--line);
}

.lg-pop__sub {
  margin-bottom: 6px;
  font-size: 12px;
  font-weight: 600;
  color: var(--tx2);
}

.lg-pop__row {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
  justify-content: space-between;
  font-size: 12.5px;
}

.lg-pop__row--tight {
  margin-top: 8px;
}

.lg-pop__label {
  font-weight: 600;
  color: var(--tx2);
}

.lg-seg {
  display: inline-flex;
  padding: 3px;
  background: var(--trk);
  border-radius: 10px;
}

.lg-seg > button {
  padding: 4px 10px;
  font-family: inherit;
  font-size: 12px;
  font-weight: 500;
  color: var(--tx2);
  cursor: pointer;
  background: transparent;
  border: 0;
  border-radius: 8px;
  transition: color 0.2s;
}

.lg-seg > button:hover {
  color: var(--tx);
}

.lg-seg > button.on {
  font-weight: 600;
  color: var(--tx);
  background: var(--pill);
  box-shadow: var(--pillsh);
}

.lg-pop__presets {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 7px;
}

.lg-pre {
  padding: 6px 5px;
  text-align: center;
  cursor: pointer;
  background: var(--inp-bg);
  border: 1px solid var(--line2);
  border-radius: var(--rc);
  transition:
    border-color 0.15s,
    background 0.15s;
}

.lg-pre:hover {
  border-color: var(--ink-ctl);
}

.lg-pre.on {
  color: var(--tx);
  background: var(--ink-ctl-s2);
  border-color: var(--ink-ctl);
}

.lg-pre__n {
  display: block;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--tx);
}

.lg-pre__d {
  display: block;
  margin-top: 1px;
  font-size: 10.5px;
  color: var(--tx3);
}

.lg-sl {
  display: grid;
  grid-template-columns: 1fr auto;
  gap: 2px 8px;
  align-items: center;
  margin-top: 6px;
  font-size: 12.5px;
  color: var(--tx2);
}

.lg-sl output {
  font-size: 12px;
  color: var(--tx2);
  font-variant-numeric: tabular-nums;
}

.lg-sl input[type='range'] {
  grid-column: 1 / -1;
  width: 100%;
  height: 4px;
  margin: 3px 0;
  cursor: pointer;
  background: linear-gradient(
    to right,
    var(--ink-ctl) 0%,
    var(--ink-ctl) var(--pct, 50%),
    var(--trk) var(--pct, 50%),
    var(--trk) 100%
  );
  border-radius: 999px;
  outline: none;
  -webkit-appearance: none;
  appearance: none;
}

.lg-sl input[type='range']::-webkit-slider-thumb {
  width: 14px;
  height: 14px;
  background: #fff;
  border: 1px solid rgba(15, 23, 42, 0.24);
  border-radius: 50%;
  box-shadow:
    0 1px 4px rgba(15, 23, 42, 0.28),
    inset 0 1px 0 rgba(255, 255, 255, 0.9);
  -webkit-appearance: none;
  appearance: none;
}

.lg-sw {
  position: relative;
  flex: none;
  width: 42px;
  height: 24px;
  cursor: pointer;
  background: var(--trk);
  border: 1px solid var(--line);
  border-radius: 13px;
  transition:
    background 0.28s,
    border-color 0.28s;
}

.lg-sw::after {
  position: absolute;
  top: 2px;
  left: 2px;
  width: 18px;
  height: 18px;
  content: '';
  background: #fff;
  border-radius: 10px;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.28);
  transition: transform 0.36s cubic-bezier(0.3, 1.25, 0.5, 1);
}

.lg-sw.on {
  background: var(--el-color-primary);
  border-color: var(--el-color-primary);
}

.lg-sw.on::after {
  background: #fff;
  transform: translateX(18px);
}

.lg-audit {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 7px 10px;
  margin-top: 8px;
  font-size: 12px;
  color: var(--tx2);
  background: var(--trk);
  border-radius: 9px;
  font-variant-numeric: tabular-nums;
}

.lg-audit b {
  color: var(--tx);
}

.lg-pop__foot {
  display: flex;
  gap: 10px;
  align-items: center;
  justify-content: space-between;
  margin-top: 10px;
}

.lg-btn {
  height: 29px;
  padding: 0 11px;
  font-family: inherit;
  font-size: 12.5px;
  font-weight: 500;
  color: var(--tx);
  cursor: pointer;
  background: rgba(var(--gl), 0.72);
  border: 0;
  border-radius: 999px;
  box-shadow: inset 0 0 0 1px var(--line);
  transition:
    background 0.2s,
    transform 0.16s;
}

.lg-btn:hover {
  background: rgba(var(--gl), 0.96);
}

.lg-btn:active {
  transform: scale(0.97);
}

.lg-pop__hint {
  font-size: 11.5px;
  color: var(--tx3);
}
</style>
