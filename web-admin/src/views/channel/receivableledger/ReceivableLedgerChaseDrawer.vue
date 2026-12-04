<template>
  <el-drawer
    v-model="visible"
    :title="title"
    size="560px"
    class="chase-drawer"
    @closed="reset"
  >
    <div v-loading="loading" class="chase">
      <template v-if="draft && Number(draft.amount) > 0">
        <!-- 事实区：只列账本里真实存在的数字，不堆图表 -->
        <div class="chase__facts">
          <div class="chase__fact">
            <span class="chase__fact-label">项目</span>
            <span class="chase__fact-value">{{ draft.opportunityName || '—' }}</span>
          </div>
          <div class="chase__fact">
            <span class="chase__fact-label">这次要催</span>
            <span class="chase__fact-value is-num">
              {{ formatWan(draft.amount) }}
              <!-- 催款要能报准数：万元缩写之外给出精确到分的金额 -->
              <span class="chase__muted">（{{ formatMoneyExact(draft.amount) }}）</span>
            </span>
          </div>
          <div class="chase__fact">
            <span class="chase__fact-label">对应期次</span>
            <span class="chase__fact-value">{{
              draft.installments?.length
                ? draft.installments.join('、')
                : draft.kind === 'arrears'
                  ? '已开票未收'
                  : draft.kind === 'signed_not_invoiced'
                    ? '整份合同未开票'
                    : '—'
            }}</span>
          </div>
          <div class="chase__fact">
            <span class="chase__fact-label">到期情况</span>
            <span class="chase__fact-value">{{
              dueText(draft.overdueDays, draft.kind)
            }}</span>
          </div>
          <div v-if="draft.contractAmount != null" class="chase__fact">
            <span class="chase__fact-label">合同已收</span>
            <span
              class="chase__fact-value is-num"
              :title="`已收 ${formatMoneyExact(draft.receivedAmount)} / 合同 ${formatMoneyExact(draft.contractAmount)}`"
            >
              {{ formatWan(draft.receivedAmount) }} / {{ formatWan(draft.contractAmount) }}
              <span class="chase__muted">（已收 {{ receivedPercent }}%）</span>
              <div class="chase__muted">还差 {{ formatMoneyExact(draft.remainingAmount) }}</div>
            </span>
          </div>
          <div v-if="draft.invoiceNos?.length" class="chase__fact">
            <span class="chase__fact-label">发票号</span>
            <span class="chase__fact-value">{{ draft.invoiceNos.join('、') }}</span>
          </div>
          <div v-if="draft.lastPromiseDate" class="chase__fact">
            <span class="chase__fact-label">上次承诺</span>
            <span class="chase__fact-value">{{ draft.lastPromiseDate }}</span>
          </div>
          <div v-if="draft.daysSinceLastLog != null" class="chase__fact">
            <span class="chase__fact-label">上次催款</span>
            <span class="chase__fact-value">
              {{ draft.daysSinceLastLog === 0 ? '今天已经催过' : draft.daysSinceLastLog + ' 天前' }}
            </span>
          </div>
          <div v-if="lines.length" class="chase__fact">
            <span class="chase__fact-label">对账提示</span>
            <span class="chase__fact-value">{{ lines }}</span>
          </div>
        </div>

        <p class="chase__hint">话术已按单据实际数字拼好，直接复制发给对方即可；想改措辞可以在下面改。</p>
        <el-input
          v-model="text"
          type="textarea"
          :rows="6"
          placeholder="催办话术"
          class="chase__text"
        />

        <div class="chase__footer">
          <el-button type="primary" @click="copy">复制话术</el-button>
          <el-button v-if="emitLog" @click="goLog">催完，记一笔</el-button>
          <el-button link @click="visible = false">关闭</el-button>
        </div>
      </template>
      <div v-else-if="!loading" class="chase__empty">还没有可催的金额：这单未到期或已收齐。</div>
    </div>
  </el-drawer>
</template>

<script setup lang="ts">
import { ReceivableLedgerApi, ReceivableLedgerChase } from '@/api/channel/receivableledger'
import { formatMoneyExact, formatWan } from '../components/useChannelFormat'

defineOptions({ name: 'ReceivableLedgerChaseDrawer' })

/** 宿主若接了 @log，就给一个「催完记一笔」的入口（记录仍走既有催款弹层，人工确认才落库） */
const emit = defineEmits<{ log: [draft: ReceivableLedgerChase] }>()
const emitLog = ref(false)  // 默认关闭：只有宿主接了记录入口才显示，避免死按钮

const visible = ref(false)
const loading = ref(false)
const draft = ref<ReceivableLedgerChase>()
const text = ref('')
const title = ref('一键催办')

const lines = computed(() => {
  const parts: string[] = []
  if (draft.value?.channelName) parts.push(draft.value.channelName)
  if (draft.value?.contactName) {
    parts.push(
      draft.value.contactPhone
        ? `对接人 ${draft.value.contactName}（${draft.value.contactPhone}）`
        : `对接人 ${draft.value.contactName}`
    )
  }
  return parts.join(' · ')
})

/** 已收占合同额的比例：所有接口都回 0 时显示 0 而不是 NaN */
const receivedPercent = computed(() => {
  const total = Number(draft.value?.contractAmount ?? 0)
  if (!(total > 0)) return 0
  const received = Number(draft.value?.receivedAmount ?? 0)
  return Math.max(0, Math.min(100, Math.round((received / total) * 100)))
})

const dueText = (days?: number | null, kind?: string | null) => {
  if (kind === 'signed_not_invoiced') return '还没开票'
  if (days === null || days === undefined) return '—'
  if (days > 0) return `已逾期 ${days} 天`
  if (days === 0) return '今天到期'
  return `还有 ${-days} 天到期`
}

const reset = () => {
  draft.value = undefined
  text.value = ''
  title.value = '一键催办'
}

const open = async (contractId: number, opportunityName?: string | null) => {
  title.value = opportunityName ? `一键催办 · ${opportunityName}` : '一键催办'
  visible.value = true
  loading.value = true
  try {
    const data = await ReceivableLedgerApi.chaseDraft(contractId)
    draft.value = data
    text.value = data?.text ?? ''
  } catch (error: any) {
    draft.value = undefined
    // 把后端给的原因（没有已签合同 / 没有要催的金额 / 无权查看）如实说出来；
    // 这类是「这一单本来就不能催」，不必留一个空抽屉让人反复点。
    const reason = String(error?.message || error?.msg || '').trim()
    // 只把「业务原因」说给用户；框架的通用报错（带 status code / Network Error）不展示
    const isBusinessReason = reason && !/status code|Network Error|timeout/i.test(reason)
    if (isBusinessReason) {
      useMessage().warning(reason)
      visible.value = false
    } else {
      useMessage().error('生成催办话术失败，请稍后再试')
    }
  } finally {
    loading.value = false
  }
}

const copy = async () => {
  if (!text.value.trim()) {
    useMessage().warning('话术为空，请先填写')
    return
  }
  try {
    await navigator.clipboard.writeText(text.value)
    useMessage().success('已复制，可直接粘贴发微信')
  } catch {
    useMessage().warning('复制失败，请手动全选文字复制')
  }
}

const goLog = () => {
  if (!draft.value) return
  visible.value = false
  emit('log', draft.value)
}

defineExpose({
  open,
  /** 宿主没有记录入口时传 false，按钮不出现 */
  setLogEnabled: (enabled: boolean) => {
    emitLog.value = enabled
  }
})
</script>

<style lang="scss" scoped>
.chase__facts {
  border: 1px solid var(--el-border-color-light);
  border-radius: 6px;
  padding: 12px 14px;
  margin-bottom: 12px;
}

.chase__fact {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  padding: 4px 0;
  font-size: 13px;

  & + & {
    border-top: 1px dashed var(--el-border-color-lighter);
  }
}

.chase__fact-label {
  color: var(--el-text-color-secondary);
  flex-shrink: 0;
}

.chase__fact-value {
  text-align: right;
  color: var(--el-text-color-primary);
  word-break: break-all;

  &.is-num {
    font-variant-numeric: tabular-nums;
    font-weight: 600;
  }
}

.chase__muted {
  color: var(--el-text-color-secondary);
  font-weight: 400;
}

.chase__hint {
  margin: 0 0 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.chase__text {
  margin-bottom: 16px;
}

.chase__footer {
  display: flex;
  align-items: center;
  gap: 12px;
}

.chase__empty {
  padding: 32px 0;
  text-align: center;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
</style>
