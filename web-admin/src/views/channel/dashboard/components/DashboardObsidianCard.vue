<script lang="ts" setup>
/**
 * 九期 Phase 2 · 午夜曜石焦点主账卡（.cd-obsidian + data-glass="obsidian"）
 *
 * 只对有合同 / 私账权限的视角按真实口径渲染；没有权限就不渲染整块，绝不出死按钮。
 * 全部数字来自首页已按权限脱敏过的真实接口口径：
 *   - 综合回款率 = 已收 / 本方合同额；
 *   - 已开票未回款 / 待排·待补合同 / 逾期未收 三条进度条；
 *   - 超 30 天预警条：取待办里真实逾期的收款单，不编造条数。
 */
import { computed } from 'vue'
import SplitAmount from '@/design/components/SplitAmount.vue'
import ChannelSvgIcon from '@/design/icons/ChannelSvgIcon.vue'
import DashboardObsidianGauge from './DashboardObsidianGauge.vue'
import { formatWan } from '../../components/useChannelFormat'
import type { DashboardRisk, DashboardSummary } from '@/api/channel/dashboard'

defineOptions({ name: 'DashboardObsidianCard' })

const props = withDefaults(
  defineProps<{
    summary?: DashboardSummary
    risks?: DashboardRisk[]
    /** 是否有合同 / 私账口径（父级按能力并集算好传进来） */
    visible?: boolean
    /** 是否能催办（决定「复制催款单」按钮出不出） */
    canChase?: boolean
    /** 能否打开 AI 助手记回款（决定「去助手记回款」按钮出不出；助手入口权限码 channel:assistant:query） */
    canReceipt?: boolean
    /** 是否能看历史老账缺漏（决定「集中补录」出不出） */
    canStale?: boolean
    staleCount?: number
    channelCount?: number
    /** 复制催款单是否正在生成 */
    copying?: boolean
  }>(),
  {
    risks: () => [],
    visible: false,
    canChase: false,
    canReceipt: false,
    canStale: false,
    staleCount: 0,
    channelCount: 0,
    copying: false
  }
)

const emit = defineEmits<{
  (e: 'copy-chase'): void
  (e: 'record-receipt'): void
  (e: 'go-stale'): void
  (e: 'go-channels'): void
  (e: 'go-overdue'): void
}>()

const DAY = 24 * 3600 * 1000
const overdueDays = (due?: number | string | null) => {
  if (!due) return 0
  return Math.floor((Date.now() - new Date(due).getTime()) / DAY)
}

const pct = (part?: number | string | null, whole?: number | string | null) => {
  const p = Number(part ?? 0)
  const w = Number(whole ?? 0)
  if (!w || !Number.isFinite(p) || !Number.isFinite(w)) return 0
  return Math.max(0, Math.min(100, Math.round((p / w) * 100)))
}

const ownContract = computed(() => Number(props.summary?.ownContractAmount ?? 0))
const received = computed(() => Number(props.summary?.receivedAmount ?? 0))
const unpaid = computed(() => Number(props.summary?.unpaidAmount ?? 0))
const invoicedUnreceived = computed(() => Number(props.summary?.invoicedUnreceivedAmount ?? 0))
const unplanned = computed(() => Number(props.summary?.unplannedAmount ?? 0))
const overdue = computed(() => Number(props.summary?.overdueAmount ?? 0))

/** 综合回款率：分母为 0 时给 0，绝不出现 NaN 画一条满轨 */
const receiptRate = computed(() => pct(received.value, ownContract.value))

const unpaidCount = computed(() => Number(props.summary?.signedNotReceivedCount ?? 0))

/** 三条进度条：分母都用「还没收回的钱」，一眼看出构成 */
const bars = computed(() => [
  {
    key: 'invoiced',
    label: '已开票未回款',
    amount: invoicedUnreceived.value,
    pct: pct(invoicedUnreceived.value, unpaid.value),
    tone: ''
  },
  {
    key: 'unplanned',
    label: '待排 / 待补合同',
    amount: unplanned.value,
    pct: pct(unplanned.value, unpaid.value),
    tone: 'ok'
  },
  {
    key: 'overdue',
    label: '逾期未收（按约定日）',
    amount: overdue.value,
    pct: pct(overdue.value, unpaid.value),
    tone: 'bad'
  }
])

/** 超 30 天预警：只数待办里真实逾期超过 30 天的收款单 */
const over30 = computed(() => {
  const rows = props.risks.filter((row) => {
    if (!row.dueTime) return false
    if (row.kind !== 'overdue_receivable' && row.kind !== 'invoiced_not_received') return false
    return overdueDays(row.dueTime) > 30
  })
  const maxDays = rows.reduce((max, row) => Math.max(max, overdueDays(row.dueTime)), 0)
  return { count: rows.length, maxDays }
})

const showAlert = computed(() => over30.value.count > 0)
const showActions = computed(() => props.canChase || props.canReceipt || props.canStale)
</script>

<template>
  <article v-if="visible" class="cd cd-obsidian obs-card" data-glass="obsidian">
    <div class="obs-top">
      <span class="obs-title-wrap"><i class="obs-dot"></i>钱收得怎么样</span>
      <button
        v-if="channelCount > 0"
        type="button"
        class="obs-ch-link"
        @click="emit('go-channels')"
      >
        {{ channelCount }} 家渠道
        <ChannelSvgIcon name="chevR" :size="13" />
      </button>
    </div>

    <div class="obs-mid">
      <DashboardObsidianGauge :receipt-rate="receiptRate" />

      <div class="obs-core">
        <div>
          <div class="obs-core-lbl">
            还没收回的钱<template v-if="unpaidCount > 0"> · {{ unpaidCount }} 笔未结清</template>
          </div>
          <div class="obs-core-amt">
            <SplitAmount :value="summary?.unpaidAmount ?? null" prefix="¥" />
          </div>
        </div>
        <div class="obs-bars">
          <div v-for="bar in bars" :key="bar.key" class="obs-bar-row">
            <div class="obs-bar-head">
              <span>{{ bar.label }}</span>
              <b>{{ formatWan(bar.amount) }}</b>
            </div>
            <div class="obs-trk"><i :class="bar.tone" :style="{ width: `${bar.pct}%` }"></i></div>
          </div>
        </div>
      </div>
    </div>

    <button v-if="showAlert" type="button" class="obs-alert" @click="emit('go-overdue')">
      <span class="obs-alert__text">
        <ChannelSvgIcon name="alert" :size="15" />
        <span>
          <!-- 这里数的是「开票/催收待办挂了 30 天以上」，不是约定日逾期；上面「逾期未收 0 元」只算约定日，
               两句并排时要说清口径，否则读成自相矛盾（e2e-full v4 P1-3） -->
          {{ over30.count }} 笔开票或催收挂了 30 天还没收<template v-if="over30.maxDays > 0"
            >，最久 {{ over30.maxDays }} 天</template
          >
        </span>
      </span>
      <span class="obs-alert__go">去催收 ›</span>
    </button>

    <div v-if="showActions" class="obs-acts">
      <button
        v-if="canChase"
        type="button"
        class="obs-btn-ghost"
        :disabled="copying"
        @click="emit('copy-chase')"
      >
        <ChannelSvgIcon name="copy" :size="14" />
        <span>{{ copying ? '正在生成…' : '复制微信催款单' }}</span>
      </button>
      <button v-if="canReceipt" type="button" class="obs-btn-solid" @click="emit('record-receipt')">
        <ChannelSvgIcon name="plus" :size="14" />
        <span>去助手记回款</span>
      </button>
      <button
        v-if="canStale && staleCount > 0"
        type="button"
        class="obs-btn-ghost"
        @click="emit('go-stale')"
      >
        <ChannelSvgIcon name="archive" :size="14" />
        <span>集中补录 {{ staleCount }} 条</span>
      </button>
    </div>
  </article>
</template>

<style scoped>
.obs-card {
  display: flex;
  flex-direction: column;
  min-width: 0;
  padding: var(--pad-card, 20px 22px);
  color: var(--el-text-color-primary);
  background: var(--el-bg-color-overlay, #fff);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: var(--r, 16px);
}

/* 经典老版：清爽白底深字卡片，绝不把 LiquidGlass 的深色曜石卡渗进来 */
html[data-ui-edition='classic'] .obs-card {
  --obs-tx: var(--el-text-color-primary);
  --obs-tx2: var(--el-text-color-secondary);
  --obs-tx3: var(--el-text-color-placeholder);
  --obs-ac: var(--el-color-primary);
  --obs-tick-off: var(--el-border-color);
}

html[data-ui-edition='classic'] .obs-card .obs-title-wrap,
html[data-ui-edition='classic'] .obs-card .obs-bar-head b {
  color: var(--el-text-color-primary);
}

html[data-ui-edition='classic'] .obs-card .obs-core-lbl,
html[data-ui-edition='classic'] .obs-card .obs-bar-head,
html[data-ui-edition='classic'] .obs-card .obs-ch-link {
  color: var(--el-text-color-regular);
}

html[data-ui-edition='classic'] .obs-card .obs-trk {
  background: var(--el-fill-color-light);
}

html[data-ui-edition='classic'] .obs-card .obs-trk i {
  background: var(--el-color-primary);
}

html[data-ui-edition='classic'] .obs-card .obs-trk i.ok {
  background: var(--el-color-success);
}

html[data-ui-edition='classic'] .obs-card .obs-trk i.bad {
  background: var(--el-color-danger);
}

html[data-ui-edition='classic'] .obs-card .obs-alert {
  color: var(--el-color-danger);
  background: var(--el-color-danger-light-9);
  border-color: var(--el-color-danger-light-7);
}

html[data-ui-edition='classic'] .obs-card .obs-alert__go {
  color: var(--el-color-danger);
}

html[data-ui-edition='classic'] .obs-card .obs-btn-ghost {
  color: var(--el-text-color-primary);
  background: var(--el-fill-color-light);
  border-color: var(--el-border-color);
}

html[data-ui-edition='classic'] .obs-card .obs-btn-ghost:hover {
  background: var(--el-fill-color);
}

html[data-ui-edition='classic'] .obs-card .obs-btn-solid {
  color: var(--el-color-white);
  background: var(--el-color-primary);
}

html[data-ui-edition='classic'] .obs-card .obs-ch-link {
  background: var(--el-fill-color-light);
  border-color: var(--el-border-color-lighter);
}

/* LiquidGlass：非 lg-webgl-ready（CSS 降级 / 无头 Chrome 无 GPU）保持深邃曜石实底，
   防白底白字；高对比亮字不受 WebGL 状态影响 */
html[data-ui-edition='liquid'] .obs-card {
  color: var(--obs-tx, #f4f8ff);
  background: rgba(14, 22, 38, 0.94);
  border: 1px solid rgba(180, 205, 240, 0.14);
  box-shadow:
    inset 0 1px 0 rgba(255, 255, 255, 0.12),
    0 16px 36px -14px rgba(10, 18, 34, 0.45);
}

html[data-ui-edition='liquid'][data-theme='dark'] .obs-card,
html[data-ui-edition='liquid'].dark .obs-card {
  background: rgba(9, 15, 28, 0.96);
}

/* WebGL 2.0 就绪：清掉 CSS 曜石实底与描边，透出 GLASS_FS（uVariant=2.0）
   原生渲染的深邃曜石折射、边缘高光与鼠标跟随光斑 */
html[data-ui-edition='liquid'].lg-webgl-ready .obs-card {
  background: transparent;
  border-color: transparent;
  box-shadow: none;
}

.obs-top {
  display: flex;
  gap: 10px;
  align-items: center;
  justify-content: space-between;
}

.obs-title-wrap {
  display: flex;
  gap: 8px;
  align-items: center;
  font-size: 14.5px;
  font-weight: 600;
  color: var(--obs-tx, #f4f8ff);
}

.obs-dot {
  width: 7px;
  height: 7px;
  background: var(--obs-ac, #58b8ff);
  border-radius: 50%;
}

.obs-ch-link {
  display: inline-flex;
  gap: 4px;
  align-items: center;
  padding: 3px 8px;
  font-family: inherit;
  font-size: 12px;
  color: var(--obs-tx2, #b4c8e2);
  cursor: pointer;
  background: rgb(255 255 255 / 6%);
  border: 1px solid var(--obs-line, rgba(160, 205, 255, 0.14));
  border-radius: 999px;
  transition:
    background 0.16s,
    color 0.16s;
}

.obs-ch-link:hover {
  color: #fff;
  background: rgb(255 255 255 / 12%);
}

.obs-mid {
  display: grid;
  grid-template-columns: 142px minmax(0, 1fr);
  gap: 18px;
  align-items: center;
  margin: 16px 0;
}

.obs-core {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-width: 0;
}

.obs-core-lbl {
  font-size: 12px;
  color: var(--obs-tx2, #b4c8e2);
}

.obs-core-amt {
  margin-top: 2px;
  font-size: 30px;
  line-height: 1.05;
  font-variant-numeric: tabular-nums;
}

.obs-bars {
  display: flex;
  flex-direction: column;
  gap: 9px;
  width: 100%;
}

.obs-bar-row {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.obs-bar-head {
  display: flex;
  gap: 8px;
  align-items: center;
  justify-content: space-between;
  font-size: 12px;
  color: var(--obs-tx2, #b4c8e2);
}

.obs-bar-head b {
  font-weight: 550;
  font-variant-numeric: tabular-nums;
  color: var(--obs-tx, #f4f8ff);
}

.obs-trk {
  height: 4px;
  overflow: hidden;
  background: var(--obs-trk, rgba(160, 205, 255, 0.14));
  border-radius: 999px;
}

.obs-trk i {
  display: block;
  height: 100%;
  background: var(--obs-ac, #58b8ff);
  border-radius: 999px;
  transition: width 0.4s cubic-bezier(0.2, 0.8, 0.2, 1);
}

.obs-trk i.ok {
  background: var(--obs-ok, #6ee0ac);
}

.obs-trk i.bad {
  background: var(--obs-bad, #ff8aa0);
}

.obs-alert {
  display: flex;
  gap: 10px;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  padding: 9px 12px;
  font-family: inherit;
  font-size: 12.5px;
  color: #ffd5dd;
  text-align: left;
  cursor: pointer;
  background: rgb(255 110 138 / 10%);
  border: 1px solid rgb(255 128 150 / 24%);
  border-radius: 10px;
  transition:
    background 0.16s,
    border-color 0.16s;
}

.obs-alert:hover {
  background: rgb(255 110 138 / 16%);
  border-color: rgb(255 140 162 / 38%);
}

.obs-alert__text {
  display: flex;
  gap: 8px;
  align-items: center;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.obs-alert__go {
  flex: none;
  font-weight: 500;
  color: #ffb4c2;
}

.obs-acts {
  display: flex;
  gap: 10px;
  padding-top: 14px;
  margin-top: 14px;
}

.obs-btn-ghost {
  display: inline-flex;
  flex: 1;
  gap: 6px;
  align-items: center;
  justify-content: center;
  height: 36px;
  padding: 0 14px;
  font-family: inherit;
  font-size: 13px;
  font-weight: 500;
  color: #eef5ff;
  white-space: nowrap;
  cursor: pointer;
  background: rgb(255 255 255 / 6%);
  border: 1px solid rgb(180 215 255 / 24%);
  border-radius: 999px;
  transition:
    background 0.16s,
    transform 0.12s;
}

.obs-btn-ghost:hover {
  background: rgb(255 255 255 / 12%);
}

.obs-btn-ghost:active {
  transform: scale(0.97);
}

.obs-btn-ghost:disabled {
  cursor: default;
  opacity: 0.6;
}

.obs-btn-solid {
  display: inline-flex;
  flex: 1;
  gap: 6px;
  align-items: center;
  justify-content: center;
  height: 36px;
  padding: 0 14px;
  font-family: inherit;
  font-size: 13px;
  font-weight: 600;
  color: #0d1b30;
  white-space: nowrap;
  cursor: pointer;
  background: #f4f8ff;
  border: 0;
  border-radius: 999px;
  transition:
    filter 0.16s,
    transform 0.12s;
}

.obs-btn-solid:hover {
  filter: brightness(0.96);
}

.obs-btn-solid:active {
  transform: scale(0.97);
}

@media (width <= 560px) {
  .obs-mid {
    grid-template-columns: minmax(0, 1fr);
  }

  .obs-acts {
    flex-direction: column;
  }
}

/* 大屏（≥1920px）：曜石卡纵向自然排布，不做 flex 拉伸填满，
   避免「底部 3 按钮被推到最底、中间留一条大空洞」 */
@media (width >= 1920px) {
  .obs-mid {
    align-items: center;
    margin: 18px 0;
  }

  .obs-acts {
    margin-top: 16px;
  }
}
</style>
