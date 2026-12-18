<template>
  <ContentWrap>
    <!-- 搜索工作栏 -->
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
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="到账记录编码" prop="code">
        <el-input
          v-model="queryParams.code"
          placeholder="请输入到账记录编码"
          clearable
          @keyup.enter="handleQuery"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="状态" prop="status">
        <el-select v-model="queryParams.status" placeholder="请选择状态" clearable class="!w-240px">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_RECEIPT_STATUS)"
            :key="dict.value"
            :label="dict.label"
            :value="dict.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="创建时间" prop="createTime" v-show="isExpand">
        <el-date-picker
          v-model="queryParams.createTime"
          value-format="YYYY-MM-DD HH:mm:ss"
          type="daterange"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          :default-time="[new Date(1970, 0, 1, 0, 0, 0), new Date(1970, 0, 1, 23, 59, 59)]"
          class="!w-220px"
        />
      </el-form-item>
      <el-form-item>
        <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
        <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
        <el-button @click="isExpand = !isExpand"
          >{{ isExpand ? '收起' : '展开'
          }}<Icon :icon="isExpand ? 'ep:arrow-up' : 'ep:arrow-down'" class="ml-5px"
        /></el-button>
        <el-button
          type="primary"
          plain
          @click="openForm('create')"
          v-hasPermi="['channel:receipt:create']"
        >
          <Icon icon="ep:plus" class="mr-5px" /> 新增
        </el-button>
        <el-button
          type="success"
          plain
          @click="handleExport"
          :loading="exportLoading"
          v-hasPermi="['channel:receipt:export']"
        >
          <Icon icon="ep:download" class="mr-5px" /> 导出
        </el-button>
        <ChannelColumnSetting v-model="hidden" :columns="columnOptions" />
      </el-form-item>
    </el-form>
  </ContentWrap>

  <!-- 列表 -->
  <ContentWrap>
    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table
      row-key="id"
      v-else
      v-loading="loading"
      :data="list"
      :stripe="true"
      :show-overflow-tooltip="true"
      :max-height="tableMaxHeight"
    >
      <el-table-column v-if="!isHidden('id')" label="编号" align="center" prop="id" width="80" />
      <el-table-column
        v-if="!isHidden('opportunity')"
        label="所属商机"
        align="left"
        min-width="150"
      >
        <template #default="scope">{{ opportunityName(scope.row.opportunityId) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('code')"
        label="到账记录编码"
        align="center"
        prop="code"
        width="150"
      />
      <el-table-column
        v-if="!isHidden('payerParty')"
        label="实际付款主体"
        align="left"
        min-width="170"
      >
        <template #default="scope">{{ partyName(scope.row.payerPartyId) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('amount')"
        label="实际到账金额"
        align="right"
        prop="amount"
        :formatter="amountFormatter"
        sortable
        min-width="140"
      />
      <el-table-column
        v-if="!isHidden('currency')"
        label="币种"
        align="center"
        prop="currency"
        width="110"
      />
      <el-table-column
        v-if="!isHidden('receivedTime')"
        label="实际到账时间"
        align="center"
        prop="receivedTime"
        :formatter="dateTimeFormatter"
        width="180"
      />
      <el-table-column
        v-if="!isHidden('bankReference')"
        label="银行交易参考号"
        align="left"
        prop="bankReference"
        min-width="160"
      />
      <el-table-column
        v-if="!isHidden('status')"
        label="状态"
        align="center"
        prop="status"
        width="110"
      >
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_RECEIPT_STATUS" :value="scope.row.status" />
        </template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('confirmedBy')"
        label="到账核验用户"
        align="left"
        min-width="150"
      >
        <template #default="scope">{{ userName(scope.row.confirmedBy) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('confirmedTime')"
        label="到账核验时间"
        align="center"
        prop="confirmedTime"
        :formatter="dateFormatter"
        width="180"
      />
      <el-table-column
        v-if="!isHidden('remark')"
        label="到账备注"
        align="left"
        prop="remark"
        min-width="200"
      />
      <el-table-column v-if="!isHidden('attachment')" label="到账凭证" align="left" min-width="160">
        <template #default="scope">
          <ChannelAttachment :value="scope.row.attachmentFileIds" />
        </template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('createTime')"
        label="创建时间"
        align="center"
        prop="createTime"
        :formatter="dateFormatter"
        sortable
        width="180"
      />
      <el-table-column label="操作" align="center" fixed="right" min-width="200">
        <template #default="scope">
          <el-button
            link
            type="primary"
            @click="openForm('update', scope.row.id)"
            v-hasPermi="['channel:receipt:update']"
            >编辑</el-button
          >
          <el-button
            v-if="scope.row.status === 'draft'"
            link
            type="primary"
            @click="handleConfirm(scope.row)"
            v-hasPermi="['channel:receipt:confirm']"
            >确认</el-button
          >
          <el-button
            v-if="scope.row.status !== 'void'"
            link
            type="danger"
            @click="voidRef.open({ ...scope.row, name: scope.row.code })"
            v-hasPermi="['channel:receipt:void']"
            >作废</el-button
          >
        </template>
      </el-table-column>
      <template #empty>
        <el-empty :image-size="80" description="暂无到账流水" />
      </template>
    </el-table>
    <!-- 分页 -->
    <Pagination
      :total="total"
      v-model:page="queryParams.pageNo"
      v-model:limit="queryParams.pageSize"
      @pagination="getList"
    />
  </ContentWrap>

  <ReceiptForm ref="formRef" @success="getList" />
  <ChannelStatusDialog
    ref="voidRef"
    title="作废到账记录"
    :dict-type="DICT_TYPE.CHANNEL_RECEIPT_STATUS"
    :transitions="{ draft: ['void'], confirmed: ['void'] }"
    :require-reason-for="['void']"
    :api="voidApi"
    @success="getList"
  />
</template>

<script setup lang="ts">
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { dateFormatter, dateTimeFormatter, amountFormatter } from '../components/useChannelFormat'
import download from '@/utils/download'
import { ReceiptApi, Receipt } from '@/api/channel/receipt'
import ReceiptForm from './ReceiptForm.vue'
import OpportunitySelect from '../components/OpportunitySelect.vue'
import ChannelStatusDialog from '../components/ChannelStatusDialog.vue'
import ChannelAttachment from '../components/ChannelAttachment.vue'
import { useChannelNames } from '../components/useChannelNames'
import { useChannelTableHeight } from '../components/useChannelTableHeight'
import { useChannelColumns } from '../components/useChannelColumns'
import ChannelColumnSetting from '../components/ChannelColumnSetting.vue'

/** 实际到账流水 列表 */
defineOptions({ name: 'ChannelReceipt' })

const message = useMessage() // 消息弹窗
const { tableMaxHeight } = useChannelTableHeight() // 表格高度自适应
const { hidden, isHidden } = useChannelColumns([
  'bankReference',
  'remark',
  'attachment',
  'createTime'
]) // 列显隐
const isExpand = ref(false) // 搜索区展开/收起
const columnOptions = [
  { key: 'id', label: '编号' },
  { key: 'opportunity', label: '所属商机' },
  { key: 'code', label: '到账记录编码' },
  { key: 'payerParty', label: '实际付款主体' },
  { key: 'amount', label: '实际到账金额' },
  { key: 'currency', label: '币种' },
  { key: 'receivedTime', label: '实际到账时间' },
  { key: 'bankReference', label: '银行交易参考号' },
  { key: 'status', label: '状态' },
  { key: 'confirmedBy', label: '到账核验用户' },
  { key: 'confirmedTime', label: '到账核验时间' },
  { key: 'remark', label: '到账备注' },
  { key: 'attachment', label: '到账凭证' },
  { key: 'createTime', label: '创建时间' }
]
const { userName, partyName, opportunityName, loadUsers, loadParties, loadOpportunities } =
  useChannelNames()

const voidApi = (data: any) => ReceiptApi.voidReceipt(data)

const loading = ref(true) // 列表的加载中
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<Receipt[]>([]) // 列表的数据
const total = ref(0) // 列表的总页数
const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  opportunityId: undefined,
  code: undefined,
  status: undefined,
  createTime: []
})
const queryFormRef = ref() // 搜索的表单
const exportLoading = ref(false) // 导出的加载中
const formRef = ref()
const voidRef = ref()

/** 查询列表 */
const getList = async () => {
  loading.value = true
  try {
    const data = await ReceiptApi.getReceiptPage(queryParams)
    list.value = data.list
    total.value = data.total
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

/** 搜索按钮操作 */
const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}

/** 重置按钮操作 */
const resetQuery = () => {
  queryFormRef.value.resetFields()
  handleQuery()
}

const openForm = (type: 'create' | 'update', id?: number) => formRef.value.open(type, id)

const handleConfirm = async (row: Receipt) => {
  if (!row.id || row.lockVersion === undefined) return
  try {
    await message.confirm(`确认到账记录【${row.code}】？确认后将无法直接修改金额。`)
    await ReceiptApi.confirmReceipt({ id: row.id, lockVersion: row.lockVersion })
    message.success('已确认到账')
    await getList()
  } catch {}
}

/** 导出按钮操作 */
const handleExport = async () => {
  try {
    // 导出的二次确认
    await message.exportConfirm()
  } catch {
    return
  }
  exportLoading.value = true
  try {
    // 发起导出
    const data = await ReceiptApi.exportReceipt(queryParams)
    download.excel(data, '实际到账流水.xls')
  } catch {
    message.error('导出失败，请稍后重试')
  } finally {
    exportLoading.value = false
  }
}

/** 初始化 **/
onMounted(async () => {
  await Promise.all([loadUsers(), loadParties(), loadOpportunities()])
  getList()
})
</script>
