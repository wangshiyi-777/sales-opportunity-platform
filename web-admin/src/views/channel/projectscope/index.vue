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
      <el-form-item label="交付项目编号" prop="projectId">
        <el-input-number
          v-model="queryParams.projectId"
          :controls="false"
          :min="1"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="确认功能名称快照" prop="name">
        <el-input
          v-model="queryParams.name"
          placeholder="请输入确认功能名称快照"
          clearable
          @keyup.enter="handleQuery"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="状态：active有效、removed经确认移除" prop="status">
        <el-select
          v-model="queryParams.status"
          placeholder="请选择状态：active有效、removed经确认移除"
          clearable
          class="!w-240px"
        >
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_PROJECT_SCOPE_STATUS)"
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
          type="success"
          plain
          @click="handleExport"
          :loading="exportLoading"
          v-hasPermi="['channel:project-scope:export']"
        >
          <Icon icon="ep:download" class="mr-5px" /> 导出
        </el-button>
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
    >
      <el-table-column label="编号" align="center" prop="id" />
      <el-table-column label="交付项目编号" align="center" prop="projectId" />
      <el-table-column label="来源" align="center" prop="sourceType">
        <template #default="scope">
          <dict-tag
            :type="DICT_TYPE.CHANNEL_PROJECT_SCOPE_SOURCE_TYPE"
            :value="scope.row.sourceType"
          />
        </template>
      </el-table-column>
      <el-table-column label="来源功能或变更明细编号" align="center" prop="sourceItemId" />
      <el-table-column label="确认功能名称快照" align="left" prop="name" />
      <el-table-column label="确认范围快照" align="left" prop="description" />
      <el-table-column label="验收标准快照" align="left" prop="acceptanceCriteria" />
      <el-table-column label="状态" align="center" prop="status">
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_PROJECT_SCOPE_STATUS" :value="scope.row.status" />
        </template>
      </el-table-column>
      <el-table-column label="确认录入用户" align="left" prop="confirmedBy" />
      <el-table-column
        label="范围确认时间"
        align="center"
        prop="confirmedTime"
        :formatter="dateFormatter"
        width="180px"
      />
      <el-table-column
        label="创建时间"
        align="center"
        prop="createTime"
        :formatter="dateFormatter"
        sortable
        width="180px"
      />
    </el-table>
    <!-- 分页 -->
    <Pagination
      :total="total"
      v-model:page="queryParams.pageNo"
      v-model:limit="queryParams.pageSize"
      @pagination="getList"
    />
  </ContentWrap>
</template>

<script setup lang="ts">
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { dateFormatter } from '@/utils/formatTime'
import download from '@/utils/download'
import { ProjectScopeApi, ProjectScope } from '@/api/channel/projectscope'

/** 已确认交付范围快照 列表 */
defineOptions({ name: 'ChannelProjectScope' })

const message = useMessage() // 消息弹窗

const loading = ref(true) // 列表的加载中
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<ProjectScope[]>([]) // 列表的数据
const total = ref(0) // 列表的总页数
const queryParams = reactive<{
  pageNo: number
  pageSize: number
  projectId?: number
  name?: string
  status?: string
  createTime: string[]
}>({
  pageNo: 1,
  pageSize: 10,
  projectId: undefined,
  name: undefined,
  status: undefined,
  createTime: []
})
const queryFormRef = ref() // 搜索的表单
const exportLoading = ref(false) // 导出的加载中

/** 查询列表 */
const getList = async () => {
  loading.value = true
  try {
    const data = await ProjectScopeApi.getProjectScopePage(queryParams)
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
const route = useRoute()
const resetQuery = () => {
  queryFormRef.value.resetFields()
  // 从项目详情带着 ?projectId= 进来的，重置只该清掉自己刚加的筛选，不该把这个项目也丢掉
  const fromQuery = Number(route.query.projectId)
  queryParams.projectId = Number.isInteger(fromQuery) && fromQuery > 0 ? fromQuery : undefined
  handleQuery()
}

/** 导出按钮操作 */
const handleExport = async () => {
  try {
    // 导出的二次确认
    await message.exportConfirm()
    // 发起导出
    exportLoading.value = true
    const data = await ProjectScopeApi.exportProjectScope(queryParams)
    download.excel(data, '已确认交付范围快照.xls')
  } catch {
  } finally {
    exportLoading.value = false
  }
}

/** 初始化 **/
/** 从项目详情「交付范围 N 条 ›」点进来时带 ?projectId=，直接筛到这个项目（书签/新标签页打开也生效） */
onMounted(() => {
  const fromQuery = Number(route.query.projectId)
  if (Number.isInteger(fromQuery) && fromQuery > 0) {
    queryParams.projectId = fromQuery
  }
  getList()
})
</script>
