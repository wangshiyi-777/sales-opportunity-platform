<template>
  <section v-if="hasData" class="fin-pool" :class="{ 'ch-panel': !collapsed }">
    <div class="fin-pool__head ch-group-title">
      <span>财务指令池</span>
      <span class="ch-text-muted">商务发起，财务在这里处理完自动回推</span>
      <el-button class="ml-auto" size="small" :loading="loading" @click="load">刷新</el-button>
    </div>

    <!-- 商务这边看自己发出去的指令与回执 -->
    <div v-if="!canHandle && mine.length" class="fin-pool__mine">
      <div class="fin-pool__col-title">我发起的（近 50 条）</div>
      <div v-for="item in mine" :key="item.id" class="fin-card">
        <div class="fin-card__head">
          <span class="fin-card__opp">{{ item.opportunity_name || '—' }}</span>
          <span class="ch-tag">{{ INSTRUCTION_TYPE_LABELS[item.instruction_type] }}</span>
          <span class="ch-num fin-card__amount">{{ formatMoneyExact(item.requested_amount) }}</span>
        </div>
        <div class="fin-card__meta">
          <span>{{ MINE_STATUS[item.status] ?? item.status }}</span>
          <span v-if="item.reply_note" class="ch-text-muted">{{ item.reply_note }}</span>
        </div>
        <div v-if="item.reply_file_ids" class="fin-card__actions">
          <el-button size="small" link type="primary" @click="downloadReply(item)"
            >下载发票附件</el-button
          >
        </div>
      </div>
    </div>

    <div v-if="canHandle" class="fin-pool__cols">
      <!-- 左：待开票 -->
      <div class="fin-pool__col">
        <div class="fin-pool__col-title">
          待开票指令 <b class="ch-num">{{ invoices.length }}</b>
        </div>
        <el-skeleton v-if="loading && !invoices.length" :rows="3" animated />
        <div v-else-if="!invoices.length" class="fin-pool__empty">暂无待开票</div>
        <div v-for="item in invoices" :key="item.id" class="fin-card">
          <div class="fin-card__head">
            <span class="fin-card__opp">{{ item.opportunity_name || '—' }}</span>
            <span class="ch-num fin-card__amount">{{
              formatMoneyExact(item.requested_amount)
            }}</span>
          </div>
          <div class="fin-card__meta">
            <span>{{ item.contract_name || item.contract_code }}</span>
            <span v-if="item.invoice_type">{{ invoiceTypeLabel(item.invoice_type) }}</span>
            <span v-if="item.tax_rate != null" class="ch-num">{{ item.tax_rate }}%</span>
          </div>
          <div v-if="buyer(item)" class="fin-card__buyer">
            <span v-for="line in buyer(item)" :key="line">{{ line }}</span>
          </div>
          <div v-if="item.requester_note" class="fin-card__note">{{ item.requester_note }}</div>
          <div class="fin-card__actions">
            <el-button size="small" @click="openIssue(item)">填票号回传</el-button>
          </div>
        </div>
      </div>

      <!-- 右：待查账 -->
      <div class="fin-pool__col">
        <div class="fin-pool__col-title">
          待查账指令 <b class="ch-num">{{ receipts.length }}</b>
        </div>
        <el-skeleton v-if="loading && !receipts.length" :rows="3" animated />
        <div v-else-if="!receipts.length" class="fin-pool__empty">暂无待查账</div>
        <div v-for="item in receipts" :key="item.id" class="fin-card">
          <div class="fin-card__head">
            <span class="fin-card__opp">{{ item.opportunity_name || '—' }}</span>
            <span class="ch-num fin-card__amount">{{
              formatMoneyExact(item.requested_amount)
            }}</span>
          </div>
          <div class="fin-card__meta">
            <span>{{ item.contract_name || item.contract_code }}</span>
            <span class="ch-text-muted">{{ formatDateTime(item.create_time) }}</span>
          </div>
          <div v-if="item.requester_note" class="fin-card__note">{{ item.requester_note }}</div>
          <div class="fin-card__actions">
            <el-button size="small" @click="notArrived(item)">暂未到账</el-button>
            <el-button size="small" type="primary" @click="openReceipt(item)">确认已到账</el-button>
          </div>
        </div>
      </div>
    </div>

    <!-- 确认到账 -->
    <el-dialog v-model="receiptVisible" title="确认已到账" width="460px" append-to-body>
      <el-form label-position="top">
        <el-form-item label="项目">{{ current?.opportunity_name }}</el-form-item>
        <el-form-item
          v-if="current?.plan_name || current?.contract_amount != null"
          label="核对金额"
        >
          <div class="fin-dialog__ctx">
            <div v-if="current?.plan_name">
              本期 {{ current.plan_name }}，还差 {{ formatMoneyExact(current.plan_outstanding) }}
            </div>
            <div v-if="current?.contract_amount != null">
              合同 {{ formatMoneyExact(current.contract_amount) }}，已收
              {{ formatMoneyExact(current.contract_received) }}
            </div>
          </div>
        </el-form-item>
        <el-form-item label="实际到账金额" required>
          <el-input v-model="receiptForm.receivedAmount" class="!w-220px">
            <template #append>元</template>
          </el-input>
          <div class="fin-dialog__hint"
            >商务报称 {{ formatMoneyExact(current?.requested_amount) }}</div
          >
        </el-form-item>
        <el-form-item label="到账日期">
          <el-date-picker
            v-model="receiptForm.receivedDate"
            type="date"
            value-format="YYYY-MM-DD"
            class="!w-full"
          />
        </el-form-item>
        <el-form-item label="付款方">
          <ChannelPartySelect
            v-model="receiptForm.payerPartyId"
            :opportunity-id="current?.opportunity_id"
            role="payer"
          />
        </el-form-item>
        <el-form-item label="备注">
          <el-input
            v-model="receiptForm.note"
            type="textarea"
            :rows="2"
            placeholder="如：建行基本户 15:20 入账"
          />
        </el-form-item>
      </el-form>
      <!-- E-12：这笔钱核销到哪一期——自动配对最吻合的一期，也可手动点别的期 -->
      <ReceiptPlanMatcher
        v-if="receiptPlans.length"
        v-model="receiptForm.planId"
        :plans="receiptPlans"
        :requested-amount="Number(receiptForm.receivedAmount) || 0"
      />
      <el-form-item v-if="shortfall() > 0" label="差额处理">
        <el-checkbox v-model="receiptForm.withBankFee">
          差额 {{ formatAmount(shortfall(), '') }} 元记为银行手续费，同步发起平账申请给老板审批
        </el-checkbox>
        <!-- 平账申请必须带凭证，否则后端会拒收；这里直接让用户上传 -->
        <div v-if="receiptForm.withBankFee" class="fin-dialog__fee-upload">
          <ChannelUploadFile v-model="receiptForm.deductionFileIds" :limit="3" />
          <div class="fin-dialog__tip"
            >请上传银行扣费回单等凭证；不上传则只记备注，不自动发起平账申请。</div
          >
        </div>
      </el-form-item>
      <div class="fin-dialog__tip">确认后会自动建到账单、确认到账并顺位核销，一步完成。</div>
      <template #footer>
        <el-button @click="receiptVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitReceipt">确认已到账</el-button>
      </template>
    </el-dialog>

    <!-- 开票回传 -->
    <el-dialog v-model="issueVisible" title="已开出并回传" width="460px" append-to-body>
      <el-form label-position="top">
        <el-form-item label="项目">{{ current?.opportunity_name }}</el-form-item>
        <el-form-item label="开票金额" required>
          <el-input v-model="issueForm.amount" class="!w-220px">
            <template #append>元</template>
          </el-input>
        </el-form-item>
        <el-form-item label="发票号码">
          <el-input v-model="issueForm.invoiceNo" placeholder="选填" />
        </el-form-item>
        <el-form-item label="开票日期">
          <el-date-picker
            v-model="issueForm.issuedDate"
            type="date"
            value-format="YYYY-MM-DD"
            class="!w-full"
          />
        </el-form-item>
        <el-form-item label="电子发票附件（拖入后自动识票预填）">
          <ChannelUploadFile v-model="issueForm.replyFileIds" :limit="5" @change="onInvoiceFile" />
        </el-form-item>
        <div v-if="recognizing" class="fin-dialog__hint">正在识别发票…</div>
        <div v-else-if="recognizeNote" class="fin-dialog__hint">{{ recognizeNote }}</div>
        <el-form-item label="备注">
          <el-input v-model="issueForm.note" placeholder="选填" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="issueVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitIssue">已开出并回传</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<script setup lang="ts">
import {
  FinanceInstructionApi,
  FinanceInstruction,
  ReceiptConfirmRequest,
  InvoiceIssuedRequest,
  INSTRUCTION_TYPE_LABELS
} from '@/api/channel/financeinstruction'
import { OpportunityPartyApi } from '@/api/channel/opportunityparty'
import ChannelUploadFile from '../components/ChannelUploadFile.vue'
import ChannelPartySelect from '../components/ChannelPartySelect.vue'
import ReceiptPlanMatcher from '../finance/ReceiptPlanMatcher.vue'
import { useContractPlans } from '../finance/useContractPlans'
import { formatAmount, formatDateTime, formatMoneyExact } from '../components/useChannelFormat'
import { checkPermi } from '@/utils/permission'
import { resolveChannelFile } from '../components/useChannelFiles'
import { ElMessageBox } from 'element-plus'

/**
 * 财务「待开票 / 待查账」双队列（二期 §2.5）。
 *
 * 视觉按《UI视觉升级与设计规范》：两栏纯白细边框、浅灰标签、
 * 每个卡片只有一个实心蓝主按钮（确认已到账 / 已开出并回传）。
 */
defineOptions({ name: 'FinanceInstructionPool' })

const props = withDefaults(defineProps<{ collapsed?: boolean }>(), { collapsed: false })
const message = useMessage()
const loading = ref(false)
const saving = ref(false)
/** 财务处理权限：有它才是财务视角（双队列），否则显示「我发起的」回执 */
const canHandle = computed(() => checkPermi(['channel:finance:instruction:handle']))
const mine = ref<FinanceInstruction[]>([])
const MINE_STATUS: Record<string, string> = {
  pending: '财务处理中',
  completed: '已完成',
  not_arrived: '财务回复：暂未到账',
  rejected: '已驳回'
}
/** 下载回传的电子发票：先把 infra_file 编号换成真实 URL 再打开（路径 /get 只返回元数据 JSON） */
const downloadReply = async (item: FinanceInstruction) => {
  const ids = String(item.reply_file_ids || '').replace(/[\[\]"]/g, '')
  const first = ids
    .split(',')
    .map((id) => id.trim())
    .find(Boolean)
  if (!first) return
  const file = await resolveChannelFile(Number(first))
  if (file?.url) window.open(file.url)
}
const invoices = ref<FinanceInstruction[]>([])
const receipts = ref<FinanceInstruction[]>([])
const current = ref<FinanceInstruction>()

const INVOICE_TYPES: Record<string, string> = {
  special: '专票',
  normal: '普票',
  electronic: '电子票'
}
const invoiceTypeLabel = (type: string) => INVOICE_TYPES[type] ?? type

/** 购方四要素：财务开票要复制税号/开户行 */
const buyer = (item: FinanceInstruction): string[] => {
  if (!item.buyer_snapshot_json) return []
  try {
    const data = JSON.parse(item.buyer_snapshot_json) as Record<string, string>
    return [
      data.name ? `名称 ${data.name}` : '',
      data.taxNo ? `税号 ${data.taxNo}` : '',
      data.bankName ? `${data.bankName} ${data.bankAccount ?? ''}` : ''
    ].filter(Boolean)
  } catch {
    return []
  }
}

const load = async () => {
  loading.value = true
  try {
    if (canHandle.value) {
      const all = await FinanceInstructionApi.pending()
      invoices.value = all.filter((item) => item.instruction_type === 'issue_invoice')
      receipts.value = all.filter((item) => item.instruction_type === 'check_receipt')
    } else {
      mine.value = await FinanceInstructionApi.mine().catch(() => [])
      invoices.value = []
      receipts.value = []
    }
  } finally {
    loading.value = false
  }
}

const receiptVisible = ref(false)
/** 这一单还没收清的期次（选核销目标用） */
const { plans: receiptPlans, load: loadReceiptPlans } = useContractPlans()
const receiptForm = reactive<
  ReceiptConfirmRequest & { withBankFee: boolean; deductionFileIds: string }
>({
  receivedAmount: 0,
  receivedDate: null,
  payerPartyId: null,
  note: '',
  withBankFee: false,
  // 手续费平账的凭证（平账申请必填附件）
  deductionFileIds: '',
  // E-12：核销到哪一期（不选则后端按最早未收清自动选）
  planId: null
})

/** 报称金额与实际到账的差额（常见是银行手续费） */
const shortfall = () =>
  Math.round(
    ((current.value?.requested_amount ?? 0) - Number(receiptForm.receivedAmount || 0)) * 100
  ) / 100

const openReceipt = async (item: FinanceInstruction) => {
  current.value = item
  Object.assign(receiptForm, {
    receivedAmount: item.requested_amount,
    receivedDate: new Date().toISOString().slice(0, 10),
    payerPartyId: null,
    note: '',
    withBankFee: false,
    deductionFileIds: '',
    planId: item.receivable_plan_id ?? null
  })
  receiptVisible.value = true
  // 先把这一单的期次拉下来，配对结果出来会自动选中「金额最吻合」的那期
  loadReceiptPlans(item.contract_id)
  // 付款方只有一家时直接带出来，财务不用每次都点一下；多家时仍让人选
  try {
    const parties = (
      await OpportunityPartyApi.getOpportunityPartyPage({
        pageNo: 1,
        pageSize: 100,
        opportunityId: item.opportunity_id,
        role: 'payer'
      })
    ).list
    if (parties.length === 1 && parties[0].partyId) {
      receiptForm.payerPartyId = parties[0].partyId
    }
  } catch (error) {
    // 取不到就让用户自己选，不影响流程
  }
}

const submitReceipt = async () => {
  const amount = Number(String(receiptForm.receivedAmount).replace(/,/g, ''))
  if (Number.isNaN(amount) || amount <= 0) {
    message.warning('请填写实际到账金额')
    return
  }
  if (receiptForm.withBankFee && !receiptForm.deductionFileIds) {
    const ok = await ElMessageBox.confirm(
      '没有上传手续费凭证，差额只会记录在备注里，不会自动发起平账申请。要继续吗？',
      '缺少凭证',
      { type: 'warning', confirmButtonText: '仍然确认到账', cancelButtonText: '回去补凭证' }
    ).then(
      () => true,
      () => false
    )
    if (!ok) return
  }
  saving.value = true
  try {
    const result = await FinanceInstructionApi.confirmReceipt(current.value!.id, {
      ...receiptForm,
      receivedAmount: amount
    })
    message.success('已确认到账并核销')
    // P2：手续费平账是提交后异步发起；缺附件时后端返回 skipped，提示财务补凭证
    if (result?.bankFee === 'skipped') {
      message.warning('手续费平账需要凭证，已跳过自动发起，请在平账页带凭证补一张')
    } else if (result?.bankFee === 'queued') {
      message.info('手续费平账申请已按凭证发起，待总控审批')
    }
    receiptVisible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

const notArrived = async (item: FinanceInstruction) => {
  const { value } = await ElMessageBox.prompt('给商务的回执说明', '暂未到账', {
    inputValue: '截至今日未见入账',
    inputPlaceholder: '如：截至今日 16:00 建行基本户未见入账'
  })
  await FinanceInstructionApi.notArrived(item.id, value)
  message.success('已退回商务')
  await load()
}

const issueVisible = ref(false)
const issueForm = reactive<InvoiceIssuedRequest>({
  amount: 0,
  invoiceNo: '',
  issuedDate: null,
  invoiceType: null,
  replyFileIds: '',
  note: ''
})

const openIssue = (item: FinanceInstruction) => {
  current.value = item
  Object.assign(issueForm, {
    amount: item.requested_amount,
    invoiceNo: '',
    issuedDate: new Date().toISOString().slice(0, 10),
    invoiceType: item.invoice_type ?? null,
    replyFileIds: '',
    note: ''
  })
  issueVisible.value = true
}

/** 拖入/选好电子发票后调识票接口预填票号、日期、金额（无看图模型时给出提示，照常手填） */
const recognizing = ref(false)
const recognizeNote = ref('')
const onInvoiceFile = async () => {
  // 取最后一张附件来识别（一般一次只传一张票）
  const ids = String(issueForm.replyFileIds || '')
    .replace(/[\[\]"]/g, '')
    .split(',')
    .map((item) => Number(item.trim()))
    .filter((id) => !Number.isNaN(id) && id > 0)
  if (!ids.length) {
    recognizeNote.value = ''
    return
  }
  recognizing.value = true
  recognizeNote.value = ''
  try {
    const result = await FinanceInstructionApi.recognize(ids[ids.length - 1])
    if (result.recognized) {
      if (result.invoiceNo) issueForm.invoiceNo = result.invoiceNo
      if (result.issuedDate) issueForm.issuedDate = result.issuedDate
      if (result.amount) issueForm.amount = result.amount
      recognizeNote.value = '已按发票自动填好票号、日期和金额，请核对。'
    } else {
      recognizeNote.value = result.message || '没识别出来（是否配了看图模型），票号与金额请手填。'
    }
  } catch {
    recognizeNote.value = '识票失败，票号与金额请手填。'
  } finally {
    recognizing.value = false
  }
}

const submitIssue = async () => {
  const amount = Number(String(issueForm.amount).replace(/,/g, ''))
  if (Number.isNaN(amount) || amount <= 0) {
    message.warning('请填写开票金额')
    return
  }
  saving.value = true
  try {
    await FinanceInstructionApi.issueInvoice(current.value!.id, { ...issueForm, amount })
    message.success('已开出并回传')
    issueVisible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

/** 四期：0 条待处理时整块不渲染，占高为 0（铁律） */
const hasData = computed(
  () => invoices.value.length + receipts.value.length + mine.value.length > 0
)

onMounted(load)
</script>

<style scoped>
.fin-pool {
  margin-bottom: 16px;
}

.fin-pool__head {
  margin-bottom: 10px;
}

.fin-pool__cols {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(320px, 1fr));
  gap: 14px;
  align-items: start;
}

.fin-pool__col-title {
  padding-bottom: 6px;
  margin-bottom: 6px;
  font-size: 13px;
  color: var(--ch-ink-2);
  border-bottom: 1px solid var(--ch-border-light);
}

.fin-pool__empty {
  padding: 20px 0;
  font-size: 13px;
  color: var(--ch-ink-3);
  text-align: center;
}

.fin-card {
  padding: 8px 0;
  border-bottom: 1px solid var(--ch-border-light);
}

.fin-card:last-child {
  border-bottom: none;
}

.fin-card__head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  font-size: 13px;
}

.fin-card__opp {
  flex: 1;
  min-width: 0;
  color: var(--ch-ink);
}

.fin-card__amount {
  color: var(--ch-ink);
  font-weight: 600;
}

.fin-card__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 3px;
  font-size: 12px;
  color: var(--ch-ink-3);
}

.fin-card__buyer {
  display: flex;
  flex-direction: column;
  gap: 1px;
  margin-top: 4px;
  font-size: 12px;
  color: var(--ch-ink-2);
}

.fin-card__note {
  margin-top: 4px;
  font-size: 12px;
  color: var(--ch-ink-3);
}

.fin-card__actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 6px;
}

.fin-dialog__hint,
.fin-dialog__tip {
  font-size: 12px;
  color: var(--ch-ink-3);
}

.fin-dialog__ctx {
  font-size: 12px;
  line-height: 1.7;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}

.fin-dialog__tip {
  margin-top: 4px;
  color: var(--ch-amber);
}
</style>
