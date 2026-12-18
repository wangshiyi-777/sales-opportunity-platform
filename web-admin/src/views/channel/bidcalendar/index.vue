<template>
  <ContentWrap>
    <div class="mb-8px flex flex-wrap items-center gap-8px">
      <el-date-picker
        v-model="range"
        type="daterange"
        value-format="YYYY-MM-DD"
        range-separator="至"
        start-placeholder="开始日期"
        end-placeholder="结束日期"
        class="bid-range"
        style="
          width: 260px;
          flex: none;
          --el-date-editor-width: 260px;
          --el-date-editor-daterange-width: 260px;
        "
        :clearable="false"
        @change="load"
      />
      <el-button plain :loading="loading" @click="load">查询</el-button>
      <div class="flex items-center gap-8px text-12px">
        <span v-for="type in BID_CALENDAR_TYPES" :key="type.value" class="flex items-center">
          <span class="dot" :style="{ backgroundColor: type.color }"></span>{{ type.label }}
        </span>
      </div>
    </div>

    <!-- 按类型给个条数：一眼看出这段时间签约多还是收款多，不用自己数 -->
    <div v-if="!firstLoading && events.length" class="cal-counts">
      <span v-for="item in typeCounts" :key="item.value" class="cal-counts__item">
        <span class="dot" :style="{ backgroundColor: item.color }"></span>{{ item.label }}
        <b class="cal-counts__num">{{ item.count }}</b>
      </span>
    </div>
    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table v-else v-loading="loading" :data="events" :stripe="true">
      <el-table-column label="日期" prop="date" width="130" />
      <el-table-column label="类型" width="120" align="center">
        <template #default="{ row }">
          <el-tag size="small" effect="plain" :style="{ color: typeColor(row.type) }">
            {{ bidCalendarTypeLabel(row.type) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="事项" prop="title" min-width="240" show-overflow-tooltip />
      <el-table-column label="关联编号" prop="refId" width="120" align="center" />
      <template #empty>
        <el-empty description="该时间段没有关键节点" :image-size="80" />
      </template>
    </el-table>
  </ContentWrap>
</template>

<script setup lang="ts">
import {
  BID_CALENDAR_TYPES,
  BidCalendarApi,
  BidCalendarEvent,
  bidCalendarTypeLabel
} from '@/api/channel/bidcalendar'

defineOptions({ name: 'ChannelBidCalendar' })

const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const events = ref<BidCalendarEvent[]>([])
// 当前时间段里各类型节点的条数（与上面图例同一套颜色）
const typeCounts = computed(() =>
  BID_CALENDAR_TYPES.map((type) => ({
    ...type,
    count: events.value.filter((item) => item.type === type.value).length
  }))
)


const monthRange = () => {
  const now = new Date()
  const first = new Date(now.getFullYear(), now.getMonth(), 1)
  const last = new Date(now.getFullYear(), now.getMonth() + 1, 0)
  const fmt = (d: Date) =>
    `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
  return [fmt(first), fmt(last)]
}
const range = ref<string[]>(monthRange())

const typeColor = (type: string) =>
  BID_CALENDAR_TYPES.find((item) => item.value === type)?.color ?? 'inherit'

const load = async () => {
  if (!range.value || range.value.length !== 2) return
  loading.value = true
  try {
    events.value = await BidCalendarApi.events(range.value[0], range.value[1])
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

onMounted(load)
</script>

<style scoped>
/* e2e-full v5 P1-11：日期范围框必须收窄，不能被 el-date-editor 的 100% 宽度变量拉满整行 */
.bid-range {
  width: 260px !important;
  max-width: 260px;
  flex: none;
  --el-date-editor-width: 260px;
  --el-date-editor-daterange-width: 260px;
}

.dot {
  display: inline-block;
  width: 8px;
  height: 8px;
  margin-right: 4px;
  border-radius: 50%;
}
</style>

<style lang="scss" scoped>
.cal-counts {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  margin-bottom: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.cal-counts__item {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.cal-counts__num {
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-regular);
}
</style>
