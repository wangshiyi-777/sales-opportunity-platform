<template>
  <ContentWrap>
    <div class="mb-8px flex items-center justify-between">
      <div class="flex items-center gap-8px">
        <el-date-picker
          v-model="year"
          type="year"
          value-format="YYYY"
          placeholder="选择年度"
          class="!w-140px"
        />
        <el-button type="primary" @click="loadPerformance">查询业绩</el-button>
      </div>
      <el-button
        type="primary"
        plain
        @click="openRule()"
        v-hasPermi="['channel:commission-rule:create']"
      >
        <Icon icon="ep:plus" class="mr-5px" />新增提成规则
      </el-button>
    </div>
    <el-table v-loading="performanceLoading" :data="performance" :stripe="true">
      <el-table-column label="用户" min-width="140">
        <template #default="{ row }">{{ row.userName || row.userId }}</template>
      </el-table-column>
      <el-table-column label="回款额" min-width="150" align="right">
        <template #default="{ row }">{{ formatMoneyExact(row.receiptAmount) }}</template>
      </el-table-column>
      <el-table-column label="合同额" min-width="150" align="right">
        <template #default="{ row }">{{ formatMoneyExact(row.contractAmount) }}</template>
      </el-table-column>
      <el-table-column label="提成基数" min-width="130">
        <template #default="{ row }">{{ row.base ? CommissionBaseLabel[row.base] : '—' }}</template>
      </el-table-column>
      <el-table-column label="提成比例" min-width="110" align="right">
        <template #default="{ row }">{{
          row.rate == null ? '—' : (Number(row.rate) * 100).toFixed(2) + '%'
        }}</template>
      </el-table-column>
      <el-table-column label="提成额" min-width="140" align="right">
        <template #default="{ row }">{{
          row.commissionAmount == null ? '—' : formatMoneyExact(row.commissionAmount)
        }}</template>
      </el-table-column>
      <template #empty><el-empty description="暂无业绩数据" :image-size="80" /></template>
    </el-table>
    <!-- 合计放在表下方：算提成的人要的是总额，不是逐行相加 -->
    <div v-if="performance.length" class="perf-total">
      <span>合计 · {{ performance.length }} 人</span>
      <span class="perf-total__item"
        >回款额 <b>{{ formatWan(totalOf('receiptAmount')) }}</b></span
      >
      <span class="perf-total__item"
        >合同额 <b>{{ formatWan(totalOf('contractAmount')) }}</b></span
      >
      <span class="perf-total__item"
        >提成 <b>{{ formatWan(totalOf('commissionAmount')) }}</b></span
      >
    </div>
  </ContentWrap>

  <ContentWrap>
    <div class="mb-8px font-600">提成规则（用户为空即默认规则，对所有用户生效）</div>
    <el-table v-loading="ruleLoading" :data="rules" :stripe="true">
      <el-table-column label="用户" min-width="150">
        <template #default="{ row }">{{ row.userName || '默认规则' }}</template>
      </el-table-column>
      <el-table-column label="提成基数" min-width="130">
        <template #default="{ row }">{{ CommissionBaseLabel[row.base] || row.base }}</template>
      </el-table-column>
      <el-table-column label="提成比例" min-width="110" align="right">
        <template #default="{ row }">{{ (Number(row.rate) * 100).toFixed(2) + '%' }}</template>
      </el-table-column>
      <el-table-column label="说明" prop="remark" min-width="200" show-overflow-tooltip />
      <el-table-column label="操作" width="140" align="center" fixed="right">
        <template #default="{ row }">
          <el-button
            link
            type="primary"
            @click="openRule(row)"
            v-hasPermi="['channel:commission-rule:update']"
            >编辑</el-button
          >
          <el-button
            link
            type="danger"
            @click="removeRule(row)"
            v-hasPermi="['channel:commission-rule:delete']"
            >删除</el-button
          >
        </template>
      </el-table-column>
      <template #empty><el-empty description="还没有提成规则" :image-size="80" /></template>
    </el-table>
  </ContentWrap>

  <Drawer v-model="ruleVisible" title="提成规则" width="480px">
    <el-form :model="ruleForm" label-width="90px">
      <el-form-item label="用户">
        <UserSelect v-model="ruleForm.userId" placeholder="留空即默认规则" />
      </el-form-item>
      <el-form-item label="提成基数" required>
        <el-select v-model="ruleForm.base" class="!w-full">
          <el-option label="回款额" value="receipt" />
          <el-option label="合同额" value="contract" />
        </el-select>
      </el-form-item>
      <el-form-item label="提成比例" required>
        <el-input v-model="ruleForm.rate">
          <template #append>%</template>
        </el-input>
      </el-form-item>
      <el-form-item label="说明">
        <el-input v-model="ruleForm.remark" maxlength="500" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="ruleVisible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submitRule">保存</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import {
  CommissionRule,
  CommissionRuleApi,
  CommissionBaseLabel,
  PerformanceApi,
  PerformanceSummary
} from '@/api/channel/performance'
import UserSelect from '../components/UserSelect.vue'
import { formatMoneyExact, formatWan, sumAmounts } from '../components/useChannelFormat'

defineOptions({ name: 'ChannelPerformance' })

const message = useMessage()
const year = ref(String(new Date().getFullYear()))
const performance = ref<PerformanceSummary[]>([])
const performanceLoading = ref(false)

// 按分累加：几行带小数的提成加起来不能差 1 分
const totalOf = (key: 'receiptAmount' | 'contractAmount' | 'commissionAmount'): number =>
  sumAmounts(performance.value.map((row: any) => row[key]))

const rules = ref<CommissionRule[]>([])
const ruleLoading = ref(false)
const ruleVisible = ref(false)
const saving = ref(false)
const ruleForm = reactive<CommissionRule>({ userId: null, rate: '', base: 'receipt', remark: '' })

const loadPerformance = async () => {
  performanceLoading.value = true
  try {
    performance.value = await PerformanceApi.summary({ year: Number(year.value) })
  } finally {
    performanceLoading.value = false
  }
}

const getRules = async () => {
  ruleLoading.value = true
  try {
    rules.value = await CommissionRuleApi.list()
  } finally {
    ruleLoading.value = false
  }
}

const openRule = (row?: CommissionRule) => {
  Object.assign(ruleForm, {
    id: row?.id,
    userId: row?.userId ?? null,
    base: row?.base ?? 'receipt',
    rate: row ? String(Number(row.rate) * 100) : '',
    remark: row?.remark ?? ''
  })
  ruleVisible.value = true
}

const submitRule = async () => {
  const percent = Number(String(ruleForm.rate).replace(/,/g, ''))
  if (Number.isNaN(percent) || percent < 0 || percent > 100) {
    message.warning('请填写 0 到 100 之间的提成比例')
    return
  }
  saving.value = true
  try {
    const data: CommissionRule = { ...ruleForm, rate: percent / 100 }
    if (ruleForm.id) await CommissionRuleApi.update(data)
    else await CommissionRuleApi.create(data)
    message.success('已保存')
    ruleVisible.value = false
    await getRules()
    await loadPerformance()
  } finally {
    saving.value = false
  }
}

const removeRule = async (row: CommissionRule) => {
  await message.dangerConfirm(`删除后「${row.userName || '默认规则'}」这条提成规则不可恢复。`, {
    title: `删除提成规则「${row.userName || '默认规则'}」？`,
    action: '删除'
  })
  await CommissionRuleApi.remove(row.id!)
  message.success('已删除')
  await getRules()
  await loadPerformance()
}

onMounted(() => {
  loadPerformance()
  getRules()
})
</script>

<style lang="scss" scoped>
.perf-total {
  display: flex;
  gap: 24px;
  padding: 8px 12px;
  font-size: 13px;
  color: var(--el-text-color-regular);
  border-top: 1px solid var(--el-border-color-lighter);
  font-variant-numeric: tabular-nums;
}

.perf-total__item b {
  font-weight: 600;
}
</style>
