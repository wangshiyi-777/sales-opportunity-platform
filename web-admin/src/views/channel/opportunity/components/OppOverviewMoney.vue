<script lang="ts" setup>
/**
 * 九期 Phase 4 · 商机概览「钱」区（从 OpportunityDetailDrawer 拆出）
 *
 * 减法铁律：
 *   1. 零嵌套描边白卡 —— 一律用「组标题 + 1px 细分割线」分区；
 *   2. 金额口径唯一入口 useChannelFormat（formatAmount / SplitAmount），NULL 一律显示 `—`，
 *      绝不把 NULL 价格当 0 计算；
 *   3. 行级权限显隐：整块只在后端下发的本单关系允许看金额时才渲染，
 *      跨单 DELIVERY_ONLY 的兼职人员绝不露出敏感金额，也不露出会 403 的死按钮。
 */
import { computed } from 'vue'
import SplitAmount from '@/design/components/SplitAmount.vue'
import { formatMoneyExact } from '../../components/useChannelFormat'

defineOptions({ name: 'OppOverviewMoney' })

const props = defineProps<{
  /** 后端按本单关系脱敏后的金额概览（字段可能整体为 null） */
  amounts?: Record<string, any> | null
  /** 三价：成本价 / 约定价 / 合同价 + 差额（由父组件 prices 计算） */
  prices: {
    cost: number | null
    agreed: number | null
    contract: number | null
    costGap: number | null
    collectionGap: number | null
    fee: number
    costFromQuote?: boolean
    agreedFromQuote?: boolean
  }
  /** 能不能看底账（成本价 / 约定价 / 差额） */
  canSecret: boolean
  /** 能不能看合同与回款 */
  canContract: boolean
  /** 回款通道名（经某某回款），为空走结算方式文案 */
  collectionText?: string
  /** 缺口径：有没有「补齐价格」入口可点（缺价时才给） */
  canFixPrice?: boolean
}>()

const emit = defineEmits<{
  (e: 'fix-price'): void
}>()

/** 只有真正有值才当数字用；null / '' 一律 null（不参与任何求和与比较） */
const num = (value: unknown): number | null => {
  if (value === null || value === undefined || value === '') return null
  const parsed = Number(value)
  return Number.isNaN(parsed) ? null : parsed
}

const tone = (value: number | null) =>
  value === null ? '' : value > 0 ? 'is-owed' : value < 0 ? 'is-negative' : ''

/** 三价条：缺价时给「缺 · 去补」而不是 `—`，让人知道下一步做什么 */
const priceCells = computed(() => [
  {
    key: 'cost',
    label: '成本价',
    value: props.prices.cost,
    missing: props.prices.cost === null,
    fromQuote: !!props.prices.costFromQuote,
    tone: ''
  },
  {
    key: 'agreed',
    label: '约定价',
    value: props.prices.agreed,
    missing: props.prices.agreed === null,
    fromQuote: !!props.prices.agreedFromQuote,
    tone: ''
  },
  {
    key: 'contract',
    label: '合同价',
    value: props.prices.contract,
    missing: false,
    fromQuote: false,
    tone: ''
  },
  {
    key: 'costGap',
    label: '开发成本差额',
    value: props.prices.costGap,
    missing: false,
    fromQuote: false,
    tone: tone(props.prices.costGap)
  },
  {
    key: 'collectionGap',
    label: '实际收款差额',
    value: props.prices.collectionGap,
    missing: false,
    fromQuote: false,
    tone: tone(props.prices.collectionGap)
  }
])

/** 合同与回款一行六格：没有数据就整格显示 `—`，不折成 0 */
const moneyCells = computed(() => {
  const a = props.amounts ?? {}
  return [
    { key: 'upstream', label: '渠道/客户合同额', value: num(a.upstreamContractAmount), hint: '' },
    {
      key: 'own',
      label: '本方合同额',
      value: num(a.ownContractAmount),
      hint: num(a.pendingOwnContractCount) ? `另有 ${num(a.pendingOwnContractCount)} 份待签` : ''
    },
    {
      key: 'receivable',
      label: '应收合计',
      value: num(a.receivableAmount),
      hint: num(a.unplannedAmount) ? `未排计划 ${formatMoneyExact(a.unplannedAmount)}` : ''
    },
    {
      key: 'invoiced',
      label: '已开票',
      value: num(a.invoicedAmount),
      hint: num(a.invoicedUnreceivedAmount)
        ? `开票未收 ${formatMoneyExact(a.invoicedUnreceivedAmount)}`
        : num(a.uninvoicedAmount)
          ? `未开票 ${formatMoneyExact(a.uninvoicedAmount)}`
          : ''
    },
    {
      key: 'received',
      label: '已收合计',
      value: num(a.receivedAmount),
      hint: '',
      // 真的收到了才标绿；空值 `—` 不上色，避免把「没数据」画成「已收清」
      tone: (num(a.receivedAmount) ?? 0) > 0 ? 'is-ok' : ''
    },
    {
      key: 'unpaid',
      label: '未收',
      value: num(a.unpaidAmount),
      hint: num(a.overdueAmount) ? `其中逾期 ${formatMoneyExact(a.overdueAmount)}` : '',
      tone: num(a.overdueAmount) ? 'is-bad' : ''
    }
  ]
})

/** 整块是否值得渲染：没有任何一个口径有值就不占地方 */
const hasAnyMoney = computed(() => moneyCells.value.some((cell) => cell.value !== null))
</script>

<template>
  <div class="opp-money">
    <!-- 组一：底账三价（只有能看底账的人才渲染这一整块） -->
    <section v-if="canSecret" class="opp-money__sec">
      <div class="opp-money__head">
        <span class="opp-money__title">三价与差额</span>
        <span class="opp-money__hint">只有你和财务看得到</span>
      </div>
      <div class="opp-money__grid">
        <div
          v-for="cell in priceCells"
          :key="cell.key"
          class="opp-money__cell"
          :class="[cell.tone, { 'is-clickable': cell.missing && canFixPrice }]"
          :title="cell.missing && canFixPrice ? `点这里补${cell.label}` : ''"
          @click="cell.missing && canFixPrice && emit('fix-price')"
        >
          <span class="opp-money__label">
            {{ cell.label }}
            <em v-if="cell.fromQuote">报价</em>
          </span>
          <span v-if="cell.missing" class="opp-money__missing">
            缺
            <template v-if="canFixPrice"> · 去补</template>
          </span>
          <SplitAmount v-else class="opp-money__value" :value="cell.value" />
        </div>
        <div v-if="collectionText || prices.fee > 0" class="opp-money__cell">
          <span class="opp-money__label">回款</span>
          <span class="opp-money__text">{{ collectionText || '直接回款' }}</span>
          <em v-if="prices.fee > 0" class="opp-money__sub"
            >通道费 {{ formatMoneyExact(prices.fee) }}</em
          >
        </div>
      </div>
    </section>

    <!-- 组二：合同与回款（只有能看合同的人才渲染这一整块） -->
    <section v-if="canContract && hasAnyMoney" class="opp-money__sec">
      <div class="opp-money__head">
        <span class="opp-money__title">合同与回款</span>
        <span class="opp-money__hint">本方合同口径</span>
      </div>
      <div class="opp-money__grid is-money">
        <div v-for="cell in moneyCells" :key="cell.key" class="opp-money__cell" :class="cell.tone">
          <span class="opp-money__label">{{ cell.label }}</span>
          <SplitAmount class="opp-money__value" :value="cell.value" />
          <em v-if="cell.hint" class="opp-money__sub">{{ cell.hint }}</em>
        </div>
      </div>
    </section>
  </div>
</template>

<style lang="scss" scoped>
/*
  颜色一律写成 `var(--liquid-令牌, Element 兜底)`：
  liquid 版走九期令牌，classic 老版令牌未定义时自动落到 Element 变量，不会出现
  「边框消失 / 文字继承成黑色」的降级事故。
*/

/* 组与组之间只留 1px 细分割线；组内零描边白卡 */
.opp-money {
  display: flex;
  flex-direction: column;
  gap: 14px;
  margin-bottom: 14px;
}

.opp-money__sec + .opp-money__sec {
  padding-top: 14px;
  border-top: 1px solid var(--line, var(--el-border-color-lighter));
}

.opp-money__head {
  display: flex;
  gap: 8px;
  align-items: baseline;
  margin-bottom: 8px;
}

.opp-money__title {
  font-size: 12px;
  font-weight: 600;
  color: var(--tx3, var(--el-text-color-secondary));
  letter-spacing: 0.02em;
}

.opp-money__hint {
  font-size: 11.5px;
  color: var(--tx3, var(--el-text-color-secondary));
}

/* 金额格：固定 3 列（窄屏 2 列 / 1 列），格间 1px 竖切线
   —— 固定列数才能用 nth-child 精确去掉「每行第一格」的竖线，换行不断线 */
.opp-money__grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  row-gap: 12px;
}

.opp-money__cell {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
  padding: 0 14px;
  border-left: 1px solid var(--line, var(--el-border-color-lighter));
}

.opp-money__cell:nth-child(3n + 1) {
  padding-left: 0;
  border-left: 0;
}

@media (width <= 900px) {
  .opp-money__grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .opp-money__cell:nth-child(3n + 1) {
    padding-left: 14px;
    border-left: 1px solid var(--line, var(--el-border-color-lighter));
  }

  .opp-money__cell:nth-child(2n + 1) {
    padding-left: 0;
    border-left: 0;
  }
}

@media (width <= 560px) {
  .opp-money__grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .opp-money__cell,
  .opp-money__cell:nth-child(3n + 1),
  .opp-money__cell:nth-child(2n + 1) {
    padding: 8px 0 0;
    border-top: 1px solid var(--line, var(--el-border-color-lighter));
    border-left: 0;
  }

  .opp-money__cell:first-child {
    padding-top: 0;
    border-top: 0;
  }
}

.opp-money__label {
  font-size: 12px;
  color: var(--tx3, var(--el-text-color-secondary));
}

.opp-money__label em {
  margin-left: 4px;
  font-style: normal;
  color: var(--tx-ph, var(--el-text-color-placeholder));
}

.opp-money__value {
  font-size: 15px;
}

.opp-money__text {
  font-size: 13px;
  font-weight: 500;
  color: var(--tx, var(--el-text-color-primary));
}

.opp-money__sub {
  font-size: 11.5px;
  font-style: normal;
  color: var(--tx3, var(--el-text-color-secondary));
}

.opp-money__missing {
  font-size: 13px;
  font-weight: 500;
  color: var(--warn, var(--el-color-warning-dark-2));
}

.opp-money__cell.is-clickable {
  cursor: pointer;
}

.opp-money__cell.is-clickable:hover .opp-money__missing {
  text-decoration: underline;
}

.opp-money__cell.is-owed .opp-money__value,
.opp-money__cell.is-bad .opp-money__value {
  color: var(--bad, var(--el-color-danger));
}

.opp-money__cell.is-negative .opp-money__value,
.opp-money__cell.is-ok .opp-money__value {
  color: var(--ok, var(--el-color-success));
}

.opp-money__cell.is-bad .opp-money__sub {
  color: var(--bad, var(--el-color-danger));
}
</style>
