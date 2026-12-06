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
      <el-form-item label="验收名称" prop="name">
        <el-input
          v-model="queryParams.name"
          placeholder="请输入里程碑或验收名称"
          clearable
          @keyup.enter="handleQuery"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="类型" prop="kind">
        <el-select v-model="queryParams.kind" placeholder="请选择类型" clearable class="!w-240px">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_ACCEPTANCE_KIND)"
            :key="dict.value"
            :label="dict.label"
            :value="dict.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item v-show="isExpand" label="状态" prop="status">
        <el-select v-model="queryParams.status" placeholder="请选择状态" clearable class="!w-240px">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_ACCEPTANCE_STATUS)"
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
          @click="formRef.open()"
          v-hasPermi="['channel:acceptance:create']"
        >
          <Icon icon="ep:plus" class="mr-5px" /> 新增
        </el-button>
        <el-button
          type="success"
          plain
          @click="handleExport"
          :loading="exportLoading"
          v-hasPermi="['channel:acceptance:export']"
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
      <el-table-column v-if="!isHidden('project')" label="所属项目" align="left" min-width="150">
        <template #default="scope">{{ projectName(scope.row.projectId) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('name')"
        label="验收名称"
        align="left"
        prop="name"
        min-width="160"
      />
      <el-table-column v-if="!isHidden('kind')" label="类型" align="center" prop="kind" width="110">
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_ACCEPTANCE_KIND" :value="scope.row.kind" />
        </template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('status')"
        label="状态"
        align="center"
        prop="status"
        width="110"
      >
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_ACCEPTANCE_STATUS" :value="scope.row.status" />
        </template>
      </el-table-column>
      <el-table-column v-if="!isHidden('plannedDate')" label="计划验收日期" align="center" width="120">
        <template #default="scope">
          {{ scope.row.plannedDate || '-' }}
          <!-- 还没通过的里程碑过了计划日期：红色「已过 N 天」比一个日期更能提醒人去推进 -->
          <div v-if="lateDays(scope.row) > 0" class="acc-late">已过 {{ lateDays(scope.row) }} 天</div>
        </template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('completedTime')"
        label="实际验收时间"
        align="center"
        prop="completedTime"
        :formatter="dateFormatter"
        width="180"
      />
      <el-table-column
        v-if="!isHidden('confirmedBy')"
        label="录入验收用户"
        align="left"
        min-width="150"
      >
        <template #default="scope">{{ userName(scope.row.confirmedBy) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('result')"
        label="验收结论"
        align="left"
        prop="result"
        min-width="200"
      />
      <el-table-column
        v-if="!isHidden('attachment')"
        label="验收附件"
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
            v-if="scope.row.status === 'pending'"
            link
            type="primary"
            @click="confirmRef.open(scope.row)"
            v-hasPermi="['channel:acceptance:confirm']"
            >录入结果</el-button
          >
        </template>
      </el-table-column>
      <template #empty>
        <el-empty :image-size="80" description="暂无验收记录" />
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

  <AcceptanceForm ref="formRef" @success="getList" />
  <AcceptanceConfirmDialog ref="confirmRef" @success="getList" />
</template>

<script setup lang="ts">
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { dateFormatter } from '../components/useChannelFormat'
import download from '@/utils/download'
import { AcceptanceApi, Acceptance } from '@/api/channel/acceptance'
import AcceptanceForm from './AcceptanceForm.vue'
import AcceptanceConfirmDialog from './AcceptanceConfirmDialog.vue'
import ProjectSelect from '../components/ProjectSelect.vue'
import ChannelAttachment from '../components/ChannelAttachment.vue'
import { useChannelNames } from '../components/useChannelNames'
import { useChannelTableHeight } from '../components/useChannelTableHeight'
import { useChannelColumns } from '../components/useChannelColumns'
import ChannelColumnSetting from '../components/ChannelColumnSetting.vue'

/** 项目验收记录 列表 */
defineOptions({ name: 'ChannelAcceptance' })

const message = useMessage() // 消息弹窗
/** 未通过（未开始 / 进行中）的里程碑过了计划日期几天；已通过、无日期或不超期返回 0 */
const lateDays = (row: { plannedDate?: string | null; status?: string | null }): number => {
  if (!row.plannedDate || ['passed'].includes(String(row.status ?? ''))) return 0
  const planned = new Date(`${String(row.plannedDate).slice(0, 10)}T00:00:00`)
  if (Number.isNaN(planned.getTime())) return 0
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  const days = Math.floor((today.getTime() - planned.getTime()) / 86_400_000)
  return days > 0 ? days : 0
}

const { userName, projectName, loadUsers, loadProjects } = useChannelNames()

const loading = ref(true) // 列表的加载中
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<Acceptance[]>([]) // 列表的数据
const total = ref(0) // 列表的总页数
const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  projectId: undefined,
  name: undefined,
  kind: undefined,
  status: undefined,
  createTime: []
})
const queryFormRef = ref() // 搜索的表单
const exportLoading = ref(false) // 导出的加载中
const formRef = ref()
const confirmRef = ref()

const { tableMaxHeight } = useChannelTableHeight()
const { hidden, isHidden } = useChannelColumns()
const columnOptions = [
  { key: 'id', label: '编号' },
  { key: 'project', label: '所属项目' },
  { key: 'name', label: '验收名称' },
  { key: 'kind', label: '类型' },
  { key: 'status', label: '状态' },
  { key: 'plannedDate', label: '计划验收日期' },
  { key: 'completedTime', label: '实际验收时间' },
  { key: 'confirmedBy', label: '录入验收用户' },
  { key: 'result', label: '验收结论' },
  { key: 'attachment', label: '验收附件' },
  { key: 'createTime', label: '创建时间' }
]
const isExpand = ref(false)

/** 查询列表 */
const getList = async () => {
  loading.value = true
  try {
    const data = await AcceptanceApi.getAcceptancePage(queryParams)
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
  } catch {
    return
  }
  exportLoading.value = true
  try {
    // 发起导出
    const data = await AcceptanceApi.exportAcceptance(queryParams)
    download.excel(data, '项目验收记录.xls')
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
.acc-late {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-color-danger);
  font-variant-numeric: tabular-nums;
}
</style>
