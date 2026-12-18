<template>
  <ContentWrap>
    <div class="mb-12px flex flex-wrap items-center gap-8px">
      <el-date-picker
        v-model="year"
        type="year"
        value-format="YYYY"
        placeholder="选择年度"
        class="!w-160px"
      />
      <el-button
        type="primary"
        :loading="freezing"
        v-hasPermi="['channel:year-snapshot:freeze']"
        @click="freeze"
      >
        <Icon icon="ep:snowflake" class="mr-5px" /> 冻结该年度
      </el-button>
      <el-button @click="getList"> <Icon icon="ep:refresh" class="mr-5px" /> 刷新 </el-button>
      <span class="text-13px text-[var(--el-text-color-secondary)]"
        >每年年末冻结后，合同、回款、欠款口径不再变化。</span
      >
    </div>
    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table v-else v-loading="loading" :data="list" :stripe="true">
      <el-table-column label="年度" prop="year" width="90" />
      <el-table-column label="合同额" align="right" class-name="money-col" min-width="140">
        <template #default="{ row }">{{ formatMoneyExact(row.contractAmount) }}</template>
      </el-table-column>
      <el-table-column label="回款额" align="right" class-name="money-col" min-width="140">
        <template #default="{ row }">{{ formatMoneyExact(row.receivedAmount) }}</template>
      </el-table-column>
      <el-table-column label="未收" align="right" class-name="money-col" min-width="140">
        <template #default="{ row }">{{ formatMoneyExact(row.unpaidAmount) }}</template>
      </el-table-column>
      <el-table-column label="电信欠款" align="right" class-name="money-col" min-width="140">
        <template #default="{ row }">{{ formatMoneyExact(row.outstandingAmount) }}</template>
      </el-table-column>
      <el-table-column label="冻结时间" min-width="170">
        <template #default="{ row }">{{ formatDateTime(row.freezeTime) }}</template>
      </el-table-column>
      <el-table-column label="冻结人" prop="creator" width="120" />
      <!-- 跨年对比要一眼看出涨跌：同列的「较上年」小字比另做图表更省地方 -->
      <el-table-column
        label="合同额（较上年）"
        align="right"
        class-name="money-col"
        min-width="170"
      >
        <template #default="{ row, $index }">
          <div>{{ formatMoneyExact(row.contractAmount) }}</div>
          <div v-if="yoyText(row.contractAmount, $index)" class="snap-yoy">
            {{ yoyText(row.contractAmount, $index) }}
          </div>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty description="还没有年度快照，选择年度后点「冻结该年度」" :image-size="80" />
      </template>
    </el-table>
  </ContentWrap>
</template>

<script setup lang="ts">
import { YearSnapshot, YearSnapshotApi } from '@/api/channel/yearsnapshot'
import { formatDateTime, formatMoneyExact } from '../components/useChannelFormat'

defineOptions({ name: 'ChannelYearSnapshot' })

const message = useMessage()
/**
 * 与「上一条快照」（表里上一行，按年度倒序即为上一年）比增减。
 * 按分求差再换算，避免 0.01 尾差把「持平」写成涨一点。
 * 没有上一年或上一年为 0 时不比较（除以 0 没有意义）。
 */
const yoyText = (value?: number | string | null, index?: number): string => {
  if (index == null || index <= 0) return ''
  const prev = Number(list.value[index - 1]?.contractAmount ?? 0)
  const now = Number(value ?? 0)
  if (!prev) return ''
  const diff = Math.round(now * 100) - Math.round(prev * 100)
  if (diff === 0) return '与上年持平'
  const pct = ((diff / 100 / prev) * 100).toFixed(1)
  return `${diff > 0 ? '+' : ''}${pct}% 较上年`
}

const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const freezing = ref(false)
const year = ref<string>(String(new Date().getFullYear()))
const list = ref<YearSnapshot[]>([])

const getList = async () => {
  loading.value = true
  try {
    list.value = await YearSnapshotApi.list()
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

const freeze = async () => {
  if (!year.value) {
    message.warning('请选择年度')
    return
  }
  await message.dangerConfirm(
    '冻结后按当前口径把这一年的合同、回款、欠款数字存档，之后业务改动不再改变这个快照；重复冻结会覆盖上一次。',
    {
      title: `冻结 ${year.value} 年度的合同、回款、欠款口径？`,
      action: '冻结'
    }
  )
  freezing.value = true
  try {
    await YearSnapshotApi.freeze(Number(year.value))
    message.success('已冻结')
    await getList()
  } finally {
    freezing.value = false
  }
}

onMounted(getList)
</script>

<style lang="scss" scoped>
.snap-yoy {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}

/* R7-15：金额列右对齐 + 等宽数字 */
:deep(.money-col .cell) {
  font-variant-numeric: tabular-nums;
}
</style>
