<template>
  <div class="agent-pending" :class="`is-${state}`">
    <div class="agent-pending__head">
      <Icon icon="ep:edit-pen" class="mr-4px" />
      <span class="agent-pending__title">{{ card.title }}</span>
      <el-tag v-if="state === 'done'" type="success" size="small" class="ml-auto">已执行</el-tag>
      <el-tag v-else-if="state === 'cancelled'" type="info" size="small" class="ml-auto">已取消</el-tag>
      <el-tag v-else type="warning" size="small" class="ml-auto">待你确认</el-tag>
    </div>
    <ul v-if="card.notes?.length" class="agent-pending__notes">
      <li v-for="note in card.notes" :key="note">{{ note }}</li>
    </ul>
    <el-form label-position="top" size="small" :disabled="state !== 'pending'" class="agent-pending__form">
      <template v-for="field in visibleFields" :key="field.key">
        <el-form-item :label="field.label" :required="field.required">
          <span v-if="field.type === 'readonly'" class="agent-pending__readonly">{{ field.value }}</span>
          <el-input
            v-else-if="field.type === 'textarea'"
            v-model="values[field.key]"
            type="textarea"
            :autosize="{ minRows: 2, maxRows: 6 }"
          />
          <el-date-picker
            v-else-if="field.type === 'date'"
            v-model="values[field.key]"
            type="date"
            value-format="YYYY-MM-DD"
            class="!w-full"
          />
          <el-select v-else-if="field.type === 'select'" v-model="values[field.key]" class="!w-full">
            <el-option v-for="option in field.options" :key="option.value" :label="option.label" :value="option.value" />
          </el-select>
          <el-input v-else-if="field.type === 'number'" v-model="values[field.key]" inputmode="decimal">
            <template v-if="isMoney(field)" #append>{{ moneyHint(values[field.key]) }}</template>
          </el-input>
          <el-input v-else v-model="values[field.key]" />
        </el-form-item>
      </template>
    </el-form>
    <div v-if="state === 'pending'" class="agent-pending__actions">
      <el-button size="small" :loading="busy === 'cancel'" @click="decide(false)">取消</el-button>
      <el-button size="small" type="primary" :loading="busy === 'ok'" @click="decide(true)">确认执行</el-button>
    </div>
    <div v-if="resultText" class="agent-pending__result">{{ resultText }}</div>
  </div>
</template>

<script setup lang="ts">
import { AgentApi, AgentField, AgentPendingCard } from '@/api/channel/agent'

defineOptions({ name: 'ChannelAgentPendingForm' })

const props = defineProps<{ card: AgentPendingCard }>()
const emit = defineEmits<{ done: [result: { reply: string; opportunityId?: number }] }>()
const message = useMessage()

const state = ref<'pending' | 'done' | 'cancelled'>('pending')
const busy = ref<'' | 'ok' | 'cancel'>('')
const resultText = ref('')
const values = reactive<Record<string, any>>({})
props.card.fields.forEach((field) => (values[field.key] = field.value ?? ''))
const visibleFields = computed(() => props.card.fields.filter((field) => field.type !== 'hidden'))

const isMoney = (field: AgentField) => /金额|预算/.test(field.label)
const moneyHint = (value: any) => {
  const n = Number(String(value ?? '').replace(/,/g, ''))
  if (!value || Number.isNaN(n)) return '元'
  return n >= 10000 ? `${Math.round(n / 100) / 100} 万` : '元'
}

const decide = async (accept: boolean) => {
  if (accept) {
    const missing = props.card.fields.find(
      (field) => field.required && field.type !== 'readonly' && !String(values[field.key] ?? '').trim()
    )
    if (missing) {
      message.warning(`请填写${missing.label}`)
      return
    }
  }
  busy.value = accept ? 'ok' : 'cancel'
  try {
    const changed: Record<string, any> = {}
    props.card.fields.forEach((field) => {
      if (!['hidden', 'readonly'].includes(field.type) && values[field.key] !== (field.value ?? '')) {
        changed[field.key] = values[field.key]
      }
    })
    const result = await AgentApi.confirm({ actionId: props.card.actionId, accept, fields: changed })
    state.value = accept ? 'done' : 'cancelled'
    resultText.value = result.reply
    emit('done', result)
  } finally {
    busy.value = ''
  }
}
</script>

<style scoped>
.agent-pending {
  padding: 10px 12px;
  border: 1px dashed var(--el-color-primary);
  border-radius: 8px;
  background: var(--el-bg-color);
}

.agent-pending.is-done {
  border-style: solid;
  border-color: var(--el-color-success-light-5);
}

.agent-pending.is-cancelled {
  border-style: solid;
  border-color: var(--el-border-color);
  opacity: 0.75;
}

.agent-pending__head {
  display: flex;
  align-items: center;
  margin-bottom: 6px;
  font-weight: 600;
}

.agent-pending__notes {
  margin: 0 0 8px;
  padding-left: 18px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.agent-pending__form :deep(.el-form-item) {
  margin-bottom: 8px;
}

.agent-pending__readonly {
  color: var(--el-text-color-regular);
}

.agent-pending__actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}

.agent-pending__result {
  margin-top: 6px;
  font-size: 13px;
  color: var(--el-color-success);
}
</style>
