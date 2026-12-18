import { computed, type Ref } from 'vue'

/** 综合回款率：分母为 0 时给 0，绝不出现 NaN 画一条满轨 */
export const useObsidianGauge = (receiptRate: Ref<number>) => {
  /* ---------------- SVG 刻度环表（48 根刻度，亮到进度位置） ---------------- */
  const TOTAL_TICKS = 48
  const ticks = computed(() => {
    const lit = Math.round((receiptRate.value / 100) * TOTAL_TICKS)
    const list: { x1: string; y1: string; x2: string; y2: string; stroke: string; width: string }[] = []
    for (let i = 0; i < TOTAL_TICKS; i++) {
      const rad = ((-90 + (i / TOTAL_TICKS) * 360) * Math.PI) / 180
      const r1 = 50
      const r2 = i % 4 === 0 ? 63 : 59
      const isLit = i < lit
      const t = i / Math.max(1, lit)
      const stroke = isLit
        ? `rgb(${Math.round(52 + 64 * t)}, ${Math.round(145 + 80 * t)}, 255)`
        : 'var(--obs-tick-off, rgba(160, 205, 255, 0.17))'
      list.push({
        x1: (69 + r1 * Math.cos(rad)).toFixed(1),
        y1: (69 + r1 * Math.sin(rad)).toFixed(1),
        x2: (69 + r2 * Math.cos(rad)).toFixed(1),
        y2: (69 + r2 * Math.sin(rad)).toFixed(1),
        stroke,
        width: isLit ? '2.1' : '1.65'
      })
    }
    return list
  })

  return { ticks }
}
