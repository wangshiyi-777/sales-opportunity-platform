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
      <el-form-item label="商机编码" prop="code">
        <el-input
          v-model="queryParams.code"
          placeholder="请输入商机编码"
          clearable
          @keyup.enter="handleQuery"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="商机名称" prop="name">
        <el-input
          v-model="queryParams.name"
          placeholder="请输入商机名称"
          clearable
          @keyup.enter="handleQuery"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="商机负责人" prop="ownerUserId">
        <UserSelect v-model="queryParams.ownerUserId" placeholder="请选择负责人" class="!w-240px" />
      </el-form-item>
      <el-form-item label="阶段" prop="stage" v-show="isExpand">
        <el-select v-model="queryParams.stage" placeholder="请选择阶段" clearable class="!w-240px">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_OPPORTUNITY_STAGE)"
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
          :default-time="[new Date('1 00:00:00'), new Date('1 23:59:59')]"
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
          v-hasPermi="['channel:opportunity:create']"
        >
          <Icon icon="ep:plus" class="mr-5px" /> 新增
        </el-button>
        <el-button
          type="warning"
          plain
          @click="importRef.open()"
          v-hasPermi="['channel:opportunity:import']"
        >
          <Icon icon="ep:upload" class="mr-5px" /> 导入 Excel
        </el-button>
        <el-button plain @click="batchRef.open()" v-hasPermi="['channel:opportunity:import']">
          <Icon icon="ep:clock" class="mr-5px" /> 导入记录
        </el-button>
        <el-button
          type="success"
          plain
          @click="handleExport"
          :loading="exportLoading"
          v-hasPermi="['channel:opportunity:export']"
        >
          <Icon icon="ep:download" class="mr-5px" /> 导出
        </el-button>
        <ChannelColumnSetting v-model="hidden" :columns="columnOptions" />
        <el-button
          type="danger"
          plain
          :disabled="selectedIds.length === 0"
          @click="handleDeleteBatch"
          v-hasPermi="['channel:opportunity:delete']"
        >
          <Icon icon="ep:delete" class="mr-5px" /> 批量删除
        </el-button>
      </el-form-item>
    </el-form>
  </ContentWrap>

  <!-- 列表 -->
  <ContentWrap>
    <el-table
      row-key="id"
      v-loading="loading"
      :data="list"
      :stripe="true"
      :show-overflow-tooltip="true"
      :max-height="tableMaxHeight"
      class="cursor-pointer"
      @selection-change="handleSelectionChange"
      @row-click="handleRowClick"
    >
      <el-table-column type="selection" width="50" />
      <el-table-column v-if="!isHidden('id')" label="编号" align="center" prop="id" width="80" />
      <el-table-column
        v-if="!isHidden('code')"
        label="商机编码"
        align="center"
        prop="code"
        width="150"
      />
      <el-table-column
        v-if="!isHidden('name')"
        label="商机名称"
        align="left"
        prop="name"
        min-width="160"
      />
      <el-table-column v-if="!isHidden('owner')" label="商机负责人" align="left" min-width="150">
        <template #default="scope">{{ userName(scope.row.ownerUserId) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('stage')"
        label="阶段"
        align="center"
        prop="stage"
        width="110"
      >
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_OPPORTUNITY_STAGE" :value="scope.row.stage" />
        </template>
      </el-table-column>
      <el-table-column v-if="!isHidden('chain')" label="业务链路" align="center" width="170">
        <template #default="scope">
          <ChainStatusCell :status="chainMap[scope.row.id]" />
        </template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('primaryChannelParty')"
        label="主渠道主体"
        align="left"
        min-width="150"
      >
        <template #default="scope">{{ partyName(scope.row.primaryChannelPartyId) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('customerBudget')"
        label="客户预算"
        align="right"
        prop="customerBudget"
        :formatter="amountFormatter"
        sortable
        min-width="120"
      />
      <el-table-column
        v-if="!isHidden('awardedAmount')"
        label="中标金额"
        align="right"
        prop="awardedAmount"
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
        v-if="!isHidden('lastFollowUpTime')"
        label="最后跟进时间"
        align="center"
        prop="lastFollowUpTime"
        :formatter="dateFormatter"
        width="180"
      />
      <el-table-column
        v-if="!isHidden('nextFollowUpTime')"
        label="下次跟进时间"
        align="center"
        prop="nextFollowUpTime"
        :formatter="dateFormatter"
        width="180"
      />
      <el-table-column
        v-if="!isHidden('nextAction')"
        label="下一步动作"
        align="left"
        prop="nextAction"
        min-width="160"
      />
      <el-table-column
        v-if="!isHidden('expectedSignDate')"
        label="预计签约日期"
        align="center"
        prop="expectedSignDate"
        :formatter="dateFormatter2"
        width="120"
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
          <el-button link type="primary" @click="detailRef.open(scope.row)">详情</el-button>
          <el-button
            v-if="!['won', 'lost'].includes(scope.row.stage)"
            link
            type="primary"
            @click="openForm('update', scope.row.id)"
            v-hasPermi="['channel:opportunity:update']"
            >编辑</el-button
          >
          <el-dropdown
            trigger="click"
            v-hasPermi="[
              'channel:opportunity:change-stage',
              'channel:follow-up:create',
              'channel:opportunity:share',
              'channel:opportunity:relate',
              'channel:opportunity:delete'
            ]"
          >
            <el-button link type="primary"><Icon icon="ep:d-arrow-right" /> 更多</el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item
                  v-if="scope.row.stage !== 'won'"
                  @click="stageFormRef.open(scope.row.id)"
                  v-hasPermi="['channel:opportunity:change-stage']"
                >
                  {{ scope.row.stage === 'lost' ? '重新打开' : '变更阶段' }}
                </el-dropdown-item>
                <el-dropdown-item
                  @click="followUpFormRef.open('create', undefined, scope.row.id)"
                  v-hasPermi="['channel:follow-up:create']"
                >
                  记跟进
                </el-dropdown-item>
                <el-dropdown-item
                  @click="shareRef.open(scope.row)"
                  v-hasPermi="['channel:opportunity:share']"
                >
                  共享
                </el-dropdown-item>
                <el-dropdown-item
                  @click="partyLinkRef.open(scope.row)"
                  v-hasPermi="['channel:opportunity:relate']"
                >
                  关联参与方
                </el-dropdown-item>
                <el-dropdown-item
                  v-if="scope.row.stage === 'new'"
                  divided
                  class="text-[var(--el-color-danger)]"
                  @click="handleDelete(scope.row.id)"
                  v-hasPermi="['channel:opportunity:delete']"
                >
                  删除
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty :image-size="80" description="暂无商机数据" />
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

  <OpportunityForm ref="formRef" @success="getList" />
  <OpportunityStageForm ref="stageFormRef" @success="getList" />
  <FollowUpForm ref="followUpFormRef" @success="getList" />
  <OpportunityShareDialog ref="shareRef" @success="getList" />
  <OpportunityPartyLinkDialog ref="partyLinkRef" @success="getList" />
  <OpportunityDetailDrawer ref="detailRef" @changed="getList" />
  <ExcelImportDialog ref="importRef" @success="getList" @records="batchRef.open()" />
  <ImportBatchDrawer ref="batchRef" @changed="getList" />
</template>

<script setup lang="ts">
import { CHANNEL_DATA_CHANGED } from '../components/agent/useAgentContext'
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { dateFormatter, dateFormatter2, amountFormatter } from '../components/useChannelFormat'
import download from '@/utils/download'
import { OpportunityApi, Opportunity, OpportunityChainStatus } from '@/api/channel/opportunity'
import OpportunityForm from './OpportunityForm.vue'
import OpportunityStageForm from './OpportunityStageForm.vue'
import OpportunityShareDialog from './OpportunityShareDialog.vue'
import OpportunityPartyLinkDialog from './OpportunityPartyLinkDialog.vue'
import OpportunityDetailDrawer from './OpportunityDetailDrawer.vue'
import ExcelImportDialog from './ExcelImportDialog.vue'
import ImportBatchDrawer from './ImportBatchDrawer.vue'
import FollowUpForm from '../followup/FollowUpForm.vue'
import UserSelect from '../components/UserSelect.vue'
import { useChannelNames } from '../components/useChannelNames'
import { useChannelTableHeight } from '../components/useChannelTableHeight'
import { useChannelColumns } from '../components/useChannelColumns'
import ChannelColumnSetting from '../components/ChannelColumnSetting.vue'
import ChainStatusCell from '../components/ChainStatusCell.vue'

/** 渠道商机 列表 */
defineOptions({ name: 'ChannelOpportunity' })

const message = useMessage() // 消息弹窗
const { userName, partyName, loadUsers, loadParties } = useChannelNames()
const { tableMaxHeight } = useChannelTableHeight() // 表格高度自适应
const { hidden, isHidden } = useChannelColumns() // 列显隐
const isExpand = ref(false) // 搜索区展开/收起
const columnOptions = [
  { key: 'id', label: '编号' },
  { key: 'code', label: '商机编码' },
  { key: 'name', label: '商机名称' },
  { key: 'owner', label: '商机负责人' },
  { key: 'stage', label: '阶段' },
  { key: 'chain', label: '业务链路' },
  { key: 'primaryChannelParty', label: '主渠道主体' },
  { key: 'customerBudget', label: '客户预算' },
  { key: 'awardedAmount', label: '中标金额' },
  { key: 'currency', label: '币种' },
  { key: 'lastFollowUpTime', label: '最后跟进时间' },
  { key: 'nextFollowUpTime', label: '下次跟进时间' },
  { key: 'nextAction', label: '下一步动作' },
  { key: 'expectedSignDate', label: '预计签约日期' },
  { key: 'createTime', label: '创建时间' }
]

const loading = ref(true) // 列表的加载中
const list = ref<Opportunity[]>([]) // 列表的数据
const total = ref(0) // 列表的总页数
const selectedIds = ref<number[]>([]) // 选中的编号
const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  code: undefined,
  name: undefined,
  ownerUserId: undefined,
  stage: undefined,
  createTime: []
})
const queryFormRef = ref() // 搜索的表单
const exportLoading = ref(false) // 导出的加载中
const formRef = ref()
const stageFormRef = ref()
const followUpFormRef = ref()
const shareRef = ref()
const partyLinkRef = ref()
const detailRef = ref()
const importRef = ref()
const batchRef = ref()

/** 查询列表 */
const getList = async () => {
  loading.value = true
  try {
    const data = await OpportunityApi.getOpportunityPage(queryParams)
    list.value = data.list
    total.value = data.total
  } finally {
    loading.value = false
  }
}

/** 业务链路状态：列表加载后批量补齐，失败不影响列表 */
const chainMap = ref<Record<number, OpportunityChainStatus>>({})
const loadChainStatus = async (rows: Opportunity[]) => {
  const ids = rows.map((row) => row.id).filter((id): id is number => !!id)
  if (!ids.length) {
    chainMap.value = {}
    return
  }
  try {
    const data = await OpportunityApi.getChainStatus(ids)
    chainMap.value = Object.fromEntries((data || []).map((item) => [item.opportunityId, item]))
  } catch {
    chainMap.value = {}
  }
}
watch(list, (rows) => loadChainStatus(rows))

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

/** 行点击打开详情 */
const handleRowClick = (row: Opportunity, column: any) => {
  if (column?.type === 'selection' || column?.label === '操作') return
  detailRef.value?.open(row)
}

const handleDelete = async (id: number) => {
  try {
    await message.delConfirm()
    await OpportunityApi.deleteOpportunity(id)
    message.success('删除成功')
    await getList()
  } catch {}
}

/** 批量选择 */
const handleSelectionChange = (rows: Opportunity[]) => {
  selectedIds.value = rows.map((row) => row.id!).filter(Boolean)
}

/** 批量删除按钮操作 */
const handleDeleteBatch = async () => {
  if (!selectedIds.value.length) return
  try {
    await message.delConfirm(`确认删除选中的 ${selectedIds.value.length} 条商机？`)
  } catch {
    return
  }
  try {
    await Promise.all(selectedIds.value.map((id) => OpportunityApi.deleteOpportunity(id)))
    message.success('删除成功')
    selectedIds.value = []
    await getList()
  } catch {
    message.error('批量删除失败，请稍后重试')
  }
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
    const data = await OpportunityApi.exportOpportunity(queryParams)
    download.excel(data, '渠道商机.xls')
  } catch {
    message.error('导出失败，请稍后重试')
  } finally {
    exportLoading.value = false
  }
}

/** 初始化 **/
onMounted(async () => {
  await Promise.all([loadUsers(), loadParties()])
  getList()
})

/** 业务助手写入数据后自动刷新 */
const refreshOnChange = () => getList()
onMounted(() => window.addEventListener(CHANNEL_DATA_CHANGED, refreshOnChange))
onUnmounted(() => window.removeEventListener(CHANNEL_DATA_CHANGED, refreshOnChange))
</script>
