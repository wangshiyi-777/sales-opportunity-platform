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
      <el-form-item label="所属项目" prop="projectId">
        <ProjectSelect
          v-model="queryParams.projectId"
          placeholder="搜索项目名称"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="变更单编码" prop="code">
        <el-input
          v-model="queryParams.code"
          placeholder="请输入变更单编码"
          clearable
          @keyup.enter="handleQuery"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="变更标题" prop="title">
        <el-input
          v-model="queryParams.title"
          placeholder="请输入变更标题"
          clearable
          @keyup.enter="handleQuery"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item v-show="isExpand" label="评估负责人" prop="ownerUserId">
        <UserSelect v-model="queryParams.ownerUserId" placeholder="请选择负责人" class="!w-240px" />
      </el-form-item>
      <el-form-item v-show="isExpand" label="状态" prop="status">
        <el-select v-model="queryParams.status" placeholder="请选择状态" clearable class="!w-240px">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_CHANGE_STATUS)"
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
          v-hasPermi="['channel:change:create']"
        >
          <Icon icon="ep:plus" class="mr-5px" /> 新增草稿
        </el-button>
        <el-button
          type="success"
          plain
          @click="handleExport"
          :loading="exportLoading"
          v-hasPermi="['channel:change:export']"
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
      <el-table-column v-if="!isHidden('project')" label="所属项目" align="left" min-width="150">
        <template #default="scope">{{ projectName(scope.row.projectId) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('code')"
        label="变更单编码"
        align="center"
        prop="code"
        width="150"
      />
      <el-table-column
        v-if="!isHidden('title')"
        label="变更标题"
        align="left"
        prop="title"
        min-width="160"
      />
      <el-table-column
        v-if="!isHidden('requestedTime')"
        label="提出时间"
        align="center"
        prop="requestedTime"
        :formatter="dateFormatter"
        width="180"
      />
      <el-table-column v-if="!isHidden('owner')" label="评估负责人" align="left" min-width="150">
        <template #default="scope">{{ userName(scope.row.ownerUserId) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('status')"
        label="状态"
        align="center"
        prop="status"
        width="130"
      >
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_CHANGE_STATUS" :value="scope.row.status" />
          <!-- 提出多久了：变更拖得越久越容易烂尾，比只写「草稿 / 评估中」更早暴露风险 -->
          <div v-if="pendingDays(scope.row) > 0" class="change-pending">
            已挂 {{ pendingDays(scope.row) }} 天
          </div>
        </template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('description')"
        label="变更需求说明"
        align="left"
        prop="description"
        min-width="200"
      />
      <el-table-column
        v-if="!isHidden('impactSummary')"
        label="影响说明"
        align="left"
        prop="impactSummary"
        min-width="200"
      />
      <el-table-column
        v-if="!isHidden('scheduleDeltaDays')"
        label="工期增减天数"
        align="right"
        prop="scheduleDeltaDays"
        width="120"
      />
      <el-table-column
        v-if="!isHidden('ourCostDelta')"
        label="我方成本增减"
        align="right"
        prop="ourCostDelta"
        :formatter="amountFormatter"
        sortable
        min-width="120"
      />
      <el-table-column
        v-if="!isHidden('settlementQuoteDelta')"
        label="结算报价增减"
        align="right"
        prop="settlementQuoteDelta"
        :formatter="amountFormatter"
        sortable
        min-width="120"
      />
      <el-table-column
        v-if="!isHidden('externalQuoteDelta')"
        label="对外报价增减"
        align="right"
        prop="externalQuoteDelta"
        :formatter="amountFormatter"
        sortable
        min-width="120"
      />
      <el-table-column
        v-if="!isHidden('confirmedBy')"
        label="录入确认用户"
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
        v-if="!isHidden('attachment')"
        label="变更附件"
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
            v-if="['draft', 'assessing'].includes(scope.row.status)"
            link
            type="primary"
            @click="openForm('update', scope.row.id)"
            v-hasPermi="['channel:change:update']"
            >编辑</el-button
          >
          <el-button
            link
            type="primary"
            @click="statusRef.open({ ...scope.row, name: scope.row.title })"
            v-hasPermi="['channel:change:change-status']"
            >状态迁移</el-button
          >
        </template>
      </el-table-column>
      <template #empty>
        <el-empty :image-size="80" description="暂无变更单" />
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

  <ChangeForm ref="formRef" @success="getList" />
  <ChannelStatusDialog
    ref="statusRef"
    title="变更单状态迁移"
    :dict-type="DICT_TYPE.CHANNEL_CHANGE_STATUS"
    :transitions="{
      draft: ['assessing', 'cancelled'],
      assessing: ['pending_confirmation', 'cancelled'],
      pending_confirmation: ['confirmed', 'rejected', 'cancelled'],
      confirmed: ['implemented']
    }"
    :require-evidence-for="['confirmed', 'rejected', 'cancelled']"
    :require-reason-for="['cancelled']"
    enable-change-settlement
    :api="changeStatusApi"
    @success="getList"
  />
</template>

<script setup lang="ts">
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { dateFormatter, amountFormatter } from '../components/useChannelFormat'
import download from '@/utils/download'
import { ChangeApi, Change } from '@/api/channel/change'
import ChangeForm from './ChangeForm.vue'
import ProjectSelect from '../components/ProjectSelect.vue'
import UserSelect from '../components/UserSelect.vue'
import ChannelStatusDialog from '../components/ChannelStatusDialog.vue'
import ChannelAttachment from '../components/ChannelAttachment.vue'
import { useChannelNames } from '../components/useChannelNames'
import { useChannelTableHeight } from '../components/useChannelTableHeight'
import { useChannelColumns } from '../components/useChannelColumns'
import ChannelColumnSetting from '../components/ChannelColumnSetting.vue'

/** 项目需求变更单 列表 */
defineOptions({ name: 'ChannelChange' })

const message = useMessage() // 消息弹窗
/** 还没走完流程（草稿 / 评估中 / 待确认）的变更从提出到现在挂了多少天；其余状态返回 0 */
const pendingDays = (row: { requestedTime?: string | null; status?: string | null }): number => {
  if (!row.requestedTime || !['draft', 'assessing', 'pending_confirmation'].includes(String(row.status ?? ''))) return 0
  const at = new Date(row.requestedTime)
  if (Number.isNaN(at.getTime())) return 0
  return Math.max(0, Math.floor((Date.now() - at.getTime()) / 86_400_000))
}

const { userName, projectName, loadUsers, loadProjects } = useChannelNames()

const changeStatusApi = (data: any) => ChangeApi.changeChangeStatus(data)

const loading = ref(true) // 列表的加载中
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<Change[]>([]) // 列表的数据
const total = ref(0) // 列表的总页数
const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  projectId: undefined,
  code: undefined,
  title: undefined,
  ownerUserId: undefined,
  status: undefined,
  createTime: []
})
const queryFormRef = ref() // 搜索的表单
const exportLoading = ref(false) // 导出的加载中
const formRef = ref()
const statusRef = ref()

const { tableMaxHeight } = useChannelTableHeight()
const { hidden, isHidden } = useChannelColumns([
  'impactSummary',
  'scheduleDeltaDays',
  'attachment',
  'createTime'
])
const columnOptions = [
  { key: 'id', label: '编号' },
  { key: 'project', label: '所属项目' },
  { key: 'code', label: '变更单编码' },
  { key: 'title', label: '变更标题' },
  { key: 'requestedTime', label: '提出时间' },
  { key: 'owner', label: '评估负责人' },
  { key: 'status', label: '状态' },
  { key: 'description', label: '变更需求说明' },
  { key: 'impactSummary', label: '影响说明' },
  { key: 'scheduleDeltaDays', label: '工期增减天数' },
  { key: 'ourCostDelta', label: '我方成本增减' },
  { key: 'settlementQuoteDelta', label: '结算报价增减' },
  { key: 'externalQuoteDelta', label: '对外报价增减' },
  { key: 'confirmedBy', label: '录入确认用户' },
  { key: 'confirmedTime', label: '确认时间' },
  { key: 'attachment', label: '变更附件' },
  { key: 'createTime', label: '创建时间' }
]
const isExpand = ref(false)

/** 查询列表 */
const getList = async () => {
  loading.value = true
  try {
    const data = await ChangeApi.getChangePage(queryParams)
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
    const data = await ChangeApi.exportChange(queryParams)
    download.excel(data, '项目需求变更单.xls')
  } catch {
    message.error('导出失败，请稍后重试')
  } finally {
    exportLoading.value = false
  }
}

/** 初始化 **/
onMounted(async () => {
  await Promise.all([loadUsers(), loadProjects()])
  getList()
})
</script>

<style lang="scss" scoped>
.change-pending {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}
</style>
