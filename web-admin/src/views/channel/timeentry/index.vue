<template>
  <ContentWrap>
    <div class="mb-8px flex items-center justify-between">
      <div class="flex items-center gap-8px">
        <el-date-picker
          v-model="week"
          type="date"
          value-format="YYYY-MM-DD"
          placeholder="选择周内任意一天"
          class="!w-180px"
          @change="load"
        />
        <!-- 选周内任意一天都按那一周（周一起）统计：把实际查询的那一周写出来，避免以为选了 12-03 就只看 12-03 -->
        <span v-if="weekRange" class="text-12px text-[var(--el-text-color-secondary)]">
          {{ weekRange }}
        </span>
        <span class="text-13px text-[var(--el-text-color-secondary)]">按所选日期所在周汇总</span>
      </div>
      <el-button
        type="primary"
        plain
        @click="openForm()"
        v-hasPermi="['channel:time-entry:create']"
      >
        <Icon icon="ep:plus" class="mr-5px" />登记投入
      </el-button>
    </div>

    <el-descriptions v-if="summary" :column="3" border class="mb-12px">
      <el-descriptions-item label="本周投入">{{ summary.totalHours }} 小时</el-descriptions-item>
      <el-descriptions-item label="本周回款">{{
        formatMoneyExact(summary.receivedAmount)
      }}</el-descriptions-item>
      <el-descriptions-item label="粗略回报/小时">
        {{ formatMoneyExact(summary.returnPerHour) }}
      </el-descriptions-item>
    </el-descriptions>
    <div v-if="summary?.byCategory?.length" class="mb-12px flex flex-wrap gap-8px">
      <el-tag v-for="item in summary.byCategory" :key="item.category" type="info">
        {{ timeEntryCategoryLabel(item.category) }}：{{ item.hours }} 小时
      </el-tag>
    </div>

    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table v-else v-loading="loading" :data="list" :stripe="true">
      <el-table-column label="用户" min-width="120">
        <template #default="{ row }">{{ row.userName || row.userId }}</template>
      </el-table-column>
      <el-table-column label="周起始" prop="weekStart" min-width="120" />
      <el-table-column label="类别" min-width="100">
        <template #default="{ row }">{{ timeEntryCategoryLabel(row.category) }}</template>
      </el-table-column>
      <el-table-column label="小时" prop="hours" min-width="90" align="right" />
      <el-table-column label="备注" prop="remark" min-width="220" show-overflow-tooltip />
      <el-table-column label="操作" width="90" align="center" fixed="right">
        <template #default="{ row }">
          <el-button
            link
            type="danger"
            @click="remove(row)"
            v-hasPermi="['channel:time-entry:delete']"
            >删除</el-button
          >
        </template>
      </el-table-column>
      <template #empty><el-empty description="本周还没有投入记录" :image-size="80" /></template>
    </el-table>
  </ContentWrap>

  <Drawer v-model="visible" title="登记时间投入" width="440px">
    <el-form :model="form" label-width="90px">
      <el-form-item label="用户">
        <UserSelect v-model="form.userId" placeholder="留空即当前用户" />
      </el-form-item>
      <el-form-item label="周内日期">
        <el-date-picker
          v-model="form.weekStart"
          type="date"
          value-format="YYYY-MM-DD"
          class="!w-full"
        />
      </el-form-item>
      <el-form-item label="类别" required>
        <el-select v-model="form.category" class="!w-full">
          <el-option
            v-for="item in TIME_ENTRY_CATEGORIES"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="小时" required>
        <el-input v-model="form.hours" />
      </el-form-item>
      <el-form-item label="备注">
        <el-input v-model="form.remark" maxlength="500" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import {
  TimeEntry,
  TimeEntryApi,
  TimeEntrySummary,
  TIME_ENTRY_CATEGORIES,
  timeEntryCategoryLabel
} from '@/api/channel/timeentry'
import UserSelect from '../components/UserSelect.vue'
import { formatMoneyExact } from '../components/useChannelFormat'

defineOptions({ name: 'ChannelTimeEntry' })

const message = useMessage()
const week = ref(new Date().toISOString().slice(0, 10))
/** 实际统计的范围：选周内任意一天都归到那一周（周一起，周日止），这里写出来免得误解 */
const weekRange = computed(() => {
  const picked = week.value
  if (!picked) return ''
  const d = new Date(picked + 'T00:00:00')
  if (Number.isNaN(d.getTime())) return ''
  const dow = (d.getDay() + 6) % 7
  const start = new Date(d)
  start.setDate(d.getDate() - dow)
  const end = new Date(start)
  end.setDate(start.getDate() + 6)
  const fmt = (x: Date) => `${x.getMonth() + 1}-${String(x.getDate()).padStart(2, '0')}`
  return `统计这一周：${fmt(start)} ~ ${fmt(end)}`
})
const list = ref<TimeEntry[]>([])
const summary = ref<TimeEntrySummary | null>(null)
const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const visible = ref(false)
const saving = ref(false)
const form = reactive<TimeEntry>({
  userId: null,
  weekStart: week.value,
  hours: '',
  category: 'follow_up',
  remark: ''
})

const load = async () => {
  loading.value = true
  try {
    list.value = await TimeEntryApi.list({ week: week.value })
    summary.value = await TimeEntryApi.summary(week.value)
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

const openForm = () => {
  Object.assign(form, {
    userId: null,
    weekStart: week.value,
    hours: '',
    category: 'follow_up',
    remark: ''
  })
  visible.value = true
}

const submit = async () => {
  const hours = Number(String(form.hours).replace(/,/g, ''))
  if (Number.isNaN(hours) || hours < 0) {
    message.warning('请填写不小于 0 的小时数')
    return
  }
  saving.value = true
  try {
    await TimeEntryApi.create({ ...form, hours })
    message.success('已登记')
    visible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

const remove = async (row: TimeEntry) => {
  await message.dangerConfirm('删除后这条投入记录不再计入工时统计，不可恢复。', {
    title: '删除这条投入记录？',
    action: '删除'
  })
  await TimeEntryApi.remove(row.id!)
  message.success('已删除')
  await load()
}

onMounted(load)
</script>
