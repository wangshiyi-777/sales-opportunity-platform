<template>
  <div class="obs-gauge">
    <svg class="viz-svg" viewBox="0 0 138 138" :aria-label="`回款比例 ${receiptRate}%`">
      <circle
        cx="69"
        cy="69"
        r="42"
        fill="rgba(255,255,255,0.03)"
        stroke="rgba(160,205,255,0.12)"
        stroke-width="1"
      />
      <line
        v-for="(tick, index) in ticks"
        :key="index"
        :x1="tick.x1"
        :y1="tick.y1"
        :x2="tick.x2"
        :y2="tick.y2"
        :stroke="tick.stroke"
        :stroke-width="tick.width"
        stroke-linecap="round"
      />
      <text
        x="69"
        y="67"
        text-anchor="middle"
        fill="var(--obs-tx, #f4f8ff)"
        stroke="none"
        font-size="22"
        font-weight="600"
        style="letter-spacing: -0.03em"
      >
        {{ receiptRate }}%
      </text>
      <text
        x="69"
        y="85"
        text-anchor="middle"
        fill="var(--obs-tx2, #b4c8e2)"
        stroke="none"
        font-size="11"
      >
        回款比例
      </text>
    </svg>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'

/** 曜石卡的回款进度刻度环（48 根刻度，亮到进度位置）。数字与颜色口径完全由外层传入。 */
defineOptions({ name: 'DashboardObsidianGauge' })

const props = defineProps<{ receiptRate: number }>()

/* ---------------- SVG 刻度环表（48 根刻度，亮到进度位置） ---------------- */
const TOTAL_TICKS = 48
const ticks = computed(() => {
  const lit = Math.round((props.receiptRate / 100) * TOTAL_TICKS)
  const list: { x1: string; y1: string; x2: string; y2: string; stroke: string; width: string }[] =
    []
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
</script>

<style scoped>
.obs-gauge {
  display: grid;
  place-items: center;
}
.obs-gauge svg {
  display: block;
  width: 138px;
  height: 138px;
}
</style>
