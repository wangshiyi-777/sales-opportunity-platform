<template>
  <ContentWrap v-loading="loading">
    <div class="dc-intro">
      <ChIcon name="alert-circle" :size="14" />
      让系统成为唯一数据来源：下面统计系统内已有的数据，并列出仍需补录的项目。补录完成后，日常查看与对账就不必再维护 Excel。
    </div>

    <!-- 指标带：无外盒 0.5px 半截竖切线四格，等宽大字 + 一行浅灰标签 -->
    <section class="dc-strip" aria-label="数据量">
      <div v-for="item in counters" :key="item.label" class="dc-strip__cell">
        <span class="dc-strip__icon">
          <ChIcon :name="item.icon" :size="14" />
        </span>
        <div class="dc-strip__body">
          <div class="dc-strip__num">{{ item.value }}</div>
          <div class="dc-strip__label">{{ item.label }}</div>
        </div>
      </div>
    </section>

    <!-- 只说一句总体结论：几项达标、几项要补，翻不翻表都心里有数 -->
    <div v-if="!firstLoading && summary" class="dc-overall" :class="{ 'is-warn': pendingCount > 0 }">
      <ChBadge :tone="pendingCount > 0 ? 'amber' : 'emerald'" :icon="pendingCount > 0 ? 'alert' : 'check'">
        {{ pendingCount > 0 ? `待补 ${pendingCount} 项` : '全部达标' }}
      </ChBadge>
      <span>{{ overallText }}</span>
    </div>

    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table v-else :data="summary?.checks ?? []" class="ch-table">
      <el-table-column label="自检项" prop="label" min-width="200" />
      <el-table-column label="数量" prop="count" width="100" align="right">
        <template #default="{ row }">
          <span class="dc-num">{{ row.count }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="118" align="center">
        <template #default="{ row }">
          <ChBadge v-if="row.level === 'ok'" tone="emerald" icon="check" dense>已达标</ChBadge>
          <ChBadge v-else tone="amber" icon="alert" dense>需补录</ChBadge>
        </template>
      </el-table-column>
      <el-table-column label="建议" prop="hint" min-width="280" show-overflow-tooltip />
      <el-table-column label="操作" width="90" align="center">
        <template #default="{ row }">
          <!-- 需补录的项一点就去对应的列表，不用自己找入口 -->
          <el-button
            v-if="row.level !== 'ok' && checkLink(row.key)"
            link
            type="primary"
            @click="router.push(checkLink(row.key)!)"
            >去补</el-button
          >
          <span v-else class="dc-muted">—</span>
        </template>
      </el-table-column>
    </el-table>

    <div class="dc-foot">
      <span class="dc-muted">统计日期：{{ summary?.asOfDate || '—' }}</span>
      <el-button plain :loading="loading" @click="load">
        <ChIcon name="arrow-right" :size="13" class="mr-5px" /> 重新自检
      </el-button>
    </div>
  </ContentWrap>
</template>

<script setup lang="ts">
import { DataCheckApi, DataCheckSummary } from '@/api/channel/datacheck'
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'
import type { ChIconName } from '../components/ChIcon.vue'

defineOptions({ name: 'ChannelDataCheck' })

const router = useRouter()
const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const summary = ref<DataCheckSummary | null>(null)

const counters = computed<{ label: string; value: number; icon: ChIconName }[]>(() => [
  { label: '商机', value: summary.value?.opportunityCount ?? 0, icon: 'folder' },
  { label: '合同', value: summary.value?.contractCount ?? 0, icon: 'file-text' },
  { label: '到账流水', value: summary.value?.receiptCount ?? 0, icon: 'wallet' },
  { label: '还款承诺', value: summary.value?.promiseCount ?? 0, icon: 'check' }
])

/** 还需补录的自检项数量；0 表示全部达标 */
const pendingCount = computed(() => (summary.value?.checks ?? []).filter((item) => item.level !== 'ok').length)
const okCount = computed(() => (summary.value?.checks ?? []).filter((item) => item.level === 'ok').length)
const overallText = computed(() => {
  const checks = summary.value?.checks ?? []
  if (!checks.length) return '还没有可自检的数据'
  return pendingCount.value === 0
    ? `自检 ${checks.length} 项全部达标，系统里已有的是完整的一份。`
    : `自检 ${checks.length} 项：${okCount.value} 项达标、${pendingCount.value} 项还需补录（见下表）。`
})

/**
 * 自检项 → 去哪补。只给确实有对应页面的几项；其余留空，不给一个点不到地方的按钮。
 * 缺成本价 / 约定价、赢单未签合同都在商机列表里按「有欠款」筛；无跟进记录在商机列表按名称/阶段找。
 */
const checkLink = (key: string): string | null => {
  if (!key) return null
  if (['missingCost', 'missingAgreed', 'wonWithoutContract', 'noFollowUp'].includes(key)) {
    return '/channel/ledger-detail/opportunity'
  }
  return null
}

const load = async () => {
  loading.value = true
  try {
    summary.value = await DataCheckApi.summary()
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

onMounted(load)
</script>

<style lang="scss" scoped>
.dc-intro {
  display: flex;
  gap: 8px;
  align-items: flex-start;
  margin-bottom: 12px;
  font-size: 12.5px;
  line-height: 1.65;
  color: var(--ap-ink-3, var(--el-text-color-secondary));

  svg {
    flex: none;
    margin-top: 2px;
  }
}

/* 指标带：无外盒，格间 0.5px 半截竖切线（上下各留 8px，不接顶不接底） */
.dc-strip {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  margin-bottom: 14px;

  &__cell {
    display: flex;
    gap: 10px;
    align-items: center;
    min-width: 0;
    padding: 2px 16px;

    & + & {
      border-left: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));
    }

    &:first-child {
      padding-left: 2px;
    }
  }

  &__icon {
    display: inline-flex;
    flex: none;
    align-items: center;
    justify-content: center;
    width: 26px;
    height: 26px;
    color: var(--ap-cobalt, var(--el-color-primary));
    background: var(--ap-cobalt-bg, var(--el-color-primary-light-9));
    border-radius: 999px;
  }

  &__body {
    min-width: 0;
  }

  &__num {
    font-size: 22px;
    font-weight: 500;
    line-height: 1.2;
    color: var(--ap-ink-1, var(--el-text-color-primary));
    font-variant-numeric: tabular-nums;
  }

  &__label {
    margin-top: 2px;
    overflow: hidden;
    font-size: 11.5px;
    color: var(--ap-ink-3, var(--el-text-color-secondary));
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}

.dc-overall {
  display: flex;
  gap: 8px;
  align-items: center;
  margin-bottom: 10px;
  font-size: 12.5px;
  color: var(--ap-ink-2, var(--el-text-color-regular));

  &.is-warn {
    color: var(--ap-ink-1, var(--el-text-color-primary));
  }
}

.dc-num {
  font-variant-numeric: tabular-nums;
}

.dc-muted {
  font-size: 12px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
}

.dc-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 12px;
}

/* 老版：指标带退回朴素平铺，不带走钴蓝图标井与切线 */
html[data-ui-edition='classic'] .dc-strip__icon {
  display: none;
}

html[data-ui-edition='classic'] .dc-strip__cell + .dc-strip__cell {
  border-left: 0;
}

html[data-ui-edition='classic'] .dc-strip__num {
  font-size: 20px;
  font-weight: 600;
}
</style>
