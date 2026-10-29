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
.dot {
  display: inline-block;
  width: 8px;
  height: 8px;
  margin-right: 4px;
  border-radius: 50%;
}
</style>
