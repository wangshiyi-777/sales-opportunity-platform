<script lang="ts" setup>
/**
 * 九期 Phase 0 · 完整外观实验室（14 项实时参数 + 引擎状态 + 对比度自检 + 一键恢复默认）
 *
 * 供 Phase 3 嵌入「设置 → 外观与光学材质」。本阶段只交付组件，不改设置页导航项。
 */
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import {
  useLiquidAppearance,
  type LiquidDensity,
  type LiquidPresetKey
} from '../engine/useLiquidAppearance'
import ChannelSvgIcon from '../icons/ChannelSvgIcon.vue'
import { useUiEdition } from '@/hooks/web/useUiEdition'

defineOptions({ name: 'AppearanceLabView' })

const { isLiquid } = useUiEdition()

const props = withDefaults(defineProps<{ engineMode?: string }>(), { engineMode: '' })

const detectedMode = ref<string>('css')
const syncDetectedMode = () => {
  if (typeof document === 'undefined') return
  const root = document.documentElement
  const attr = root.getAttribute('data-lg-engine')
  if (attr === 'webgl2' || attr === 'canvas2d' || attr === 'css') {
    detectedMode.value = attr
  } else if (root.classList.contains('lg-webgl-ready')) {
    detectedMode.value = 'webgl2'
  } else {
    detectedMode.value = 'css'
  }
}
let modeObserver: MutationObserver | null = null
onMounted(() => {
  syncDetectedMode()
  if (typeof MutationObserver !== 'undefined') {
    modeObserver = new MutationObserver(syncDetectedMode)
    modeObserver.observe(document.documentElement, {
      attributes: true,
      attributeFilter: ['class', 'data-lg-engine']
    })
  }
})
onUnmounted(() => {
  modeObserver?.disconnect()
  modeObserver = null
})

const {
  state,
  theme,
  params,
  presets,
  sliders,
  setMode,
  setBackdrop,
  setDensity,
  setPreset,
  setParam,
  setGlobal,
  setMotion,
  reset,
  audit
} = useLiquidAppearance()

const presetKeys = Object.keys(presets) as LiquidPresetKey[]
const densityOptions: { key: LiquidDensity; label: string }[] = [
  { key: 'compact', label: '紧凑' },
  { key: 'standard', label: '标准' },
  { key: 'comfortable', label: '舒适' }
]

const report = ref(audit())
watch(
  () => [
    params.value.glass,
    params.value.refraction,
    params.value.edge,
    params.value.blur,
    theme.value
  ],
  () => {
    report.value = audit()
  }
)

const isDark = computed(() => theme.value === 'dark')
const effectiveEngineMode = computed(() => props.engineMode || detectedMode.value)
// R1-08：对外只讲人话（增强 / 标准 / 省电），不暴露 WebGL 2.0 / Canvas 2D / backdrop-filter 等技术词
// 增强效果 = WebGL 2.0 光场引擎；标准效果 = Canvas 2D 降级；省电模式 = 纯 CSS 降级
const engineLabel = computed(() => {
  if (effectiveEngineMode.value === 'webgl2') {
    return state.backdrop === 'aurora' ? '增强效果 · 极光幕布' : '增强效果 · 微粒雾光'
  }
  if (effectiveEngineMode.value === 'canvas2d') return '标准效果'
  return '省电模式'
})

const pct = (v: number, min: number, max: number) =>
  `${(((v - min) / Math.max(1, max - min)) * 100).toFixed(1)}%`
</script>

<template>
  <div class="lg-lab">
    <header class="lg-lab__head">
      <div>
        <h2 class="lg-lab__title">外观与光学材质</h2>
        <p class="lg-lab__sub">浅色组与深色组参数分别保存；调整即时生效并持久化。</p>
      </div>
      <div class="lg-lab__engine">
        <ChannelSvgIcon name="sliders" :size="16" />
        <span>{{ engineLabel }}</span>
      </div>
    </header>

    <section
      class="lg-lab__sec"
      :class="{ cd: isLiquid }"
      :data-glass="isLiquid ? 'card' : undefined"
    >
      <h3 class="lg-lab__h3">主题与光场</h3>
      <div class="lg-lab__row">
        <span class="lg-lab__label">主题模式</span>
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
      <div class="lg-lab__row">
        <span class="lg-lab__label">环境光场</span>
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
      <div class="lg-lab__row">
        <span class="lg-lab__label">界面密度</span>
        <div class="lg-seg" role="group" aria-label="界面密度">
          <button
            v-for="d in densityOptions"
            :key="d.key"
            type="button"
            :class="{ on: state.density === d.key }"
            @click="setDensity(d.key)"
          >
            {{ d.label }}
          </button>
        </div>
      </div>
    </section>

    <section
      class="lg-lab__sec"
      :class="{ cd: isLiquid }"
      :data-glass="isLiquid ? 'card' : undefined"
    >
      <h3 class="lg-lab__h3">卡片材质方案（{{ isDark ? '深色组' : '浅色组' }}）</h3>
      <div class="lg-lab__presets">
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

    <section
      class="lg-lab__sec"
      :class="{ cd: isLiquid }"
      :data-glass="isLiquid ? 'card' : undefined"
    >
      <h3 class="lg-lab__h3">液态玻璃与光场参数</h3>
      <label v-for="s in sliders" :key="s.key" class="lg-sl">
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
    </section>

    <section
      class="lg-lab__sec"
      :class="{ cd: isLiquid }"
      :data-glass="isLiquid ? 'card' : undefined"
    >
      <h3 class="lg-lab__h3">动画与排版</h3>
      <div class="lg-lab__row">
        <span class="lg-lab__label">环境光场缓慢流动</span>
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
      <label class="lg-sl">
        <span>字体大小</span>
        <output>{{ state.fontSize }}px</output>
        <input
          type="range"
          min="13"
          max="16"
          step="0.5"
          :value="state.fontSize"
          :style="{ '--pct': pct(state.fontSize, 13, 16) }"
          @input="setGlobal('fontSize', Number(($event.target as HTMLInputElement).value))"
        />
      </label>
    </section>

    <section
      class="lg-lab__sec"
      :class="{ cd: isLiquid }"
      :data-glass="isLiquid ? 'card' : undefined"
    >
      <h3 class="lg-lab__h3">对比度自检</h3>
      <div class="lg-audit">
        <span>主字</span>
        <b>{{ report.primary.toFixed(1) }}:1</b>
        <span>次字</span>
        <b>{{ report.secondary.toFixed(1) }}:1</b>
        <span>曜石卡</span>
        <b>{{ report.obsidian.toFixed(1) }}:1</b>
        <span class="lg-audit__verdict" :class="{ bad: !report.pass }">
          {{ report.pass ? '达标' : '低于门限' }}
        </span>
      </div>
      <p class="lg-lab__hint">门限：主字 ≥ 10:1、次字 ≥ 5.5:1、曜石卡 ≥ 10:1。</p>
    </section>

    <footer class="lg-lab__foot">
      <button type="button" class="lg-btn" @click="reset">
        <ChannelSvgIcon name="ref" :size="15" />
        <span>恢复默认</span>
      </button>
      <span class="lg-lab__hint">恢复默认只还原外观参数，不影响任何业务数据。</span>
    </footer>
  </div>
</template>

<style scoped>
.lg-lab {
  display: flex;
  flex-direction: column;
  gap: 18px;
  max-width: 760px;
  color: var(--tx);
}

.lg-lab__head {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: flex-start;
  justify-content: space-between;
}

.lg-lab__title {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
  color: var(--tx);
}

.lg-lab__sub {
  margin: 4px 0 0;
  font-size: 13px;
  color: var(--tx2);
}

.lg-lab__engine {
  display: inline-flex;
  gap: 6px;
  align-items: center;
  padding: 4px 10px;
  font-size: 12px;
  color: var(--tx2);
  background: var(--trk);
  border-radius: 999px;
}

.lg-lab__sec {
  padding-top: 14px;
  border-top: 1px solid var(--line);
}

/* 新版：分组卡片挂 data-glass="card" + .cd 后玻璃面自带描边，去掉叠线的 border-top */
html[data-ui-edition='liquid'] .lg-lab__sec.cd {
  padding: 16px 18px;
  background: transparent;
  border: 0;
  border-radius: var(--r);
}

.lg-lab__h3 {
  margin: 0 0 8px;
  font-size: 13px;
  font-weight: 600;
  color: var(--tx2);
}

.lg-lab__row {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
  justify-content: space-between;
  margin-top: 8px;
  font-size: 13px;
}

.lg-lab__label {
  font-weight: 500;
  color: var(--tx2);
}

.lg-seg {
  display: inline-flex;
  padding: 3px;
  background: var(--trk);
  border-radius: 10px;
}

.lg-seg > button {
  padding: 5px 12px;
  font-family: inherit;
  font-size: 12.5px;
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

.lg-lab__presets {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
}

.lg-pre {
  padding: 8px 6px;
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
  background: var(--ink-ctl-s2);
  border-color: var(--ink-ctl);
}

.lg-pre__n {
  display: block;
  font-size: 13px;
  font-weight: 600;
  color: var(--tx);
}

.lg-pre__d {
  display: block;
  margin-top: 2px;
  font-size: 11px;
  color: var(--tx3);
}

.lg-sl {
  display: grid;
  grid-template-columns: 1fr auto;
  gap: 2px 8px;
  align-items: center;
  margin-top: 8px;
  font-size: 13px;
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
  margin: 4px 0;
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
  flex-wrap: wrap;
  gap: 6px 10px;
  align-items: center;
  padding: 9px 12px;
  font-size: 12.5px;
  color: var(--tx2);
  background: var(--trk);
  border-radius: 9px;
  font-variant-numeric: tabular-nums;
}

.lg-audit b {
  color: var(--tx);
}

.lg-audit__verdict {
  margin-left: auto;
  font-weight: 600;
  color: var(--ok);
}

.lg-audit__verdict.bad {
  color: var(--bad);
}

.lg-lab__hint {
  margin: 6px 0 0;
  font-size: 12px;
  color: var(--tx3);
}

.lg-lab__foot {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
  padding-top: 14px;
  border-top: 1px solid var(--line);
}

.lg-btn {
  display: inline-flex;
  gap: 6px;
  align-items: center;
  height: 30px;
  padding: 0 13px;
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
</style>
