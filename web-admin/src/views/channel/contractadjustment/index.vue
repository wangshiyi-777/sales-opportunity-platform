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
      <el-form-item label="调整单编码" prop="code">
        <el-input
          v-model="queryParams.code"
          placeholder="请输入调整单编码"
          clearable
          @keyup.enter="handleQuery"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="状态" prop="status">
        <el-select v-model="queryParams.status" placeholder="请选择状态" clearable class="!w-240px">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_CONTRACT_ADJUSTMENT_STATUS)"
            :key="dict.value"
            :label="dict.label"
            :value="dict.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item v-show="isExpand" label="创建时间" prop="createTime">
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
          v-hasPermi="['channel:contract-adjustment:create']"
        >
          <Icon icon="ep:plus" class="mr-5px" /> 新增草稿
        </el-button>
        <el-button
          type="success"
          plain
          @click="handleExport"
          :loading="exportLoading"
          v-hasPermi="['channel:contract-adjustment:export']"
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
      <el-table-column v-if="!isHidden('contract')" label="本方合同" align="left" min-width="150">
        <template #default="scope">{{ contractName(scope.row.contractId) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('code')"
        label="调整单编码"
        align="center"
        prop="code"
        width="150"
      />
      <el-table-column
        v-if="!isHidden('amountDelta')"
        label="合同增减额"
        align="right"
        prop="amountDelta"
        :formatter="amountFormatter"
        sortable
        min-width="120"
      />
      <el-table-column
        v-if="!isHidden('reason')"
        label="调整原因"
        align="left"
        prop="reason"
        min-width="200"
      />
      <el-table-column
        v-if="!isHidden('status')"
        label="状态"
        align="center"
        prop="status"
        width="110"
      >
        <template #default="scope">
          <dict-tag
            :type="DICT_TYPE.CHANNEL_CONTRACT_ADJUSTMENT_STATUS"
            :value="scope.row.status"
          />
          <!-- 草稿拖了 7 天还没确认：合同金额就一直悬着，副行点一句 -->
          <div v-if="draftDays(scope.row) >= 7" class="adj-draft-waiting">
            草稿已挂 {{ draftDays(scope.row) }} 天
          </div>
        </template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('confirmedBy')"
        label="确认用户"
        align="left"
        min-width="150"
      >
        <template #default="scope">{{ userName(scope.row.confirmedBy) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('confirmedTime')"
        label="确认时间"
        align="center"
        prop="confirmedTime"
        :formatter="dateFormatter"
        width="180"
      />
      <el-table-column
        v-if="!isHidden('confirmationEvidence')"
        label="确认依据"
        align="left"
        prop="confirmationEvidence"
        min-width="200"
      />
      <el-table-column
        v-if="!isHidden('attachment')"
        label="调整依据附件"
        align="center"
        min-width="160"
      >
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
            v-if="scope.row.status === 'draft'"
            link
            type="primary"
            @click="openForm('update', scope.row.id)"
            v-hasPermi="['channel:contract-adjustment:update']"
            >编辑</el-button
          >
          <el-button
            v-if="scope.row.status === 'draft'"
            link
            type="primary"
            @click="statusRef.open({ ...scope.row, name: scope.row.code })"
            v-hasPermi="['channel:contract-adjustment:confirm']"
            >确认</el-button
          >
        </template>
      </el-table-column>
      <template #empty>
        <el-empty :image-size="80" description="暂无调整记录" />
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

  <ContractAdjustmentForm ref="formRef" @success="getList" />
  <ChannelStatusDialog
    ref="statusRef"
    title="合同金额调整确认"
    :dict-type="DICT_TYPE.CHANNEL_CONTRACT_ADJUSTMENT_STATUS"
    :transitions="{ draft: ['confirmed', 'void'] }"
    :require-evidence-for="['confirmed', 'void']"
    :api="confirmApi"
    @success="getList"
  />
</template>

<script setup lang="ts">
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { dateFormatter, amountFormatter } from '../components/useChannelFormat'
import download from '@/utils/download'
import { ContractAdjustmentApi, ContractAdjustment } from '@/api/channel/contractadjustment'
import ContractAdjustmentForm from './ContractAdjustmentForm.vue'
import ContractSelect from '../components/ContractSelect.vue'
import ChannelStatusDialog from '../components/ChannelStatusDialog.vue'
import ChannelAttachment from '../components/ChannelAttachment.vue'
import { useChannelNames } from '../components/useChannelNames'
import { useChannelTableHeight } from '../components/useChannelTableHeight'
import { useChannelColumns } from '../components/useChannelColumns'
import ChannelColumnSetting from '../components/ChannelColumnSetting.vue'

/** 合同金额调整确认记录 列表 */
defineOptions({ name: 'ChannelContractAdjustment' })

const message = useMessage() // 消息弹窗
// 仍是草稿的合同调整单，从创建到现在几天；其它状态或解析不出返回 0
const draftDays = (row: { createTime?: string | null; status?: string | null }): number => {
  if (!row.createTime || String(row.status ?? '') !== 'draft') return 0
  const at = new Date(row.createTime)
  if (Number.isNaN(at.getTime())) return 0
  return Math.max(0, Math.floor((Date.now() - at.getTime()) / 86_400_000))
}

const { userName, contractName, loadUsers, loadContracts } = useChannelNames()

const confirmApi = (data: any) => ContractAdjustmentApi.confirmContractAdjustment(data)

const loading = ref(true) // 列表的加载中
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<ContractAdjustment[]>([]) // 列表的数据
const total = ref(0) // 列表的总页数
const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  contractId: undefined,
  code: undefined,
  status: undefined,
  createTime: []
})
const queryFormRef = ref() // 搜索的表单
const exportLoading = ref(false) // 导出的加载中
const formRef = ref()
const statusRef = ref()

const { tableMaxHeight } = useChannelTableHeight()
const { hidden, isHidden } = useChannelColumns()
const columnOptions = [
  { key: 'id', label: '编号' },
  { key: 'contract', label: '本方合同' },
  { key: 'code', label: '调整单编码' },
  { key: 'amountDelta', label: '合同增减额' },
  { key: 'reason', label: '调整原因' },
  { key: 'status', label: '状态' },
  { key: 'confirmedBy', label: '确认用户' },
  { key: 'confirmedTime', label: '确认时间' },
  { key: 'confirmationEvidence', label: '确认依据' },
  { key: 'attachment', label: '调整依据附件' },
  { key: 'createTime', label: '创建时间' }
]
const isExpand = ref(false)

/** 查询列表 */
const getList = async () => {
  loading.value = true
  try {
    const data = await ContractAdjustmentApi.getContractAdjustmentPage(queryParams)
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
  } catch {
    return
  }
  exportLoading.value = true
  try {
    // 发起导出
    const data = await ContractAdjustmentApi.exportContractAdjustment(queryParams)
    download.excel(data, '合同金额调整确认记录.xls')
  } catch {
    message.error('导出失败，请稍后重试')
  } finally {
    exportLoading.value = false
  }
}

/** 初始化 **/
onMounted(async () => {
  await Promise.all([loadUsers(), loadContracts()])
  getList()
})
</script>

<style lang="scss" scoped>
.adj-draft-waiting {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-color-warning-dark-2);
  font-variant-numeric: tabular-nums;
}
</style>
