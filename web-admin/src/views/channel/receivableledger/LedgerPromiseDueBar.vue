<template>
  <!--
    E-81：台账「承诺到期提醒」条。
    渠道嘴上说「下周三还」，这条承诺就挂在台账最上面；
    本周（含已逾期）到期的逐条列出来，谁答应的、哪天、多少钱、还差几天，
    到点没兑现的那一条直接给「记没兑现」，免得承诺过了没人跟。
  -->
  <div v-if="rows.length" class="duebar">
    <div class="duebar__head">
      <span class="duebar__title">渠道承诺本周到期的有 {{ rows.length }} 条</span>
      <span class="duebar__hint">到点没兑现的，点「记没兑现」留痕，下一轮催收会带上</span>
    </div>
    <div class="duebar__list">
      <div v-for="item in rows" :key="item.id" class="duebar__row" :class="{ 'is-overdue': item.daysLeft < 0 }">
        <span class="duebar__channel">{{ item.channelName || '未指定渠道' }}</span>
        <span class="duebar__when">{{ dateText(item) }}</span>
        <span v-if="showAmount && item.amount != null" class="duebar__amount">{{ formatWan(Number(item.amount)) }}</span>
        <span class="duebar__days">{{ daysText(item) }}</span>
        <span class="duebar__actions">
          <el-button
            v-if="canPromise"
            link
            type="primary"
            size="small"
            :loading="busyId === item.id"
            @click="markBroken(item)"
          >
            记没兑现
          </el-button>
        </span>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ElMessage, ElMessageBox } from 'element-plus'
import { DebtPromiseApi, type DebtPromiseReminder } from '@/api/channel/debtpromise'
import { formatWan } from '../components/useChannelFormat'

defineOptions({ name: 'LedgerPromiseDueBar' })

const props = defineProps<{
  rows: DebtPromiseReminder[]
  /** 金额只对欠款权限显示 */
  showAmount: boolean
  /** 能否登记承诺 / 记状态 */
  canPromise: boolean
}>()

const emit = defineEmits<{ (e: 'changed'): void }>()

const busyId = ref<number>()

const dateText = (item: DebtPromiseReminder) => item.promisedDate?.slice(0, 10) ?? ''

const daysText = (item: DebtPromiseReminder) => {
  if (item.daysLeft < 0) return `逾期 ${Math.abs(item.daysLeft)} 天`
  if (item.daysLeft === 0) return '就是今天'
  return `还有 ${item.daysLeft} 天`
}

/** 记「没兑现」：一句原因，写进承诺备注，状态转 broken，下一轮催收口径带上 */
const markBroken = async (item: DebtPromiseReminder) => {
  if (busyId.value) return
  try {
    const { value } = await ElMessageBox.prompt('渠道这次为什么没还？写一句，复盘时要用', '记没兑现', {
      inputPlaceholder: '例如：说财务走流程，下周再确认',
      confirmButtonText: '记下来',
      cancelButtonText: '算了'
    })
    if (!value?.trim()) {
      ElMessage.warning('写一句原因再记，没原因以后复盘说不清')
      return
    }
    busyId.value = item.id
    await DebtPromiseApi.update({
      id: item.id,
      status: 'broken',
      channelPartyId: item.channelPartyId,
      promisedDate: item.promisedDate,
      amount: item.amount,
      source: `没兑现：${value.trim().slice(0, 120)}`
    })
    ElMessage.success('已记为没兑现')
    emit('changed')
  } catch {
    // 取消对话框不做任何事
  } finally {
    busyId.value = undefined
  }
}
</script>

<style scoped lang="scss">
.duebar {
  margin-bottom: 10px;
  padding: 8px 12px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: var(--el-bg-color);
}

.duebar__head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin-bottom: 4px;
}

.duebar__title {
  font-size: 13px;
  font-weight: 600;
  color: var(--el-color-warning-dark-2);
}

.duebar__hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.duebar__row {
  display: grid;
  grid-template-columns: minmax(0, 160px) 100px 100px 90px minmax(0, 1fr);
  gap: 10px;
  align-items: center;
  padding: 4px 0;
  font-size: 12px;
  color: var(--el-text-color-regular);
  border-top: 1px solid var(--el-border-color-lighter);

  &:first-child {
    border-top: none;
  }

  &.is-overdue .duebar__days {
    color: var(--el-color-danger);
    font-weight: 600;
  }
}

.duebar__channel {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--el-text-color-primary);
}

.duebar__amount {
  text-align: right;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.duebar__actions {
  text-align: right;
}
</style>
