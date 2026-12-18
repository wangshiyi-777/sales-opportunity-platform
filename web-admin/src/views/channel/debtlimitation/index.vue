<template>
  <ContentWrap>
    <div class="mb-8px text-13px text-[var(--el-text-color-secondary)]">
      时效参考起点取「欠款产生日、对账确认日、书面承诺日、催款/发函日、最近还款日」中最近的一个，到期参考日
      = 起点 + 3 年；少于 6 个月标红。本条只做提醒，不构成法律意见。
    </div>
    <!-- 先给结论：几家已过参考日、几家临近、涉及多少钱，不用自己逐行数 -->
    <div v-if="!firstLoading && list.length" class="lim-sum" :class="{ 'is-bad': expiredCount > 0 }">
      <span>共 {{ list.length }} 条</span>
      <span v-if="expiredCount > 0" class="is-urgent">已过参考日 {{ expiredCount }} 条</span>
      <span v-if="urgentCount > 0">临近 {{ urgentCount }} 条</span>
      <span>涉及欠款 {{ formatMoneyExact(sumAmounts(list.map((row) => row.owedAmount))) }}</span>
    </div>
    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table v-else v-loading="loading" :data="list" :stripe="true">
      <el-table-column label="渠道" min-width="140">
        <template #default="{ row }">{{ row.channelName || '未指定渠道' }}</template>
      </el-table-column>
      <el-table-column label="涉及欠款" align="right" min-width="110">
        <template #default="{ row }">{{ formatMoneyExact(row.owedAmount) }}</template>
      </el-table-column>
      <el-table-column label="时效起点" prop="startDate" width="120" />
      <el-table-column label="到期参考日" prop="dueDate" width="120" />
      <el-table-column label="剩余" width="120" align="right">
        <template #default="{ row }">
          <!-- 已经过了参考日还写「6 个月」是最误导的一种说法：过期直接写「已过 N 天」 -->
          <span v-if="row.remainingDays != null && row.remainingDays < 0" class="is-urgent">
            已过 {{ -row.remainingDays }} 天
          </span>
          <span v-else-if="row.remainingMonths != null" :class="row.urgent ? 'is-urgent' : ''">
            {{ row.remainingMonths }} 个月
            <template v-if="row.remainingDays != null && row.remainingDays < 60"
              >（{{ row.remainingDays }} 天）</template
            >
          </span>
          <span v-else class="text-[var(--el-text-color-secondary)]">缺日期</span>
        </template>
      </el-table-column>
      <el-table-column label="起点来源" min-width="240">
        <template #default="{ row }">
          <span class="src">{{ sourceText(row) }}</span>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty description="没有需要关注的时效" :image-size="80" />
      </template>
    </el-table>
  </ContentWrap>
</template>

<script setup lang="ts">
import { DebtLimitation, DebtLimitationApi } from '@/api/channel/debtlimitation'
import { formatMoneyExact, sumAmounts } from '../components/useChannelFormat'

defineOptions({ name: 'ChannelDebtLimitation' })

const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<DebtLimitation[]>([])

// 已过参考日 / 临近（不足 6 个月且未过期）各几条
const expiredCount = computed(
  () => list.value.filter((row) => row.remainingDays != null && row.remainingDays < 0).length
)
const urgentCount = computed(
  () => list.value.filter((row) => row.urgent && (row.remainingDays == null || row.remainingDays >= 0)).length
)

const sourceText = (row: DebtLimitation) => {
  const parts: string[] = []
  if (row.debtSince) parts.push(`欠款产生 ${row.debtSince}`)
  if (row.statementConfirmed) parts.push(`对账确认 ${row.statementConfirmed.slice(0, 10)}`)
  if (row.writtenPromise) parts.push(`书面承诺 ${row.writtenPromise}`)
  if (row.lastClaim) parts.push(`催款/发函 ${row.lastClaim}`)
  if (row.lastRepayment) parts.push(`最近还款 ${row.lastRepayment}`)
  return parts.join(' · ') || '无'
}

const getList = async () => {
  loading.value = true
  try {
    list.value = await DebtLimitationApi.summary()
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

onMounted(getList)
</script>

<style scoped>
.is-urgent {
  font-weight: 600;
  color: var(--el-color-danger);
}

.src {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>

<style lang="scss" scoped>
.lim-sum {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  margin-bottom: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}

.lim-sum .is-urgent {
  color: var(--el-color-danger);
}
</style>
