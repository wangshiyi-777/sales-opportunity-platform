<template>
  <div class="payable">
    <div class="payable__head">
      <b>背靠背应付</b>
      <span class="payable__muted">外包/供应商的钱，项目回款到了再付</span>
      <el-button
        link
        type="primary"
        size="small"
        class="ml-auto"
        v-hasPermi="['channel:payable:query']"
        @click="openForm()"
      >
        <Icon icon="ep:plus" class="mr-2px" /> 登记应付
      </el-button>
    </div>
    <div v-for="row in list" :key="row.id" class="payable__row">
      <span class="payable__payee">{{ row.payee }}</span>
      <b>{{ formatAmount(row.amount, '') }}</b>
      <span class="payable__muted">{{ row.dueDate ? '约定 ' + row.dueDate : '' }}</span>
      <el-tag v-if="row.status === 'paid'" type="success" size="small"
        >已付 {{ row.paidDate || '' }}</el-tag
      >
      <el-tag v-else-if="row.covered" type="warning" size="small">回款已到，可安排付款</el-tag>
      <el-tag v-else type="info" size="small">待付</el-tag>
      <span class="ml-auto"></span>
      <el-button link size="small" type="primary" @click="openForm(row)">编辑</el-button>
      <el-button link size="small" type="danger" @click="remove(row)">删除</el-button>
    </div>

    <Drawer v-model="visible" title="背靠背应付" width="440px">
      <el-form :model="form" label-position="top">
        <el-form-item label="收款方" required>
          <el-input v-model="form.payee" maxlength="200" />
        </el-form-item>
        <el-form-item label="应付金额" required>
          <el-input v-model="form.amount"><template #append>元</template></el-input>
          <div v-if="amountWan" class="mt-2px text-12px text-[#5C6066]">= {{ amountWan }}</div>
        </el-form-item>
        <el-form-item label="约定付款日">
          <el-date-picker
            v-model="form.dueDate"
            type="date"
            value-format="YYYY-MM-DD"
            class="!w-full"
          />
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
import { formatAmount, formatWan } from '../components/useChannelFormat'

/** 商机详情「到账/核销」页签里的背靠背应付：只看本项目，回款到了提示可付 */
defineOptions({ name: 'ChannelPayablePanel' })

const props = defineProps<{ opportunityId: number }>()
const message = useMessage()
const list = ref<Payable[]>([])
const visible = ref(false)
const saving = ref(false)
const form = reactive<Payable>({
  payee: '',
  amount: '',
  dueDate: null,
  status: 'open',
  paidDate: null,
  remark: ''
})

/** 金额实时换算成「万」，避免用户数位数（25 的表单规范） */
const amountWan = computed(() => {
  const raw = form.amount
  const num = Number(raw)
  if (!raw || Number.isNaN(num)) return ''
  return Math.abs(num) < 10000 ? `${num.toFixed(2)} 元` : formatWan(num)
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
    remark: row?.remark ?? ''
  })
  visible.value = true
}

const submit = async () => {
  const amount = Number(String(form.amount).replace(/,/g, ''))
  if (!form.payee.trim() || Number.isNaN(amount) || amount < 0) {
    message.warning('请填写收款方和不小于 0 的金额')
    return
  }
  saving.value = true
  try {
    const data = { ...form, opportunityId: props.opportunityId, amount }
    if (form.id) await PayableApi.update(data)
    else await PayableApi.create(data)
    message.success('已保存')
    visible.value = false
    await load()
  } finally {
    saving.value = false
  }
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
