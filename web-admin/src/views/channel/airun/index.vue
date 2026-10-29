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
      <el-form-item label="授权业务上下文商机编号" prop="opportunityId">
        <el-input-number
          v-model="queryParams.opportunityId"
          :controls="false"
          :min="1"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="运行状态" prop="status">
        <el-select
          v-model="queryParams.status"
          placeholder="请选择运行状态"
          clearable
          class="!w-240px"
        >
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_AI_RUN_STATUS)"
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
          :default-time="[new Date('1 00:00:00'), new Date('1 23:59:59')]"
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
          v-hasPermi="['channel:ai-run:export']"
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
      <el-table-column label="授权业务上下文商机编号" align="center" prop="opportunityId" />
      <el-table-column label="发起用户" align="left" prop="actorUserId" />
      <el-table-column label="助手编码" align="center" prop="agentCode" />
      <el-table-column label="渠道商机管理平台 AI模型编号" align="center" prop="modelId" />
      <el-table-column label="提示词版本" align="center" prop="promptVersion" />
      <el-table-column
        label="输入资源引用及版本，按权限裁剪"
        align="center"
        prop="inputReferences"
      />
      <el-table-column label="AI草稿或风险建议" align="left" prop="outputContent" />
      <el-table-column label="输出资源引用" align="left" prop="outputReferences" />
      <el-table-column label="运行状态" align="center" prop="status">
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_AI_RUN_STATUS" :value="scope.row.status" />
        </template>
      </el-table-column>
      <el-table-column label="采纳状态" align="center" prop="adoptionStatus">
        <template #default="scope">
          <dict-tag
            :type="DICT_TYPE.CHANNEL_AI_RUN_ADOPTION_STATUS"
            :value="scope.row.adoptionStatus"
          />
        </template>
      </el-table-column>
      <el-table-column label="人工采纳用户" align="center" prop="adoptedBy" />
      <el-table-column
        label="人工采纳时间"
        align="center"
        prop="adoptedTime"
        :formatter="dateFormatter"
        width="180px"
      />
      <el-table-column
        label="采纳后的资源、修改内容与版本引用"
        align="center"
        prop="adoptionResult"
      />
      <el-table-column
        label="开始时间"
        align="center"
        prop="startedTime"
        :formatter="dateFormatter"
        width="180px"
      />
      <el-table-column
        label="结束时间"
        align="center"
        prop="endedTime"
        :formatter="dateFormatter"
        width="180px"
      />
      <el-table-column label="错误摘要" align="left" prop="errorSummary" />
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
import { AiRunApi, AiRun } from '@/api/channel/airun'

/** AI业务运行与人工采纳 列表 */
defineOptions({ name: 'ChannelAiRun' })

const message = useMessage() // 消息弹窗

const loading = ref(true) // 列表的加载中
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<AiRun[]>([]) // 列表的数据
const total = ref(0) // 列表的总页数
const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  opportunityId: undefined,
  status: undefined,
  createTime: []
})
const queryFormRef = ref() // 搜索的表单
const exportLoading = ref(false) // 导出的加载中

/** 查询列表 */
const getList = async () => {
  loading.value = true
  try {
    const data = await AiRunApi.getAiRunPage(queryParams)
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
    const data = await AiRunApi.exportAiRun(queryParams)
    download.excel(data, 'AI业务运行与人工采纳.xls')
  } catch {
  } finally {
    exportLoading.value = false
  }
}

/** 初始化 **/
onMounted(() => {
  getList()
})
</script>
