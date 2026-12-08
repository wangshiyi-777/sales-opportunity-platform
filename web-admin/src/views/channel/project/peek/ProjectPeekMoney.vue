<!--
  速览·钱（七期 A-13 从 ProjectQuickPeekDrawer 拆出）

  四格 0.5px 竖切线并排（本方合同 / 已开票 / 已收 / 还欠），金额一律等宽右对齐。
  整块是否出现只看后端是否下了脱敏后的值：全 null 说明这是跨单交付单，
  直接换一句「这单你只参与交付，金额不外露」，绝不把 null 当 0 画。
-->
<template>
  <section class="peek-block">
    <div class="peek-block__head">
      <span class="peek-block__label"><ChIcon name="coin" :size="13" />钱</span>
      <ChBadge v-if="showMoney && Number(row?.owedAmount) > 0" tone="ruby" icon="alert">
        还欠 {{ money(row?.owedAmount) }}
      </ChBadge>
    </div>
    <div v-if="showMoney" class="peek-money">
      <div class="peek-money__cell">
        <span class="peek-money__label">本方合同</span>
        <span class="peek-money__value">{{ money(row?.contractAmount) }}</span>
      </div>
      <div class="peek-money__cell">
        <span class="peek-money__label">已开票</span>
        <span class="peek-money__value">{{ money(row?.invoicedAmount) }}</span>
      </div>
      <div class="peek-money__cell">
        <span class="peek-money__label">已收</span>
        <span class="peek-money__value" :class="receivedClass">{{ money(row?.receivedAmount) }}</span>
      </div>
      <div class="peek-money__cell">
        <span class="peek-money__label">还欠</span>
        <span class="peek-money__value" :class="{ 'is-danger': Number(row?.owedAmount) > 0 }">
          {{ money(row?.owedAmount) }}
        </span>
      </div>
    </div>
    <div v-else class="peek-block__muted">
      <ChIcon name="alert-circle" :size="12" />
      这单你只参与交付，金额不外露
    </div>
  </section>
</template>

<script setup lang="ts">
import ChIcon from '../../components/ChIcon.vue'
import ChBadge from '../../components/ChBadge.vue'
import { formatWan } from '../../components/useChannelFormat'
import type { ProjectBoardRow } from '@/api/channel/project'

defineOptions({ name: 'ProjectPeekMoney' })

const props = defineProps<{ row?: ProjectBoardRow | null }>()

/** 金额块：任一份额有值就显示；全 null 表示后端按关系抹掉了 */
const showMoney = computed(
  () =>
    props.row?.contractAmount != null ||
    props.row?.invoicedAmount != null ||
    props.row?.receivedAmount != null ||
    props.row?.owedAmount != null
)

const money = (value?: number | null) => (value == null ? '—' : formatWan(value))

/** 已收金额配色：有值且大于 0 才绿，0 走中性灰（不让「收 0」看着像已结清） */
const receivedClass = computed(() => {
  const value = Number(props.row?.receivedAmount)
  if (props.row?.receivedAmount == null) return ''
  return value > 0 ? 'is-ok' : 'is-zero'
})
</script>

<style lang="scss" scoped>
/* 速览四个子件共用的块头：小标题 + 右侧微标/计数，块与块之间 0.5px 切线 */
.peek-block {
  padding: 12px 0;
  border-bottom: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));

  &:last-child {
    border-bottom: 0;
  }
}

.peek-block__head {
  display: flex;
  gap: 8px;
  align-items: center;
  margin-bottom: 8px;
}

.peek-block__label {
  display: flex;
  gap: 6px;
  align-items: center;
  font-size: 12px;
  font-weight: 500;
  color: var(--ap-ink-2, var(--el-text-color-regular));
}

.peek-block__hint {
  margin-left: auto;
  font-size: 11.5px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
  font-variant-numeric: tabular-nums;
}

.peek-block__head .ch-badge {
  margin-left: auto;
}

.peek-block__muted {
  display: flex;
  gap: 6px;
  align-items: center;
  font-size: 12px;
  color: var(--ap-ink-3, var(--el-text-color-placeholder));
}

.peek-money {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  padding: 2px 0 2px;

  &__cell {
    display: flex;
    flex-direction: column;
    gap: 3px;
    min-width: 0;
    padding-left: 12px;
    border-left: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));

    &:first-child {
      padding-left: 0;
      border-left: 0;
    }
  }

  &__label {
    overflow: hidden;
    font-size: 11px;
    color: var(--ap-ink-3, var(--el-text-color-secondary));
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &__value {
    font-size: 13px;
    line-height: 1.5;
    color: var(--ap-ink-1, var(--el-text-color-primary));
    text-align: right;
    white-space: nowrap;
    font-variant-numeric: tabular-nums;

    /* 已收为 0 就是「一分没收着」，给红不给人误以为稳了；只有真收到钱才转绿 */
    &.is-ok {
      color: var(--ap-emerald, var(--el-color-success));
    }

    &.is-zero {
      color: var(--ap-ink-3, var(--el-text-color-secondary));
    }

    &.is-danger {
      color: var(--ap-ruby, var(--el-color-danger));
    }
  }
}

/* 老版：撤掉竖切线与右对齐，回到朴素四格 */
html[data-ui-edition='classic'] .peek-money__cell {
  padding-left: 8px;
  border-left: 0;
}

html[data-ui-edition='classic'] .peek-money__value {
  font-size: 13px;
  text-align: left;
}
</style>
