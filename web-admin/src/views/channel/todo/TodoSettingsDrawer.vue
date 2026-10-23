<template>
  <el-drawer v-model="visible" title="提醒设置" size="520px">
    <div v-loading="loading">
      <div v-for="rule in rules" :key="rule.id" class="setting-item">
        <div class="setting-item__head">
          <el-switch v-model="rule.enabled" @change="save(rule)" />
          <span class="setting-item__name">{{ rule.name }}</span>
        </div>
        <div class="setting-item__days">
          {{ dayLabel(rule.kind) }}
          <el-input-number
            v-model="rule.thresholdDays"
            :min="0"
            :controls="false"
            size="small"
            class="!w-90px"
            @change="save(rule)"
          />
          天
        </div>
        <div class="setting-item__remark">{{ rule.remark }}</div>
      </div>
    </div>
  </el-drawer>
</template>

<script setup lang="ts">
import { ReminderRuleApi } from '@/api/channel/reminderrule'

defineOptions({ name: 'ChannelTodoSettingsDrawer' })

const emit = defineEmits(['changed'])

const DAY_LABEL: Record<string, string> = {
  stale_opportunity: '超过',
  solution_feedback: '超过',
  quote_feedback: '超过',
  own_contract_unsigned: '超过',
  overdue_receivable: '超过',
  invoiced_not_received: '超过',
  signed_not_invoiced: '超过',
  unconfirmed_change: '超过',
  annual_fee: '到期前',
  payable_due: '到期前',
  debt_promise_due: '到期前',
  debt_limitation: '到期前'
}

const visible = ref(false)
const loading = ref(false)
const rules = ref<any[]>([])

const dayLabel = (kind?: string) => DAY_LABEL[kind ?? ''] ?? '超过'

const load = async () => {
  loading.value = true
  try {
    const data = await ReminderRuleApi.getReminderRulePage({ pageNo: 1, pageSize: 100 })
    rules.value = data.list ?? []
  } finally {
    loading.value = false
  }
}

const open = async () => {
  visible.value = true
  await load()
}

/** 只改开关和天数，其余字段（通知渠道、再次提醒间隔、附加参数）原样回传 */
const save = async (rule: any) => {
  await ReminderRuleApi.updateReminderRule({
    id: rule.id,
    code: rule.code,
    name: rule.name,
    kind: rule.kind,
    enabled: rule.enabled,
    thresholdDays: rule.thresholdDays,
    repeatIntervalDays: rule.repeatIntervalDays,
    notifyChannels: rule.notifyChannels,
    parameters: rule.parameters,
    remark: rule.remark
  })
  emit('changed')
}

defineExpose({ open })
</script>

<style lang="scss" scoped>
.setting-item {
  padding: 12px 0;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.setting-item__head {
  display: flex;
  align-items: center;
  gap: 8px;
}

.setting-item__name {
  font-weight: 500;
}

.setting-item__days {
  margin-top: 6px;
  font-size: 13px;
  color: var(--el-text-color-regular);
}

.setting-item__remark {
  margin-top: 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
