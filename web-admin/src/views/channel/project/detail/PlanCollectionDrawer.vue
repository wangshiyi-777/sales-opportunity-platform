<template>
  <Drawer v-model="visible" :title="plan?.name ?? '应收期次'" width="650">
    <div v-loading="loading">
      <el-tabs v-model="tab">
        <el-tab-pane label="正式催收" name="collection">
          <el-button v-if="opportunityId" link type="primary" @click="downloadPack"
            >下载正式催款材料包</el-button
          >
          <el-timeline v-if="logs.length" class="mt-12px">
            <el-timeline-item
              v-for="log in logs"
              :key="log.id"
              :timestamp="
                log.logDate + (log.createTime ? ` 登记于 ${formatDateTime(log.createTime)}` : '')
              "
            >
              <b>{{ collectionWays.find((item) => item.value === log.way)?.label ?? log.way }}</b>
              <p class="whitespace-pre-wrap">{{ log.content }}</p>
              <el-tag
                v-if="log.promisedPayDate"
                size="small"
                :type="promiseTagType(log.promisedPayDate, log.promiseStatus)"
              >
                承诺 {{ log.promisedPayDate }} ·
                {{ promiseLabel(log.promisedPayDate, log.promiseStatus) }}
              </el-tag>
            </el-timeline-item>
          </el-timeline>
          <el-empty v-else description="暂无正式催收记录" :image-size="70" />
          <el-form v-hasPermi="['channel:collection:manage']" label-position="top">
            <div class="flex gap-16px">
              <el-form-item label="催收日期"
                ><el-date-picker v-model="form.logDate" value-format="YYYY-MM-DD"
              /></el-form-item>
              <el-form-item label="方式">
                <el-select v-model="form.way" class="!w-120px">
                  <el-option
                    v-for="way in collectionWays"
                    :key="way.value"
                    :value="way.value"
                    :label="way.label"
                  />
                </el-select>
              </el-form-item>
            </div>
            <el-form-item label="催收记录"
              ><el-input v-model="form.content" type="textarea" :rows="3"
            /></el-form-item>
            <el-form-item label="承诺打款日期"
              ><el-date-picker v-model="form.promisedPayDate" value-format="YYYY-MM-DD"
            /></el-form-item>
            <el-form-item label="附件"
              ><ChannelUploadFile v-model="form.fileIds" :limit="5"
            /></el-form-item>
            <el-button type="primary" :loading="saving" @click="saveCollection">登记催收</el-button>
          </el-form>
        </el-tab-pane>
        <el-tab-pane label="平账扣减" name="deduction">
          <el-table :data="deductions" size="small">
            <el-table-column label="类型" width="105">
              <template #default="{ row }">{{
                row.deductionType === 'bank_fee' ? '银行手续费' : '结算折让'
              }}</template>
            </el-table-column>
            <el-table-column label="金额" width="105" align="right" class-name="money-col">
              <template #default="{ row }">{{ formatMoneyExact(row.amount) }}</template>
            </el-table-column>
            <el-table-column label="原因" prop="reason" />
            <el-table-column label="申请时间" width="150">
              <template #default="{ row }">{{ formatDate(row.createTime) }}</template>
            </el-table-column>
            <el-table-column label="状态" width="100">
              <template #default="{ row }">{{
                deductionStatus[row.status] ?? row.status
              }}</template>
            </el-table-column>
            <el-table-column v-if="canSecret" label="操作" width="150">
              <template #default="{ row }">
                <template v-if="row.status === 'pending_approval'">
                  <el-button link type="primary" @click="decide(row.id, 'approve')">批准</el-button>
                  <el-button link type="danger" @click="decide(row.id, 'reject')">驳回</el-button>
                </template>
                <el-button
                  v-if="row.status === 'approved'"
                  link
                  type="danger"
                  @click="decide(row.id, 'reverse')"
                  >冲销</el-button
                >
              </template>
            </el-table-column>
          </el-table>
          <el-form v-if="canCostAccounting" class="mt-16px" label-position="top">
            <el-form-item label="类型">
              <el-radio-group v-model="deduction.deductionType">
                <el-radio value="bank_fee">银行手续费</el-radio>
                <el-radio value="settlement_cut">结算折让</el-radio>
              </el-radio-group>
            </el-form-item>
            <el-form-item label="金额"
              ><el-input v-model="deduction.amount"
                ><template #append>元</template></el-input
              ></el-form-item
            >
            <el-form-item label="原因"
              ><el-input v-model="deduction.reason" type="textarea" maxlength="500"
            /></el-form-item>
            <el-form-item label="凭证"
              ><ChannelUploadFile v-model="deduction.fileIds" :limit="5"
            /></el-form-item>
            <el-button type="primary" :loading="saving" @click="apply">提交总控审批</el-button>
          </el-form>
        </el-tab-pane>
      </el-tabs>
    </div>
  </Drawer>
</template>

<script setup lang="ts">
import { ElMessageBox } from 'element-plus'
import request from '@/config/axios'
import download from '@/utils/download'
import { formatDate } from '@/utils/formatTime'
import { formatDateTime, formatMoneyExact } from '../../components/useChannelFormat'
import type { ReceivablePlan } from '@/api/channel/receivableplan'
import ChannelUploadFile from '../../components/ChannelUploadFile.vue'
import { useChannelPerm } from '../../components/useChannelPerm'

import { generateUUID } from '@/utils'

const emit = defineEmits<{ success: [] }>()
/**
 * 催收记录与平账扣减的幂等键：按「这一次填写」生成，提交失败重试仍用同一把。
 * 原来每次提交现生成，连点两次就会记两条。
 */
let collectionKey = 'collection-' + generateUUID()
let deductionKey = 'deduction-' + generateUUID()
const { canSecret, canCostAccounting } = useChannelPerm()
const message = useMessage()
const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const tab = ref('collection')
const plan = ref<ReceivablePlan>()
const opportunityId = ref<number>()
interface CollectionLog {
  id: number
  way: string
  logDate: string
  content: string
  promisedPayDate?: string
  promiseStatus?: string
  /** 登记时间：同一天补录几条时，靠它分前后 */
  createTime?: string | null
}
interface Deduction {
  id: number
  deductionType: string
  amount: number
  reason: string
  status: string
  /** 这条扣减是财务什么时候提的：审批时先看晾了多久 */
  createTime?: string | null
}
const logs = ref<CollectionLog[]>([])
const deductions = ref<Deduction[]>([])
const collectionWays = [
  { value: 'phone', label: '电话' },
  { value: 'wechat', label: '微信' },
  { value: 'email', label: '邮件' },
  { value: 'meeting', label: '面谈' }
]
const deductionStatus: Record<string, string> = {
  pending_approval: '待审批',
  approved: '已批准',
  rejected: '已驳回',
  reversed: '已冲销'
}
/**
 * 承诺状态别只写「待打款」：日子已经过了还是「待打款」，会让人以为还有时间。
 * 已兑现 / 未兑现按状态走；待打款再按日期拆成「今天到期 / 已超 N 天 / 还有 N 天」。
 */
const promiseLabel = (date: string, status?: string | null) => {
  if (status === 'fulfilled') return '已兑现'
  if (status === 'broken') return '未兑现'
  const due = new Date(String(date).slice(0, 10) + 'T00:00:00')
  if (Number.isNaN(due.getTime())) return '待打款'
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  const days = Math.round((today.getTime() - due.getTime()) / 86400000)
  if (days > 0) return `已超 ${days} 天未还`
  if (days === 0) return '今天到期'
  return `还有 ${-days} 天`
}
const promiseTagType = (date: string, status?: string | null) => {
  if (status === 'fulfilled') return 'success'
  if (status === 'broken') return 'danger'
  const due = new Date(String(date).slice(0, 10) + 'T00:00:00')
  if (Number.isNaN(due.getTime())) return 'info'
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  const days = Math.round((today.getTime() - due.getTime()) / 86400000)
  return days > 0 ? 'danger' : days === 0 ? 'warning' : 'info'
}

const form = reactive({ logDate: '', way: 'phone', content: '', promisedPayDate: '', fileIds: '' })
const deduction = reactive({ deductionType: 'bank_fee', amount: '', reason: '', fileIds: '' })

const load = async () => {
  if (!plan.value?.id) return
  loading.value = true
  const params = { planId: plan.value.id }
  try {
    const [collected, applied] = await Promise.all([
      request.get<CollectionLog[]>({ url: '/channel/receivable-collection/list', params }),
      request.get<Deduction[]>({ url: '/channel/receivable-deduction/list', params })
    ])
    logs.value = collected
    deductions.value = applied
  } finally {
    loading.value = false
  }
}

const open = (row: ReceivablePlan, id?: number, initialTab = 'collection') => {
  plan.value = row
  opportunityId.value = id
  tab.value = initialTab
  logs.value = []
  deductions.value = []
  Object.assign(form, {
    logDate: formatDate(new Date(), 'YYYY-MM-DD'),
    way: 'phone',
    content: '',
    promisedPayDate: '',
    fileIds: ''
  })
  Object.assign(deduction, { deductionType: 'bank_fee', amount: '', reason: '', fileIds: '' })
  visible.value = true
  return load()
}
const saveCollection = async () => {
  if (!form.logDate || !form.content.trim()) return message.warning('请填写催收日期和催收记录')
  saving.value = true
  try {
    await request.post({
      url: '/channel/receivable-collection/create',
      data: {
        ...form,
        promisedPayDate: form.promisedPayDate || undefined,
        receivablePlanId: plan.value?.id,
        // 同一次填写重复提交（连点 / 超时重试）只记一条催收记录
        requestKey: collectionKey
      }
    })
    form.content = ''
    form.promisedPayDate = ''
    form.fileIds = ''
    // 这一笔已经落库：下一次填写换一把新键
    collectionKey = 'collection-' + generateUUID()
    await load()
  } finally {
    saving.value = false
  }
}
const apply = async () => {
  if (
    !(Number(deduction.amount) > 0) ||
    !deduction.reason.trim() ||
    !deduction.fileIds ||
    deduction.fileIds === '[]'
  ) {
    return message.warning('请填写金额、原因并上传凭证')
  }
  saving.value = true
  try {
    await request.post({
      url: '/channel/receivable-deduction/apply',
      data: {
        ...deduction,
        receivablePlanId: plan.value?.id,
        // 同一次提交只落一条平账扣减，避免重复冲抵
        requestKey: deductionKey
      }
    })
    Object.assign(deduction, { amount: '', reason: '', fileIds: '' })
    deductionKey = 'deduction-' + generateUUID()
    await load()
  } finally {
    saving.value = false
  }
}
const decide = async (id: number, action: 'approve' | 'reject' | 'reverse') => {
  let reason: string | undefined
  if (action === 'approve') await message.confirm('确认用这笔扣减冲抵应收余额？')
  else {
    const result = await ElMessageBox.prompt(
      '请填写原因',
      action === 'reject' ? '驳回申请' : '冲销扣减',
      {
        inputValidator: (value) => !!value?.trim() || '请填写原因'
      }
    )
    reason = result.value
  }
  await request.put({ url: '/channel/receivable-deduction/' + action, data: { id, reason } })
  await load()
  emit('success')
}
const downloadPack = async () => {
  const result = await request.download({
    url: '/channel/receivable-collection/pack',
    params: { opportunityId: opportunityId.value }
  })
  download.zip(result, '正式催款材料包.zip')
}
defineExpose({ open })
</script>

<style scoped>
/* R7-15：金额列右对齐 + 等宽数字 */
:deep(.money-col .cell) {
  font-variant-numeric: tabular-nums;
}
</style>
