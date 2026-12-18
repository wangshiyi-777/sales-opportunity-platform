<template>
  <!--
    E-78：渠道贡献前五。
    按本月到账排前五家渠道；条带里深色是本月、浅色（上方细条）是上月同一家的位置，
    一眼看出哪家这个月起来了、哪家退下去了。右侧是较上月的增减百分比。
    没有任何渠道到账数据时整块不出。
  -->
  <div v-if="rows.length" class="contrib">
    <div class="contrib__head">
      <span class="contrib__title">渠道贡献前五</span>
      <span class="contrib__hint">{{ monthLabel }}到账排名，上一行细条是上月</span>
    </div>
    <div class="contrib__list">
      <div v-for="row in rows" :key="row.key" class="contrib__row">
        <span class="contrib__rank">{{ row.rank }}</span>
        <span class="contrib__name" :title="row.name">{{ row.name }}</span>
        <div class="contrib__track">
          <div
            class="contrib__bar is-last"
            :style="{ width: `${row.lastPercent}%` }"
            :title="`上月 ${formatWan(row.last)}`"
          ></div>
          <div
            class="contrib__bar is-now"
            :style="{ width: `${row.nowPercent}%` }"
            :title="`本月 ${formatWan(row.now)}`"
          ></div>
        </div>
        <span class="contrib__amount">{{ formatWan(row.now) }}</span>
        <span
          class="contrib__delta"
          :class="row.delta == null ? 'is-mute' : row.delta >= 0 ? 'is-up' : 'is-down'"
        >
          {{
            row.delta == null ? '上月无' : `${row.delta >= 0 ? '+' : '−'}${Math.abs(row.delta)}%`
          }}
        </span>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { formatWan } from '../components/useChannelFormat'

defineOptions({ name: 'ReviewChannelContrib' })

export interface ChannelContributionRow {
  channelPartyId?: number | null
  channelName?: string | null
  /** 本月到账 */
  amount: number
  /** 上月到账 */
  lastAmount?: number | null
}

const props = defineProps<{
  data: ChannelContributionRow[]
  monthLabel?: string
}>()

const rows = computed(() => {
  const max = Math.max(1, ...props.data.flatMap((row) => [row.amount, Number(row.lastAmount ?? 0)]))
  return props.data
    .filter((row) => row.amount > 0 || Number(row.lastAmount ?? 0) > 0)
    .slice()
    .sort((a, b) => b.amount - a.amount)
    .slice(0, 5)
    .map((row, index) => {
      const last = Number(row.lastAmount ?? 0)
      return {
        key: String(row.channelPartyId ?? row.channelName ?? index),
        rank: index + 1,
        name: row.channelName || '未指定渠道',
        now: row.amount,
        last,
        nowPercent: (row.amount / max) * 100,
        lastPercent: (last / max) * 100,
        delta: last > 0 ? Math.round(((row.amount - last) / last) * 100) : null
      }
    })
})
</script>

<style scoped lang="scss">
.contrib {
  margin-bottom: 12px;
  padding: 10px 12px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: var(--el-bg-color);
}

.contrib__head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin-bottom: 6px;
}

.contrib__title {
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.contrib__hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.contrib__row {
  display: grid;
  grid-template-columns: 16px minmax(0, 120px) minmax(0, 1fr) 84px 56px;
  gap: 8px;
  align-items: center;
  padding: 4px 0;
}

.contrib__rank {
  font-size: 12px;
  color: var(--el-text-color-placeholder);
  font-variant-numeric: tabular-nums;
}

.contrib__name {
  font-size: 12px;
  color: var(--el-text-color-regular);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.contrib__track {
  position: relative;
  height: 14px;
  background: var(--el-fill-color);
  border-radius: 3px;
}

.contrib__bar {
  position: absolute;
  left: 0;
  border-radius: 3px;

  &.is-last {
    top: 0;
    height: 5px;
    background: var(--el-color-primary-light-7);
  }

  &.is-now {
    bottom: 0;
    height: 5px;
    background: var(--el-color-primary);
  }
}

.contrib__amount {
  text-align: right;
  font-size: 12px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-primary);
}

.contrib__delta {
  text-align: right;
  font-size: 12px;
  font-variant-numeric: tabular-nums;

  &.is-up {
    color: var(--el-color-success);
  }

  &.is-down {
    color: var(--el-color-danger);
  }

  &.is-mute {
    color: var(--el-text-color-placeholder);
  }
}
</style>

<style scoped lang="scss">
/* ------------------------------------------------------------------ */
/* 九期 Phase 3：渠道贡献前五 LiquidGlass 令牌（classic 老版零污染）    */
/* ------------------------------------------------------------------ */
html[data-ui-edition='liquid'] .contrib {
  padding: 12px 0 0;
  background: transparent;
  border: 0;
  border-top: 1px solid var(--line);
  border-radius: 0;
}

html[data-ui-edition='liquid'] .contrib__title {
  font-size: 15px;
  font-weight: 600;
  color: var(--tx);
}

html[data-ui-edition='liquid'] .contrib__hint,
html[data-ui-edition='liquid'] .contrib__rank {
  color: var(--tx3);
}

html[data-ui-edition='liquid'] .contrib__name {
  color: var(--tx2);
}

/* 单色阶梯条：本月用 --cap-paid 实色，上月用浅压印色 */
html[data-ui-edition='liquid'] .contrib__track {
  background: var(--trk);
  border-radius: 999px;
}

html[data-ui-edition='liquid'] .contrib__bar {
  border-radius: 999px;
}

html[data-ui-edition='liquid'] .contrib__bar.is-last {
  background: var(--ink-ctl-s2);
}

html[data-ui-edition='liquid'] .contrib__bar.is-now {
  background: var(--cap-paid);
}

html[data-ui-edition='liquid'] .contrib__amount {
  color: var(--tx);
  font-variant-numeric: tabular-nums;
  font-feature-settings: 'tnum' 1;
}

html[data-ui-edition='liquid'] .contrib__delta.is-up {
  color: var(--ok);
}

html[data-ui-edition='liquid'] .contrib__delta.is-down {
  color: var(--bad);
}

html[data-ui-edition='liquid'] .contrib__delta.is-mute {
  color: var(--tx3);
}
</style>
