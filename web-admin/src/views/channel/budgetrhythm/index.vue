<template>
  <ContentWrap>
    <div class="mb-12px flex flex-wrap items-center gap-8px">
      <ChannelPartySelect v-model="partyId" placeholder="从名录选最终客户" class="!w-220px" />
      <el-input
        v-model="customerName"
        placeholder="或直接输入客户名称"
        clearable
        class="!w-200px"
        @keyup.enter="getData"
      />
      <el-button type="primary" @click="getData">
        <Icon icon="ep:search" class="mr-5px" /> 查询
      </el-button>
    </div>
    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table v-else v-loading="loading" :data="buckets" :stripe="true">
      <el-table-column label="月份" width="80">
        <template #default="{ row }">{{ row.month }} 月</template>
      </el-table-column>
      <el-table-column label="签约数" width="110">
        <template #default="{ row }">
          {{ row.signCount }}
          <!-- 光有数字看不出自己习惯在几月签单：最高的那几个月标一下 -->
          <el-tag v-if="peakMonths.includes(row.month)" size="small" type="info" class="ml-4px"
            >签得最多</el-tag
          >
        </template>
      </el-table-column>
      <el-table-column label="签约额" align="right" class-name="ch-num" min-width="150">
        <template #default="{ row }">{{ formatMoneyExact(row.signAmount) }}</template>
      </el-table-column>
      <el-table-column label="最终客户付款笔数" width="170">
        <template #default="{ row }">
          {{ row.paymentCount }}
          <!-- 光有笔数看不出钱多不多：平均每笔写清楚，方便判断是不是小单凑数 -->
          <div v-if="Number(row.paymentCount) > 0" class="pay-avg">
            均 {{ formatMoneyExact(paymentAvg(row)) }}
          </div>
        </template>
      </el-table-column>
      <el-table-column label="付款额" align="right" class-name="ch-num" min-width="150">
        <template #default="{ row }">{{ formatMoneyExact(row.paymentAmount) }}</template>
      </el-table-column>
      <el-table-column label="签约节奏" min-width="200">
        <template #default="{ row }">
          <div class="bar-track">
            <div class="bar" :style="{ width: barWidth(row.signAmount) }"></div>
          </div>
        </template>
      </el-table-column>
    </el-table>
  </ContentWrap>
</template>

<script setup lang="ts">
import { BudgetRhythmApi, BudgetRhythmBucket } from '@/api/channel/budgetrhythm'
import ChannelPartySelect from '../debt/PartySelect.vue'
import { formatMoneyExact } from '../components/useChannelFormat'

defineOptions({ name: 'ChannelBudgetRhythm' })

const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const partyId = ref<number | null>(null)
const customerName = ref('')
const buckets = ref<BudgetRhythmBucket[]>([])

const maxSign = computed(() =>
  buckets.value.reduce((max, item) => Math.max(max, Number(item.signAmount) || 0), 0)
)

/** 签约额最高的月份（并列都算）：看客户的签单节奏用 */
// 该月最终客户平均每笔付款额；没有笔数返回 null（不显示），避免除 0
const paymentAvg = (row: BudgetRhythmBucket): string | null => {
  const count = Number(row.paymentCount ?? 0)
  if (!count) return null
  return (Math.round(Number(row.paymentAmount ?? 0) * 100) / count / 100).toFixed(2)
}

const peakMonths = computed(() => {
  if (!maxSign.value) return [] as number[]
  return buckets.value
    .filter((item) => Number(item.signAmount) === maxSign.value)
    .map((item) => item.month)
})

const barWidth = (amount: number) => {
  if (!maxSign.value) return '0%'
  return `${Math.max(2, Math.round(((Number(amount) || 0) / maxSign.value) * 100))}%`
}

const getData = async () => {
  loading.value = true
  try {
    buckets.value = await BudgetRhythmApi.rhythm({
      partyId: partyId.value ?? undefined,
      customerName: customerName.value || undefined
    })
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

onMounted(getData)
</script>

<style scoped>
.bar-track {
  height: 10px;
  border-radius: 5px;
  background: var(--el-fill-color-light);
  overflow: hidden;
}
.bar {
  height: 100%;
  border-radius: 5px;
  background: var(--el-color-primary);
}
</style>

<style lang="scss" scoped>
.pay-avg {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}
</style>
