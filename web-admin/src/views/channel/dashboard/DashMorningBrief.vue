<template>
  <!--
    E-23：工作台晨会三分钟变化条。
    一行 Summary 胶囊（新签约 / 新到账 / 新逾期 / 新丢单），点开逐条明细并可进项目；
    四类都没变化时整块不渲染——不占首屏。
  -->
  <section v-if="brief && brief.items?.length" class="brief">
    <button type="button" class="brief__toggle" @click="expanded = !expanded">
      <span class="brief__dot"></span>
      <span class="brief__text">
        近 7 天：
        <template v-for="(item, index) in brief.items" :key="item.kind">
          <span v-if="index > 0" class="brief__sep">·</span>
          {{ item.label }} <b>{{ item.count }}</b>
          <span v-if="item.amount" class="brief__amount">{{ formatWan(item.amount) }}</span>
        </template>
      </span>
      <span class="brief__more">{{ expanded ? '收起' : '看明细' }}</span>
    </button>

    <div v-if="expanded" class="brief__panel">
      <div v-for="item in brief.items" :key="item.kind" class="brief__group">
        <div class="brief__group-head">
          {{ item.label }} {{ item.count }}
          <el-button link type="primary" size="small" @click="go(item.route)">查看全部 ›</el-button>
        </div>
        <div
          v-for="(row, index) in item.rows"
          :key="`${item.kind}-${index}`"
          class="brief__row"
          :class="{ 'is-link': !!row.opportunityId }"
          @click="openRow(row)"
        >
          <span class="brief__date">{{ shortDate(row.date) }}</span>
          <span class="brief__title">{{ row.title || '—' }}</span>
          <span class="brief__sub">{{ row.sub }}</span>
          <span v-if="row.amount" class="brief__row-amount">{{ formatWan(row.amount) }}</span>
        </div>
        <div v-if="item.count > item.rows.length" class="brief__rest">
          另有 {{ item.count - item.rows.length }} 条，点「查看全部」
        </div>
      </div>
    </div>
  </section>
</template>

<script setup lang="ts">
import { formatWan } from '../components/useChannelFormat'

defineOptions({ name: 'DashMorningBrief' })

interface BriefRow {
  opportunityId?: number | null
  title?: string
  sub?: string
  amount?: number | null
  date?: string
}
interface BriefItem {
  kind: string
  label: string
  count: number
  amount?: number | null
  route?: string
  rows: BriefRow[]
}
interface Brief {
  from?: string
  to?: string
  items: BriefItem[]
}

const props = defineProps<{ brief: Brief | null }>()

const expanded = ref(false)
const emit = defineEmits<{
  (e: 'open', opportunityId: number): void
  (e: 'go', route: string): void
}>()

/** 只到月-日：这是一周内的变化，不写年份 */
const shortDate = (date?: string) => (date ? String(date).slice(5, 10) : '')

const openRow = (row: BriefRow) => {
  if (row.opportunityId) emit('open', row.opportunityId)
}

const go = (route?: string) => {
  if (route) emit('go', route)
}

// 从别处刷新了数据、内容变了就收起，避免刚展开又看到旧明细
watch(
  () => props.brief,
  () => {
    expanded.value = false
  }
)
</script>

<style scoped lang="scss">
.brief {
  margin-bottom: 12px;
  border: 1px solid var(--ch-border, var(--el-border-color-lighter));
  border-radius: 8px;
  background: var(--el-bg-color);
  overflow: hidden;
}

.brief__toggle {
  display: flex;
  width: 100%;
  align-items: center;
  gap: 8px;
  padding: 8px 12px;
  font-size: 13px;
  color: var(--el-text-color-regular);
  background: transparent;
  border: none;
  cursor: pointer;
  text-align: left;

  &:hover .brief__more {
    color: var(--el-color-primary);
  }
}

.brief__dot {
  flex: none;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--el-color-primary);
}

.brief__text {
  flex: 1;
  min-width: 0;

  b {
    font-variant-numeric: tabular-nums;
  }
}

.brief__sep {
  margin: 0 6px;
  color: var(--el-text-color-placeholder);
}

.brief__amount {
  margin-left: 2px;
  color: var(--el-color-success);
  font-variant-numeric: tabular-nums;
}

.brief__more {
  flex: none;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.brief__panel {
  padding: 0 12px 10px;
  border-top: 1px solid var(--el-border-color-lighter);
}

.brief__group-head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  padding: 8px 0 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.brief__row {
  display: grid;
  grid-template-columns: 44px minmax(0, 1.4fr) minmax(0, 1fr) 84px;
  gap: 8px;
  align-items: baseline;
  padding: 5px 4px;
  border-radius: 4px;
  font-size: 13px;

  &.is-link {
    cursor: pointer;

    &:hover {
      background: var(--el-fill-color-light);
    }
  }
}

.brief__date {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}

.brief__title,
.brief__sub {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.brief__title {
  color: var(--el-text-color-primary);
}

.brief__sub {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.brief__row-amount {
  text-align: right;
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-regular);
}

.brief__rest {
  padding: 2px 4px 6px;
  font-size: 12px;
  color: var(--el-text-color-placeholder);
}
</style>
