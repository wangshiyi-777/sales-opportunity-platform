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
      <el-form-item label="来源商机编号" prop="opportunityId">
        <el-input-number
          v-model="queryParams.opportunityId"
          :controls="false"
          :min="1"
          @keyup.enter="handleQuery"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="项目编码" prop="code">
        <el-input
          v-model="queryParams.code"
          placeholder="请输入项目编码"
          clearable
          @keyup.enter="handleQuery"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="项目名称" prop="name">
        <el-input
          v-model="queryParams.name"
          placeholder="请输入项目名称"
          clearable
          @keyup.enter="handleQuery"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item v-show="isExpand" label="交付负责人" prop="ownerUserId">
        <el-input-number
          v-model="queryParams.ownerUserId"
          :controls="false"
          :min="1"
          @keyup.enter="handleQuery"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item v-show="isExpand" label="状态" prop="status">
        <el-select v-model="queryParams.status" placeholder="请选择状态" clearable class="!w-240px">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_PROJECT_STATUS)"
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
          v-hasPermi="['channel:project:create']"
        >
          <Icon icon="ep:plus" class="mr-5px" /> 新增
        </el-button>
        <el-button
          type="success"
          plain
          @click="handleExport"
          :loading="exportLoading"
          v-hasPermi="['channel:project:export']"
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
      <!-- 编号是数据库流水号，填单要填的是「项目编码」：列头写清，免得对着两串数字填错 -->
      <el-table-column v-if="!isHidden('id')" label="编号" align="center" prop="id" width="80">
        <template #header><span title="数据库流水号，不是项目编码">项目号</span></template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('opportunity')"
        label="所属商机"
        align="left"
        min-width="120"
      >
        <template #default="scope">{{ opportunityName(scope.row.opportunityId) }}</template>
      </el-table-column>
      <el-table-column v-if="!isHidden('contract')" label="本方合同" align="left" min-width="150">
        <template #default="scope">{{ contractName(scope.row.ownContractId) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('baselineSolution')"
        label="基线方案版本"
        align="center"
        min-width="110"
      >
        <template #default="scope">{{
          solutionVersionLabel(scope.row.baselineSolutionVersionId)
        }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('code')"
        label="项目编码"
        align="center"
        prop="code"
        width="110"
      />
      <el-table-column
        v-if="!isHidden('name')"
        label="项目名称"
        align="left"
        prop="name"
        min-width="130"
      />
      <el-table-column v-if="!isHidden('owner')" label="交付负责人" align="left" min-width="110">
        <template #default="scope">{{ userName(scope.row.ownerUserId) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('status')"
        label="状态"
        align="center"
        prop="status"
        width="96"
      >
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_PROJECT_STATUS" :value="scope.row.status" />
        </template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('plannedStartDate')"
        label="计划开始日期"
        align="center"
        prop="plannedStartDate"
        :formatter="dateFormatter2"
        width="108"
      />
      <el-table-column
        v-if="!isHidden('plannedEndDate')"
        label="计划结束日期"
        align="center"
        prop="plannedEndDate"
        :formatter="dateFormatter2"
        width="108"
      />
      <el-table-column
        v-if="!isHidden('actualStartDate')"
        label="实际开始日期"
        align="center"
        prop="actualStartDate"
        :formatter="dateFormatter2"
        width="108"
      />
      <el-table-column
        v-if="!isHidden('actualEndDate')"
        label="实际结束日期"
        align="center"
        prop="actualEndDate"
        :formatter="dateFormatter2"
        width="108"
      />
      <el-table-column
        v-if="!isHidden('remark')"
        label="项目备注"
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
      <el-table-column label="操作" align="center" fixed="right" width="150">
        <template #default="scope">
          <el-button
            link
            type="primary"
            @click="openForm('update', scope.row.id)"
            v-hasPermi="['channel:project:update']"
          >
            编辑
          </el-button>
          <el-button
            link
            type="primary"
            @click="statusRef.open({ ...scope.row, name: scope.row.name })"
            v-hasPermi="['channel:project:change-status']"
          >
            状态迁移
          </el-button>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty :image-size="80" description="暂无交付项目" />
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

  <ProjectForm ref="formRef" @success="getList" />
  <ChannelStatusDialog
    ref="statusRef"
    title="交付项目状态迁移"
    :dict-type="DICT_TYPE.CHANNEL_PROJECT_STATUS"
    :transitions="{
      planned: ['delivering', 'cancelled'],
      delivering: ['accepting', 'cancelled'],
      accepting: ['delivering', 'accepted', 'cancelled'],
      accepted: ['closed']
    }"
    :api="projectStatusApi"
    @success="getList"
  />
</template>

<script setup lang="ts">
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { dateFormatter, dateFormatter2 } from '../components/useChannelFormat'
import download from '@/utils/download'
import { ProjectApi, Project } from '@/api/channel/project'
import ProjectForm from './ProjectForm.vue'
import ChannelStatusDialog from '../components/ChannelStatusDialog.vue'
import { useChannelNames } from '../components/useChannelNames'
import { useChannelTableHeight } from '../components/useChannelTableHeight'
import { useChannelColumns } from '../components/useChannelColumns'
import ChannelColumnSetting from '../components/ChannelColumnSetting.vue'

/** 交付项目 列表 */
defineOptions({ name: 'ChannelProject' })

const message = useMessage() // 消息弹窗
const {
  opportunityName,
  contractName,
  solutionVersionLabel,
  userName,
  loadOpportunities,
  loadContracts,
  loadSolutions,
  loadUsers
} = useChannelNames() // 外键名称解析

const projectStatusApi = (data: any) => ProjectApi.changeProjectStatus(data)

const loading = ref(true) // 列表的加载中
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<Project[]>([]) // 列表的数据
const total = ref(0) // 列表的总页数
const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  opportunityId: undefined,
  code: undefined,
  name: undefined as string | undefined,
  ownerUserId: undefined,
  status: undefined,
  createTime: []
})
const queryFormRef = ref() // 搜索的表单
const exportLoading = ref(false) // 导出的加载中
const formRef = ref() // 表单 Ref
const statusRef = ref() // 状态迁移 Ref

const { tableMaxHeight } = useChannelTableHeight()
const { hidden, isHidden } = useChannelColumns([
  'remark',
  'createTime',
  'contract',
  'baselineSolution'
])
const columnOptions = [
  { key: 'id', label: '编号' },
  { key: 'opportunity', label: '所属商机' },
  { key: 'contract', label: '本方合同' },
  { key: 'baselineSolution', label: '基线方案版本' },
  { key: 'code', label: '项目编码' },
  { key: 'name', label: '项目名称' },
  { key: 'owner', label: '交付负责人' },
  { key: 'status', label: '状态' },
  { key: 'plannedStartDate', label: '计划开始日期' },
  { key: 'plannedEndDate', label: '计划结束日期' },
  { key: 'actualStartDate', label: '实际开始日期' },
  { key: 'actualEndDate', label: '实际结束日期' },
  { key: 'remark', label: '项目备注' },
  { key: 'createTime', label: '创建时间' }
]
const isExpand = ref(false)

/** 打开表单弹窗 */
const openForm = (type: 'create' | 'update', id?: number) => formRef.value.open(type, id)

/** 查询列表 */
const getList = async () => {
  loading.value = true
  try {
    const data = await ProjectApi.getProjectPage(queryParams)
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
    const data = await ProjectApi.exportProject(queryParams)
    download.excel(data, '交付项目.xls')
  } catch {
    message.error('导出失败，请稍后重试')
  } finally {
    exportLoading.value = false
  }
}

/** 从别处跳过来时带项目名筛选（如研发页「去项目列表」） */
const applyRouteFilter = (fetch = true) => {
  const name = useRoute().query.name
  if (name && String(name) !== queryParams.name) {
    queryParams.name = String(name)
    queryParams.pageNo = 1
    if (fetch) {
      getList()
    }
  }
}

/** 初始化 **/
onMounted(() => {
  applyRouteFilter(false)
  loadOpportunities()
  loadContracts()
  loadSolutions()
  loadUsers()
  getList()
})

// 页面开了缓存：第二次跳过来不会再走 onMounted，这里补一次，否则名称筛选不生效
onActivated(() => applyRouteFilter())
</script>
