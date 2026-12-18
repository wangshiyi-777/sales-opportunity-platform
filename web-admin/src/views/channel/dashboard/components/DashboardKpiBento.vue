<script lang="ts" setup>
import { computed, useId } from 'vue'
import SplitAmount from '@/design/components/SplitAmount.vue'
import ChannelSvgIcon from '@/design/icons/ChannelSvgIcon.vue'
import type { ChannelSvgIconName } from '@/design/icons/channelSvgIcon'
import { useChannelPerm } from '../../components/useChannelPerm'
import type { ChannelLens } from '../../components/useChannelPerm'
import { formatWan } from '../../components/useChannelFormat'
import type { DashboardRisk, DashboardSummary } from '@/api/channel/dashboard'
import type { DebtSummary } from '@/api/channel/debt'
import type { ChannelWeeklyReport } from '@/api/channel/kpi'

defineOptions({ name: 'DashboardKpiBento' })

export interface KpiRoute {
  name?: string
  path?: string
  query?: Record<string, string>
}

interface KpiCard {
  key: string
  icon: ChannelSvgIconName
  tone: 'ac' | 'warn' | 'bad' | 'ok'
  title: string
  tag?: string
  money?: number | string | null
  count?: number
  unit?: string
  meta: string
  exact?: string
  route?: KpiRoute
  points?: number[]
}

const props = withDefaults(
  defineProps<{
    summary?: DashboardSummary
    debt?: DebtSummary
    weekly?: ChannelWeeklyReport
    risks?: DashboardRisk[]
    lens?: ChannelLens
    myDeliveryCount?: number
    todayFollowCount?: number
    todayDueCount?: number
    unsignedStuckDays?: number
    series?: { unreceived?: number[]; outstanding?: number[] }
  }>(),
  {
    risks: () => [],
    lens: 'all',
    myDeliveryCount: 0,
    todayFollowCount: 0,
    todayDueCount: 0,
    unsignedStuckDays: 0,
    series: () => ({})
  }
)

const emit = defineEmits<{ (e: 'go', route: KpiRoute): void }>()

const {
  canSecret,
  capPresales,
  capContractView,
  capFinanceOps,
  capDeliveryManage,
  capDeliveryExec,
  capDevCode
} = useChannelPerm()

const inLens = (key: ChannelLens) => props.lens === 'all' || props.lens === key

const DAY = 24 * 3600 * 1000
const overdueDays = (due?: number | string | null) => {
  if (!due) return 0
  return Math.floor((Date.now() - new Date(due).getTime()) / DAY)
}

const cards = computed<KpiCard[]>(() => {
  const data = props.summary
  const list: KpiCard[] = []

  // 总控账号在「全部」下给全貌四卡；切到具体视角时按该视角出卡，
  // 否则老板账号切视角永远看到同样四张卡（用户反馈「点了没反应」）。
  if (canSecret.value && inLens('all')) {
    if (data?.wonNotSignedCount != null) {
      list.push({
        key: 'unsigned',
        icon: 'doc',
        tone: 'warn',
        title: '电信签了、还没跟我们签',
        count: Number(data.wonNotSignedCount),
        unit: '个',
        tag: Number(data.wonNotSignedCount) > 0 ? '待补签' : undefined,
        meta: [
          `约定价合计 ${formatWan(data.wonNotSignedAmount)}`,
          props.unsignedStuckDays > 0 ? `最久的已 ${props.unsignedStuckDays} 天` : ''
        ]
          .filter(Boolean)
          .join(' · '),
        route: { name: 'ChannelProjectBoard' }
      })
    }

    list.push({
      key: 'uncollected',
      icon: 'coin',
      tone: 'ac',
      title: '签了还没收完',
      money: data?.unpaidAmount,
      tag: Number(data?.invoicedUnreceivedAmount) > 0 ? '待回款' : undefined,
      exact: `本方合同 ${formatWan(data?.ownContractAmount)}，已收 ${formatWan(
        data?.receivedAmount
      )}，未收 ${formatWan(data?.unpaidAmount)}`,
      meta: `合同 ${formatWan(data?.ownContractAmount)} · 已收 ${formatWan(
        data?.receivedAmount
      )} · 开票未收 ${formatWan(data?.invoicedUnreceivedAmount)}`,
      route: { name: 'ChannelProjectBoard' },
      points: props.series.unreceived
    })

    if (props.debt) {
      const delta = Number(props.weekly?.outstandingDelta ?? 0)
      list.push({
        key: 'debt',
        icon: 'alert',
        tone: 'bad',
        title: '电信还欠我们',
        money: props.debt.outstandingAmount,
        tag: Number(props.debt.outstandingAmount) > 0 ? '欠得多' : undefined,
        exact: formatWan(props.debt.outstandingAmount),
        meta: [
          delta !== 0 ? `本周${delta > 0 ? '多了' : '少了'} ${formatWan(Math.abs(delta))}` : '',
          Number(props.debt.costGapAmount) !== 0
            ? `开发成本差额 ${formatWan(props.debt.costGapAmount)}`
            : '',
          `${props.debt.projectCount ?? 0} 个项目`
        ]
          .filter(Boolean)
          .join(' · '),
        route: { name: 'ChannelLedger' },
        points: props.series.outstanding
      })
    }

    const deliveryDue = props.risks.filter(
      (row) => row.kind === 'milestone' || row.kind === 'delivery_item' || row.kind === 'acceptance'
    )
    const pendingGate = props.risks.filter(
      (row) => row.kind === 'scope' || row.kind === 'scope_gate'
    )
    const dueSoon = deliveryDue.filter((row) => {
      if (!row.dueTime) return false
      const d = overdueDays(row.dueTime)
      return d > 0 || d >= -3
    })
    list.push({
      key: 'delivery',
      icon: 'cal',
      tone: 'ok',
      title: '交付临期 / 待拍板',
      count: dueSoon.length,
      unit: '件',
      tag: pendingGate.length > 0 ? '本周' : undefined,
      exact: `交付临期 ${dueSoon.length} 件（含超期），超范围待拍板 ${pendingGate.length} 件`,
      meta: [
        `超范围待拍板 ${pendingGate.length} 件`,
        dueSoon.length > 0 ? '点进去按截止日排' : '眼下没有临期件'
      ].join(' · '),
      route: { name: 'ChannelProjectBoard' }
    })

    return list.slice(0, 4)
  }

  if (inLens('sales') && (capPresales.value || canSecret.value)) {
    list.push({
      key: 'active',
      icon: 'proj',
      tone: 'ac',
      title: '负责的活跃商机',
      count: Number(data?.activeOpportunityCount ?? 0),
      unit: '个',
      meta: '还没赢单也没丢单的在跟项目'
    })
    list.push({
      key: 'follow',
      icon: 'clock',
      tone: 'warn',
      title: '今天该跟进',
      count: props.todayFollowCount,
      unit: '件',
      meta: '计划跟进与停滞商机'
    })
    if (canSecret.value) {
      if (data?.wonNotSignedCount != null) {
        list.push({
          key: 'unsigned',
          icon: 'doc',
          tone: 'warn',
          title: '电信签了、还没跟我们签',
          count: Number(data.wonNotSignedCount),
          unit: '个',
          tag: Number(data.wonNotSignedCount) > 0 ? '待补签' : undefined,
          meta: [
            `约定价合计 ${formatWan(data.wonNotSignedAmount)}`,
            props.unsignedStuckDays > 0 ? `最久的已 ${props.unsignedStuckDays} 天` : ''
          ]
            .filter(Boolean)
            .join(' · '),
          route: { name: 'ChannelProjectBoard' }
        })
      }
      list.push({
        key: 'stagnant',
        icon: 'clock',
        tone: 'warn',
        title: '商机停滞',
        count: props.risks.filter((row) => row.kind === 'stagnant_opportunity').length,
        unit: '件',
        meta: '很久没人动过的在跟商机'
      })
    }
  }

  if (inLens('finance') && capContractView.value) {
    list.push({
      key: 'mine-unpaid',
      icon: 'coin',
      tone: 'ac',
      title: '我的待回款',
      money: data?.unpaidAmount,
      meta:
        Number(data?.unplannedAmount) > 0
          ? `含未排期 ${formatWan(data?.unplannedAmount)}（还没排进应收计划）`
          : '已签本方合同里还没收到的钱',
      points: props.series.unreceived
    })
  }

  if (inLens('finance') && capFinanceOps.value) {
    list.push({
      key: 'invoiced-unreceived',
      icon: 'fin',
      tone: 'warn',
      title: '已开票未回款',
      money: data?.invoicedUnreceivedAmount,
      meta: '票已经开了，钱还没到'
    })
    list.push({
      key: 'unplanned',
      icon: 'doc',
      tone: 'warn',
      title: '待排正式应收',
      money: data?.unplannedAmount,
      meta: '签了合同但还没排进应收计划'
    })
  }

  if (inLens('delivery') && capDeliveryManage.value) {
    list.push({
      key: 'delivering',
      icon: 'proj',
      tone: 'ok',
      title: '交付中的项目',
      count: Number(data?.deliveringProjectCount ?? 0),
      unit: '个',
      meta: '已立项、还没结项的项目'
    })
  }

  if (inLens('delivery') && (capDeliveryExec.value || capDevCode.value)) {
    list.push({
      key: 'my-work',
      icon: 'layers',
      tone: 'ok',
      title: '待我处理的事项',
      count: props.myDeliveryCount,
      unit: '件',
      meta: '指派给我、还没关掉的交付事项'
    })
  }

  // 本视角一张卡都没有时，只给一张如实的「今天到期」，不复制四张同款占位
  if (!list.length) {
    list.push({
      key: 'due-today',
      icon: 'cal',
      tone: 'ac',
      title: '今天到期',
      count: props.todayDueCount,
      unit: '件',
      meta: '今天到期还没办掉的待办'
    })
  }

  return list.slice(0, 4)
})

const SPARK_W = 68
const SPARK_H = 26
const SPARK_PAD = 4
const uid = useId()

const toneColor = (tone: KpiCard['tone']) =>
  tone === 'bad'
    ? 'var(--bad, var(--el-color-danger))'
    : tone === 'warn'
      ? 'var(--warn, var(--el-color-warning))'
      : tone === 'ok'
        ? 'var(--ok, var(--el-color-success))'
        : 'var(--ac, var(--el-color-primary))'

const spark = (points: number[]) => {
  const min = Math.min(...points)
  const max = Math.max(...points)
  const span = Math.max(0.01, max - min)
  const pts = points.map((v, i) => {
    const x = (i / Math.max(1, points.length - 1)) * (SPARK_W - 6) + 2
    const y = SPARK_H - SPARK_PAD - ((v - min) / span) * (SPARK_H - SPARK_PAD * 2)
    return [x, y] as const
  })
  const line = pts
    .map((p, i) => `${i === 0 ? 'M' : 'L'}${p[0].toFixed(1)},${p[1].toFixed(1)}`)
    .join(' ')
  const last = pts[pts.length - 1]
  const area = `${line} L${last[0].toFixed(1)},${SPARK_H} L${pts[0][0].toFixed(1)},${SPARK_H} Z`
  return { line, area, last }
}

const hasSpark = (item: KpiCard) => !!item.points && item.points.length > 1
const sparkOf = (item: KpiCard) => spark(item.points as number[])
const sparkId = (item: KpiCard) => `sp-${uid}-${item.key}`
</script>

<template>
  <section v-if="cards.length" class="kpi-bento" :class="{ 'is-3': cards.length === 3 }">
    <article
      v-for="item in cards"
      :key="item.key"
      class="cd kb-card"
      data-glass="kpi"
      :class="[`is-${item.tone}`, { 'is-link': !!item.route }]"
      :title="item.exact"
      @click="item.route && emit('go', item.route)"
    >
      <div class="kb-top">
        <span class="kb-ico" :class="item.tone">
          <ChannelSvgIcon :name="item.icon" :size="15" />
        </span>
        <span class="kb-t">{{ item.title }}</span>
        <span v-if="item.tag" class="kb-tag" :class="item.tone">{{ item.tag }}</span>
      </div>

      <div class="kb-mid">
        <div class="kb-val">
          <SplitAmount v-if="item.money !== undefined" :value="item.money" prefix="¥" />
          <template v-else>
            {{ item.count ?? 0 }}<span v-if="item.unit" class="kb-unit">{{ item.unit }}</span>
          </template>
        </div>
        <svg
          v-if="hasSpark(item)"
          class="spark-svg viz-svg"
          :viewBox="`0 0 ${SPARK_W} ${SPARK_H}`"
          aria-hidden="true"
        >
          <defs>
            <linearGradient :id="sparkId(item)" x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" :style="{ stopColor: toneColor(item.tone), stopOpacity: 0.24 }" />
              <stop offset="100%" :style="{ stopColor: toneColor(item.tone), stopOpacity: 0 }" />
            </linearGradient>
          </defs>
          <path :d="sparkOf(item).area" :fill="`url(#${sparkId(item)})`" stroke="none" />
          <path
            :d="sparkOf(item).line"
            fill="none"
            :stroke="toneColor(item.tone)"
            stroke-width="1.8"
            stroke-linecap="round"
            stroke-linejoin="round"
          />
          <circle
            :cx="sparkOf(item).last[0].toFixed(1)"
            :cy="sparkOf(item).last[1].toFixed(1)"
            r="2.5"
            :fill="toneColor(item.tone)"
            stroke="none"
          />
        </svg>
      </div>

      <!-- R1-10：副标题单行省略时，用 title 露出全文，悬停即见完整口径 -->
      <div class="kb-meta" :title="item.meta">{{ item.meta }}</div>
    </article>
  </section>
</template>

<style scoped>
.kpi-bento {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
}

.kpi-bento.is-3 {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.kb-card {
  display: flex;
  flex-direction: column;
  gap: 11px;
  min-width: 0;
  padding: 18px 16px 16px;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: var(--r, 16px);
  transition:
    transform 0.18s cubic-bezier(0.2, 0.8, 0.2, 1),
    background 0.18s;
}

.kb-card.is-link {
  cursor: pointer;
}

.kb-card.is-link:hover {
  background: var(--el-fill-color-blank);
  transform: translateY(-1px);
}

.kb-top {
  display: flex;
  gap: 7px;
  align-items: center;
  min-width: 0;
}

.kb-ico {
  display: grid;
  flex: none;
  place-items: center;
  width: 26px;
  height: 26px;
  color: var(--el-text-color-primary);
  background: var(--el-fill-color-light);
  border-radius: 8px;
}

.kb-ico.warn {
  color: var(--warn, var(--el-color-warning));
  background: var(--warn-s, var(--el-color-warning-light-9));
}

.kb-ico.bad {
  color: var(--bad, var(--el-color-danger));
  background: var(--bad-s, var(--el-color-danger-light-9));
}

.kb-ico.ok {
  color: var(--ok, var(--el-color-success));
  background: var(--ok-s, var(--el-color-success-light-9));
}

.kb-t {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  font-size: 12.5px;
  font-weight: 500;
  color: var(--tx2, var(--el-text-color-regular));
  text-overflow: ellipsis;
  white-space: nowrap;
}

.kb-tag {
  flex: none;
  padding: 1px 6px;
  font-size: 11px;
  color: var(--tx3, var(--el-text-color-secondary));
  background: var(--trk, var(--el-fill-color-light));
  border-radius: 999px;
}

.kb-tag.warn {
  color: var(--warn, var(--el-color-warning));
  background: var(--warn-s, var(--el-color-warning-light-9));
}

.kb-tag.bad {
  color: var(--bad, var(--el-color-danger));
  background: var(--bad-s, var(--el-color-danger-light-9));
}

.kb-mid {
  display: flex;
  gap: 10px;
  align-items: flex-end;
  justify-content: space-between;
}

.kb-val {
  min-width: 0;
  font-size: calc(var(--fs, 15px) * 2.08);
  line-height: 1.04;
  font-variant-numeric: tabular-nums;
}

.kb-unit {
  margin-left: 3px;
  font-size: 13px;
  font-weight: 400;
  color: var(--tx3, var(--el-text-color-secondary));
}

.spark-svg {
  flex: none;
  width: 68px;
  height: 26px;
  overflow: visible;
}

.kb-meta {
  /* 副文允许两行：单行省略号把「开票未收 44.06 万」切成「开票未收...」，关键数字看不到 */
  display: -webkit-box;
  overflow: hidden;
  font-size: 12px;
  line-height: 1.5;
  color: var(--tx3, var(--el-text-color-secondary));
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

html[data-ui-edition='liquid'] .kb-card {
  background: transparent;
  border: 0;
}

@media (width <= 1200px) {
  .kpi-bento {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (width <= 560px) {
  .kpi-bento,
  .kpi-bento.is-3 {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
