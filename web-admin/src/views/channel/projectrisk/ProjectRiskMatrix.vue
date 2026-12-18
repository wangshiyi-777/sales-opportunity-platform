<template>
  <!--
    E-34：风险的四象限小矩阵。
    横轴 = 停留天数（多久没动），纵轴 = 涉及金额（仅欠款权限可见）。
    点任一格筛出那一类的项目；没有金额权限时只在「天数」一维上分高/低两档。
  -->
  <section class="risk-matrix">
    <div class="risk-matrix__head">
      <span class="risk-matrix__title">按「金额 × 停留天数」一眼分清轻重</span>
      <span class="risk-matrix__axis">{{ showAmount ? '纵轴：金额' : '无欠款权限，只看天数' }} · 横轴：停留天数</span>
    </div>
    <div v-if="showAmount" class="risk-matrix__grid">
      <div v-for="cell in quadrants" :key="cell.key" class="rm-cell" :class="[`is-${cell.tone}`, { 'is-active': active === cell.key }]">
        <button type="button" class="rm-cell__hit" :title="cell.hint" @click="emit('pick', active === cell.key ? '' : cell.key)">
          <span class="rm-cell__name">{{ cell.name }}</span>
          <b class="rm-cell__count">{{ cell.count }}</b>
          <span class="rm-cell__amount">{{ cell.amount > 0 ? formatWan(cell.amount) : '—' }}</span>
        </button>
      </div>
    </div>
    <div v-else class="risk-matrix__grid is-two">
      <div v-for="cell in simpleBands" :key="cell.key" class="rm-cell" :class="[`is-${cell.tone}`, { 'is-active': active === cell.key }]">
        <button type="button" class="rm-cell__hit" :title="cell.hint" @click="emit('pick', active === cell.key ? '' : cell.key)">
          <span class="rm-cell__name">{{ cell.name }}</span>
          <b class="rm-cell__count">{{ cell.count }}</b>
        </button>
      </div>
    </div>
    <div v-if="active" class="risk-matrix__clear">
      已按这一格筛出 {{ filteredCount }} 个项目
      <button type="button" @click="emit('pick', '')">看全部</button>
    </div>
  </section>
</template>

<script setup lang="ts">
import type { ProjectRisk } from '@/api/channel/projectrisk'
import { formatWan } from '../components/useChannelFormat'

defineOptions({ name: 'ProjectRiskMatrix' })

const props = defineProps<{
  rows: ProjectRisk[]
  /** 是否有欠款权限（没有就把金额维换成「中/轻」两档） */
  showAmount: boolean
  /** 当前筛选的象限（空表示全部） */
  active?: string
}>()

const emit = defineEmits<{ (e: 'pick', key: string): void }>()

/** 天数分档：14 天（两周没人碰）与 30 天（一个月）是两个常识阈值 */
const SLOW = 14
const LONG = 30
/** 金额分档：50 万以上算「钱多」，与看板「大额重点单」同一口径 */
const BIG = 500000

const dayOf = (row: ProjectRisk) => Number(row.staleDays ?? 0)
const moneyOf = (row: ProjectRisk) => Number(row.owed ?? 0)

const quadrants = computed(() => {
  const defs = [
    { key: 'big-long', name: '钱多又拖很久', tone: 'danger', match: (r: ProjectRisk) => moneyOf(r) >= BIG && dayOf(r) >= LONG, hint: '金额大、一个月以上没动：先处理这一格' },
    { key: 'big-slow', name: '钱多且两周没动', tone: 'warning', match: (r: ProjectRisk) => moneyOf(r) >= BIG && dayOf(r) >= SLOW && dayOf(r) < LONG, hint: '金额大、两周到一个月没动' },
    { key: 'small-long', name: '钱少但拖很久', tone: 'warning', match: (r: ProjectRisk) => moneyOf(r) < BIG && dayOf(r) >= LONG, hint: '金额不大，但已经晾了一个多月' },
    { key: 'other', name: '其余在动', tone: 'info', match: (r: ProjectRisk) => !(moneyOf(r) >= BIG && dayOf(r) >= SLOW) && !(moneyOf(r) < BIG && dayOf(r) >= LONG), hint: '最近还有推进的风险单' }
  ]
  return defs.map((def) => {
    const rows = props.rows.filter(def.match)
    return { key: def.key, name: def.name, tone: def.tone, hint: def.hint, count: rows.length, amount: rows.reduce((acc, r) => acc + moneyOf(r), 0) }
  })
})

const simpleBands = computed(() => [
  { key: 'slow-30', name: '超 30 天没动', tone: 'danger', count: props.rows.filter((r) => dayOf(r) >= LONG).length, hint: '一个月以上没推进' },
  { key: 'slow-14', name: '14–30 天没动', tone: 'warning', count: props.rows.filter((r) => dayOf(r) >= SLOW && dayOf(r) < LONG).length, hint: '两周到一个月没推进' },
  { key: 'moving', name: '两周内动过', tone: 'info', count: props.rows.filter((r) => dayOf(r) < SLOW).length, hint: '最近还有推进' }
])

const filteredCount = computed(() => {
  const key = props.active
  if (!key) return props.rows.length
  const inQuad = quadrants.value.find((cell) => cell.key === key)
  if (inQuad) {
    const def = {
      'big-long': (r: ProjectRisk) => moneyOf(r) >= BIG && dayOf(r) >= LONG,
      'big-slow': (r: ProjectRisk) => moneyOf(r) >= BIG && dayOf(r) >= SLOW && dayOf(r) < LONG,
      'small-long': (r: ProjectRisk) => moneyOf(r) < BIG && dayOf(r) >= LONG,
      other: (r: ProjectRisk) => !(moneyOf(r) >= BIG && dayOf(r) >= SLOW) && !(moneyOf(r) < BIG && dayOf(r) >= LONG)
    }[key]
    return def ? props.rows.filter(def).length : props.rows.length
  }
  return props.rows.length
})
</script>

<style scoped lang="scss">
/* 七期 A-09：四象限矩阵也走白瓷/曜石分组盒与细切线，夜间不再沿用老版灰底 */
/* e2e-full v5 P1-21：外层已是一张白卡，这里不再套带边框子容器（零嵌套卡片） */
.risk-matrix {
  padding: 0 0 12px;
  margin-bottom: 12px;
  background: transparent;
  border: 0;
  border-bottom: 0.5px solid var(--ap-line, var(--el-border-color-lighter));
  border-radius: 0;
}

.risk-matrix__head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin-bottom: 8px;
}

.risk-matrix__title {
  font-size: 13px;
  color: var(--el-text-color-primary);
}

.risk-matrix__axis {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.risk-matrix__grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;

  &.is-two {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

/* e2e-full v5 P1-21：子卡不再各自描边（零嵌套卡片），只用语义底色块 + 选中态细线区分 */
.rm-cell {
  overflow: hidden;
  background: var(--ap-bg-subtle, var(--el-fill-color-light));
  border: 0;
  border-radius: 10px;
  box-shadow: inset 0 0 0 0.5px var(--ap-line-soft, var(--el-border-color-lighter));

  &.is-danger {
    background: var(--ap-ruby-bg, var(--el-color-danger-light-9));
    box-shadow: inset 0 0 0 0.5px var(--ap-ruby-bd, var(--el-border-color-lighter));
  }

  &.is-warning {
    background: var(--ap-amber-bg, var(--el-color-warning-light-9));
    box-shadow: inset 0 0 0 0.5px var(--ap-amber-bd, var(--el-border-color-lighter));
  }

  &.is-active {
    box-shadow: inset 0 0 0 1px var(--ap-cobalt, var(--el-color-primary));
  }
}

.rm-cell__hit {
  display: flex;
  flex-direction: column;
  gap: 2px;
  width: 100%;
  padding: 8px 10px;
  text-align: left;
  background: transparent;
  border: none;
  cursor: pointer;
}

.rm-cell__name {
  font-size: 12px;
  color: var(--el-text-color-regular);
}

.rm-cell__count {
  font-size: 20px;
  font-weight: 500;
  color: var(--el-text-color-primary);
  font-variant-numeric: tabular-nums;
}

.rm-cell__amount {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}

.risk-matrix__clear {
  margin-top: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);

  button {
    margin-left: 8px;
    padding: 0;
    color: var(--el-color-primary);
    background: none;
    border: none;
    cursor: pointer;
  }
}
</style>
