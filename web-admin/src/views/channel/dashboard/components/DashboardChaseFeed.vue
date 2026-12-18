<script lang="ts" setup>
/**
 * 九期 Phase 2 · 右栏「待催回款 / 逾期合同」快捷流（data-glass="card"）
 *
 * 结构：组标题 + 单层卡片 + 1px 细分割线（零嵌套白卡）。
 * 金额列与操作按钮严格同行右对齐 + tabular-nums，探针 misalignedMoney 恒为 0。
 * 行尾按钮只按真实能力出：有合同号且能催才出「催办」，否则按权限出「记催款」，都没有就不出按钮。
 */
import { ref } from 'vue'
import { useSpringPill } from '@/design/motion/useSpringPill'
import SplitAmount from '@/design/components/SplitAmount.vue'
import ChannelSvgIcon from '@/design/icons/ChannelSvgIcon.vue'
import { formatWan } from '../../components/useChannelFormat'

defineOptions({ name: 'DashboardChaseFeed' })

export interface ChaseFeedRow {
  key: string
  name: string
  sub: string
  amount: number | string | null
  /** 逾期 / 临期：决定图标与语义色 */
  tone?: 'bad' | 'warn'
  contractId?: number | null
  channelPartyId?: number | null
}

const props = withDefaults(
  defineProps<{
    /** 本周必催（有渠道欠款权限才给） */
    weekRows?: ChaseFeedRow[]
    weekTotal?: number
    weekMoreCount?: number
    /** 今天已过期还没办掉的件数（醒目提示在卡标题旁） */
    overdueToday?: number
    /** 逾期合同（本人可见范围） */
    overdueRows?: ChaseFeedRow[]
    overdueTotal?: number
    overdueCount?: number
    invoicedCount?: number
    invoicedUnreceived?: number
    /** 是否有渠道欠款权限（决定能不能切「本周必催 / 逾期合同」） */
    canPrivateDebt?: boolean
    /** 是否能按合同催办（决定「催办」按钮） */
    canChase?: boolean
    /** 是否能登记催款（决定「记催款」按钮） */
    canCollection?: boolean
    /** 是否能复制整份催款清单 */
    canCopyList?: boolean
    copying?: boolean
  }>(),
  {
    weekRows: () => [],
    weekTotal: 0,
    weekMoreCount: 0,
    overdueToday: 0,
    overdueRows: () => [],
    overdueTotal: 0,
    overdueCount: 0,
    invoicedCount: 0,
    invoicedUnreceived: 0,
    canPrivateDebt: false,
    canChase: false,
    canCollection: false,
    canCopyList: false,
    copying: false
  }
)

const emit = defineEmits<{
  (e: 'chase', row: ChaseFeedRow): void
  (e: 'collection', row: ChaseFeedRow): void
  (e: 'copy-list'): void
  (e: 'go-ledger'): void
  (e: 'go-never-touched'): void
}>()

const tab = ref<'week' | 'overdue'>('week')
const segBox = ref<HTMLElement | null>(null)
useSpringPill(segBox, tab)

const showTabs = () => props.canPrivateDebt
const rows = () => (showTabs() && tab.value === 'overdue' ? props.overdueRows : props.weekRows)
const total = () => (showTabs() && tab.value === 'overdue' ? props.overdueTotal : props.weekTotal)

const emptyText = () =>
  showTabs() && tab.value === 'overdue'
    ? '你这边没有逾期或开票未收的合同。'
    : props.canPrivateDebt
      ? '这周没有承诺到期或签了没收完的单子。'
      : '你这边没有逾期或开票未收。'

/** 行尾按钮口径：有合同号 + 能催 → 催办；否则有渠道 + 能登记 → 记催款 */
const actionOf = (row: ChaseFeedRow): 'chase' | 'collection' | '' => {
  if (row.contractId && props.canChase) return 'chase'
  if (row.channelPartyId && props.canCollection) return 'collection'
  return ''
}
</script>

<template>
  <aside v-if="weekRows.length || overdueRows.length" class="cd feed-card" data-glass="card">
    <div class="feed-head">
      <h2>
        待催回款
        <!-- e2e-full v5 P1-8：过期件数从顶部小灰字提到卡标题旁，一眼看到 -->
        <span v-if="overdueToday > 0" class="feed-late">今天有 {{ overdueToday }} 件过期</span>
      </h2>
      <span class="feed-total">
        <SplitAmount :value="total()" />
      </span>
    </div>

    <nav v-if="showTabs()" ref="segBox" class="liquid-seg is-full" aria-label="待催回款分类">
      <i class="pill"></i>
      <button type="button" :class="{ on: tab === 'week' }" @click="tab = 'week'">
        本周必催<em v-if="weekRows.length">{{ weekRows.length }}</em>
      </button>
      <button type="button" :class="{ on: tab === 'overdue' }" @click="tab = 'overdue'">
        逾期合同<em v-if="overdueCount">{{ overdueCount }}</em>
      </button>
    </nav>

    <div v-if="!rows().length" class="feed-empty">{{ emptyText() }}</div>

    <div v-else class="feed-list">
      <div v-for="row in rows()" :key="row.key" class="money-row">
        <span class="fd-ico" :class="row.tone === 'bad' ? 'bad' : ''">
          <ChannelSvgIcon :name="row.tone === 'bad' ? 'alert' : 'clock'" :size="14" />
        </span>
        <div class="money-row__main">
          <div class="money-row__name">{{ row.name }}</div>
          <div class="money-row__sub">{{ row.sub }}</div>
        </div>
        <div class="money-row__right">
          <b>{{ formatWan(row.amount) }}</b>
          <button
            v-if="actionOf(row) === 'chase'"
            type="button"
            class="go"
            @click="emit('chase', row)"
          >
            催办
          </button>
          <button
            v-else-if="actionOf(row) === 'collection'"
            type="button"
            class="go"
            @click="emit('collection', row)"
          >
            记催款
          </button>
        </div>
      </div>
    </div>

    <div v-if="showTabs() && tab === 'week' && weekMoreCount > 0" class="feed-note">
      另有 {{ weekMoreCount }} 笔未列出（已计入合计）
    </div>
    <div v-if="showTabs() && tab === 'overdue'" class="feed-note">
      <template v-if="overdueCount">共 {{ overdueCount }} 份合同逾期</template>
      <template v-if="overdueCount && invoicedCount">；</template>
      <template v-if="invoicedCount">
        开票未收 {{ formatWan(invoicedUnreceived) }}（{{ invoicedCount }} 份）
      </template>
    </div>

    <div class="feed-foot">
      <button
        v-if="showTabs() && tab === 'week' && weekRows.length && canCopyList"
        type="button"
        class="wide"
        :disabled="copying"
        @click="emit('copy-list')"
      >
        <ChannelSvgIcon name="copy" :size="14" />
        <span>{{ copying ? '正在生成…' : '合并复制微信催款清单' }}</span>
      </button>
      <button
        v-if="showTabs() && tab === 'overdue'"
        type="button"
        class="lk"
        @click="emit('go-ledger')"
      >
        去回款台账逐单催办 ›
      </button>
      <button
        v-if="showTabs() && tab === 'overdue'"
        type="button"
        class="lk"
        @click="emit('go-never-touched')"
      >
        只看从没催过的 ›
      </button>
    </div>
  </aside>
</template>

<style scoped>
.feed-card {
  display: flex;
  flex-direction: column;
  min-width: 0;
  padding: var(--pad-card, 20px 20px 14px);
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: var(--r, 16px);
}

html[data-ui-edition='liquid'] .feed-card {
  background: transparent;
  border: 0;
}

.feed-head {
  display: flex;
  gap: 8px;
  align-items: baseline;
  justify-content: space-between;
}

.feed-head h2 {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
  color: var(--tx, var(--el-text-color-primary));
}

/* e2e-full v5 P1-8：过期件数提到标题旁，醒目红字，不再藏成顶部小灰字 */
.feed-late {
  margin-left: 8px;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--bad, var(--el-color-danger));
  font-variant-numeric: tabular-nums;
}

.feed-total {
  font-size: 17px;
  font-variant-numeric: tabular-nums;
  color: var(--bad, var(--el-color-danger));
}

.liquid-seg {
  margin: 12px 0 6px;
}

.liquid-seg.is-full {
  display: grid;
  grid-auto-flow: column;
  grid-auto-columns: 1fr;
  width: 100%;
}

.liquid-seg em {
  font-style: normal;
  font-size: 11.5px;
  color: var(--tx3, var(--el-text-color-secondary));
}

.feed-empty {
  padding: 20px 0;
  font-size: 13px;
  color: var(--tx3, var(--el-text-color-secondary));
  text-align: center;
}

.feed-list {
  flex: 1;
  min-width: 0;
  /* e2e-full v5 P1-8：首屏至少放得下 5 行，不再只露 2 行 */
  min-height: 280px;
}

.money-row {
  display: grid;
  grid-template-columns: 28px minmax(0, 1fr) auto;
  gap: 7px;
  align-items: center;
  padding: 10px 0;
  border-bottom: 1px solid var(--line, var(--el-border-color-lighter));
}

.fd-ico {
  display: grid;
  flex: none;
  place-items: center;
  width: 28px;
  height: 28px;
  color: var(--warn, var(--el-color-warning));
  background: var(--warn-s, var(--el-color-warning-light-9));
  border-radius: 50%;
}

.fd-ico.bad {
  color: var(--bad, var(--el-color-danger));
  background: var(--bad-s, var(--el-color-danger-light-9));
}

.money-row__main {
  min-width: 0;
}

.money-row__name {
  overflow: hidden;
  font-size: 13px;
  font-weight: 500;
  color: var(--tx, var(--el-text-color-primary));
  text-overflow: ellipsis;
  white-space: nowrap;
}

.money-row__sub {
  margin: 0;
  overflow: hidden;
  font-size: 12px;
  color: var(--tx3, var(--el-text-color-secondary));
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* 金额与按钮同行基线对齐：都用 inline-flex + align-items:center，探针 misalignedMoney 恒为 0 */
.money-row__right {
  display: inline-flex;
  flex: 0 0 auto;
  gap: 10px;
  align-items: center;
  justify-content: flex-end;
  white-space: nowrap;
}

.money-row__right b {
  display: inline;
  font-size: 13.5px;
  font-weight: 600;
  line-height: 1;
  font-variant-numeric: tabular-nums;
  color: var(--tx, var(--el-text-color-primary));
}

.go {
  height: 24px;
  padding: 0 9px;
  font-family: inherit;
  font-size: 12px;
  font-weight: 500;
  color: var(--tx, var(--el-text-color-primary));
  cursor: pointer;
  background: var(--ink-ctl-s, var(--el-fill-color-light));
  border: 0;
  border-radius: 999px;
  transition:
    transform 0.14s,
    background 0.18s,
    color 0.18s;
}

.go:hover {
  color: var(--ink-ctl-tx, var(--el-color-white));
  background: var(--ink-ctl, var(--el-text-color-primary));
}

.go:active {
  transform: scale(0.94);
}

.feed-note {
  padding-top: 8px;
  font-size: 12px;
  color: var(--tx3, var(--el-text-color-secondary));
}

.feed-foot {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 14px;
  align-items: center;
  padding-top: 10px;
  margin-top: 8px;
  border-top: 1px solid var(--line, var(--el-border-color-lighter));
}

.wide {
  display: flex;
  gap: 8px;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 36px;
  font-family: inherit;
  font-size: 13px;
  font-weight: 500;
  color: var(--tx, var(--el-text-color-primary));
  cursor: pointer;
  background: var(--ink-ctl-s, var(--el-fill-color-light));
  border: 0;
  border-radius: 999px;
  transition:
    background 0.18s,
    color 0.18s,
    transform 0.14s;
}

.wide:hover {
  color: var(--ink-ctl-tx, var(--el-color-white));
  background: var(--ink-ctl, var(--el-text-color-primary));
}

.wide:disabled {
  cursor: default;
  opacity: 0.6;
}

.lk {
  padding: 0;
  font-family: inherit;
  font-size: 12.5px;
  color: var(--ac, var(--el-color-primary));
  cursor: pointer;
  background: transparent;
  border: 0;
}

.lk:hover {
  text-decoration: underline;
}
</style>
