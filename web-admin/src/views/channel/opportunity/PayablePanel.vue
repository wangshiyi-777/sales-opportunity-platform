<template>
  <div class="payable">
    <div class="payable__head">
      <b>收到钱再付的款</b>
      <span class="payable__muted">外包/供应商的钱，项目回款到了再付</span>
      <el-button
        link
        type="primary"
        size="small"
        class="ml-auto"
        v-hasPermi="['channel:payable:create']"
        @click="openForm()"
      >
        <Icon icon="ep:plus" class="mr-2px" /> 登记应付
      </el-button>
    </div>
    <div v-for="row in list" :key="row.id" class="payable__row">
      <span class="payable__payee">{{ row.payee }}</span>
      <el-tag v-if="row.costCategory && row.costCategory !== 'outsource'" size="small" type="info">
        {{ COST_CATEGORY_LABELS[row.costCategory] }}
      </el-tag>
      <b>{{ formatMoneyExact(row.amount) }}</b>
      <span class="payable__muted">{{ row.dueDate ? '约定 ' + row.dueDate : '' }}</span>
      <el-tag v-if="row.status === 'paid'" type="success" size="small"
        >已付 {{ row.paidDate || '' }}</el-tag
      >
      <el-tag v-else-if="row.cashSufficient" type="warning" size="small">可付款</el-tag>
      <el-tag v-else-if="row.conditionMet === false" type="info" size="small"
        >等待关联期次核销</el-tag
      >
      <el-tag v-else type="info" size="small"
        >可用资金差 {{ formatMoneyExact(row.cashShortfall) }}</el-tag
      >
      <span class="ml-auto"></span>
      <el-button
        v-if="row.status === 'open' && row.cashSufficient"
        v-hasPermi="['channel:payable:update']"
        link
        type="success"
        @click="confirmPay(row)"
        >确认付款</el-button
      >
      <el-button
        v-if="row.status === 'open' && !row.cashSufficient && canSecret"
        v-hasPermi="['channel:payable:update']"
        link
        type="warning"
        @click="confirmPay(row, true)"
        >特批垫付</el-button
      >
      <el-button
        link
        size="small"
        type="primary"
        v-hasPermi="['channel:payable:update']"
        @click="openForm(row)"
        >编辑</el-button
      >
      <el-button
        link
        size="small"
        type="danger"
        v-hasPermi="['channel:payable:delete']"
        @click="remove(row)"
        >删除</el-button
      >
    </div>

    <Drawer v-model="visible" title="收到钱再付的款" width="440px">
      <el-form :model="form" label-position="top">
        <el-form-item label="收款方" required>
          <el-input v-model="form.payee" maxlength="200" />
        </el-form-item>
        <el-form-item label="成本类别" required>
          <el-radio-group v-model="form.costCategory">
            <el-radio v-for="(label, key) in COST_CATEGORY_LABELS" :key="key" :value="key">
              {{ label }}
            </el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="应付金额" required>
          <el-input v-model="form.amount"><template #append>元</template></el-input>
          <div
            v-if="amountWan"
            class="mt-2px text-12px text-[var(--ap-ink-3,var(--el-text-color-secondary))]"
            >= {{ amountWan }}</div
          >
        </el-form-item>
        <el-form-item label="关联合同">
          <ContractSelect
            v-model="form.contractId"
            kind="own"
            :opportunity-id="opportunityId"
            placeholder="先选本方合同，再选上游期次"
            @update:model-value="form.linkedReceivablePlanId = null"
          />
          <div class="text-12px text-[var(--el-text-color-secondary)]">
            只列当前商机的本方合同，避免串到别的项目。
          </div>
        </el-form-item>
        <el-form-item label="上游收款期次">
          <ReceivablePlanSelect
            v-if="form.contractId"
            v-model="form.linkedReceivablePlanId"
            :contract-id="form.contractId"
            placeholder="可选，绑定后该期核销到账才允许付款"
          />
          <div
            v-else-if="form.linkedReceivablePlanId"
            class="text-12px text-[var(--el-text-color-warning)]"
          >
            已绑定第 {{ form.linkedReceivablePlanId }} 号期次，但缺关联合同；补选合同后可重新绑定。
          </div>
          <div v-else class="text-12px text-[var(--el-text-color-secondary)]">
            先选关联合同，才能绑定上游收款期次。
          </div>
          <div v-if="form.contractId" class="text-12px text-[var(--el-text-color-secondary)]">
            绑定后：该期次核销到账前这笔应付只能等；核销到账后按现金池顺序可付。
          </div>
        </el-form-item>
        <el-form-item label="约定付款日">
          <el-date-picker
            v-model="form.dueDate"
            type="date"
            value-format="YYYY-MM-DD"
            class="!w-full"
          />
        </el-form-item>
        <el-form-item label="进项票状态">
          <el-radio-group v-model="form.inputInvoiceStatus">
            <el-radio v-for="(label, key) in INPUT_INVOICE_STATUS_LABELS" :key="key" :value="key">
              {{ label }}
            </el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="form.inputInvoiceStatus !== 'none'" label="进项税率">
          <el-input v-model="form.inputTaxRate" class="!w-180px"
            ><template #append>%</template></el-input
          >
        </el-form-item>
        <el-form-item v-if="form.inputInvoiceStatus !== 'none'" label="进项票号">
          <el-input v-model="form.inputInvoiceNo" maxlength="64" placeholder="选填" />
        </el-form-item>
        <el-form-item label="付款水单">
          <ChannelUploadFile v-model="form.fileIds" :limit="10" />
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status">
            <el-radio value="open">待付</el-radio>
            <el-radio value="paid">已付</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="form.status === 'paid'" label="付款日">
          <el-date-picker
            v-model="form.paidDate"
            type="date"
            value-format="YYYY-MM-DD"
            class="!w-full"
          />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" maxlength="500" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="visible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">保存应付</el-button>
      </template>
    </Drawer>
  </div>
</template>

<script setup lang="ts">
import { Payable, PayableApi } from '@/api/channel/payable'
import ReceivablePlanSelect from '../components/ReceivablePlanSelect.vue'
import ContractSelect from '../components/ContractSelect.vue'
import ChannelUploadFile from '../components/ChannelUploadFile.vue'
import { useChannelPerm } from '../components/useChannelPerm'
import { formatAmountWan, formatMoneyExact } from '../components/useChannelFormat'

/** 商机详情「到账/核销」页签里的背靠背应付：只看本项目，回款到了提示可付 */
defineOptions({ name: 'ChannelPayablePanel' })

const props = defineProps<{ opportunityId: number }>()
const message = useMessage()
const { canSecret } = useChannelPerm()

/** 扩展字段的展示口径：与后端 PayableSaveReqVO 校验的白名单一致 */
const COST_CATEGORY_LABELS: Record<NonNullable<Payable['costCategory']>, string> = {
  outsource: '外包',
  purchase: '采购',
  other: '其它'
}
const INPUT_INVOICE_STATUS_LABELS: Record<NonNullable<Payable['inputInvoiceStatus']>, string> = {
  none: '未收票',
  pending: '待开票',
  received: '已收票'
}

const list = ref<Payable[]>([])
const visible = ref(false)
const saving = ref(false)
const form = reactive<Payable>({
  payee: '',
  amount: '',
  dueDate: null,
  status: 'open',
  paidDate: null,
  remark: '',
  // R5-07：编辑时记下打开那刻的版本号，保存回传，后端据此防止后写覆盖
  lockVersion: undefined
})

/** 金额实时换算成「万」，避免用户数位数（25 的表单规范） */
const amountWan = computed(() => {
  const raw = form.amount
  const num = Number(raw)
  if (!raw || Number.isNaN(num)) return ''
  return formatAmountWan(num)
})

const load = async () => {
  try {
    list.value = (await PayableApi.list()).filter(
      (item) => item.opportunityId === props.opportunityId
    )
  } catch {
    list.value = []
  }
}
watch(() => props.opportunityId, load, { immediate: true })

const openForm = (row?: Payable) => {
  Object.assign(form, {
    id: row?.id,
    contractId: row?.contractId ?? null,
    payee: row?.payee ?? '',
    amount: row?.amount ?? '',
    dueDate: row?.dueDate ?? null,
    status: row?.status ?? 'open',
    paidDate: row?.paidDate ?? null,
    remark: row?.remark ?? '',
    linkedReceivablePlanId: row?.linkedReceivablePlanId ?? null,
    costCategory: row?.costCategory ?? 'outsource',
    inputInvoiceStatus: row?.inputInvoiceStatus ?? 'none',
    inputTaxRate: row?.inputTaxRate ?? undefined,
    inputInvoiceNo: row?.inputInvoiceNo ?? '',
    fileIds: row?.fileIds ?? '',
    lockVersion: row?.lockVersion
  })
  visible.value = true
}

const submit = async () => {
  const amount = Number(String(form.amount).replace(/,/g, ''))
  if (!form.payee.trim() || Number.isNaN(amount) || amount < 0) {
    message.warning('请填写收款方和不小于 0 的金额')
    return
  }
  const taxRate = form.inputTaxRate == null ? undefined : Number(form.inputTaxRate)
  if (taxRate != null && (Number.isNaN(taxRate) || taxRate < 0 || taxRate > 100)) {
    message.warning('进项税率应为 0 到 100 之间的数字')
    return
  }
  saving.value = true
  try {
    const data = {
      ...form,
      opportunityId: props.opportunityId,
      amount,
      inputTaxRate: taxRate,
      inputInvoiceNo: form.inputInvoiceNo?.trim() || undefined
    }
    if (form.id) await PayableApi.update(data)
    else await PayableApi.create(data)
    message.success('已保存')
    visible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

const confirmPay = async (row: Payable, allowAdvanceFunding = false) => {
  if (!row.id) return
  await message.confirm(
    allowAdvanceFunding
      ? '特批垫资付款：本次付款将超过项目已核销回款的可用资金，确认由公司垫资支付？'
      : '确认已向供应商付款？'
  )
  await PayableApi.confirmPay(row.id, allowAdvanceFunding)
  message.success(allowAdvanceFunding ? '已按特批垫资确认付款' : '付款已确认')
  await load()
}

const remove = async (row: Payable) => {
  await message.dangerConfirm('删除后不可恢复。', {
    title: `删除给「${row.payee}」的这笔应付？`,
    action: '删除'
  })
  await PayableApi.remove(row.id!)
  message.success('已删除')
  await load()
}
</script>

<style scoped>
.payable {
  margin-top: 12px;
}

.payable__head,
.payable__row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  font-size: 13px;
}

.payable__row {
  padding: 6px 0;
  border-top: 1px solid var(--el-border-color-extra-light);
}

.payable__row b {
  font-variant-numeric: tabular-nums;
}

.payable__payee {
  min-width: 120px;
}

.payable__muted {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
