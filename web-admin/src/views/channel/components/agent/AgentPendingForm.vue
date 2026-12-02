<template>
  <div class="agent-pending" :class="`is-${state}`">
    <div v-for="card in pending.cards" :key="card.toolCallId" class="agent-pending__card">
      <div class="agent-pending__head">
        <el-checkbox
          v-if="pending.cards.length > 1"
          v-model="approved[card.toolCallId]"
          :disabled="state !== 'pending' || !!card.error"
          class="mr-6px"
        />
        <Icon v-else icon="ep:edit-pen" class="mr-4px" />
        <span class="agent-pending__title">{{ card.title }}</span>
        <el-tag
          v-if="state === 'done'"
          :type="approved[card.toolCallId] ? 'success' : 'info'"
          size="small"
          class="ml-auto"
        >
          {{ approved[card.toolCallId] ? '已确认' : '未执行' }}
        </el-tag>
        <el-tag v-else-if="state === 'cancelled'" type="info" size="small" class="ml-auto"
          >已取消</el-tag
        >
        <el-tag v-else-if="card.error" type="danger" size="small" class="ml-auto">无法执行</el-tag>
        <el-tag v-else type="warning" size="small" class="ml-auto">待你确认</el-tag>
      </div>
      <div v-if="card.error" class="agent-pending__error">{{ card.error }}</div>
      <ul v-if="card.notes?.length" class="agent-pending__notes">
        <li v-for="note in card.notes" :key="note">{{ note }}</li>
      </ul>
      <el-form
        v-if="!card.error"
        label-position="top"
        size="small"
        :disabled="state !== 'pending' || !approved[card.toolCallId]"
        class="agent-pending__form"
      >
        <template v-for="field in visible(card)" :key="field.key">
          <el-form-item :label="field.label" :required="field.required">
            <span v-if="field.type === 'readonly'" class="agent-pending__readonly">{{
              field.value
            }}</span>
            <el-input
              v-else-if="field.type === 'textarea'"
              v-model="values[card.toolCallId][field.key]"
              type="textarea"
              :autosize="{ minRows: 2, maxRows: 6 }"
            />
            <el-date-picker
              v-else-if="field.type === 'date'"
              v-model="values[card.toolCallId][field.key]"
              type="date"
              value-format="YYYY-MM-DD"
              class="!w-full"
            />
            <el-select
              v-else-if="field.type === 'select'"
              v-model="values[card.toolCallId][field.key]"
              class="!w-full"
            >
              <el-option
                v-for="option in field.options"
                :key="option.value"
                :label="option.label"
                :value="option.value"
              />
            </el-select>
            <el-input
              v-else-if="field.type === 'number'"
              v-model="values[card.toolCallId][field.key]"
              inputmode="decimal"
            >
              <template v-if="isMoney(field)" #append>{{
                moneyHint(values[card.toolCallId][field.key])
              }}</template>
            </el-input>
            <el-input v-else v-model="values[card.toolCallId][field.key]" />
          </el-form-item>
        </template>
      </el-form>
    </div>
    <div v-if="state === 'pending'" class="agent-pending__actions">
      <span v-if="expireText" class="agent-pending__expire">{{ expireText }}</span>
      <el-button size="small" :loading="busy === 'cancel'" :disabled="!!busy" @click="decide(false)"
        >取消</el-button
      >
      <el-button
        size="small"
        type="primary"
        :loading="busy === 'ok'"
        :disabled="!!busy || !anyApproved"
        @click="decide(true)"
      >
        确认执行
      </el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { AgentApi, AgentField, AgentPending, AgentToolCard } from '@/api/channel/agent'

defineOptions({ name: 'ChannelAgentPendingForm' })

const props = defineProps<{ pending: AgentPending }>()
const emit = defineEmits<{ decided: [approvedAny: boolean] }>()
const message = useMessage()

const state = ref<'pending' | 'done' | 'cancelled'>('pending')
const busy = ref<'' | 'ok' | 'cancel'>('')
const values = reactive<Record<string, Record<string, any>>>({})
const approved = reactive<Record<string, boolean>>({})
props.pending.cards.forEach((card) => {
  approved[card.toolCallId] = !card.error
  values[card.toolCallId] = {}
  card.fields.forEach((field) => (values[card.toolCallId][field.key] = field.value ?? ''))
})

const visible = (card: AgentToolCard) => card.fields.filter((field) => field.type !== 'hidden')
const anyApproved = computed(() => props.pending.cards.some((card) => approved[card.toolCallId]))
const expireText = computed(() => {
  if (!props.pending.expiresAt) return ''
  const date = new Date(props.pending.expiresAt)
  return Number.isNaN(date.getTime())
    ? ''
    : `请在 ${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')} 前确认`
})

const isMoney = (field: AgentField) => /金额|预算/.test(field.label)
const moneyHint = (value: any) => {
  const n = Number(String(value ?? '').replace(/,/g, ''))
  if (!value || Number.isNaN(n)) return '元'
  return n >= 10000 ? `${Math.round(n / 100) / 100} 万` : '元'
}

/** 只提交改过的可编辑字段，后端还会按卡片可编辑字段再过滤一次 */
const changedFields = (card: AgentToolCard) => {
  const changed: Record<string, any> = {}
  card.fields.forEach((field) => {
    if (
      !['hidden', 'readonly'].includes(field.type) &&
      values[card.toolCallId][field.key] !== (field.value ?? '')
    ) {
      changed[field.key] = values[card.toolCallId][field.key]
    }
  })
  return changed
}

const decide = async (accept: boolean) => {
  if (accept) {
    for (const card of props.pending.cards) {
      if (!approved[card.toolCallId]) continue
      const missing = card.fields.find(
        (field) =>
          field.required &&
          !['readonly', 'hidden'].includes(field.type) &&
          !String(values[card.toolCallId][field.key] ?? '').trim()
      )
      if (missing) {
        message.warning(`「${card.title}」请填写${missing.label}`)
        return
      }
    }
  }
  busy.value = accept ? 'ok' : 'cancel'
  try {
    await AgentApi.confirm({
      runId: props.pending.runId,
      replyId: props.pending.replyId,
      decisions: props.pending.cards.map((card) => {
        const ok = accept && approved[card.toolCallId]
        return {
          toolCallId: card.toolCallId,
          approved: ok,
          fields: ok ? changedFields(card) : undefined
        }
      })
    })
    if (!accept) props.pending.cards.forEach((card) => (approved[card.toolCallId] = false))
    state.value = accept ? 'done' : 'cancelled'
    emit('decided', accept && anyApproved.value)
  } catch (error: any) {
    // confirm 接口要等后端把决策续跑完才返回，超过 20 秒会超时；
    // 这时决策其实已经提交，后续输出还能通过 reconnect 拿到，不能提示「失败，请重试」——
    // 用户重复点会导致重复确认，所以按「已提交」处理，交给上层继续接收
    const msg = String(error?.msg || error?.message || '')
    if (/timeout|超时|time out/i.test(msg)) {
      state.value = accept ? 'done' : 'cancelled'
      emit('decided', accept && anyApproved.value)
      return
    }
    message.error(msg || '确认失败，请重试')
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

.agent-pending__card + .agent-pending__card {
  margin-top: 10px;
  padding-top: 10px;
  border-top: 1px dashed var(--el-border-color);
}

.agent-pending__head {
  display: flex;
  align-items: center;
  margin-bottom: 6px;
  font-weight: 600;
}

.agent-pending__error {
  margin-bottom: 6px;
  font-size: 12px;
  color: var(--el-color-danger);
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
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
}

.agent-pending__expire {
  margin-right: auto;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
