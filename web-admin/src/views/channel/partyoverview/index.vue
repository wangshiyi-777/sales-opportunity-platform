<template>
  <ContentWrap>
    <!-- 九期 Phase 3：新版用柔和玻璃分段栏（弹簧胶囊），老版保持原生 el-tabs -->
    <nav v-if="isLiquid" ref="segRef" class="pv-seg liquid-seg" role="tablist">
      <i class="pill" aria-hidden="true"></i>
      <button
        v-for="item in TYPES"
        :key="item.name"
        type="button"
        role="tab"
        :aria-selected="type === item.name"
        :class="{ on: type === item.name }"
        @click="pickType(item.name)"
      >
        {{ item.label }}
      </button>
    </nav>
    <el-tabs v-else v-model="type" @tab-change="load">
      <el-tab-pane label="渠道" name="channel" />
      <el-tab-pane label="客户" name="customer" />
      <el-tab-pane label="回款通道" name="collection" />
      <el-tab-pane label="全部" name="all" />
    </el-tabs>

    <div class="pv-search">
      <el-input
        v-model="keyword"
        placeholder="按名称搜索"
        clearable
        class="!w-260px"
      >
        <template #prefix><Icon icon="ep:search" /></template>
      </el-input>
    </div>

    <!-- E-54：名录两行摘要——合作规模、最近成交、老账占比、联系最久 -->
    <PartyDirectoryBrief :rows="viewList" :can-see-debt="canSeeDebt" />

    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <div
      v-else
      class="pv-table-wrap"
      :class="{ cd: isLiquid }"
      :data-glass="isLiquid ? 'table' : undefined"
    >
      <el-table v-loading="loading" :data="viewList" stripe @row-click="openDetail">
        <el-table-column label="名称" min-width="200">
          <template #default="{ row }">
            <el-button link type="primary">{{ row.name }}</el-button>
            <el-tag v-if="row.aliasCount" size="small" type="info" class="ml-5px"
              >别名 {{ row.aliasCount }}</el-tag
            >
          </template>
        </el-table-column>
        <el-table-column label="项目数" align="center" width="180">
          <template #default="{ row }">
            <span
              v-if="row.projectCount === null || row.projectCount === undefined"
              class="pv-muted"
              >—</span
            >
            <template v-else
              >在谈 {{ row.projectCount ?? 0 }} / 赢单 {{ row.wonCount ?? 0 }} / 丢单
              {{ row.lostCount ?? 0 }}</template
            >
          </template>
        </el-table-column>
        <el-table-column label="合同额 / 已收" align="right" width="200">
          <template #default="{ row }">
            <template v-if="isLiquid">
              <SplitAmount :value="row.contractAmount" />
              <span class="pv-sep">/</span>
              <SplitAmount :value="row.received" />
            </template>
            <template v-else
              >{{ formatWan(row.contractAmount) }} / {{ formatWan(row.received) }}</template
            >
          </template>
        </el-table-column>
        <el-table-column label="还欠" align="right" width="120">
          <template #default="{ row }">
            <span v-if="row.owed === null || row.owed === undefined" class="pv-muted">—</span>
            <SplitAmount
              v-else-if="isLiquid"
              :value="row.owed"
              :class="{ 'pv-danger': Number(row.owed) > 0 }"
            />
            <span v-else :class="Number(row.owed) > 0 ? 'pv-danger' : ''">{{
              formatWan(row.owed)
            }}</span>
          </template>
        </el-table-column>
        <el-table-column label="承诺兑现率" align="right" width="120">
          <template #default="{ row }">
            <span
              v-if="row.promiseFulfillRate === null || row.promiseFulfillRate === undefined"
              class="pv-muted"
              >—</span
            >
            <span v-else>{{ (Number(row.promiseFulfillRate) * 100).toFixed(0) }}%</span>
          </template>
        </el-table-column>
        <el-table-column label="最近联系" align="center" width="130">
          <template #default="{ row }">
            <template v-if="row.lastContactDate">
              <div>{{ row.lastContactDate }}</div>
              <!-- 多久没联系也要写出来：一年多没联系过的渠道，打电话前心里得有数 -->
              <div v-if="silentDays(row.lastContactDate) >= 60" class="pv-silent">
                {{ silentDays(row.lastContactDate) }} 天没联系
              </div>
            </template>
            <span v-else class="pv-muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="主要联系人" min-width="160">
          <template #default="{ row }">
            <span v-if="row.mainContactName"
              >{{ row.mainContactName }} {{ row.mainContactPhone }}</span
            >
            <span v-else class="pv-muted">—</span>
          </template>
        </el-table-column>
      </el-table>
    </div>
  </ContentWrap>

  <PartyDetailDrawer ref="detailRef" @changed="load" @opportunity="openOpportunity" />
</template>

<script setup lang="ts">
import { PartyOverviewApi, type PartyOverview } from '@/api/channel/partyoverview'
import { formatWan } from '../components/useChannelFormat'
import PartyDetailDrawer from './PartyDetailDrawer.vue'
import PartyDirectoryBrief from './PartyDirectoryBrief.vue'
import { checkPermi } from '@/utils/permission'
import { openProjectDetail } from '../components/useOpenProject'
import { CHANNEL_DATA_CHANGED } from '../components/agent/useAgentContext'
import { useUiEdition } from '@/hooks/web/useUiEdition'
import { useSpringPill } from '@/design/motion/useSpringPill'
import SplitAmount from '@/design/components/SplitAmount.vue'

defineOptions({ name: 'ChannelPartyOverview' })

/** E-54：欠款维只给有欠款权限的人（与后端 `debt:query + finance:secret` 同口径） */
const canSeeDebt = computed(
  () => checkPermi(['channel:debt:query']) && checkPermi(['channel:finance:secret'])
)

/** 最近一次联系距今多少天；60 天内不打扰，超过才在日期下写一句 */
const silentDays = (date?: string | null): number => {
  if (!date) return 0
  const at = new Date(`${String(date).slice(0, 10)}T00:00:00`)
  if (Number.isNaN(at.getTime())) return 0
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return Math.max(0, Math.floor((today.getTime() - at.getTime()) / 86_400_000))
}

const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<PartyOverview[]>([])
const type = ref('channel')
/** P1-28：按名称快速过滤，不改分页与后端查询 */
const keyword = ref('')
const viewList = computed(() => {
  const k = keyword.value.trim()
  return k ? list.value.filter((row) => String(row.name ?? '').includes(k)) : list.value
})
const detailRef = ref()

/** 九期 Phase 3：新版分段栏（弹簧胶囊）+ 单色/语义分层，老版完全不受影响 */
const { isLiquid } = useUiEdition()
const TYPES = [
  { name: 'channel', label: '渠道' },
  { name: 'customer', label: '客户' },
  { name: 'collection', label: '回款通道' },
  { name: 'all', label: '全部' }
]
const segRef = ref<HTMLElement | null>(null)
useSpringPill(segRef, type)

const pickType = (name: string) => {
  if (type.value === name) return
  type.value = name
  load()
}

const load = async () => {
  loading.value = true
  try {
    list.value = (await PartyOverviewApi.overview(type.value)) ?? []
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}
const openDetail = (row: PartyOverview) => detailRef.value?.open(row)
const openOpportunity = (opportunity: any) => openProjectDetail(opportunity?.id ?? opportunity)

const refreshOnChange = () => load()
onMounted(async () => {
  await load()
  window.addEventListener(CHANNEL_DATA_CHANGED, refreshOnChange)
})
onUnmounted(() => window.removeEventListener(CHANNEL_DATA_CHANGED, refreshOnChange))
</script>

<style lang="scss" scoped>
.pv-muted {
  color: var(--el-text-color-placeholder);
}

.pv-danger {
  color: var(--el-color-danger);
}

.pv-sep {
  margin: 0 4px;
  color: var(--el-text-color-placeholder);
}

/* 新版：分段导航栏与内容区之间留一点呼吸位 */
.pv-seg {
  margin-bottom: 12px;
}
</style>

<style lang="scss" scoped>
.pv-silent {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-color-warning-dark-2);
  font-variant-numeric: tabular-nums;
}

/* 九期 Phase 3：金额列等宽右对齐 + 单色/语义分层（classic 老版零污染） */
html[data-ui-edition='liquid'] .pv-muted {
  color: var(--tx3);
}

html[data-ui-edition='liquid'] .pv-danger {
  color: var(--bad);
}

html[data-ui-edition='liquid'] .pv-sep {
  color: var(--tx-ph);
}

html[data-ui-edition='liquid'] .pv-silent {
  color: var(--warn);
}

/* 顶部玻璃分段栏 + 名录表格容器：透明底 + 圆角 --r（classic 老版零污染） */
html[data-ui-edition='liquid'] .pv-seg {
  padding: 6px;
  background: transparent;
  border-radius: var(--r);
}

html[data-ui-edition='liquid'] .pv-seg > button {
  border-radius: var(--rc);
}

html[data-ui-edition='liquid'] .pv-table-wrap {
  padding: 6px 8px;
  background: transparent;
  border-radius: var(--r);
}
</style>

<style lang="scss" scoped>
.pv-search {
  display: flex;
  justify-content: flex-end;
  margin-bottom: 10px;
}
</style>
