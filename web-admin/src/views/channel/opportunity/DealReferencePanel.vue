<template>
  <div v-loading="loading" class="deal-ref">
    <div class="deal-ref__head">
      <b>接单参考</b>
      <span class="deal-ref__muted">按这个渠道的历史数据算，只做参考</span>
    </div>

    <div class="deal-ref__grid">
      <!-- 15. 报价建议 -->
      <div class="deal-ref__item">
        <div class="deal-ref__label">建议报价</div>
        <template v-if="advice?.suggestedPrice != null">
          <div class="deal-ref__value is-primary">{{
            formatMoneyExact(advice.suggestedPrice)
          }}</div>
          <div class="deal-ref__muted">
            区间 {{ formatMoneyExact(advice.suggestedLow) }} ~
            {{ formatMoneyExact(advice.suggestedHigh) }} · 同渠道
            {{ advice.sampleCount }} 个项目平均压价
            {{ percent(advice.avgCutRate) }}
          </div>
        </template>
        <div v-else class="deal-ref__muted">{{ advice?.notes || '同渠道历史样本不足' }}</div>
      </div>

      <!-- 39. 项目风险分 -->
      <div class="deal-ref__item">
        <div class="deal-ref__label">风险</div>
        <template v-if="risk">
          <div class="deal-ref__value">
            <el-tag size="small" :type="projectRiskLevel(risk.level).type">{{
              projectRiskLevel(risk.level).label
            }}</el-tag>
            {{ Math.round(Number(risk.score)) }} 分
          </div>
          <div class="deal-ref__muted">{{ risk.reason || '—' }}</div>
        </template>
        <div v-else class="deal-ref__muted">已丢单或不计欠款，不评分</div>
      </div>

      <!-- 34. 成本价校准 -->
      <div class="deal-ref__item">
        <div class="deal-ref__label">成本价偏差</div>
        <template v-if="calibration && calibration.sampleCount > 0">
          <div
            class="deal-ref__value"
            :class="{ 'is-danger': Number(calibration.avgDeviationRate) > 0 }"
          >
            {{ signedPercent(calibration.avgDeviationRate) }}
          </div>
          <div class="deal-ref__muted">
            该渠道 {{ calibration.sampleCount }} 个项目实际成本相对报价成本的平均偏差
          </div>
        </template>
        <div v-else class="deal-ref__muted">还没有登记过实际成本</div>
      </div>
    </div>

    <!-- 50. 合作底线 -->
    <div v-if="warnings.length" class="deal-ref__warn">
      <div v-for="(item, index) in warnings" :key="index">
        <Icon icon="ep:warning" class="mr-4px" />{{ item }}
      </div>
    </div>

    <!-- 55. 相似项目 -->
    <div v-if="similar.length" class="deal-ref__similar">
      <div class="deal-ref__label">相似项目</div>
      <div v-for="item in similar" :key="item.opportunityId" class="deal-ref__row">
        <span class="deal-ref__name">{{ item.name }}</span>
        <span class="deal-ref__muted">{{ item.channelName || '未指定渠道' }}</span>
        <span>成本 {{ formatMoneyExact(item.costPrice) }}</span>
        <span>约定 {{ formatMoneyExact(item.agreedPrice) }}</span>
        <span>合同 {{ formatMoneyExact(item.contractAmount) }}</span>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { QuoteAdvice, QuoteAdviceApi } from '@/api/channel/quoteadvice'
import { SimilarProject, SimilarProjectApi } from '@/api/channel/similarproject'
import { CostCalibration, CostCalibrationApi } from '@/api/channel/costcalibration'
import { ProjectRisk, ProjectRiskApi, projectRiskLevel } from '@/api/channel/projectrisk'
import { DebtApi } from '@/api/channel/debt'
import { formatMoneyExact } from '../components/useChannelFormat'

/**
 * 商机详情「报价」页签里的接单参考：把报价建议、风险分、成本价校准、合作底线、相似项目放在一处，
 * 报价前看一眼即可，不再分散在各自的菜单页。
 */
defineOptions({ name: 'ChannelDealReferencePanel' })

const props = defineProps<{
  opportunityId: number
  channelPartyId?: number | null
  costPrice?: number | null
  agreedPrice?: number | null
  contractAmount?: number | null
}>()

const loading = ref(false)
const advice = ref<QuoteAdvice>()
const risk = ref<ProjectRisk | null>(null)
const calibration = ref<CostCalibration>()
const warnings = ref<string[]>([])
const similar = ref<SimilarProject[]>([])

const percent = (value?: number | null) =>
  value == null ? '—' : (Number(value) * 100).toFixed(1) + '%'
const signedPercent = (value?: number | null) =>
  value == null ? '—' : (Number(value) > 0 ? '+' : '') + (Number(value) * 100).toFixed(1) + '%'

const safe = <T,>(promise: Promise<T>, fallback: T) => promise.catch(() => fallback)

const load = async () => {
  loading.value = true
  try {
    const channel = props.channelPartyId || undefined
    const [a, r, c, s, sim] = await Promise.all([
      safe(QuoteAdviceApi.opportunity(props.opportunityId), undefined),
      safe(ProjectRiskApi.get(props.opportunityId), null),
      channel ? safe(CostCalibrationApi.get(channel), undefined) : Promise.resolve(undefined),
      safe(
        DebtApi.simulate({
          opportunityId: props.opportunityId,
          channelPartyId: channel,
          costPrice: props.costPrice,
          agreedPrice: props.agreedPrice,
          expectedContractAmount: props.contractAmount
        }),
        undefined
      ),
      safe(SimilarProjectApi.list(props.opportunityId), [] as SimilarProject[])
    ])
    advice.value = a
    risk.value = r
    calibration.value = c
    warnings.value = s?.warnings ?? []
    similar.value = sim.slice(0, 5)
  } finally {
    loading.value = false
  }
}

watch(() => [props.opportunityId, props.costPrice, props.agreedPrice], load, { immediate: true })
</script>

<style scoped>
.deal-ref {
  margin-bottom: 12px;
  padding: 10px 12px;
  border-radius: 8px;
  background: var(--el-fill-color-light);
}

.deal-ref__head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin-bottom: 8px;
  font-size: 13px;
}

.deal-ref__grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(200px, 1fr));
  gap: 12px;
}

.deal-ref__label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.deal-ref__value {
  margin: 2px 0;
  font-size: 16px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.deal-ref__value.is-primary {
  color: var(--el-color-primary);
}

.deal-ref__value.is-danger {
  color: var(--el-color-danger);
}

.deal-ref__muted {
  font-size: 12px;
  line-height: 1.5;
  color: var(--el-text-color-secondary);
}

.deal-ref__warn {
  margin-top: 8px;
  font-size: 12px;
  line-height: 1.7;
  color: var(--el-color-warning-dark-2);
}

.deal-ref__similar {
  margin-top: 10px;
}

.deal-ref__row {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  padding: 4px 0;
  font-size: 12px;
  border-top: 1px solid var(--el-border-color-extra-light);
}

.deal-ref__name {
  min-width: 160px;
  font-weight: 500;
}
</style>
