<template>
  <ContentWrap>
    <el-alert
      v-if="dueList.length"
      :title="`有 ${dueList.length} 笔应付对应项目回款已到，可安排付款`"
      type="success"
      :closable="false"
      show-icon
      class="mb-8px"
    />
    <div class="mb-8px flex items-center justify-between">
      <el-radio-group v-model="status" @change="load">
        <el-radio-button value="open">待付</el-radio-button>
        <el-radio-button value="paid">已付</el-radio-button>
      </el-radio-group>
      <el-button type="primary" plain @click="openForm()" v-hasPermi="['channel:payable:query']">
        <Icon icon="ep:plus" class="mr-5px" />新增应付
      </el-button>
    </div>

    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table v-else v-loading="loading" :data="list" :stripe="true">
      <el-table-column label="项目" min-width="180" show-overflow-tooltip>
        <template #default="{ row }">{{ row.opportunityName || row.opportunityId }}</template>
      </el-table-column>
      <el-table-column label="收款方" prop="payee" min-width="150" show-overflow-tooltip />
      <el-table-column label="应付金额" min-width="130" align="right">
        <template #default="{ row }">{{ formatAmount(row.amount) }}</template>
      </el-table-column>
      <el-table-column label="项目已回款" min-width="130" align="right">
        <template #default="{ row }">{{ formatAmount(row.receivedAmount) }}</template>
      </el-table-column>
      <el-table-column label="约定付款日" prop="dueDate" min-width="120" />
      <el-table-column label="状态" min-width="120" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.status === 'paid'" type="success" size="small">已付</el-tag>
          <el-tag v-else-if="row.covered" type="warning" size="small">回款已到</el-tag>
          <el-tag v-else type="info" size="small">待付</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="140" align="center" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openForm(row)">编辑</el-button>
          <el-button link type="danger" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
      <template #empty><el-empty description="暂无应付记录" :image-size="80" /></template>
    </el-table>
  </ContentWrap>

  <Drawer v-model="visible" title="背靠背应付" width="480px">
    <el-form :model="form" label-width="100px">
      <el-form-item label="关联商机" required>
        <OpportunitySelect v-model="form.opportunityId" placeholder="搜索商机" />
      </el-form-item>
      <el-form-item label="关联合同">
        <ContractSelect v-model="form.contractId" placeholder="可选，搜索合同" />
      </el-form-item>
      <el-form-item label="收款方" required>
        <el-input v-model="form.payee" maxlength="200" />
      </el-form-item>
      <el-form-item label="应付金额" required>
        <el-input v-model="form.amount"><template #append>元</template></el-input>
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
      <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { Payable, PayableApi } from '@/api/channel/payable'
import OpportunitySelect from '../components/OpportunitySelect.vue'
import ContractSelect from '../components/ContractSelect.vue'
import { formatAmount } from '../components/useChannelFormat'

defineOptions({ name: 'ChannelPayable' })

const message = useMessage()
const status = ref<'open' | 'paid'>('open')
const list = ref<Payable[]>([])
const dueList = ref<Payable[]>([])
const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const visible = ref(false)
const saving = ref(false)
const form = reactive<Payable>({
  opportunityId: null,
  contractId: null,
  payee: '',
  amount: '',
  dueDate: null,
  status: 'open',
  paidDate: null,
  remark: ''
})

const load = async () => {
  loading.value = true
  try {
    list.value = await PayableApi.list(status.value)
    dueList.value = status.value === 'open' ? await PayableApi.due() : []
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

const openForm = (row?: Payable) => {
  Object.assign(form, {
    id: row?.id,
    opportunityId: row?.opportunityId ?? null,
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
  if (!form.opportunityId) {
    message.warning('请选择关联商机')
    return
  }
  const amount = Number(String(form.amount).replace(/,/g, ''))
  if (Number.isNaN(amount) || amount < 0) {
    message.warning('请填写不小于 0 的应付金额')
    return
  }
  saving.value = true
  try {
    const data: Payable = { ...form, amount }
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
  await message.dangerConfirm('删除后这笔应付不可恢复。', {
    title: `删除对「${row.payee}」的应付？`,
    action: '删除'
  })
  await PayableApi.remove(row.id!)
  message.success('已删除')
  await load()
}

onMounted(load)
</script>
