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
      <el-form-item label="本方合同" prop="contractId">
        <ContractSelect
          v-model="queryParams.contractId"
          kind="own"
          placeholder="搜索本方合同"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="应收款项名称" prop="name">
        <el-input
          v-model="queryParams.name"
          placeholder="请输入应收款项名称"
          clearable
          @keyup.enter="handleQuery"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="计划状态" prop="status">
        <el-select
          v-model="queryParams.status"
          placeholder="请选择计划状态"
          clearable
          class="!w-240px"
        >
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_RECEIVABLE_PLAN_STATUS)"
            :key="dict.value"
            :label="dict.label"
            :value="dict.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="催收负责人" prop="ownerUserId" v-show="isExpand">
        <UserSelect v-model="queryParams.ownerUserId" placeholder="请选择负责人" class="!w-240px" />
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
          v-hasPermi="['channel:receivable-plan:create']"
        >
          <Icon icon="ep:plus" class="mr-5px" /> 新增
        </el-button>
        <el-button
          type="success"
          plain
          @click="handleExport"
          :loading="exportLoading"
          v-hasPermi="['channel:receivable-plan:export']"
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
      <el-table-column v-if="!isHidden('contract')" label="本方合同" align="left" min-width="150">
        <template #default="scope">{{ contractName(scope.row.contractId) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('installmentNo')"
        label="期次"
        align="center"
        prop="installmentNo"
        width="100"
      />
      <el-table-column
        v-if="!isHidden('name')"
        label="应收款项名称"
        align="left"
        prop="name"
        min-width="160"
      />
      <el-table-column
        v-if="!isHidden('payerParty')"
        label="预计付款主体"
        align="left"
        min-width="150"
      >
        <template #default="scope">{{ partyName(scope.row.payerPartyId) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('amount')"
        label="本期应收金额"
        align="right"
        prop="amount"
        :formatter="amountFormatter"
        sortable
        min-width="120"
      />
      <el-table-column
        v-if="!isHidden('currency')"
        label="币种"
        align="center"
        prop="currency"
        width="110"
      />
      <el-table-column
        v-if="!isHidden('triggerType')"
        label="触发依据"
        align="left"
        prop="triggerType"
        width="110"
      >
        <template #default="scope">
          <dict-tag
            :type="DICT_TYPE.CHANNEL_RECEIVABLE_PLAN_TRIGGER_TYPE"
            :value="scope.row.triggerType"
          />
        </template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('acceptance')"
        label="挂的里程碑"
        align="left"
        min-width="150"
      >
        <template #default="scope">{{ acceptanceName(scope.row.acceptanceId) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('triggerDescription')"
        label="付款触发条件"
        align="left"
        prop="triggerDescription"
        min-width="200"
      />
      <el-table-column
        v-if="!isHidden('dueDate')"
        label="到期日"
        align="center"
        prop="dueDate"
        :formatter="dateFormatter2"
        width="120"
      />
      <el-table-column
        v-if="!isHidden('status')"
        label="计划状态"
        align="center"
        prop="status"
        width="110"
      >
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_RECEIVABLE_PLAN_STATUS" :value="scope.row.status" />
        </template>
      </el-table-column>
      <el-table-column v-if="!isHidden('owner')" label="催收负责人" align="left" min-width="150">
        <template #default="scope">{{ userName(scope.row.ownerUserId) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('remark')"
        label="应收备注"
        align="left"
        prop="remark"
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
            link
            type="primary"
            @click="openForm('update', scope.row.id)"
            v-hasPermi="['channel:receivable-plan:update']"
            >编辑</el-button
          >
          <el-button
            v-if="scope.row.status === 'active'"
            link
            type="danger"
            @click="statusRef.open({ ...scope.row, name: scope.row.name })"
            v-hasPermi="['channel:receivable-plan:cancel']"
            >取消</el-button
          >
        </template>
      </el-table-column>
      <template #empty>
        <el-empty :image-size="80" description="暂无应收计划" />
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

  <ReceivablePlanForm ref="formRef" @success="getList" />
  <ChannelStatusDialog
    ref="statusRef"
    title="取消应收计划"
    :dict-type="DICT_TYPE.CHANNEL_RECEIVABLE_PLAN_STATUS"
    :transitions="{ active: ['cancelled'] }"
    :require-reason-for="['cancelled']"
    :api="cancelApi"
    @success="getList"
  />
</template>

<script setup lang="ts">
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { dateFormatter, dateFormatter2, amountFormatter } from '../components/useChannelFormat'
import download from '@/utils/download'
import { ReceivablePlanApi, ReceivablePlan } from '@/api/channel/receivableplan'
import ReceivablePlanForm from './ReceivablePlanForm.vue'
import ContractSelect from '../components/ContractSelect.vue'
import UserSelect from '../components/UserSelect.vue'
import ChannelStatusDialog from '../components/ChannelStatusDialog.vue'
import { useChannelNames } from '../components/useChannelNames'
import { useChannelTableHeight } from '../components/useChannelTableHeight'
import { useChannelColumns } from '../components/useChannelColumns'
import ChannelColumnSetting from '../components/ChannelColumnSetting.vue'

/** 本方合同应收计划 列表 */
defineOptions({ name: 'ChannelReceivablePlan' })

const message = useMessage() // 消息弹窗
const { tableMaxHeight } = useChannelTableHeight() // 表格高度自适应
const { hidden, isHidden } = useChannelColumns([
  'triggerDescription',
  'acceptance',
  'remark',
  'createTime'
]) // 列显隐
const isExpand = ref(false) // 搜索区展开/收起
const columnOptions = [
  { key: 'id', label: '编号' },
  { key: 'contract', label: '本方合同' },
  { key: 'installmentNo', label: '期次' },
  { key: 'name', label: '应收款项名称' },
  { key: 'payerParty', label: '预计付款主体' },
  { key: 'amount', label: '本期应收金额' },
  { key: 'currency', label: '币种' },
  { key: 'triggerType', label: '触发依据' },
  { key: 'acceptance', label: '挂的里程碑' },
  { key: 'triggerDescription', label: '付款触发条件' },
  { key: 'dueDate', label: '到期日' },
  { key: 'status', label: '计划状态' },
  { key: 'owner', label: '催收负责人' },
  { key: 'remark', label: '应收备注' },
  { key: 'createTime', label: '创建时间' }
]
const {
  userName,
  partyName,
  contractName,
  acceptanceName,
  loadUsers,
  loadParties,
  loadContracts,
  loadAcceptances
} = useChannelNames()

const cancelApi = (data: any) => ReceivablePlanApi.cancelReceivablePlan(data)

const loading = ref(true) // 列表的加载中
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<ReceivablePlan[]>([]) // 列表的数据
const total = ref(0) // 列表的总页数
const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  contractId: undefined,
  name: undefined,
  status: undefined,
  ownerUserId: undefined,
  createTime: []
})
const queryFormRef = ref() // 搜索的表单
const exportLoading = ref(false) // 导出的加载中
const formRef = ref()
const statusRef = ref()

/** 查询列表 */
const getList = async () => {
  loading.value = true
  try {
    const data = await ReceivablePlanApi.getReceivablePlanPage(queryParams)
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

/** 导出按钮操作 */
const handleExport = async () => {
  try {
    // 导出的二次确认
    await message.exportConfirm()
    // 发起导出
    exportLoading.value = true
    const data = await ReceivablePlanApi.exportReceivablePlan(queryParams)
    download.excel(data, '本方合同应收计划.xls')
  } catch {
  } finally {
    exportLoading.value = false
  }
}

/** 初始化 **/
onMounted(async () => {
  await Promise.all([loadUsers(), loadParties(), loadContracts(), loadAcceptances()])
  getList()
})
</script>
