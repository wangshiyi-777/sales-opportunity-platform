<template>
  <ContentWrap>
    <!-- 搜索工作栏 -->
    <el-form
      class="-mb-15px"
      :model="queryParams"
      ref="queryFormRef"
      :inline="true"
      label-width="68px"
    >
      <el-form-item label="状态" prop="status">
        <el-select v-model="queryParams.status" placeholder="请选择状态" clearable class="!w-240px">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_RECEIPT_ALLOCATION_STATUS)"
            :key="dict.value"
            :label="dict.label"
            :value="dict.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="创建时间" prop="createTime">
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
        <el-button
          type="primary"
          plain
          @click="allocateRef.open()"
          v-hasPermi="['channel:receipt-allocation:allocate']"
        >
          <Icon icon="ep:plus" class="mr-5px" /> 核销
        </el-button>
        <el-button
          type="success"
          plain
          @click="handleExport"
          :loading="exportLoading"
          v-hasPermi="['channel:receipt-allocation:export']"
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
      v-else
      row-key="id"
      v-loading="loading"
      :data="list"
      :stripe="true"
      :show-overflow-tooltip="true"
      :max-height="tableMaxHeight"
    >
      <el-table-column v-if="!isHidden('id')" label="编号" align="center" prop="id" width="80" />
      <el-table-column v-if="!isHidden('receipt')" label="到账记录" align="left" min-width="150">
        <template #default="scope">{{ receiptCode(scope.row.receiptId) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('receivablePlan')"
        label="应收计划"
        align="left"
        min-width="150"
      >
        <template #default="scope">{{ receivablePlanName(scope.row.receivablePlanId) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('amount')"
        label="本次核销金额"
        align="right"
        prop="amount"
        :formatter="amountFormatter"
        sortable
        min-width="120"
      />
      <el-table-column
        v-if="!isHidden('status')"
        label="状态"
        align="center"
        prop="status"
        width="110"
      >
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_RECEIPT_ALLOCATION_STATUS" :value="scope.row.status" />
        </template>
      </el-table-column>
      <el-table-column v-if="!isHidden('allocatedBy')" label="核销人" align="left" min-width="150">
        <template #default="scope">{{ userName(scope.row.allocatedBy) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('allocatedTime')"
        label="核销时间"
        align="center"
        prop="allocatedTime"
        :formatter="dateFormatter"
        width="180"
      />
      <el-table-column v-if="!isHidden('reversedBy')" label="冲销人" align="left" min-width="150">
        <template #default="scope">{{ userName(scope.row.reversedBy) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('reversedTime')"
        label="冲销时间"
        align="center"
        prop="reversedTime"
        :formatter="dateFormatter"
        width="180"
      />
      <el-table-column
        v-if="!isHidden('reversalReason')"
        label="冲销原因"
        align="left"
        prop="reversalReason"
        min-width="200"
      />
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
            v-if="scope.row.status === 'active'"
            link
            type="danger"
            @click="reverseRef.open(scope.row)"
            v-hasPermi="['channel:receipt-allocation:reverse']"
            >冲销</el-button
          >
        </template>
      </el-table-column>
      <template #empty>
        <el-empty :image-size="80" description="暂无核销记录" />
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

  <ReceiptAllocationAllocateDialog ref="allocateRef" @success="getList" />
  <ReceiptAllocationReverseDialog ref="reverseRef" @success="getList" />
</template>

<script setup lang="ts">
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { dateFormatter, amountFormatter } from '../components/useChannelFormat'
import download from '@/utils/download'
import { ReceiptAllocationApi, ReceiptAllocation } from '@/api/channel/receiptallocation'
import ReceiptAllocationAllocateDialog from './ReceiptAllocationAllocateDialog.vue'
import ReceiptAllocationReverseDialog from './ReceiptAllocationReverseDialog.vue'
import { useChannelNames } from '../components/useChannelNames'
import { useChannelTableHeight } from '../components/useChannelTableHeight'
import { useChannelColumns } from '../components/useChannelColumns'
import ChannelColumnSetting from '../components/ChannelColumnSetting.vue'

/** 到账与应收计划核销 列表 */
defineOptions({ name: 'ChannelReceiptAllocation' })

const message = useMessage() // 消息弹窗
const { tableMaxHeight } = useChannelTableHeight() // 表格高度自适应
const { hidden, isHidden } = useChannelColumns() // 列显隐
const columnOptions = [
  { key: 'id', label: '编号' },
  { key: 'receipt', label: '到账记录' },
  { key: 'receivablePlan', label: '应收计划' },
  { key: 'amount', label: '本次核销金额' },
  { key: 'status', label: '状态' },
  { key: 'allocatedBy', label: '核销人' },
  { key: 'allocatedTime', label: '核销时间' },
  { key: 'reversedBy', label: '冲销人' },
  { key: 'reversedTime', label: '冲销时间' },
  { key: 'reversalReason', label: '冲销原因' },
  { key: 'createTime', label: '创建时间' }
]
const { userName, receiptCode, receivablePlanName, loadUsers, loadReceipts, loadReceivablePlans } =
  useChannelNames()

const loading = ref(true) // 列表的加载中
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<ReceiptAllocation[]>([]) // 列表的数据
const total = ref(0) // 列表的总页数
const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  status: undefined,
  createTime: []
})
const queryFormRef = ref() // 搜索的表单
const exportLoading = ref(false) // 导出的加载中
const allocateRef = ref()
const reverseRef = ref()

/** 查询列表 */
const getList = async () => {
  loading.value = true
  try {
    const data = await ReceiptAllocationApi.getReceiptAllocationPage(queryParams)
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

/** 导出按钮操作 */
const handleExport = async () => {
  try {
    // 导出的二次确认
    await message.exportConfirm()
    // 发起导出
    exportLoading.value = true
    const data = await ReceiptAllocationApi.exportReceiptAllocation(queryParams)
    download.excel(data, '到账与应收计划核销.xls')
  } catch {
  } finally {
    exportLoading.value = false
  }
}

/** 初始化 **/
onMounted(async () => {
  await Promise.all([loadUsers(), loadReceipts(), loadReceivablePlans()])
  getList()
})
</script>
