<template>
  <div
    class="rv-cards"
    :class="{ cd: isLiquid }"
    :data-glass="isLiquid ? 'card' : undefined"
    v-loading="loading"
  >
    <!-- E-17：点数字下钻，列出组成这笔钱的每一笔 -->
    <div
      class="rv-card is-drill"
      title="点开看这笔钱由哪些合同组成"
      @click="emit('drill', 'signed')"
    >
      <span class="rv-card__label">签约</span>
      <b class="rv-card__value">{{ formatWan(cards.signed) }}</b>
      <span v-if="cards.signedDelta" class="rv-card__delta" :class="cards.signedDeltaTone">
        {{ cards.signedDelta }}
      </span>
    </div>
    <div
      class="rv-card is-drill"
      title="点开看这笔钱由哪些到账组成"
      @click="emit('drill', 'received')"
    >
      <span class="rv-card__label">回款</span>
      <b class="rv-card__value is-success">{{ formatWan(cards.received) }}</b>
      <span v-if="cards.receivedDelta" class="rv-card__delta" :class="cards.receivedDeltaTone">
        {{ cards.receivedDelta }}
      </span>
    </div>
    <!-- 四期：电信还款 / 欠款是老板私账口径，只给有渠道账权限的人看 -->
    <div v-if="canLedger" class="rv-card">
      <span class="rv-card__label">电信还款</span>
      <b class="rv-card__value">{{ formatWan(cards.repayment) }}</b>
      <span class="rv-card__hint">欠款 {{ cards.debtText }}</span>
    </div>
    <div class="rv-card">
      <span class="rv-card__label">{{ mode === 'week' ? '本周新签 / 丢单' : '新增 / 丢单' }}</span>
      <b class="rv-card__value">{{ cards.newCount }} / {{ cards.lostCount }}</b>
      <span v-if="cards.lostHint" class="rv-card__hint is-danger">丢：{{ cards.lostHint }}</span>
      <span v-else class="rv-card__hint">按建单时间统计</span>
    </div>
    <div class="rv-card">
      <span class="rv-card__label">年度目标进度</span>
      <b class="rv-card__value">{{ cards.targetText }}</b>
      <span v-if="cards.targetHint" class="rv-card__hint" :class="cards.targetTone">
        {{ cards.targetHint }}
      </span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { formatWan } from '../components/useChannelFormat'

/**
 * 复盘顶部五张数字卡（从 reviewboard/index.vue 机械抽出，结构与类名原样搬）：
 * 签约 / 回款 / 电信还款 / 新增·丢单 / 年度目标进度；点签约 / 回款可下钻。数据由父组件传入。
 */
defineOptions({ name: 'ReviewKpiCards' })

const props = defineProps<{
  isLiquid: boolean
  loading: boolean
  mode: 'week' | 'month' | 'year'
  canLedger: boolean
  cards: Record<string, any>
}>()
const emit = defineEmits<{ drill: [kind: 'signed' | 'received'] }>()
void props
</script>

<style scoped lang="scss">
.rv-cards {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 0;
  margin-bottom: 14px;
}

@media (max-width: 1100px) {
  .rv-cards {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

.rv-card.is-drill {
  cursor: pointer;

  &:hover .rv-card__value {
    color: var(--el-color-primary);
  }
}

.drill-num {
  cursor: pointer;
  border-bottom: 1px dashed transparent;

  &:hover {
    color: var(--el-color-primary);
    border-bottom-color: var(--el-color-primary-light-5);
  }
}

.rv-card {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
  padding: 12px 14px;
  background: var(--el-fill-color-lighter);
  border: 0.5px solid transparent;
  border-radius: 8px;

  &__label {
    display: block;
    overflow: hidden;
    font-size: 12px;
    color: var(--el-text-color-secondary);
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &__value {
    display: block;
    font-size: 20px;
    font-weight: 500;
    line-height: 1.25;
    color: var(--ap-ink-1, var(--el-text-color-primary));
    font-variant-numeric: tabular-nums;
    white-space: nowrap;

    &.is-success {
      color: var(--ap-emerald, var(--el-color-success));
    }
  }

  /* 涨跌走丝绒胶囊，不用裸色字 */
  &__delta,
  &__hint {
    display: inline-flex;
    gap: 4px;
    align-items: center;
    align-self: flex-start;
    max-width: 100%;
    padding: 0 7px;
    margin-top: 2px;
    overflow: hidden;
    font-size: 11px;
    line-height: 18px;
    color: var(--el-text-color-secondary);
    text-overflow: ellipsis;
    white-space: nowrap;
    background: transparent;
    border: 0.5px solid var(--el-border-color-lighter);
    border-radius: 999px;
  }

  &__delta.is-good,
  &__hint.is-good {
    color: var(--ap-emerald, var(--el-color-success));
    background: var(--ap-emerald-bg, var(--el-color-success-light-9));
    border-color: var(--ap-emerald-bd, var(--el-color-success-light-7));
  }

  &__delta.is-bad,
  &__hint.is-bad {
    color: var(--ap-ruby, var(--el-color-danger));
    background: var(--ap-ruby-bg, var(--el-color-danger-light-9));
    border-color: var(--ap-ruby-bd, var(--el-color-danger-light-7));
  }
}

html:is([data-ui-edition='apple'], [data-ui-edition='liquid']) .rv-cards {
  gap: 0;
}

html:is([data-ui-edition='apple'], [data-ui-edition='liquid']) .rv-card {
  background: transparent;
  border: 0;
  border-radius: 0;
  padding: 4px 18px;
}

html:is([data-ui-edition='apple'], [data-ui-edition='liquid']) .rv-card:first-child {
  padding-left: 2px;
}

html:is([data-ui-edition='apple'], [data-ui-edition='liquid']) .rv-card + .rv-card {
  border-left: 0.5px solid var(--ap-line-soft);
}

html:is([data-ui-edition='apple'], [data-ui-edition='liquid']) .rv-card.is-drill:hover {
  background: var(--ap-bg-hover);
}

html[data-ui-edition='classic'] .rv-card {
  gap: 0;
  padding: 12px;
  background: var(--el-fill-color-lighter);
  border-color: transparent;
}

html[data-ui-edition='classic'] .rv-card .rv-card__delta,
html[data-ui-edition='classic'] .rv-card .rv-card__hint {
  display: block;
  padding: 0;
  margin-top: 4px;
  font-size: 12px;
  background: transparent;
  border: 0;
  border-radius: 0;
}

html[data-ui-edition='liquid'] .rv-cards {
  padding: 10px 14px;
  border: 0;
  border-top: 0;
  border-radius: var(--r);
}

html[data-ui-edition='liquid'] .rv-card + .rv-card {
  border-left-color: var(--line2);
}

html[data-ui-edition='liquid'] .rv-card__label {
  color: var(--tx3);
}

html[data-ui-edition='liquid'] .rv-card__value {
  color: var(--tx);
  font-variant-numeric: tabular-nums;
  font-feature-settings: 'tnum' 1;
}

html[data-ui-edition='liquid'] .rv-card__value.is-success {
  color: var(--ok);
}

html[data-ui-edition='liquid'] .rv-card__delta,
html[data-ui-edition='liquid'] .rv-card__hint {
  color: var(--tx2);
  border-color: var(--line2);
}

html[data-ui-edition='liquid'] .rv-card__delta.is-good,
html[data-ui-edition='liquid'] .rv-card__hint.is-good {
  color: var(--ok);
  background: var(--ok-s);
  border-color: transparent;
}

html[data-ui-edition='liquid'] .rv-card__delta.is-bad,
html[data-ui-edition='liquid'] .rv-card__hint.is-bad {
  color: var(--bad);
  background: var(--bad-s);
  border-color: transparent;
}

html[data-ui-edition='liquid'] .rv-card.is-drill:hover {
  background: var(--hov);
}

html[data-ui-edition='liquid'] .rv-card.is-drill:hover .rv-card__value,
html[data-ui-edition='liquid'] .drill-num:hover {
  color: var(--ac);
}

html[data-ui-edition='liquid'] .drill-num {
  font-variant-numeric: tabular-nums;
  font-feature-settings: 'tnum' 1;
  border-bottom-color: transparent;
}

html[data-ui-edition='liquid'] .drill-num:hover {
  border-bottom-color: var(--ac);
}
</style>
