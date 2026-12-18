<template>
  <ContentWrap>
    <el-form
      class="-mb-15px"
      :model="queryParams"
      ref="queryFormRef"
      :inline="true"
      label-width="auto"
    >
      <el-form-item label="所属商机" prop="opportunityId">
        <OpportunitySelect
          v-model="queryParams.opportunityId"
          placeholder="搜索商机名称"
          class="!w-220px"
        />
      </el-form-item>
      <el-form-item label="发票号码" prop="invoiceNo">
        <el-input
          v-model="queryParams.invoiceNo"
          placeholder="请输入发票号码"
          clearable
          @keyup.enter="handleQuery"
          class="!w-200px"
        />
      </el-form-item>
      <el-form-item label="状态" prop="status">
        <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-160px">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_INVOICE_STATUS)"
            :key="dict.value"
            :label="dict.label"
            :value="dict.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-checkbox v-model="onlyMissing">只看待补票号</el-checkbox>
      </el-form-item>
      <el-form-item label="开票日期" prop="issuedDate">
        <el-date-picker
          v-model="queryParams.issuedDate"
          value-format="YYYY-MM-DD"
          type="daterange"
          start-placeholder="开始"
          end-placeholder="结束"
          class="!w-220px"
        />
      </el-form-item>
      <el-form-item>
        <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
        <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
        <el-button
          type="primary"
          plain
          @click="formRef.open('create')"
          v-hasPermi="['channel:invoice:create']"
        >
          <Icon icon="ep:plus" class="mr-5px" /> 登记待开票
        </el-button>
      </el-form-item>
    </el-form>
  </ContentWrap>

  <ContentWrap v-if="!isApple">
    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <div
      v-else
      class="invoice-table-wrap"
      :class="{ cd: isLiquid }"
      :data-glass="isLiquid ? 'table' : undefined"
    >
      <el-table
        v-loading="loading"
        :data="list"
        :stripe="true"
        :show-overflow-tooltip="true"
        :max-height="tableMaxHeight"
      >
        <el-table-column label="商机" min-width="160">
          <template #default="scope">{{ opportunityName(scope.row.opportunityId) }}</template>
        </el-table-column>
        <el-table-column label="合同" min-width="150">
          <template #default="scope">{{ contractName(scope.row.contractId) }}</template>
        </el-table-column>
        <el-table-column label="应收期次" min-width="130">
          <template #default="scope">{{ receivablePlanName(scope.row.receivablePlanId) }}</template>
        </el-table-column>
        <el-table-column label="发票号码" prop="invoiceNo" min-width="130">
          <template #default="scope">{{ scope.row.invoiceNo || '—' }}</template>
        </el-table-column>
        <el-table-column label="类型" width="130">
          <template #default="scope">
            <dict-tag :type="DICT_TYPE.CHANNEL_INVOICE_TYPE" :value="scope.row.invoiceType" />
          </template>
        </el-table-column>
        <el-table-column
          label="金额"
          align="right"
          prop="amount"
          min-width="140"
          :formatter="amountFormatter"
        />
        <el-table-column label="开票日期" prop="issuedDate" width="120">
          <template #default="scope">
            {{ scope.row.issuedDate || (scope.row.status === 'issued' ? '原表未记录' : '—') }}
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template #default="scope">
            <dict-tag :type="DICT_TYPE.CHANNEL_INVOICE_STATUS" :value="scope.row.status" />
          </template>
        </el-table-column>
        <el-table-column label="负责人" width="100">
          <template #default="scope">{{ userName(scope.row.ownerUserId) }}</template>
        </el-table-column>
        <el-table-column label="操作" align="center" width="200" :fixed="isApple ? false : 'right'">
          <template #default="scope">
            <template v-if="scope.row.status === 'draft'">
              <el-button
                link
                type="primary"
                @click="formRef.open('update', scope.row.id)"
                v-hasPermi="['channel:invoice:update']"
              >
                编辑
              </el-button>
              <el-button
                v-if="scope.row.status === 'draft'"
                link
                type="success"
                @click="issueRef.open(scope.row)"
                v-hasPermi="['channel:invoice:issue']"
              >
                登记已开票
              </el-button>
            </template>
            <el-button
              v-if="scope.row.status === 'issued'"
              v-hasPermi="['channel:invoice:void']"
              link
              type="warning"
              @click="redOffsetRef.open(scope.row)"
              >红冲</el-button
            >
            <el-button
              v-if="['draft', 'issued'].includes(scope.row.status)"
              link
              type="danger"
              @click="voidRef.open(scope.row, 'void')"
              v-hasPermi="['channel:invoice:void']"
            >
              {{ scope.row.status === 'issued' ? '作废' : '取消' }}
            </el-button>
            <el-button
              v-if="needsInvoiceNo(scope.row)"
              link
              type="primary"
              @click="fillInvoiceNo(scope.row)"
              v-hasPermi="['channel:invoice:update']"
            >
              补录发票号
            </el-button>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty :image-size="80" description="暂无开票记录" />
        </template>
      </el-table>
    </div>
    <template v-if="!isApple">
      <Pagination
        :total="total"
        v-model:page="queryParams.pageNo"
        v-model:limit="queryParams.pageSize"
        @pagination="getList"
      />
    </template>
  </ContentWrap>

  <ContentWrap v-if="isApple && !firstLoading" class="!mt-12px !mb-0">
    <div class="inv-metrics" aria-live="polite">
      <span
        >本页 <b>{{ list.length }}</b> 张票</span
      >
      <i class="inv-metrics__sep"></i>
      <span
        >合计 <b>{{ amountFormatter(null, null, pageAmount) }}</b></span
      >
      <i class="inv-metrics__sep"></i>
      <span class="is-muted">已开票 {{ pageIssued }}</span>
      <i class="inv-metrics__sep"></i>
      <span class="is-muted">待开票 {{ pageDraft }}</span>
    </div>
    <div
      class="invoice-inv-table"
      :class="{ cd: isLiquid }"
      :data-glass="isLiquid ? 'table' : undefined"
    >
      <AppleInvoiceTable
        :rows="list"
        :loading="loading"
        @edit="(row) => formRef?.open('update', row.id)"
        @issue="(row) => issueRef?.open(row)"
        @red-offset="(row) => redOffsetRef?.open(row)"
        @void="(row) => voidRef?.open(row, 'void')"
        @fill-no="(row) => fillInvoiceNo(row)"
      />
    </div>
    <Pagination
      class="mt-12px"
      :total="total"
      v-model:page="queryParams.pageNo"
      v-model:limit="queryParams.pageSize"
      @pagination="getList"
    />
  </ContentWrap>
  <InvoiceForm ref="formRef" @success="getList" />
  <InvoiceIssueDialog ref="issueRef" @success="getList" />
  <InvoiceRedOffsetDrawer ref="redOffsetRef" @success="getList" />
  <ChannelStatusDialog
    ref="voidRef"
    title="作废/红冲发票"
    :dict-type="DICT_TYPE.CHANNEL_INVOICE_STATUS"
    :transitions="{ draft: ['void'], issued: ['void'] }"
    :require-reason-for="['void']"
    :api="InvoiceApi.voidInvoice"
    @success="getList"
  />
</template>

<script setup lang="ts">
import InvoiceRedOffsetDrawer from './InvoiceRedOffsetDrawer.vue'
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { amountFormatter } from '../components/useChannelFormat'
import { InvoiceApi, Invoice } from '@/api/channel/invoice'
import { ElMessageBox } from 'element-plus'
import InvoiceForm from './InvoiceForm.vue'
import InvoiceIssueDialog from './InvoiceIssueDialog.vue'
import OpportunitySelect from '../components/OpportunitySelect.vue'
import ChannelStatusDialog from '../components/ChannelStatusDialog.vue'
import AppleInvoiceTable from './AppleInvoiceTable.vue'
import { useChannelNames } from '../components/useChannelNames'
import { useChannelTableHeight } from '../components/useChannelTableHeight'
import { useUiEdition } from '@/hooks/web/useUiEdition'

/** 开票管理：按应收计划登记待开票、登记已开票、作废/红冲 */
defineOptions({ name: 'ChannelInvoice' })

/** 八期 B-01/B-05：新版用卡片行台账（无固定列叠字），经典老版沿用原 table */
const { isApple, isLiquid } = useUiEdition()

const { userName, opportunityName, contractName, receivablePlanName, loadUsers } = useChannelNames()
const { tableMaxHeight } = useChannelTableHeight()
const loading = ref(true)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<Invoice[]>([])
const total = ref(0)
/** 新版卡片台账顶部的单行标尺：本页几张、合计多少、已开/待开各几条 */
const pageAmount = computed(() =>
  list.value.reduce((sum, row) => sum + (Number(row.amount) || 0), 0)
)
const pageIssued = computed(() => list.value.filter((row) => row.status === 'issued').length)
const pageDraft = computed(() => list.value.filter((row) => row.status === 'draft').length)
const queryFormRef = ref()
const formRef = ref()
const issueRef = ref()
const voidRef = ref()
const redOffsetRef = ref()
const queryParams = reactive<{
  pageNo: number
  pageSize: number
  opportunityId?: number
  invoiceNo?: string
  status?: string
  issuedDate: any[]
}>({
  pageNo: 1,
  pageSize: 10,
  opportunityId: undefined,
  invoiceNo: undefined,
  status: undefined,
  issuedDate: []
})

/**
 * e2e-full v5 P1-6：只看待补票号。
 * 后端没有专门的 missing 参数，但「原表未记录」是真实入库的占位票号
 * （见 ChannelInvoiceService.PLACEHOLDER_INVOICE_NOS），开票已发的行按这个票号 like 就能精确筛出，
 * 不破坏分页；取消勾选时恢复原有筛选。
 */
const onlyMissing = ref(false)
watch(onlyMissing, (on) => {
  queryParams.invoiceNo = on ? '原表未记录' : undefined
  queryParams.status = on ? 'issued' : undefined
  handleQuery()
})

/** 已开票但票号还是占位/空着：需要补录 */
const needsInvoiceNo = (row: Pick<Invoice, 'status' | 'invoiceNo'>) =>
  row.status === 'issued' && (!row.invoiceNo || row.invoiceNo === '原表未记录')

/** 补录发票号：复用后端 update-no 接口（权限 channel:invoice:update） */
const fillInvoiceNo = async (row: { id?: number | null; lockVersion?: number }) => {
  if (!row.id) return
  try {
    const { value } = await ElMessageBox.prompt('填上这张票的真实发票号码', '补录发票号', {
      inputPlaceholder: '例如 0441234567',
      inputValidator: (v: string) => (v && v.trim() ? true : '发票号不能为空'),
      confirmButtonText: '保存',
      cancelButtonText: '取消'
    })
    await InvoiceApi.updateInvoiceNo(row.id!, row.lockVersion ?? 0, value.trim())
    useMessage().success('发票号已补录')
    await getList()
  } catch {
    // 用户取消或校验失败，什么都不做
  }
}

const getList = async () => {
  loading.value = true
  try {
    const data = await InvoiceApi.getInvoicePage(queryParams)
    list.value = data.list
    total.value = data.total
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}
const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}
const resetQuery = () => {
  queryFormRef.value.resetFields()
  onlyMissing.value = false
  queryParams.invoiceNo = undefined
  queryParams.status = undefined
  handleQuery()
}

onMounted(() => {
  loadUsers()
  getList()
})
</script>

<style scoped>
/* 八期 B-05：新版卡片台账顶部的单行标尺（0.5px 竖切线，等宽数字） */
.inv-metrics {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
  padding: 0 2px 9px;
  font-size: 12px;
  color: var(--ap-ink-2);
}

.inv-metrics b {
  font-family: var(--ap-font-num);
  font-size: 13px;
  font-variant-numeric: tabular-nums;
  font-weight: 500;
  color: var(--ap-ink-1);
}

.inv-metrics .is-muted {
  color: var(--ap-ink-3);
}

.inv-metrics__sep {
  width: 0.5px;
  height: 12px;
  background: var(--ap-line);
}

/* ------------------------------------------------------------------ */
/* 九期 Phase 3：开票台账 LiquidGlass 令牌体系（classic 老版零污染）    */
/* ------------------------------------------------------------------ */
html[data-ui-edition='liquid'] .inv-metrics {
  color: var(--tx2);
}

html[data-ui-edition='liquid'] .inv-metrics b {
  font-variant-numeric: tabular-nums;
  font-feature-settings: 'tnum' 1;
  color: var(--tx);
}

html[data-ui-edition='liquid'] .inv-metrics .is-muted {
  color: var(--tx3);
}

html[data-ui-edition='liquid'] .inv-metrics__sep {
  background: var(--line2);
}

/* 开票台账：主汇总指标 + 表格容器透明 + 圆角 --r（classic 固定列实底规则不动） */
html[data-ui-edition='liquid'] .invoice-table-wrap {
  padding: 6px 8px;
  background: transparent;
  border-radius: var(--r);
}

html[data-ui-edition='liquid'] .invoice-inv-table {
  padding: 10px 12px;
  background: transparent;
  border-radius: var(--r);
}
</style>
