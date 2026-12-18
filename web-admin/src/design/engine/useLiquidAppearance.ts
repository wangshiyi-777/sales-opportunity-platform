/**
 * 九期 Phase 0 · 外观与光学材质状态引擎
 *
 * 职责：
 *   1. 维护 `edition`（'liquid' | 'classic'）与日/夜 `mode`（'light' | 'dark' | 'auto'）；
 *   2. 维护 `backdrop`（mist / aurora）、`preset`（velvet / crystal / dense）与 14 项实时参数，
 *      浅色组与深色组分别保存；
 *   3. 持久化到 localStorage('qd_lg_ui_v6')（与原型同键，老缓存自动合并默认值）；
 *   4. 联动 <html data-ui-edition> / data-theme / data-density / html.dark 与 appStore.setIsDark；
 *   5. 提供 audit() 对比度自检（WCAG 主字 ≥10:1、次字 ≥5.5:1、曜石卡 ≥10:1）。
 *
 * 暗黑态归属：liquid 模式由本引擎统一管理；切到 classic 时**保留当时的日/夜状态**，
 * 绝不强行改回暗黑或日间（经典老版零污染）。
 */
import { computed, reactive, ref, watch } from 'vue'
import { useAppStore } from '@/store/modules/app'
import { useUiEdition } from '@/hooks/web/useUiEdition'

export type LiquidMode = 'light' | 'dark' | 'auto'
export type LiquidBackdrop = 'mist' | 'aurora'
export type LiquidDensity = 'compact' | 'standard' | 'comfortable'
export type LiquidPresetKey = 'velvet' | 'crystal' | 'dense'

export const LIQUID_STORAGE_KEY = 'qd_lg_ui_v6'

/** 浅/深色组各自保存的 8 项光学参数（+ preset 标记） */
export interface LiquidParams {
  glass: number
  refraction: number
  edge: number
  blur: number
  thickness: number
  depth: number
  bgBlue: number
  bgBrightness: number
  preset: LiquidPresetKey | 'custom'
}

export interface LiquidState {
  mode: LiquidMode
  backdrop: LiquidBackdrop
  motion: boolean
  animSpeed: number
  radius: number
  density: LiquidDensity
  fontSize: number
  light: LiquidParams
  dark: LiquidParams
}

export interface PresetDef {
  label: string
  desc: string
  light: Omit<LiquidParams, 'preset'>
  dark: Omit<LiquidParams, 'preset'>
}

/** 三档卡片材质预设（数值与图纸 §2.3 逐项对齐） */
export const PRESETS: Record<LiquidPresetKey, PresetDef> = {
  velvet: {
    label: '静奢雾玻',
    desc: '无边丝绒雾',
    light: {
      glass: 72,
      refraction: 34,
      edge: 6,
      blur: 32,
      thickness: 5,
      depth: 74,
      bgBlue: 78,
      bgBrightness: 98
    },
    dark: {
      glass: 64,
      refraction: 36,
      edge: 8,
      blur: 32,
      thickness: 5,
      depth: 78,
      bgBlue: 76,
      bgBrightness: 96
    }
  },
  crystal: {
    label: '冰透厚玻璃',
    desc: '极光厚折射',
    light: {
      glass: 25,
      refraction: 100,
      edge: 0,
      blur: 36,
      thickness: 8,
      depth: 93,
      bgBlue: 100,
      bgBrightness: 94
    },
    dark: {
      glass: 32,
      refraction: 100,
      edge: 0,
      blur: 36,
      thickness: 8,
      depth: 90,
      bgBlue: 96,
      bgBrightness: 96
    }
  },
  dense: {
    label: '高密瓷白',
    desc: '高对比稳重',
    light: {
      glass: 88,
      refraction: 52,
      edge: 16,
      blur: 20,
      thickness: 6,
      depth: 66,
      bgBlue: 64,
      bgBrightness: 99
    },
    dark: {
      glass: 82,
      refraction: 52,
      edge: 16,
      blur: 20,
      thickness: 6,
      depth: 70,
      bgBlue: 64,
      bgBrightness: 97
    }
  }
}

/** 8 项光学滑块的定义（min / max / step / 单位），外观浮层与实验室共用 */
export const PARAM_SLIDERS: {
  key: Exclude<keyof LiquidParams, 'preset'>
  label: string
  min: number
  max: number
  step: number
  unit: string
}[] = [
  { key: 'glass', label: '玻璃浓度', min: 12, max: 100, step: 1, unit: '%' },
  { key: 'refraction', label: '边缘折射强度', min: 0, max: 100, step: 1, unit: '%' },
  { key: 'edge', label: '边缘高光', min: 0, max: 100, step: 1, unit: '%' },
  { key: 'blur', label: '磨砂程度', min: 0, max: 44, step: 1, unit: 'px' },
  { key: 'thickness', label: '玻璃厚度', min: 1, max: 10, step: 1, unit: '' },
  { key: 'depth', label: '空间深度', min: 0, max: 100, step: 1, unit: '%' },
  { key: 'bgBlue', label: '光场色彩浓度', min: 0, max: 100, step: 1, unit: '%' },
  { key: 'bgBrightness', label: '背景亮度', min: 75, max: 118, step: 1, unit: '%' }
]

const withPreset = (
  key: LiquidPresetKey,
  group: 'light' | 'dark'
): LiquidParams => ({ ...PRESETS[key][group], preset: key })

/** 全局默认（浅色 + 静奢雾光 + 静奢雾玻 + 舒适密度） */
export const createDefaults = (): LiquidState => ({
  mode: 'light',
  backdrop: 'mist',
  motion: true,
  animSpeed: 0.9,
  radius: 16,
  density: 'comfortable',
  fontSize: 15,
  light: withPreset('velvet', 'light'),
  dark: withPreset('velvet', 'dark')
})

const isMode = (v: unknown): v is LiquidMode => v === 'light' || v === 'dark' || v === 'auto'
const isBackdrop = (v: unknown): v is LiquidBackdrop => v === 'mist' || v === 'aurora'
const isDensity = (v: unknown): v is LiquidDensity =>
  v === 'compact' || v === 'standard' || v === 'comfortable'

const num = (v: unknown, fallback: number, min: number, max: number) => {
  const n = Number(v)
  if (!Number.isFinite(n)) return fallback
  return Math.min(max, Math.max(min, n))
}

const sanitizeParams = (raw: unknown, fallback: LiquidParams): LiquidParams => {
  if (!raw || typeof raw !== 'object') return { ...fallback }
  const r = raw as Partial<LiquidParams>
  const preset =
    r.preset === 'velvet' || r.preset === 'crystal' || r.preset === 'dense' || r.preset === 'custom'
      ? r.preset
      : fallback.preset
  return {
    glass: num(r.glass, fallback.glass, 12, 100),
    refraction: num(r.refraction, fallback.refraction, 0, 100),
    edge: num(r.edge, fallback.edge, 0, 100),
    blur: num(r.blur, fallback.blur, 0, 44),
    thickness: num(r.thickness, fallback.thickness, 1, 10),
    depth: num(r.depth, fallback.depth, 0, 100),
    bgBlue: num(r.bgBlue, fallback.bgBlue, 0, 100),
    bgBrightness: num(r.bgBrightness, fallback.bgBrightness, 75, 118),
    preset
  }
}

/** 读缓存并逐字段校验，坏数据一律回落默认值，绝不把页面搞成半截状态 */
const readState = (): LiquidState => {
  const def = createDefaults()
  try {
    const raw = JSON.parse(localStorage.getItem(LIQUID_STORAGE_KEY) || 'null')
    if (!raw || typeof raw !== 'object') return def
    const r = raw as Partial<LiquidState>
    return {
      mode: isMode(r.mode) ? r.mode : def.mode,
      backdrop: isBackdrop(r.backdrop) ? r.backdrop : def.backdrop,
      motion: typeof r.motion === 'boolean' ? r.motion : def.motion,
      animSpeed: num(r.animSpeed, def.animSpeed, 0.5, 1.5),
      radius: num(r.radius, def.radius, 6, 20),
      density: isDensity(r.density) ? r.density : def.density,
      fontSize: num(r.fontSize, def.fontSize, 13, 16),
      light: sanitizeParams(r.light, def.light),
      dark: sanitizeParams(r.dark, def.dark)
    }
  } catch {
    return def
  }
}

const save = (state: LiquidState) => {
  try {
    localStorage.setItem(LIQUID_STORAGE_KEY, JSON.stringify(state))
  } catch {
    // 隐私模式写不进去就只保留内存态
  }
}

/* ------------------------------------------------------------------ */
/* WCAG 对比度自检（与原型 computeAudit 同口径）                        */
/* ------------------------------------------------------------------ */
const hex = (s: string): [number, number, number] =>
  [1, 3, 5].map((i) => parseInt(s.trim().slice(i, i + 2), 16) / 255) as [number, number, number]

const luminance = (c: [number, number, number]) => {
  const f = (v: number) => (v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4))
  return 0.2126 * f(c[0]) + 0.7152 * f(c[1]) + 0.0722 * f(c[2])
}

const contrast = (a: [number, number, number], b: [number, number, number]) => {
  const la = luminance(a)
  const lb = luminance(b)
  return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05)
}

export interface LiquidAudit {
  primary: number
  secondary: number
  obsidian: number
  /** 是否满足主字 ≥10:1、次字 ≥5.5:1、曜石卡 ≥10:1 */
  pass: boolean
}

const cssVar = (name: string): string => {
  if (typeof document === 'undefined') return ''
  return getComputedStyle(document.documentElement).getPropertyValue(name) || ''
}

const safeHex = (name: string, fallback: string) => {
  const v = cssVar(name).trim()
  return /^#[0-9a-f]{6}$/i.test(v) ? v : fallback
}

let mediaQuery: MediaQueryList | null = null
let mediaBound = false

const state = reactive<LiquidState>(readState())
const systemDark = ref<boolean>(
  typeof matchMedia !== 'undefined' ? matchMedia('(prefers-color-scheme: dark)').matches : false
)

const resolveTheme = (): 'light' | 'dark' => {
  if (state.mode === 'auto') {
    return systemDark.value ? 'dark' : 'light'
  }
  return state.mode
}

const theme = computed<'light' | 'dark'>(resolveTheme)

/** 当前主题对应的那一组光学参数（浅色组 / 深色组分别保存） */
const params = computed<LiquidParams>(() => state[theme.value])

/**
 * 把状态写到 <html> 与 Element 暗色开关上。
 *
 * 日/夜归属：
 *   - liquid 模式：由本引擎统一写入 data-theme / html.dark / appStore.setIsDark；
 *   - classic 模式：**保留当时的日/夜状态**，只有用户显式点日/夜快切（force=true）才改，
 *     绝不因为切到 classic 就强行改回暗黑或日间。
 */
/** 用户显式改日/夜后，下一次 apply 即使在 classic 模式也要生效 */
let forceNextApply = false

const apply = (force = false) => {
  if (typeof document === 'undefined') return
  const root = document.documentElement
  const isLiquid = root.getAttribute('data-ui-edition') !== 'classic'
  const forced = force || forceNextApply
  forceNextApply = false

  /** 只在值真的变了时才写 DOM：避免 MutationObserver 无意义重复触发 */
  const setAttr = (name: string, value: string) => {
    if (root.getAttribute(name) !== value) root.setAttribute(name, value)
  }

  if (isLiquid) {
    const d = theme.value
    const s = params.value
    setAttr('data-theme', d)
    setAttr('data-ap-theme', d)
    // 日/夜真相三处一起写：data-theme / data-ap-theme / html.dark，任何入口读到的都是同一个值
    if (root.classList.contains('dark') !== (d === 'dark')) root.classList.toggle('dark', d === 'dark')
    setAttr('data-density', state.density)
    root.style.setProperty('--fs', `${state.fontSize}px`)
    root.style.setProperty('--r', `${state.radius}px`)
    root.style.setProperty('--rc', `${Math.max(6, Math.round(state.radius * 0.72))}px`)
    root.style.setProperty('--gd', (s.glass / 100).toFixed(2))
    root.style.setProperty('--blur', `${s.blur}px`)
    root.style.setProperty('--blur-pop', `${Math.max(16, Math.round(s.blur * 1.45))}px`)
    root.style.setProperty('--blue', (s.bgBlue / 100).toFixed(2))
    root.style.setProperty('--bright', (s.bgBrightness / 100).toFixed(2))
    root.style.setProperty('--edge', (s.edge / 100).toFixed(2))
    root.style.setProperty('--depth', (s.depth / 100).toFixed(2))
    root.style.setProperty('--speed', String(state.animSpeed))
  }

  if (!isLiquid && !forced) return

  const wantDark = theme.value === 'dark'
  const appStore = useAppStore()
  if (appStore.getIsDark !== wantDark) {
    appStore.setIsDark(wantDark)
  }
  if (document.body && document.body.classList.contains('dark') !== wantDark) {
    document.body.classList.toggle('dark', wantDark)
  }
}

const persist = () => save(state)

/** 读 <html> 上的日/夜真相（class="dark" / data-theme / data-ap-theme 任一为暗即暗） */
const readDomDark = () => {
  if (typeof document === 'undefined') return false
  const root = document.documentElement
  return (
    root.classList.contains('dark') ||
    root.getAttribute('data-theme') === 'dark' ||
    root.getAttribute('data-ap-theme') === 'dark'
  )
}

/**
 * 外部切暗入口（顶栏快切、appStore.setIsDark、探针直接写 <html> 属性）统一收敛到本引擎：
 * 仅在实际有效主题真的与 theme.value 不一致时才同步 state.mode，
 * 避免 lg-fallback 类变化或用户点「跟随系统 (auto)」时把 auto 意外覆盖掉。
 */
const syncFromDom = (mutations?: MutationRecord[]) => {
  if (typeof document === 'undefined') return false
  const root = document.documentElement
  // classic 模式下不反写 state.mode，避免经典模式里的类变化覆盖新版 auto 设置
  if (root.getAttribute('data-ui-edition') === 'classic') return false
  let domDark: boolean | null = null
  if (mutations && mutations.length) {
    for (const m of mutations) {
      if (m.attributeName === 'data-theme') domDark = root.getAttribute('data-theme') === 'dark'
      else if (m.attributeName === 'data-ap-theme') domDark = root.getAttribute('data-ap-theme') === 'dark'
      else if (m.attributeName === 'class') domDark = root.classList.contains('dark')
    }
  }
  if (domDark === null) domDark = readDomDark()
  const want: 'light' | 'dark' = domDark ? 'dark' : 'light'
  // 只有外部真的把 DOM 改成了与当前有效主题不一致的值时，才同步 state.mode（保住 auto）
  const changed = theme.value !== want
  if (changed) {
    state.mode = want
  }
  try {
    const appStore = useAppStore()
    if (appStore.getIsDark !== domDark) appStore.setIsDark(domDark)
  } catch {
    // store 尚未就绪时忽略，下一次属性变化会再同步
  }
  return changed
}

/** 外观引擎对外 API */
export const useLiquidAppearance = () => {
  const { edition, isLiquid, setEdition } = useUiEdition()

  const setMode = (mode: LiquidMode) => {
    state.mode = mode
    // 用户显式改日/夜：classic 模式也要跟着切（否则经典老版永远切不动）
    forceNextApply = true
  }

  const setBackdrop = (backdrop: LiquidBackdrop) => {
    state.backdrop = backdrop
  }

  const setDensity = (density: LiquidDensity) => {
    state.density = density
  }

  /**
   * 选材质方案：浅/深两组各自应用该方案的组内数值，但 preset 标记两组同步为同一个。
   * 这样日/夜切换后「卡片材质方案」按钮的高亮与真实激活方案 100% 一致，
   * 不会出现「深色组是 crystal、页面却亮着静奢雾玻」的错位。
   */
  const setPreset = (key: LiquidPresetKey) => {
    state.light = withPreset(key, 'light')
    state.dark = withPreset(key, 'dark')
  }

  /** 改当前主题组里的单项光学参数；改完即落为「自定义微调」 */
  const setParam = (key: Exclude<keyof LiquidParams, 'preset'>, value: number) => {
    const group = theme.value
    state[group] = { ...state[group], [key]: value, preset: 'custom' }
  }

  const setGlobal = (key: 'animSpeed' | 'radius' | 'fontSize', value: number) => {
    state[key] = value
  }

  const setMotion = (motion: boolean) => {
    state.motion = motion
  }

  const reset = () => {
    const def = createDefaults()
    Object.assign(state, def)
    forceNextApply = true
  }

  /** 日/夜快切：浅 ↔ 深（跟随系统时按当前实际主题反推） */
  const toggleDark = () => setMode(theme.value === 'dark' ? 'light' : 'dark')

  /** 切到经典老版：保留当时日/夜状态，绝不强行改回暗黑或日间 */
  const toClassic = () => setEdition('classic')
  const toLiquid = () => setEdition('liquid')

  /** 对比度自检：按当前玻璃浓度估算「字 / 玻璃底」的有效对比度 */
  const audit = (): LiquidAudit => {
    const d = theme.value
    const s = params.value
    const tx1 = hex(safeHex('--tx', d === 'dark' ? '#eef2f7' : '#111827'))
    const tx2 = hex(safeHex('--tx2', d === 'dark' ? '#b4c0d0' : '#4b5563'))
    const gl: [number, number, number] = d === 'dark' ? [0.06, 0.13, 0.22] : [1, 1, 1]
    const am: [number, number, number] = d === 'dark' ? [0.1, 0.3, 0.52] : [0.64, 0.8, 0.96]
    const a = Math.max(d === 'dark' ? 0.56 : 0.58, Math.min(0.95, 0.5 + (s.glass / 100) * 0.45))
    const eff = gl.map((v, i) => v * a + am[i] * (1 - a)) as [number, number, number]
    const primary = contrast(tx1, eff)
    const secondary = contrast(tx2, eff)
    const obsidian = contrast(hex('#f4f8ff'), [0.075, 0.125, 0.215])
    return {
      primary,
      secondary,
      obsidian,
      pass: primary >= 10 && secondary >= 5.5 && obsidian >= 10
    }
  }

  return {
    state,
    edition,
    isLiquid,
    theme,
    params,
    presets: PRESETS,
    sliders: PARAM_SLIDERS,
    setMode,
    setBackdrop,
    setDensity,
    setPreset,
    setParam,
    setGlobal,
    setMotion,
    toggleDark,
    reset,
    toClassic,
    toLiquid,
    audit,
    apply
  }
}

let started = false

/**
 * App 启动时调一次：绑定状态 → DOM / store 联动与持久化。
 * 多次调用只生效一次（App.vue 挂载 + 壳层挂载都会调）。
 */
export const initLiquidAppearance = () => {
  if (started || typeof document === 'undefined') return
  started = true

  apply()
  watch(
    () => [
      state.mode,
      state.backdrop,
      state.density,
      state.motion,
      state.animSpeed,
      state.radius,
      state.fontSize,
      state.light.glass,
      state.light.refraction,
      state.light.edge,
      state.light.blur,
      state.light.thickness,
      state.light.depth,
      state.light.bgBlue,
      state.light.bgBrightness,
      state.dark.glass,
      state.dark.refraction,
      state.dark.edge,
      state.dark.blur,
      state.dark.thickness,
      state.dark.depth,
      state.dark.bgBlue,
      state.dark.bgBrightness
    ],
    () => {
      apply()
      persist()
    }
  )

  if (typeof matchMedia !== 'undefined') {
    mediaQuery = matchMedia('(prefers-color-scheme: dark)')
    systemDark.value = mediaQuery.matches
    const onChange = (e?: MediaQueryListEvent) => {
      systemDark.value = e ? e.matches : !!mediaQuery?.matches
      if (state.mode === 'auto') apply()
    }
    if (!mediaBound) {
      mediaQuery.addEventListener?.('change', onChange)
      mediaBound = true
    }
  }

  // 外部切暗入口统一收敛：MutationObserver 盯 <html> 的 class / data-theme / data-ap-theme，
  // 仅当实际 DOM 主题与 theme.value 真的不一致时才反写 state.mode 并统一对齐三处属性。
  if (typeof MutationObserver !== 'undefined') {
    let syncing = false
    const obs = new MutationObserver((mutations) => {
      if (syncing) return
      syncing = true
      try {
        if (syncFromDom(mutations)) {
          apply(true)
        }
      } finally {
        syncing = false
      }
    })
    obs.observe(document.documentElement, {
      attributes: true,
      attributeFilter: ['class', 'data-theme', 'data-ap-theme']
    })
  }
}

/** 首屏内联脚本同口径：给不依赖 store 的地方读当前实际主题 */
export const currentLiquidTheme = (): 'light' | 'dark' => resolveTheme()
