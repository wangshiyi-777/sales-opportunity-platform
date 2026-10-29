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
      <el-table-column label="合同额" min-width="140">
        <template #default="{ row }">{{ formatAmount(row.contractAmount, '') }}</template>
      </el-table-column>
      <el-table-column label="回款额" min-width="140">
        <template #default="{ row }">{{ formatAmount(row.receivedAmount, '') }}</template>
      </el-table-column>
      <el-table-column label="未收" min-width="140">
        <template #default="{ row }">{{ formatAmount(row.unpaidAmount, '') }}</template>
      </el-table-column>
      <el-table-column label="电信欠款" min-width="140">
        <template #default="{ row }">{{ formatAmount(row.outstandingAmount, '') }}</template>
      </el-table-column>
      <el-table-column label="冻结时间" prop="freezeTime" min-width="170" />
      <el-table-column label="冻结人" prop="creator" width="120" />
      <template #empty>
        <el-empty description="还没有年度快照，选择年度后点「冻结该年度」" :image-size="80" />
      </template>
    </el-table>
  </ContentWrap>
</template>

<script setup lang="ts">
import { YearSnapshot, YearSnapshotApi } from '@/api/channel/yearsnapshot'
import { formatAmount } from '../components/useChannelFormat'

defineOptions({ name: 'ChannelYearSnapshot' })

const message = useMessage()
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
