<template>
  <section class="pnl-panel">
    <div v-if="loadFailed" class="pnl-empty">
      成本与利润没加载出来（可能没权限或后端异常）。刷新页面试试，还不行就找管理员。
    </div>
    <div v-else-if="!summary" class="pnl-empty">正在算这一单的成本与利润…</div>
    <template v-else>
    <div v-if="summary.usedManDays != null" class="pnl-labor">
      <div class="pnl-labor__row">
        <span>Codeup 折算投入 {{ summary.usedManDays }} 人天</span>
        <span v-if="summary.budgetManDays != null">预算 {{ summary.budgetManDays }} 人天</span>
        <el-button
          v-if="canSecret && !summary.closed"
          link
          type="primary"
          size="small"
          @click="openCalibrate"
        >
          人工校准
        </el-button>
        <el-tooltip
          v-if="canSecret"
          content="按关联 Codeup 仓库的去重活跃人·日 × 折算系数折算；这里可人工校准覆盖"
          placement="top"
        >
          <Icon icon="ep:question-filled" class="pnl-labor__help" />
        </el-tooltip>
      </div>
      <el-progress
        v-if="percentage != null"
        :percentage="percentage"
        :status="overBudget ? 'exception' : undefined"
      />
    </div>
    <!-- E-72：合同 / 成本 / 已收 三条线同一比例尺 -->
    <PnlThreeLines
      :contract-amount="Number(summary.netIncome ?? 0) + Number(summary.externalCost ?? 0)"
      :received-amount="Number(summary.netCashFlow ?? 0) + Number(summary.externalCost ?? 0)"
      :net-income="Number(summary.netIncome ?? 0)"
      :cost-total="Number(summary.externalCost ?? 0)"
    />
    <div v-if="summary.grossProfit != null" class="pnl-grid">
      <el-descriptions :title="summary.closed ? '合同决算毛利' : '合同预计毛利'" :column="1" border>
        <el-descriptions-item label="合同收入（扣税后）">{{
          formatMoneyExact(summary.netIncome)
        }}</el-descriptions-item>
        <el-descriptions-item label="付给外面的钱">{{
          formatMoneyExact(summary.externalCost)
        }}</el-descriptions-item>
        <el-descriptions-item label="其中手续费">{{
          formatMoneyExact(summary.bankFee)
        }}</el-descriptions-item>
        <el-descriptions-item label="毛利">
          <span class="pnl-gross" :class="{ 'is-loss': Number(summary.grossProfit) < 0 }">{{
            formatMoneyExact(summary.grossProfit)
          }}</span>
          <!-- 负数是一笔亏钱的单，扫一眼就要发现，不用自己去比大小 -->
          <span v-if="Number(summary.grossProfit) < 0" class="pnl-loss">这单预计亏钱</span>
        </el-descriptions-item>
      </el-descriptions>
      <el-descriptions title="钱进出和垫税" :column="1" border>
        <el-descriptions-item label="实际进出（收的减付的）">{{
          formatMoneyExact(summary.netCashFlow)
        }}</el-descriptions-item>
        <el-descriptions-item label="先垫着的税">{{
          formatMoneyExact(summary.taxAdvanceBase)
        }}</el-descriptions-item>
      </el-descriptions>
      <el-descriptions
        v-if="summary.operatingProfit != null"
        title="算上所有成本，这单赚多少"
        :column="1"
        border
      >
        <el-descriptions-item label="渠道还没签的差价">{{
          formatMoneyExact(summary.channelUnsignedGap)
        }}</el-descriptions-item>
        <el-descriptions-item label="通道扣费">{{
          formatMoneyExact(summary.collectionFees)
        }}</el-descriptions-item>
        <el-descriptions-item label="内部研发人力成本">{{
          formatMoneyExact(summary.internalLaborCost)
        }}</el-descriptions-item>
        <el-descriptions-item label="最后赚多少">{{
          formatMoneyExact(summary.operatingProfit)
        }}</el-descriptions-item>
      </el-descriptions>
    </div>

    <!-- 总控人工校准 Codeup 折算人天 -->
    <el-dialog v-model="calibrateVisible" title="人工校准折算人天" width="420px" append-to-body>
      <el-form label-position="top">
        <el-form-item label="校准人天">
          <el-input-number
            v-model="calibrateManDays"
            :min="0"
            :precision="2"
            :step="1"
            :controls="false"
            class="!w-full"
            placeholder="填 0 以上的数字"
          />
        </el-form-item>
        <div class="text-12px text-[var(--el-text-color-secondary)]">
          填写后本项目的人天直接按此值算（单价仍按立项快照）；留空保存则恢复按 Codeup 去重活跃天 ×
          折算系数自动折算。已结项冻结的项目不可再改。
        </div>
      </el-form>
      <template #footer>
        <el-button @click="calibrateVisible = false">取消</el-button>
        <el-button :loading="calibrateSaving" @click="clearAndSave"
          >清空校准（恢复自动折算）</el-button
        >
        <el-button type="primary" :loading="calibrateSaving" @click="saveCalibrate"
          >保存校准</el-button
        >
      </template>
    </el-dialog>
    </template>
  </section>
</template>

<script setup lang="ts">
import request from '@/config/axios'
import { formatMoneyExact } from '../../components/useChannelFormat'
import { useChannelPerm } from '../../components/useChannelPerm'
import PnlThreeLines from './PnlThreeLines.vue'

const props = defineProps<{ projectId?: number }>()
const message = useMessage()
const { canSecret } = useChannelPerm()
interface ProjectPnl {
  closed: boolean
  budgetManDays?: number
  usedManDays?: number
  grossProfit?: number
  netIncome?: number
  externalCost?: number
  bankFee?: number
  netCashFlow?: number
  taxAdvanceBase?: number
  operatingProfit?: number
  channelUnsignedGap?: number
  collectionFees?: number
  internalLaborCost?: number
}
const summary = ref<ProjectPnl>()
/** 拉不到数据时给一行说明，不再整块空白（暗色下曾经整页空壳） */
const loadFailed = ref(false)
const overBudget = computed(
  () => (summary.value?.usedManDays ?? 0) > (summary.value?.budgetManDays ?? 0)
)
const percentage = computed(() => {
  const budget = summary.value?.budgetManDays
  return budget
    ? Math.min(100, Math.round((100 * (summary.value?.usedManDays ?? 0)) / budget))
    : undefined
})
watch(
  () => props.projectId,
  async (id, _, onCleanup) => {
    summary.value = undefined
    loadFailed.value = false
    if (!id) return
    let current = true
    onCleanup(() => {
      current = false
    })
    try {
      const result = await request.get<ProjectPnl>({ url: '/channel/project/pnl', params: { id } })
      if (current) summary.value = result
    } catch {
      // 403 / 后端异常时别整块空白：给一行说人话的失败态
      if (current) loadFailed.value = true
    }
  },
  { immediate: true }
)

/** 总控人工校准 manual_man_days_override：覆盖自动折算的人天 */
const calibrateVisible = ref(false)
const calibrateManDays = ref<number | undefined>(undefined)
const calibrateSaving = ref(false)
const openCalibrate = () => {
  calibrateManDays.value = summary.value?.usedManDays ?? undefined
  calibrateVisible.value = true
}
const doSave = async (manualManDays?: number) => {
  if (!props.projectId) return
  calibrateSaving.value = true
  try {
    await request.put({
      url: '/channel/project/pnl/calibrate-man-days',
      params: { id: props.projectId, manualManDays }
    })
    message.success(manualManDays == null ? '已恢复按 Codeup 自动折算' : '已校准人天')
    calibrateVisible.value = false
    const result = await request.get<ProjectPnl>({
      url: '/channel/project/pnl',
      params: { id: props.projectId }
    })
    summary.value = result
  } finally {
    calibrateSaving.value = false
  }
}
const saveCalibrate = () => {
  if (calibrateManDays.value == null || calibrateManDays.value < 0) {
    message.warning('请填写不小于 0 的校准人天，或点「清空校准」')
    return
  }
  doSave(calibrateManDays.value)
}
const clearAndSave = () => doSave(undefined)
</script>

<style scoped>
.pnl-panel {
  margin-block: 12px;
}

.pnl-empty {
  padding: 20px 14px;
  font-size: 13px;
  line-height: 1.6;
  color: var(--el-text-color-secondary);
  border: 1px dashed var(--el-border-color-lighter);
  border-radius: 8px;
}
.pnl-labor {
  display: grid;
  gap: 8px;
  margin-bottom: 14px;
}
.pnl-labor__row {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 13px;
}
.pnl-labor__help {
  color: var(--el-text-color-secondary);
  cursor: help;
}
.pnl-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(240px, 1fr));
  gap: 12px;
}

.pnl-gross {
  font-variant-numeric: tabular-nums;
}

.pnl-gross.is-loss {
  color: var(--el-color-danger);
  font-weight: 600;
}

.pnl-loss {
  margin-left: 6px;
  color: var(--el-color-danger);
  font-size: 12px;
}
</style>
