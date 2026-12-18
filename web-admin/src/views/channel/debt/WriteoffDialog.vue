<template>
  <Drawer v-model="visible" title="登记坏账核销" width="540">
    <el-form :model="form" label-position="top" class="wo-form">
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="building" :size="13" />
          <span>核谁的钱</span>
          <span class="ap-form-group__hint">
            <ChBadge v-if="amountWan" tone="ruby" icon="coin">{{ amountWan }}</ChBadge>
          </span>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="building" :size="13" />渠道主体</div>
            <el-form-item>
              <ChannelPartySelect
                v-model="form.channelPartyId"
                placeholder="如太仓电信，可不选（表示全部）"
              />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="folder" :size="13" />项目</div>
            <el-form-item>
              <ChannelOpportunitySelect
                v-model="form.opportunityId"
                placeholder="项目级核销，可不选"
              />
            </el-form-item>
          </div>
        </div>
      </section>

      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="coin" :size="13" />
          <span>核掉多少、哪一天</span>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="coin" :size="13" />核销金额</div>
            <el-form-item required>
              <el-input v-model="form.amount" placeholder="核销金额">
                <template #append>元</template>
              </el-input>
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="calendar" :size="13" />日期</div>
            <el-form-item required>
              <el-date-picker
                v-model="form.writeoffDate"
                type="date"
                value-format="YYYY-MM-DD"
                class="!w-full"
              />
            </el-form-item>
          </div>
        </div>
        <div v-if="amountWan" class="af-foot-note">= {{ amountWan }}</div>
      </section>

      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="alert-circle" :size="13" />
          <span>为什么核</span>
        </div>
        <el-form-item required class="wo-form__item--block">
          <el-input
            v-model="form.reason"
            type="textarea"
            :rows="2"
            placeholder="如：对方破产，无法收回"
            maxlength="500"
          />
        </el-form-item>
        <el-form-item class="wo-form__item--block">
          <el-input
            v-model="form.approveNote"
            type="textarea"
            :rows="2"
            maxlength="500"
            placeholder="审批说明，可留空"
          />
        </el-form-item>
        <div class="af-foot-note">坏账核销单独统计，不计入还款，也不会冲减欠款总额。</div>
      </section>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">登记核销</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { generateUUID } from '@/utils'
import { DebtApi } from '@/api/channel/debt'
import ChannelPartySelect from './PartySelect.vue'
import ChannelOpportunitySelect from '../components/OpportunitySelect.vue'
import { formatWan } from '../components/useChannelFormat'
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'

/** 坏账核销：单独统计，不计入还款 */
defineOptions({ name: 'ChannelWriteoffDialog' })

const emit = defineEmits<{ success: [] }>()
const message = useMessage()
const visible = ref(false)
const saving = ref(false)
const form = reactive<{
  channelPartyId: number | null
  opportunityId?: number
  amount: string
  writeoffDate: string
  reason: string
  approveNote: string
  /** 幂等键：同一次登记重复提交只落一笔（后端按它去重） */
  requestKey: string
}>({
  channelPartyId: null,
  opportunityId: undefined,
  amount: '',
  writeoffDate: '',
  reason: '',
  approveNote: '',
  requestKey: ''
})

/** 金额实时换算成「万」，避免用户数位数（25 的表单规范）；口径与全站一致走 formatWan */
const amountWan = computed(() => {
  const raw = form.amount
  const num = Number(raw)
  if (!raw || Number.isNaN(num)) return ''
  return formatWan(num)
})

const today = () => {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

const open = (preset?: {
  channelPartyId?: number
  opportunityId?: number
  amount?: number | null
}) => {
  Object.assign(form, {
    channelPartyId: preset?.channelPartyId ?? null,
    opportunityId: preset?.opportunityId,
    amount: preset?.amount ? String(preset.amount) : '',
    writeoffDate: today(),
    reason: '',
    approveNote: '',
    // 每次新开登记 = 新的一笔；提交时复用，连点/超时重试不会变成两笔坏账
    requestKey: 'wo-' + generateUUID()
  })
  visible.value = true
}
defineExpose({ open })

const submit = async () => {
  const amount = Number(String(form.amount).replace(/,/g, ''))
  if (!amount || amount <= 0) {
    message.warning('请填写大于 0 的核销金额')
    return
  }
  if (!form.reason.trim()) {
    message.warning('请填写核销原因')
    return
  }
  saving.value = true
  try {
    await DebtApi.createWriteoff({
      channelPartyId: form.channelPartyId || undefined,
      opportunityId: form.opportunityId || undefined,
      amount,
      reason: form.reason,
      approveNote: form.approveNote || undefined,
      writeoffDate: form.writeoffDate,
      requestKey: form.requestKey
    })
    message.success('已登记核销')
    visible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}
</script>

<style lang="scss" scoped>
.wo-form__item--block {
  margin-bottom: 8px;
}
</style>
