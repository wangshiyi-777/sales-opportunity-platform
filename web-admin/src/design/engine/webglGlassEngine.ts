/**
 * 九期 Phase 0 · WebGL 2.0 双光场 + 液态透镜引擎
 *
 * 完整移植定稿原型 `渠道商机账本-LiquidGlass原型.html` 的三趟着色器管线：
 *   1. AUR_FS   —— 环境光场：uBackdrop=1 静奢微粒雾光 ⇄ uBackdrop=0 三层蓝青极光幕布；
 *   2. BLUR_FS  —— 降采样 FBO（0.55x 环境光场 → 0.5x 水平/垂直两趟高斯模糊）；
 *   3. GLASS_FS —— 液态透镜 / 午夜曜石焦点卡（uClipRect 按滚动容器视口裁剪）。
 *
 * 铁律：
 *   - 全局只允许 1 个 WebGL Context（单实例），严禁为每张卡片各建一个；
 *   - 分层材质权重表 TIERS 7 档（refractMult / edgeMult / glassMult / blurMult）；
 *   - testFBO 失败或不支持 WebGL2 → 自动降级 Canvas 2D + html.lg-fallback；
 *   - document.hidden 时停帧；prefers-reduced-motion 时冻结环境光场 simTime，但仍照常绘制首帧与响应滚动/缩放/主题变更；
 *   - destroy() 彻底释放 FBO / 纹理 / 着色器 / VAO / Context。
 */
import type { LiquidParams, LiquidState } from './useLiquidAppearance'

/** 分层材质权重表：[refractMult, edgeMult, glassMult, blurMult] */
export const TIERS: Record<string, [number, number, number, number]> = {
  sidebar: [0.95, 1.05, 0.36, 1.0],
  'nav-pill': [1.45, 1.38, 0.94, 0.45],
  obsidian: [1.18, 1.25, 0.96, 0.72],
  kpi: [1.06, 1.12, 0.98, 0.95],
  card: [0.9, 0.96, 0.98, 0.92],
  table: [0.32, 0.76, 1.08, 0.86],
  control: [0.72, 0.96, 0.86, 0.68]
}

export type EngineMode = 'webgl2' | 'canvas2d' | 'css'

export interface GlassEngine {
  mode: EngineMode
  drawFrame: (ts: number) => void
  destroy: () => void
}

const FULL_VS = `#version 300 es
  layout(location=0) in vec2 aPos;
  out vec2 vUv;
  void main() {
    vUv = aPos * 0.5 + 0.5;
    gl_Position = vec4(aPos, 0.0, 1.0);
  }`

/* 双光场着色器：极光幕布 (0.0) ⇄ 静奢微粒雾光 (1.0) */
const AUR_FS = `#version 300 es
  precision highp float;
  in vec2 vUv;
  out vec4 fragColor;
  uniform vec2 uR;
  uniform float uT, uD, uB, uBr, uBackdrop;

  float hs(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
  }

  float ns(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    return mix(mix(hs(i), hs(i + vec2(1.0, 0.0)), f.x),
               mix(hs(i + vec2(0.0, 1.0)), hs(i + vec2(1.0, 1.0)), f.x), f.y);
  }

  float cur(vec2 u, float s, float y0, float sp, float k) {
    float t = uT * sp;
    float x = u.x * 1.3 + s;
    float w = sin(x * 1.6 + t + sin(x * 0.8 - t * 0.7) * 1.7) * 0.5 + (ns(vec2(x * 1.2, t * 0.35 + s)) - 0.5) * 1.2;
    float d = y0 + 0.13 * w - u.y;
    float f = exp(-max(d, 0.0) * k + min(d, 0.0) * 26.0);
    float ray = 0.55 + 0.45 * ns(vec2(x * 18.0 + s * 3.0, t * 0.5));
    return f * mix(1.0, ray, smoothstep(0.0, 0.25, d)) * (0.65 + 0.35 * ns(vec2(x * 0.7, t * 0.2 + s)));
  }

  void main() {
    vec2 uv = vec2(vUv.x, 1.0 - vUv.y);
    vec2 u = uv;
    u.x *= uR.x / max(uR.y, 1.0);

    /* 模式 0：三层蓝青极光幕布 */
    vec3 bg = mix(
      mix(vec3(0.99, 1.0, 1.0), vec3(0.80, 0.89, 0.98), u.y),
      mix(vec3(0.02, 0.05, 0.11), vec3(0.05, 0.12, 0.24), u.y),
      uD
    );
    float a1 = cur(u, 0.0, 0.42, 0.28, 3.2);
    float a2 = cur(u, 4.3, 0.58, 0.22, 4.2);
    float a3 = cur(u, 9.1, 0.30, 0.34, 5.0);
    float k = 0.5 + uB * 0.9;
    vec3 cA = mix(vec3(0.25, 0.55, 1.0), vec3(0.10, 0.45, 1.0), uD);
    vec3 cB = mix(vec3(0.20, 0.80, 0.97), vec3(0.08, 0.85, 1.0), uD);
    vec3 cC = mix(vec3(0.45, 0.70, 1.0), vec3(0.50, 0.70, 1.0), uD);
    vec3 L = mix(bg, cA, clamp(a1 * k * 0.55, 0.0, 0.8));
    L = mix(L, cB, clamp(a2 * k * 0.50, 0.0, 0.75));
    L = mix(L, cC, clamp(a3 * k * 0.45, 0.0, 0.7));
    L = mix(L, vec3(1.0), clamp(a1 * a3 * 0.60, 0.0, 0.4));
    vec3 D = bg + cA * a1 * k * 0.9 + cB * a2 * k * 0.8 + cC * a3 * k * 0.6;
    vec3 colAurora = mix(L, D, uD);

    /* 模式 1：静奢微粒雾光（雪花白 / 石板雾 + 极淡暖带） */
    float mt = uT * 0.14;
    float wave1 = smoothstep(-0.25, 1.15, (uv.x * 0.65 + (1.0 - uv.y) * 0.55) + 0.18 * (ns(vec2(uv.x * 1.6 + mt * 0.35, uv.y * 1.4 - mt * 0.22)) - 0.5));
    float veil = smoothstep(0.15, 0.95, wave1) * (0.45 + 0.55 * ns(vec2(uv.x * 2.1 - mt * 0.2, uv.y * 1.8 + 5.1)));
    float warmBand = clamp(exp(-pow((uv.y - (0.78 - uv.x * 0.38)) * 2.4, 2.0)) * (0.55 + 0.45 * ns(vec2(uv.x * 1.7 + 2.3, uv.y * 1.7 + mt * 0.18))), 0.0, 1.0);

    vec3 mLightBase  = mix(vec3(0.972, 0.976, 0.986), vec3(0.925, 0.942, 0.970), uv.y * 0.8 + uv.x * 0.2);
    vec3 mLightSlate = vec3(0.71, 0.79, 0.93);
    vec3 mLightWarm  = vec3(0.99, 0.91, 0.85);
    vec3 mistL = mix(mLightBase, mLightSlate, clamp(veil * (0.35 + 0.58 * uB), 0.0, 0.72));
    mistL = mix(mistL, mLightWarm, clamp(warmBand * (0.28 + 0.24 * uB), 0.0, 0.52));

    vec3 mDarkBase   = mix(vec3(0.032, 0.042, 0.064), vec3(0.052, 0.068, 0.102), uv.y * 0.85);
    vec3 mDarkSlate  = vec3(0.12, 0.19, 0.32);
    vec3 mDarkSilver = vec3(0.18, 0.22, 0.32);
    vec3 mistD = mix(mDarkBase, mDarkSlate, clamp(veil * (0.40 + 0.65 * uB), 0.0, 0.78));
    mistD = mix(mistD, mDarkSilver, clamp(warmBand * 0.42, 0.0, 0.48));
    vec3 colMist = mix(mistL, mistD, uD);

    float grain = (hs(gl_FragCoord.xy) - 0.5) * mix(0.016, 0.025, uBackdrop);
    vec3 col = mix(colAurora, colMist, uBackdrop) * uBr + grain;
    fragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
  }`

const BLUR_FS = `#version 300 es
  precision highp float;
  in vec2 vUv;
  out vec4 fragColor;
  uniform sampler2D uTex;
  uniform vec2 uDir;
  void main() {
    vec3 sum = texture(uTex, vUv).rgb * 0.204164;
    sum += texture(uTex, vUv + uDir * 1.407333).rgb * 0.304005;
    sum += texture(uTex, vUv - uDir * 1.407333).rgb * 0.304005;
    sum += texture(uTex, vUv + uDir * 3.294215).rgb * 0.093913;
    sum += texture(uTex, vUv - uDir * 3.294215).rgb * 0.093913;
    fragColor = vec4(sum, 1.0);
  }`

const GLASS_VS = `#version 300 es
  layout(location=0) in vec2 aQuad;
  uniform vec4 uRect;
  uniform vec2 uViewport;
  uniform float uPad;
  out vec2 vLocal;
  out vec2 vHalf;
  out vec2 vScreenUv;
  void main() {
    vec2 sz = uRect.zw;
    vec2 px = vec2(
      uRect.x - uPad + aQuad.x * (sz.x + uPad * 2.0),
      uRect.y - uPad + aQuad.y * (sz.y + uPad * 2.0)
    );
    vec2 ndc = vec2(
      (px.x / uViewport.x) * 2.0 - 1.0,
      1.0 - (px.y / uViewport.y) * 2.0
    );
    vHalf = sz * 0.5;
    vLocal = px - uRect.xy - vHalf;
    vScreenUv = vec2(px.x / uViewport.x, 1.0 - px.y / uViewport.y);
    gl_Position = vec4(ndc, 0.0, 1.0);
  }`

/* 液态透镜 + 午夜曜石焦点卡着色器 */
const GLASS_FS = `#version 300 es
  precision highp float;
  in vec2 vLocal;
  in vec2 vHalf;
  in vec2 vScreenUv;
  out vec4 fragColor;

  uniform sampler2D uAmbient;
  uniform sampler2D uBlurred;
  uniform vec2 uViewport;
  uniform vec4 uClipRect;
  uniform float uRadius, uDark, uGlass, uRefract, uEdge, uThickness, uDepth, uVariant;
  uniform vec2 uPointer;
  uniform vec4 uTier;

  float sdRoundedBox(vec2 p, vec2 b, float r) {
    vec2 q = abs(p) - b + vec2(r);
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
  }

  void main() {
    vec2 cssPos = vec2(vScreenUv.x * uViewport.x, (1.0 - vScreenUv.y) * uViewport.y);
    if (cssPos.x < uClipRect.x || cssPos.x > uClipRect.z || cssPos.y < uClipRect.y || cssPos.y > uClipRect.w) {
      discard;
    }

    float r = min(uRadius, min(vHalf.x, vHalf.y));
    float d = sdRoundedBox(vLocal, vHalf, r);

    if (d > 0.0) {
      float spread = mix(10.0, 26.0, uDepth);
      float sDist = sdRoundedBox(vLocal - vec2(0.0, 5.5 * uDepth), vHalf, r);
      float sh = exp(-max(sDist, 0.0) / max(spread * 0.44, 1.0));
      float shAlpha = sh * mix(0.02, uDark > 0.5 ? 0.36 : 0.11, uDepth);
      if (uVariant > 1.5) shAlpha *= 1.45;
      if (shAlpha < 0.002) discard;
      vec3 shCol = uDark > 0.5 ? vec3(0.01, 0.02, 0.05) : vec3(0.08, 0.22, 0.42);
      fragColor = vec4(shCol, shAlpha);
      return;
    }

    float aa = clamp(-d * 1.25, 0.0, 1.0);
    float inside = -d;

    float eps = 1.2;
    vec2 grad = normalize(vec2(
      sdRoundedBox(vLocal + vec2(eps, 0.0), vHalf, r) - sdRoundedBox(vLocal - vec2(eps, 0.0), vHalf, r),
      sdRoundedBox(vLocal + vec2(0.0, eps), vHalf, r) - sdRoundedBox(vLocal - vec2(0.0, eps), vHalf, r)
    ) + vec2(1e-5));

    float bezelW = mix(13.0, 25.0, uThickness);
    float tNorm = clamp(inside / bezelW, 0.0, 1.0);
    float lensSlope = pow(1.0 - tNorm, 1.85);
    float crystalZone = pow(1.0 - tNorm, 2.25);

    vec2 glNormal = vec2(grad.x, -grad.y);
    float bendPx = uRefract * uTier.x * (12.0 + 24.0 * uThickness) * lensSlope;
    vec2 refrUv = vScreenUv + (glNormal * bendPx) / uViewport;
    vec2 magShift = ((vLocal / max(vHalf, vec2(1.0))) * vec2(1.0, -1.0)) * (-3.6 * uThickness * lensSlope * uTier.x) / uViewport;
    vec2 sampleUv = clamp(refrUv + magShift, 0.002, 0.998);

    float dispPx = (1.5 + 2.3 * uThickness) * lensSlope * uRefract * uTier.x;
    vec2 dispUv = (glNormal * dispPx) / uViewport;

    vec3 sharpR = texture(uAmbient, clamp(sampleUv + dispUv, 0.002, 0.998)).rgb;
    vec3 sharpG = texture(uAmbient, sampleUv).rgb;
    vec3 sharpB = texture(uAmbient, clamp(sampleUv - dispUv, 0.002, 0.998)).rgb;
    vec3 crispSample = vec3(sharpR.r, sharpG.g, sharpB.b);

    vec3 blurR = texture(uBlurred, clamp(sampleUv + dispUv * 0.5, 0.002, 0.998)).rgb;
    vec3 blurG = texture(uBlurred, sampleUv).rgb;
    vec3 blurB = texture(uBlurred, clamp(sampleUv - dispUv * 0.5, 0.002, 0.998)).rgb;
    vec3 blurSample = vec3(blurR.r, blurG.g, blurB.b);

    float frostWeight = clamp((1.0 - crystalZone * 0.85 * uRefract) * uTier.w, 0.06, 1.0);
    vec3 glassBack = mix(crispSample, blurSample, frostWeight);

    vec2 pCss = uPointer * uViewport;
    float pSpot = exp(-length(cssPos - pCss) / max(165.0, max(vHalf.x, vHalf.y) * 0.95));

    vec2 keyDir = normalize(vec2(-0.72, -0.69));
    float dirTL = clamp(dot(grad, keyDir), 0.0, 1.0);
    float dirBR = clamp(dot(grad, -keyDir), 0.0, 1.0);

    float outerBorder = exp(-inside * 1.15);
    float innerWall   = exp(-max(inside - 2.0, 0.0) * 0.54) * smoothstep(0.4, 2.2, inside);

    float tintAlpha;
    vec3 bodyTint;
    float isNavPill = step(0.5, uVariant) * step(uVariant, 1.5);
    float isObsidian = step(1.5, uVariant);
    if (isObsidian > 0.5) {
      tintAlpha = mix(0.84, 0.95, clamp(uGlass, 0.0, 1.0));
      bodyTint = uDark < 0.5 ? vec3(0.068, 0.082, 0.115) : vec3(0.030, 0.042, 0.068);
    } else if (uDark < 0.5) {
      tintAlpha = mix(0.56, 0.94, clamp(uGlass * uTier.z, 0.0, 1.0));
      bodyTint = mix(vec3(0.990, 0.993, 0.998), vec3(0.996, 0.998, 1.0), isNavPill);
    } else {
      tintAlpha = mix(0.54, 0.90, clamp(uGlass * uTier.z, 0.0, 1.0));
      bodyTint = mix(vec3(0.065, 0.098, 0.158), vec3(0.155, 0.215, 0.310), isNavPill);
    }
    float edgeTrans = tintAlpha * (1.0 - mix(0.62, 0.50, isObsidian) * crystalZone * uRefract);
    vec3 col = mix(glassBack, bodyTint, edgeTrans);

    float innerShadow = innerWall * dirBR * (0.04 + 0.06 * uDepth) * (0.4 + 0.6 * uRefract);
    col -= (uDark > 0.5 || isObsidian > 0.5 ? vec3(0.08, 0.11, 0.16) : vec3(0.07, 0.12, 0.20)) * innerShadow;

    float rimInt = max(isNavPill * 0.26, pow(max(uEdge, 0.0), 1.35) * uTier.y * 0.58);
    float topLight = (0.36 + 0.66 * dirTL + 0.36 * pSpot * uRefract) * outerBorder * rimInt;
    float botBounce = dirBR * outerBorder * rimInt * 0.38;
    float surfaceSheen = pSpot * (0.04 + 0.09 * crystalZone) * rimInt * uRefract;

    if (isObsidian > 0.5) {
      col += vec3(0.65, 0.86, 1.0) * topLight * (uDark < 0.5 ? 0.62 : 0.72);
      col += vec3(0.24, 0.62, 0.98) * botBounce * 0.50;
      col += vec3(0.58, 0.84, 1.0) * surfaceSheen * 0.52;
      col += vec3(0.70, 0.88, 1.0) * innerWall * dirTL * rimInt * 0.22;
    } else if (uDark < 0.5) {
      col += vec3(1.0) * topLight * 0.62;
      col += vec3(0.50, 0.78, 1.0) * botBounce * 0.52;
      col += vec3(1.0) * surfaceSheen * 0.62;
      col += vec3(1.0) * innerWall * dirTL * rimInt * 0.20;
    } else {
      col += vec3(0.80, 0.92, 1.0) * topLight * 0.52;
      col += vec3(0.32, 0.62, 0.96) * botBounce * 0.44;
      col += vec3(0.68, 0.86, 1.0) * surfaceSheen * 0.48;
      col += vec3(0.76, 0.90, 1.0) * innerWall * dirTL * rimInt * 0.18;
    }

    float glassGrain = (fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - 0.5) * 0.014 * frostWeight;
    fragColor = vec4(clamp(col + glassGrain, 0.0, 1.0), aa);
  }`

interface FboTarget {
  tex: WebGLTexture
  fb: WebGLFramebuffer
  w: number
  h: number
}

export interface EngineContext {
  canvas: HTMLCanvasElement
  /** 当前主题（'light' | 'dark'） */
  theme: () => 'light' | 'dark'
  /** 当前主题组的光学参数 */
  params: () => LiquidParams
  /** 全局状态（backdrop / motion / animSpeed / radius） */
  state: () => Pick<LiquidState, 'backdrop' | 'motion' | 'animSpeed' | 'radius'>
  /** 滚动裁剪容器（#main-scroll），不存在则按整屏裁剪 */
  scrollEl: () => HTMLElement | null
}

const pointer = { x: 0.72, y: 0.22, tx: 0.72, ty: 0.22 }

let pointerBound = false
const bindPointer = () => {
  if (pointerBound || typeof window === 'undefined') return
  pointerBound = true
  window.addEventListener(
    'pointermove',
    (e) => {
      pointer.tx = Math.max(0, Math.min(1, e.clientX / Math.max(1, window.innerWidth)))
      pointer.ty = Math.max(0, Math.min(1, e.clientY / Math.max(1, window.innerHeight)))
      const root = document.documentElement
      root.style.setProperty('--mx', `${(pointer.tx * 100).toFixed(1)}%`)
      root.style.setProperty('--my', `${(pointer.ty * 100).toFixed(1)}%`)
    },
    { passive: true }
  )
}

/** 节点是否真的可见：祖先链上不能有 display:none / visibility:hidden / 近全透明 */
const isGlassVisible = (el: HTMLElement) => {
  let cur: HTMLElement | null = el
  while (cur && cur.nodeType === 1) {
    const cs = getComputedStyle(cur)
    if (cs.display === 'none' || cs.visibility === 'hidden' || parseFloat(cs.opacity) < 0.05) {
      return false
    }
    cur = cur.parentElement
  }
  return true
}

/** FBO 可用性自检：失败就整体降级，不留半截渲染 */
export function testFBO(gl: WebGL2RenderingContext): boolean {
  try {
    const tex = gl.createTexture()
    gl.bindTexture(gl.TEXTURE_2D, tex)
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA8, 8, 8, 0, gl.RGBA, gl.UNSIGNED_BYTE, null)
    const fb = gl.createFramebuffer()
    gl.bindFramebuffer(gl.FRAMEBUFFER, fb)
    gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.COLOR_ATTACHMENT0, gl.TEXTURE_2D, tex, 0)
    const ok = gl.checkFramebufferStatus(gl.FRAMEBUFFER) === gl.FRAMEBUFFER_COMPLETE
    gl.bindFramebuffer(gl.FRAMEBUFFER, null)
    gl.deleteFramebuffer(fb)
    gl.deleteTexture(tex)
    return ok
  } catch {
    return false
  }
}

const reducedMotion = () =>
  typeof matchMedia !== 'undefined' && matchMedia('(prefers-reduced-motion: reduce)').matches

/**
 * 日/夜单一真相源：只认 <html> 上的 class="dark" / data-theme="dark" / data-ap-theme="dark"。
 * 任何外部切暗入口（顶栏快切、appStore.setIsDark、探针写属性）都能立刻让 WebGL 同步变暗。
 */
export const readDomDark = () => {
  if (typeof document === 'undefined') return false
  const root = document.documentElement
  return (
    root.classList.contains('dark') ||
    root.getAttribute('data-theme') === 'dark' ||
    root.getAttribute('data-ap-theme') === 'dark'
  )
}

/** 监听 <html> 的日/夜属性变化（返回解绑函数），用于即时重绘一帧 */
export const observeDomTheme = (onChange: () => void) => {
  if (typeof document === 'undefined' || typeof MutationObserver === 'undefined') return () => {}
  const obs = new MutationObserver(() => onChange())
  obs.observe(document.documentElement, {
    attributes: true,
    attributeFilter: ['class', 'data-theme', 'data-ap-theme']
  })
  return () => obs.disconnect()
}

/** 是否需要停帧：只看页面是否不可见（reduced-motion 只冻结时钟，不停止重绘） */
export const shouldPause = () => typeof document !== 'undefined' && document.hidden

/** 当前实际主题：DOM 优先，其次外部 ctx */
export const resolveEngineTheme = (ctx: EngineContext): 'light' | 'dark' =>
  readDomDark() ? 'dark' : ctx.theme() === 'dark' ? 'dark' : 'light'
const createWebGL2Engine = (gl: WebGL2RenderingContext, ctx: EngineContext): GlassEngine => {
  const mk = (type: number, src: string) => {
    const o = gl.createShader(type)
    if (!o) throw new Error('shader alloc failed')
    gl.shaderSource(o, src)
    gl.compileShader(o)
    if (!gl.getShaderParameter(o, gl.COMPILE_STATUS)) {
      throw new Error(gl.getShaderInfoLog(o) || 'shader err')
    }
    return o
  }
  const link = (vs: string, fs: string) => {
    const p = gl.createProgram()
    if (!p) throw new Error('program alloc failed')
    const v = mk(gl.VERTEX_SHADER, vs)
    const f = mk(gl.FRAGMENT_SHADER, fs)
    gl.attachShader(p, v)
    gl.attachShader(p, f)
    gl.linkProgram(p)
    if (!gl.getProgramParameter(p, gl.LINK_STATUS)) {
      throw new Error(gl.getProgramInfoLog(p) || 'link err')
    }
    gl.deleteShader(v)
    gl.deleteShader(f)
    return p
  }

  const progAur = link(FULL_VS, AUR_FS)
  const progBlur = link(FULL_VS, BLUR_FS)
  const progGlass = link(GLASS_VS, GLASS_FS)

  const fullVao = gl.createVertexArray()
  gl.bindVertexArray(fullVao)
  const fullBuf = gl.createBuffer()
  gl.bindBuffer(gl.ARRAY_BUFFER, fullBuf)
  gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 1, -1, -1, 1, 1, 1]), gl.STATIC_DRAW)
  gl.enableVertexAttribArray(0)
  gl.vertexAttribPointer(0, 2, gl.FLOAT, false, 0, 0)

  const quadVao = gl.createVertexArray()
  gl.bindVertexArray(quadVao)
  const quadBuf = gl.createBuffer()
  gl.bindBuffer(gl.ARRAY_BUFFER, quadBuf)
  gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([0, 0, 1, 0, 0, 1, 1, 1]), gl.STATIC_DRAW)
  gl.enableVertexAttribArray(0)
  gl.vertexAttribPointer(0, 2, gl.FLOAT, false, 0, 0)
  gl.bindVertexArray(null)

  const fbo = { w: 0, h: 0, bw: 0, bh: 0, amb: null as FboTarget | null, blurH: null as FboTarget | null, blur: null as FboTarget | null }

  const makeTarget = (w: number, h: number): FboTarget => {
    const tex = gl.createTexture() as WebGLTexture
    gl.bindTexture(gl.TEXTURE_2D, tex)
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA8, w, h, 0, gl.RGBA, gl.UNSIGNED_BYTE, null)
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR)
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR)
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE)
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE)
    const fb = gl.createFramebuffer() as WebGLFramebuffer
    gl.bindFramebuffer(gl.FRAMEBUFFER, fb)
    gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.COLOR_ATTACHMENT0, gl.TEXTURE_2D, tex, 0)
    return { tex, fb, w, h }
  }
  const dropTarget = (t: FboTarget | null) => {
    if (!t) return
    gl.deleteFramebuffer(t.fb)
    gl.deleteTexture(t.tex)
  }

  const cv = ctx.canvas

  const ensureSize = () => {
    const dpr = Math.min(window.devicePixelRatio || 1, 1.75)
    const W = Math.max(1, window.innerWidth)
    const H = Math.max(1, window.innerHeight)
    const pw = Math.round(W * dpr)
    const ph = Math.round(H * dpr)
    if (cv.width !== pw || cv.height !== ph) {
      cv.width = pw
      cv.height = ph
    }
    const aw = Math.max(256, Math.round(pw * 0.55))
    const ah = Math.max(256, Math.round(ph * 0.55))
    const bw = Math.max(128, Math.round(aw * 0.5))
    const bh = Math.max(128, Math.round(ah * 0.5))
    if (fbo.w !== aw || fbo.h !== ah) {
      dropTarget(fbo.amb)
      dropTarget(fbo.blurH)
      dropTarget(fbo.blur)
      fbo.amb = makeTarget(aw, ah)
      fbo.blurH = makeTarget(bw, bh)
      fbo.blur = makeTarget(bw, bh)
      fbo.w = aw
      fbo.h = ah
      fbo.bw = bw
      fbo.bh = bh
    }
    return { W, H, pw, ph }
  }

  const uA = {
    R: gl.getUniformLocation(progAur, 'uR'),
    T: gl.getUniformLocation(progAur, 'uT'),
    D: gl.getUniformLocation(progAur, 'uD'),
    B: gl.getUniformLocation(progAur, 'uB'),
    Br: gl.getUniformLocation(progAur, 'uBr'),
    Bd: gl.getUniformLocation(progAur, 'uBackdrop')
  }
  const uBl = {
    tex: gl.getUniformLocation(progBlur, 'uTex'),
    dir: gl.getUniformLocation(progBlur, 'uDir')
  }
  const uG = {
    amb: gl.getUniformLocation(progGlass, 'uAmbient'),
    blur: gl.getUniformLocation(progGlass, 'uBlurred'),
    vp: gl.getUniformLocation(progGlass, 'uViewport'),
    rect: gl.getUniformLocation(progGlass, 'uRect'),
    clip: gl.getUniformLocation(progGlass, 'uClipRect'),
    pad: gl.getUniformLocation(progGlass, 'uPad'),
    rad: gl.getUniformLocation(progGlass, 'uRadius'),
    dark: gl.getUniformLocation(progGlass, 'uDark'),
    glass: gl.getUniformLocation(progGlass, 'uGlass'),
    refract: gl.getUniformLocation(progGlass, 'uRefract'),
    edge: gl.getUniformLocation(progGlass, 'uEdge'),
    thick: gl.getUniformLocation(progGlass, 'uThickness'),
    depth: gl.getUniformLocation(progGlass, 'uDepth'),
    ptr: gl.getUniformLocation(progGlass, 'uPointer'),
    tier: gl.getUniformLocation(progGlass, 'uTier'),
    variant: gl.getUniformLocation(progGlass, 'uVariant')
  }

  let simTime = 0
  let smoothDark = resolveEngineTheme(ctx) === 'dark' ? 1 : 0
  let smoothBackdrop = ctx.state().backdrop === 'aurora' ? 0 : 1
  let lastTs = 0
  let destroyed = false

  const drawFrame = (ts: number) => {
    if (destroyed) return
    const dt = lastTs ? Math.min(0.05, (ts - lastTs) / 1000) : 0.016
    lastTs = ts
    const st = ctx.state()
    // reduced-motion：光场时钟冻结（背景不再流动），但仍照常出帧，保证卡片与玻璃层不错位
    if (st.motion && !reducedMotion()) simTime += dt * st.animSpeed

    const tgDark = resolveEngineTheme(ctx) === 'dark' ? 1 : 0
    if (Math.abs(tgDark - smoothDark) > 0.002) {
      smoothDark += (tgDark - smoothDark) * Math.min(1, dt * 7.0)
    } else {
      smoothDark = tgDark
    }

    const tgBd = st.backdrop === 'aurora' ? 0 : 1
    if (Math.abs(tgBd - smoothBackdrop) > 0.002) {
      smoothBackdrop += (tgBd - smoothBackdrop) * Math.min(1, dt * 6.5)
    } else {
      smoothBackdrop = tgBd
    }

    pointer.x += (pointer.tx - pointer.x) * 0.1
    pointer.y += (pointer.ty - pointer.y) * 0.1

    const { W, H, pw, ph } = ensureSize()
    const tp = ctx.params()
    if (!fbo.amb || !fbo.blurH || !fbo.blur) return

    gl.disable(gl.BLEND)
    gl.bindFramebuffer(gl.FRAMEBUFFER, fbo.amb.fb)
    gl.viewport(0, 0, fbo.w, fbo.h)
    gl.useProgram(progAur)
    gl.uniform2f(uA.R, fbo.w, fbo.h)
    gl.uniform1f(uA.T, simTime)
    gl.uniform1f(uA.D, smoothDark)
    gl.uniform1f(uA.B, tp.bgBlue / 100)
    gl.uniform1f(uA.Br, tp.bgBrightness / 100)
    gl.uniform1f(uA.Bd, smoothBackdrop)
    gl.bindVertexArray(fullVao)
    gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4)

    const blurNorm = tp.blur / 36
    const passes = tp.blur < 1 ? 0 : tp.blur > 18 ? 2 : 1
    if (passes === 0) {
      gl.bindFramebuffer(gl.FRAMEBUFFER, fbo.blur.fb)
      gl.viewport(0, 0, fbo.bw, fbo.bh)
      gl.useProgram(progBlur)
      gl.activeTexture(gl.TEXTURE0)
      gl.bindTexture(gl.TEXTURE_2D, fbo.amb.tex)
      gl.uniform1i(uBl.tex, 0)
      gl.uniform2f(uBl.dir, 0, 0)
      gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4)
    } else {
      const stepPx = 1.0 + blurNorm * 3.4
      for (let i = 0; i < passes; i++) {
        const mult = i === 0 ? stepPx : stepPx * 1.65
        gl.bindFramebuffer(gl.FRAMEBUFFER, fbo.blurH.fb)
        gl.viewport(0, 0, fbo.bw, fbo.bh)
        gl.useProgram(progBlur)
        gl.activeTexture(gl.TEXTURE0)
        gl.bindTexture(gl.TEXTURE_2D, i === 0 ? fbo.amb.tex : fbo.blur.tex)
        gl.uniform1i(uBl.tex, 0)
        gl.uniform2f(uBl.dir, mult / fbo.bw, 0)
        gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4)

        gl.bindFramebuffer(gl.FRAMEBUFFER, fbo.blur.fb)
        gl.bindTexture(gl.TEXTURE_2D, fbo.blurH.tex)
        gl.uniform2f(uBl.dir, 0, mult / fbo.bh)
        gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4)
      }
    }

    gl.bindFramebuffer(gl.FRAMEBUFFER, null)
    gl.viewport(0, 0, pw, ph)
    gl.useProgram(progBlur)
    gl.activeTexture(gl.TEXTURE0)
    gl.bindTexture(gl.TEXTURE_2D, fbo.amb.tex)
    gl.uniform1i(uBl.tex, 0)
    gl.uniform2f(uBl.dir, 0, 0)
    gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4)

    gl.enable(gl.BLEND)
    gl.blendFunc(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA)
    gl.useProgram(progGlass)
    gl.activeTexture(gl.TEXTURE0)
    gl.bindTexture(gl.TEXTURE_2D, fbo.amb.tex)
    gl.uniform1i(uG.amb, 0)
    gl.activeTexture(gl.TEXTURE1)
    gl.bindTexture(gl.TEXTURE_2D, fbo.blur.tex)
    gl.uniform1i(uG.blur, 1)

    gl.uniform2f(uG.vp, W, H)
    gl.uniform1f(uG.pad, 36.0)
    gl.uniform1f(uG.dark, smoothDark)
    gl.uniform1f(uG.glass, tp.glass / 100)
    gl.uniform1f(uG.refract, tp.refraction / 100)
    gl.uniform1f(uG.edge, tp.edge / 100)
    gl.uniform1f(uG.thick, (tp.thickness - 1) / 9)
    gl.uniform1f(uG.depth, tp.depth / 100)
    gl.uniform2f(uG.ptr, pointer.x, pointer.y)

    gl.bindVertexArray(quadVao)

    const scrollEl = ctx.scrollEl()
    const sr = scrollEl
      ? scrollEl.getBoundingClientRect()
      : { left: 0, top: 0, right: W, bottom: H }
    const els = document.querySelectorAll<HTMLElement>('[data-glass]')

    for (let i = 0; i < els.length; i++) {
      const el = els[i]
      if (!isGlassVisible(el)) continue
      const tierKey = el.getAttribute('data-glass') || 'card'
      // 零嵌套玻璃卡：若外层玻璃容器（非侧栏）内部已有可见玻璃子卡，则只画内层叶子卡
      if (tierKey !== 'sidebar' && tierKey !== 'nav-pill') {
        const inner = el.querySelector<HTMLElement>(
          '[data-glass="card"], [data-glass="table"], [data-glass="kpi"], [data-glass="obsidian"]'
        )
        if (inner && isGlassVisible(inner)) continue
      }
      const rect = el.getBoundingClientRect()
      if (rect.width < 2 || rect.height < 2) continue
      if (rect.bottom < -40 || rect.top > H + 40) continue

      const cs = getComputedStyle(el)
      const tier = TIERS[tierKey] || TIERS.card
      const br = tierKey === 'sidebar' ? 0 : parseFloat(cs.borderTopLeftRadius) || st.radius
      const inScroll = Boolean(el.closest('#main-scroll'))

      if (inScroll) {
        gl.uniform4f(uG.clip, sr.left - 30, sr.top, sr.right + 30, sr.bottom + 30)
      } else {
        gl.uniform4f(uG.clip, -40, -40, W + 40, H + 40)
      }
      gl.uniform4f(uG.rect, rect.left, rect.top, rect.width, rect.height)
      gl.uniform1f(uG.rad, br)
      gl.uniform4f(uG.tier, tier[0], tier[1], tier[2], tier[3])
      gl.uniform1f(
        uG.variant,
        tierKey === 'obsidian' ? 2.0 : tierKey === 'nav-pill' ? 1.0 : 0.0
      )
      gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4)
    }
    gl.bindVertexArray(null)
  }

  let contextLost = false
  const onContextLost = (e: Event) => {
    e.preventDefault()
    contextLost = true
    if (typeof document !== 'undefined') {
      const root = document.documentElement
      root.classList.remove('lg-webgl-ready')
      root.classList.add('lg-fallback')
      root.setAttribute('data-lg-engine', 'css')
    }
  }
  ctx.canvas.addEventListener('webglcontextlost', onContextLost, false)

  const destroy = () => {
    if (destroyed) return
    destroyed = true
    ctx.canvas.removeEventListener('webglcontextlost', onContextLost, false)
    dropTarget(fbo.amb)
    dropTarget(fbo.blurH)
    dropTarget(fbo.blur)
    fbo.amb = null
    fbo.blurH = null
    fbo.blur = null
    if (!contextLost) {
      gl.bindVertexArray(null)
      gl.deleteVertexArray(fullVao)
      gl.deleteVertexArray(quadVao)
      gl.deleteBuffer(fullBuf)
      gl.deleteBuffer(quadBuf)
      gl.deleteProgram(progAur)
      gl.deleteProgram(progBlur)
      gl.deleteProgram(progGlass)
      const lose = gl.getExtension('WEBGL_lose_context')
      lose?.loseContext()
    }
  }

  return {
    mode: 'webgl2',
    drawFrame: (ts: number) => {
      if (contextLost || gl.isContextLost()) return
      drawFrame(ts)
    },
    destroy
  }
}

/** Canvas 2D 降级：静态光场渐变 + 斜向光带，卡片玻璃走 CSS backdrop-filter */
const createCanvas2DFallback = (ctx: EngineContext): GlassEngine => {
  document.documentElement.classList.add('lg-fallback')
  const cv = ctx.canvas
  const c2d = cv.getContext('2d')
  if (!c2d) return { mode: 'css', drawFrame: () => {}, destroy: () => {} }

  let t = 0
  let last = 0

  const drawFrame = (ts: number) => {
    const dt = last ? Math.min(0.05, (ts - last) / 1000) : 0.016
    last = ts
    const st = ctx.state()
    if (st.motion && !reducedMotion()) t += dt * st.animSpeed
    const W = Math.max(1, window.innerWidth)
    const H = Math.max(1, window.innerHeight)
    if (cv.width !== W || cv.height !== H) {
      cv.width = W
      cv.height = H
    }
    const dark = resolveEngineTheme(ctx) === 'dark'
    const g = c2d.createLinearGradient(0, 0, W, H)
    if (!dark) {
      g.addColorStop(0, '#FAFDFF')
      g.addColorStop(0.45, '#CFE5FC')
      g.addColorStop(1, '#E3F0FC')
    } else {
      g.addColorStop(0, '#090e17')
      g.addColorStop(0.45, '#0f1726')
      g.addColorStop(1, '#0b1220')
    }
    c2d.fillStyle = g
    c2d.fillRect(0, 0, W, H)
    c2d.save()
    c2d.translate(W * 0.5, H * 0.46)
    c2d.rotate(-0.22 + 0.04 * Math.sin(t * 0.25))
    const rib = c2d.createLinearGradient(0, -180, 0, 180)
    rib.addColorStop(0, 'rgba(30,150,240,0)')
    rib.addColorStop(0.5, dark ? 'rgba(30,170,255,0.22)' : 'rgba(55,155,245,0.28)')
    rib.addColorStop(1, 'rgba(30,150,240,0)')
    c2d.fillStyle = rib
    c2d.fillRect(-W, -180, W * 2, 360)
    c2d.restore()
  }

  return { mode: 'canvas2d', drawFrame, destroy: () => {} }
}

/** 建引擎：WebGL2 + FBO 可用则走完整管线，否则自动降级 */
export const createGlassEngine = (ctx: EngineContext): GlassEngine => {
  bindPointer()
  let gl: WebGL2RenderingContext | null = null
  try {
    gl = ctx.canvas.getContext('webgl2', {
      alpha: false,
      antialias: false,
      powerPreference: 'high-performance'
    })
  } catch {
    gl = null
  }
  if (gl && testFBO(gl)) {
    try {
      return createWebGL2Engine(gl, ctx)
    } catch {
      // 着色器编译 / 链接失败：整体降级，不留半截渲染
      document.documentElement.classList.add('lg-fallback')
    }
  }
  return createCanvas2DFallback(ctx)
}
