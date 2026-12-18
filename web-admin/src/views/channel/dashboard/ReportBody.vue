<template>
  <div v-loading="loading" class="report">
    <!-- 今天：每日一句话简报 -->
    <template v-if="mode === 'day'">
      <div class="report__text">{{ daily?.content || '今天没有到期的回款、承诺或时效提醒。' }}</div>
    </template>

    <!-- 本月：月度复盘 -->
    <template v-else-if="mode === 'month'">
      <div class="report__bar">
        <el-date-picker
          v-model="month"
          type="month"
          value-format="YYYY-MM"
          class="!w-130px"
          @change="load"
        />
        <span v-if="monthly?.saved" class="report__muted"
          >已存档 {{ fmt(monthly.createTime) }}</span
        >
        <el-button
          v-else-if="monthly"
          size="small"
          v-hasPermi="['channel:debt:create']"
          @click="saveMonthly"
        >
          存档这份复盘
        </el-button>
      </div>
      <div v-if="monthly" class="report__nums">
        <span
          >签约 <b>{{ monthly.signedCount }}</b> 个 /
          <b>{{ formatMoneyExact(monthly.signedAmount) }}</b></span
        >
        <span
          >回款 <b>{{ formatMoneyExact(monthly.receivedAmount) }}</b></span
        >
        <span
          >电信还款 <b>{{ formatMoneyExact(monthly.repaymentAmount) }}</b></span
        >
        <span>
          欠款 <b>{{ formatMoneyExact(monthly.debtCurrent) }}</b>
          <em v-if="monthly.debtChange"
            >{{ Number(monthly.debtChange) > 0 ? '+' : ''
            }}{{ formatMoneyExact(monthly.debtChange) }}</em
          >
        </span>
      </div>
      <div class="report__text">{{ monthly?.content }}</div>
    </template>

    <!-- 本年：年终总结 + 年度结账 -->
    <template v-else-if="mode === 'year'">
      <div class="report__bar">
        <el-date-picker
          v-model="year"
          type="year"
          value-format="YYYY"
          class="!w-110px"
          @change="load"
        />
        <span v-if="snapshot" class="report__muted">
          已结账 {{ fmt(snapshot.freezeTime) }}：合同
          {{ formatMoneyExact(snapshot.contractAmount) }} · 已收
          {{ formatMoneyExact(snapshot.receivedAmount) }} · 欠款
          {{ formatMoneyExact(snapshot.outstandingAmount) }}（口径已冻结）
        </span>
        <el-button
          v-else-if="checkPermi(['channel:year-snapshot:freeze'])"
          size="small"
          @click="freezeYear"
        >
          年度结账（冻结口径）
        </el-button>
      </div>
      <div class="report__text">{{ yearly?.reportText }}</div>
    </template>

    <!-- 回看某天 -->
    <template v-else-if="mode === 'at'">
      <div class="report__bar">
        <el-date-picker
          v-model="date"
          type="date"
          value-format="YYYY-MM-DD"
          class="!w-150px"
          @change="load"
        />
      </div>
      <div v-if="stateAt" class="report__nums">
        <span
          >商机 <b>{{ stateAt.totalCount }}</b> 个</span
        >
        <span v-for="(count, stage) in stateAt.stageCounts" :key="stage">
          {{ STAGE[stage] || stage }} <b>{{ count }}</b>
        </span>
        <span
          >已签合同 <b>{{ formatMoneyExact(stateAt.contractAmount) }}</b></span
        >
      </div>
      <div v-if="stateAt?.note" class="report__muted">{{ stateAt.note }}</div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { DailyBrief, DailyBriefApi } from '@/api/channel/dailybrief'
import { MonthlyReview, MonthlyReviewApi } from '@/api/channel/monthlyreview'
import { YearSummary, YearSummaryApi } from '@/api/channel/yearsummary'
import { YearSnapshot, YearSnapshotApi } from '@/api/channel/yearsnapshot'
import { StateAt, StateAtApi } from '@/api/channel/stateat'
import { checkPermi } from '@/utils/permission'
import { formatDateTime, formatMoneyExact } from '../components/useChannelFormat'

/**
 * 看板「报告」卡片除本周外的内容：今天的简报、月度复盘、年终总结与年度结账、回看某一天。
 * 原来是五个独立菜单页，现在都在看板上切换。
 */
defineOptions({ name: 'ChannelReportBody' })

const props = defineProps<{ mode: 'day' | 'month' | 'year' | 'at' }>()
const message = useMessage()

const STAGE: Record<string, string> = {
  new: '新建',
  discovery: '需求了解',
  proposal: '方案',
  quotation: '报价',
  negotiation: '谈判',
  won: '赢单',
  lost: '丢单'
}

const pad = (n: number) => String(n).padStart(2, '0')
const now = new Date()
const loading = ref(false)
const month = ref(`${now.getFullYear()}-${pad(now.getMonth() + 1)}`)
const year = ref(String(now.getFullYear()))
const date = ref(`${now.getFullYear()}-${pad(now.getMonth() + 1)}-01`)
const daily = ref<DailyBrief>()
const monthly = ref<MonthlyReview>()
const yearly = ref<YearSummary>()
const snapshot = ref<YearSnapshot | null>(null)
const stateAt = ref<StateAt>()

/** 结账时间：走统一 formatDateTime，兼容 epoch 毫秒与日期串，绝不显示毫秒数字 */
const fmt = (value?: string | number | null) =>
  value === undefined || value === null || value === '' ? '' : formatDateTime(value)

const load = async () => {
  loading.value = true
  try {
    if (props.mode === 'day') daily.value = await DailyBriefApi.today()
    else if (props.mode === 'month') monthly.value = await MonthlyReviewApi.get(month.value)
    else if (props.mode === 'year') {
      const y = Number(year.value)
      const [summary, snap] = await Promise.all([
        YearSummaryApi.get(y),
        YearSnapshotApi.get(y).catch(() => null)
      ])
      yearly.value = summary
      snapshot.value = snap
    } else if (props.mode === 'at') stateAt.value = await StateAtApi.get(date.value)
  } finally {
    loading.value = false
  }
}
watch(() => props.mode, load, { immediate: true })

/** 给看板的「复制文字版」用 */
const text = () => {
  if (props.mode === 'day') return daily.value?.content || ''
  if (props.mode === 'month') return monthly.value?.content || ''
  if (props.mode === 'year') return yearly.value?.reportText || ''
  return ''
}
defineExpose({ text })

const saveMonthly = async () => {
  monthly.value = await MonthlyReviewApi.generate(month.value)
  message.success('已存档')
}

const freezeYear = async () => {
  await message.dangerConfirm(
    '冻结后按当前口径把这一年的合同、回款、欠款数字存档，历史数字不再随改动变化；重复冻结会覆盖上一次。',
    {
      title: `冻结 ${year.value} 年的合同、回款、欠款口径？`,
      action: '冻结'
    }
  )
  snapshot.value = await YearSnapshotApi.freeze(Number(year.value))
  message.success('已结账')
}
</script>

<style scoped>
.report__bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-bottom: 10px;
}

.report__nums {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 18px;
  margin-bottom: 8px;
  font-size: 13px;
}

.report__nums b {
  font-variant-numeric: tabular-nums;
}

.report__nums em {
  margin-left: 4px;
  font-style: normal;
  color: var(--el-text-color-secondary);
}

.report__text {
  font-size: 13px;
  line-height: 1.8;
  white-space: pre-wrap;
}

.report__muted {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
