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
      <el-form-item label="待办负责人" prop="ownerUserId">
        <UserSelect v-model="queryParams.ownerUserId" placeholder="请选择负责人" class="!w-240px" />
      </el-form-item>
      <el-form-item label="待办类型" prop="kind">
        <el-select v-model="queryParams.kind" placeholder="请选择类型" clearable class="!w-240px">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_REMINDER_RULE_KIND)"
            :key="dict.value"
            :label="dict.label"
            :value="dict.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="待办标题" prop="title" v-show="isExpand">
        <el-input
          v-model="queryParams.title"
          placeholder="请输入待办标题"
          clearable
          @keyup.enter="handleQuery"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="状态" prop="status" v-show="isExpand">
        <el-select v-model="queryParams.status" placeholder="请选择状态" clearable class="!w-240px">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_TASK_STATUS)"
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
        <el-button type="warning" plain @click="riskRef.open()" v-hasPermi="['channel:task:query']">
          <Icon icon="ep:warning" class="mr-5px" /> 风险提醒
        </el-button>
        <el-button
          type="success"
          plain
          @click="handleExport"
          :loading="exportLoading"
          v-hasPermi="['channel:task:export']"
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
        <template #default="scope">{{
          scope.row.opportunityId
            ? opportunityName(scope.row.opportunityId)
            : '渠道：' + partyName(scope.row.channelPartyId)
        }}</template>
      </el-table-column>
      <el-table-column v-if="!isHidden('owner')" label="待办负责人" align="left" min-width="150">
        <template #default="scope">{{ userName(scope.row.ownerUserId) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('kind')"
        label="待办类型"
        align="center"
        prop="kind"
        width="110"
      >
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_REMINDER_RULE_KIND" :value="scope.row.kind" />
        </template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('title')"
        label="待办标题"
        align="left"
        prop="title"
        min-width="160"
      />
      <el-table-column
        v-if="!isHidden('content')"
        label="风险与下一步动作"
        align="left"
        prop="content"
        min-width="200"
      />
      <el-table-column
        v-if="!isHidden('dueTime')"
        label="截止时间"
        align="center"
        prop="dueTime"
        :formatter="dueTimeFormatter"
        width="150"
      />
      <el-table-column
        v-if="!isHidden('status')"
        label="状态"
        align="center"
        prop="status"
        width="110"
      >
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_TASK_STATUS" :value="scope.row.status" />
        </template>
      </el-table-column>
      <el-table-column v-if="!isHidden('completedBy')" label="完成人" align="left" min-width="150">
        <template #default="scope">{{ userName(scope.row.completedBy) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('completedTime')"
        label="完成时间"
        align="center"
        prop="completedTime"
        :formatter="dateFormatter"
        width="180"
      />
      <el-table-column
        v-if="!isHidden('result')"
        label="处理结果"
        align="left"
        prop="result"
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
            v-if="['pending', 'processing'].includes(scope.row.status)"
            link
            type="primary"
            @click="statusRef.open({ ...scope.row, name: scope.row.title })"
            v-hasPermi="['channel:task:update']"
            >处理</el-button
          >
        </template>
      </el-table-column>
      <template #empty>
        <el-empty :image-size="80" description="暂无待办" />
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

  <TaskRiskDialog ref="riskRef" @success="getList" />
  <ChannelStatusDialog
    ref="statusRef"
    title="处理待办"
    :dict-type="DICT_TYPE.CHANNEL_TASK_STATUS"
    :transitions="{
      pending: ['processing', 'completed', 'cancelled'],
      processing: ['completed', 'cancelled']
    }"
    :require-reason-for="['completed', 'cancelled']"
    :api="statusApi"
    @success="getList"
  />
</template>

<script setup lang="ts">
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { dateFormatter, formatDate } from '@/utils/formatTime'
import download from '@/utils/download'
import { TaskApi, Task } from '@/api/channel/task'
import TaskRiskDialog from './TaskRiskDialog.vue'
import OpportunitySelect from '../components/OpportunitySelect.vue'
import UserSelect from '../components/UserSelect.vue'
import ChannelStatusDialog from '../components/ChannelStatusDialog.vue'
import { useChannelNames } from '../components/useChannelNames'
import { useChannelTableHeight } from '../components/useChannelTableHeight'
import { useChannelColumns } from '../components/useChannelColumns'
import ChannelColumnSetting from '../components/ChannelColumnSetting.vue'

/** 内部跟进与催办待办 列表 */
defineOptions({ name: 'ChannelTask' })

const message = useMessage() // 消息弹窗
const { tableMaxHeight } = useChannelTableHeight() // 表格高度自适应

/** 截止时间必须完整到分钟：`2026-05-07 09:00`（不显示秒，也不缩成「5 天前」） */
const dueTimeFormatter = (_row: any, _column: any, cellValue: any): string =>
  cellValue ? formatDate(cellValue, 'YYYY-MM-DD HH:mm') : ''
const { hidden, isHidden } = useChannelColumns() // 列显隐
const isExpand = ref(false) // 搜索区展开/收起
const columnOptions = [
  { key: 'id', label: '编号' },
  { key: 'opportunity', label: '所属商机' },
  { key: 'owner', label: '待办负责人' },
  { key: 'kind', label: '待办类型' },
  { key: 'title', label: '待办标题' },
  { key: 'content', label: '风险与下一步动作' },
  { key: 'dueTime', label: '截止时间' },
  { key: 'status', label: '状态' },
  { key: 'completedBy', label: '完成人' },
  { key: 'completedTime', label: '完成时间' },
  { key: 'result', label: '处理结果' },
  { key: 'createTime', label: '创建时间' }
]
const { userName, opportunityName, partyName, loadUsers, loadOpportunities } = useChannelNames()

const statusApi = (data: any) => TaskApi.changeTaskStatus(data)

const loading = ref(true) // 列表的加载中
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<Task[]>([]) // 列表的数据
const total = ref(0) // 列表的总页数
const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  opportunityId: undefined,
  ownerUserId: undefined,
  kind: undefined,
  title: undefined,
  status: undefined,
  createTime: []
})
const queryFormRef = ref() // 搜索的表单
const exportLoading = ref(false) // 导出的加载中
const riskRef = ref()
const statusRef = ref()

/** 查询列表 */
const getList = async () => {
  loading.value = true
  try {
    const data = await TaskApi.getTaskPage(queryParams)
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
    const data = await TaskApi.exportTask(queryParams)
    download.excel(data, '内部跟进与催办待办.xls')
  } catch {
  } finally {
    exportLoading.value = false
  }
}

/** 初始化 **/
onMounted(async () => {
  await Promise.all([loadUsers(), loadOpportunities()])
  getList()
})
</script>
