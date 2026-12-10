<script lang="ts">
export interface AppleInvoiceRow {
  id?: number | null
  opportunityId?: number | null
  contractId?: number | null
  receivablePlanId?: number | null
  invoiceNo?: string | null
  invoiceType?: string | null
  amount?: number | string | null
  openDate?: string | null
  status?: string | null
  [key: string]: any
}
</script>

<script lang="ts" setup>
/**
 * 八期 B-01/B-05：财务「开票台账」新版表格（卡片行，零固定列叠字、零横向滚动）。
 *
 * 为什么换掉 el-table 固定列：
 *   操作列 `fixed="right"` 是 sticky 单元格，滚动到 1020px 时会压在「打开日期」等
 *   相邻金额单元格上面，文字叠在一起无法辨认——这是老站最显眼的硬伤。
 *   这里改成「一行一张紧凑卡片」：左主信息 + 右金额 + 底部凭证与操作栏，
 *   任何屏幕宽度都不会互相遮挡；经典老版仍用原 el-table，一行不改。
 */
import { computed } from 'vue'
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'
import ChEmpty from '../components/ChEmpty.vue'
import { amountFormatter } from '../components/useChannelFormat'
import { useChannelNames } from '../components/useChannelNames'
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'

defineOptions({ name: 'AppleInvoiceTable' })

const props = withDefaults(
  defineProps<{
    rows: AppleInvoiceRow[]
    loading?: boolean
  }>(),
  { loading: false }
)

const { opportunityName, contractName, receivablePlanName } = useChannelNames()

/** 卡片副行说人话：把「（Excel 导入）」「（原表无分期）」这类系统来源标记摘掉，只留业务名 */
const humanize = (text?: string | null) =>
  String(text || '')
    .replace(/[（(][^（()）]*(Excel|excel|导入|原表无分期)[^（()）]*[)）]/g, '')
    .trim()

const statusTone = (status?: string | null) => {
  if (status === 'issued') return 'emerald'
  if (status === 'void') return 'ruby'
  return 'neutral'
}

const statusLabel = (status?: string | null) => {
  const hit = getStrDictOptions(DICT_TYPE.CHANNEL_INVOICE_STATUS).find((o) => o.value === status)
  return hit?.label || status || '—'
}

const typeLabel = (row: AppleInvoiceRow) => {
  const hit = (row.invoiceType || '') as string
  if (!hit) return ''
  return { special: '增值税专用发票', normal: '增值税普通发票', special_old: '增值税专用发票' }[hit] || hit
}

const typeTone = (row: AppleInvoiceRow) =>
  String(row.invoiceType || '') === 'special' ? 'emerald' : 'cobalt'

const money = (value?: number | string | null) =>
  value == null ? '—' : amountFormatter(null, null, value)

const count = computed(() => props.rows?.length ?? 0)

const emit = defineEmits<{
  (e: 'edit', row: AppleInvoiceRow): void
  (e: 'issue', row: AppleInvoiceRow): void
  (e: 'red-offset', row: AppleInvoiceRow): void
  (e: 'void', row: AppleInvoiceRow): void
}>()
</script>

<template>
  <div v-if="count" v-loading="loading" class="inv-rows">
    <article v-for="(row, idx) in rows" :key="row.id ?? row.invoiceNo ?? idx" class="inv-row">
      <header class="inv-row__head">
        <div class="inv-row__facts">
          <div class="inv-row__name">{{ opportunityName(row.opportunityId) || '未关联商机' }}</div>
          <div class="inv-row__meta">
            <span>{{ humanize(contractName(row.contractId)) || '本方合同待补' }}</span>
            <i class="inv-row__dot"></i>
            <span>{{ humanize(receivablePlanName(row.receivablePlanId)) || '全款' }}</span>
          </div>
        </div>
        <div class="inv-row__amount">
          <div class="inv-row__num">{{ money(row.amount) }}</div>
          <ChBadge :tone="statusTone(row.status)" icon="dot" :pulse="false">
            {{ statusLabel(row.status) }}
          </ChBadge>
        </div>
      </header>

      <div class="inv-row__voucher">
        <span class="inv-row__kv">
          <ChIcon name="receipt" :size="12.5" />
          <em>发票号</em>
          <b>{{ row.invoiceNo || '原表未记录' }}</b>
        </span>
        <span class="inv-row__kv">
          <ChIcon name="calendar" :size="12.5" />
          <em>开票日</em>
          <b>{{ row.openDate || '—' }}</b>
        </span>
        <ChBadge v-if="typeLabel(row)" :tone="typeTone(row)" :pulse="false">
          {{ typeLabel(row) }}
        </ChBadge>
      </div>

      <footer class="inv-row__actions">
        <button type="button" class="inv-row__act" @click="emit('edit', row)">
          <ChIcon name="edit" :size="12.5" />编辑
        </button>
        <button
          v-if="row.status === 'draft'"
          type="button"
          class="inv-row__act is-cobalt"
          @click="emit('issue', row)"
        >
          <ChIcon name="check-circle" :size="12.5" />登记已开票
        </button>
        <button
          v-if="row.status === 'issued'"
          type="button"
          class="inv-row__act is-amber"
          @click="emit('red-offset', row)"
        >
          <ChIcon name="refresh" :size="12.5" />红冲
        </button>
        <button
          v-if="['draft', 'issued'].includes(row.status || '')"
          type="button"
          class="inv-row__act is-ruby"
          @click="emit('void', row)"
        >
          <ChIcon name="x-circle" :size="12.5" />{{ row.status === 'issued' ? '作废' : '取消' }}
        </button>
      </footer>
    </article>
  </div>
  <ChEmpty v-else icon="receipt" text="暂无开票记录" hint="右上方「登记待开票」按应收期次起一张票" />
</template>

<style scoped>
.inv-rows {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.inv-row {
  padding: 12px 14px;
  background: var(--ap-bg-card);
  border: 0.5px solid var(--ap-line);
  border-radius: var(--ap-r-group, 13px);
  transition: border-color 0.16s ease;
}

.inv-row__head {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  justify-content: space-between;
}

.inv-row__facts {
  min-width: 0;
}

.inv-row__name {
  overflow: hidden;
  font-size: 13.5px;
  font-weight: 500;
  color: var(--ap-ink-1);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.inv-row__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
  margin-top: 3px;
  font-size: 11.5px;
  color: var(--ap-ink-3);
}

.inv-row__dot {
  width: 3px;
  height: 3px;
  background: var(--ap-ink-3);
  border-radius: 50%;
  opacity: 0.6;
}

.inv-row__amount {
  display: flex;
  flex: none;
  gap: 8px;
  align-items: center;
}

.inv-row__num {
  font-family: var(--ap-font-num, ui-monospace, monospace);
  font-size: 15px;
  font-variant-numeric: tabular-nums;
  font-weight: 500;
  color: var(--ap-ink-1);
}

.inv-row__voucher {
  display: flex;
  flex-wrap: wrap;
  gap: 14px;
  align-items: center;
  padding: 7px 0;
  margin-top: 6px;
  border-top: 0.5px solid var(--ap-line-soft);
}

/* 凭证区里的细描边微标不许被拉伸成通栏横条 */
.inv-row__voucher > * {
  flex: none;
  align-self: center;
}

.inv-row__kv {
  display: inline-flex;
  gap: 5px;
  align-items: center;
  font-size: 11.5px;
  color: var(--ap-ink-2);
}

.inv-row__kv em {
  font-style: normal;
  color: var(--ap-ink-3);
}

.inv-row__kv b {
  font-weight: 500;
  color: var(--ap-ink-1);
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.inv-row__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  justify-content: flex-end;
  margin-top: 2px;
}

.inv-row__act {
  display: inline-flex;
  gap: 4px;
  align-items: center;
  height: 24px;
  padding: 0 9px;
  font-family: inherit;
  font-size: 11.5px;
  color: var(--ap-ink-2);
  cursor: pointer;
  background: var(--ap-bg-card);
  border: 0.5px solid var(--ap-line);
  border-radius: 9px;
}

.inv-row__act:hover {
  color: var(--ap-ink-1);
  background: var(--ap-bg-hover);
}

.inv-row__act.is-cobalt:hover {
  color: var(--ap-cobalt);
  border-color: var(--ap-cobalt-bd);
}

.inv-row__act.is-amber:hover {
  color: var(--ap-amber);
  border-color: var(--ap-amber-bd);
}

.inv-row__act.is-ruby:hover {
  color: var(--ap-ruby);
  border-color: var(--ap-ruby-bd);
}
</style>
