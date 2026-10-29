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
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_AI_TOOL_CALL_STATUS)"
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
          v-hasPermi="['channel:ai-tool-call:export']"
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
      <el-table-column label="AI业务运行编号" align="center" prop="aiRunId" />
      <el-table-column label="运行内调用序号" align="center" prop="sequenceNo" />
      <el-table-column label="白名单工具编码" align="center" prop="toolCode" />
      <el-table-column label="类型" align="center" prop="operation">
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_AI_TOOL_CALL_OPERATION" :value="scope.row.operation" />
        </template>
      </el-table-column>
      <el-table-column label="脱敏输入参数及资源引用" align="left" prop="inputSnapshot" />
      <el-table-column label="写操作预览内容及版本" align="center" prop="previewSnapshot" />
      <el-table-column label="脱敏执行结果或引用" align="left" prop="outputSnapshot" />
      <el-table-column label="状态" align="center" prop="status">
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_AI_TOOL_CALL_STATUS" :value="scope.row.status" />
        </template>
      </el-table-column>
      <el-table-column label="写操作确认用户" align="center" prop="confirmedBy" />
      <el-table-column
        label="确认时间"
        align="center"
        prop="confirmedTime"
        :formatter="dateFormatter"
        width="180px"
      />
      <el-table-column
        label="执行开始时间"
        align="center"
        prop="startedTime"
        :formatter="dateFormatter"
        width="180px"
      />
      <el-table-column
        label="执行结束时间"
        align="center"
        prop="endedTime"
        :formatter="dateFormatter"
        width="180px"
      />
      <el-table-column label="调用幂等键" align="left" prop="requestKey" />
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
import { AiToolCallApi, AiToolCall } from '@/api/channel/aitoolcall'

/** AI受限工具调用及确认留痕 列表 */
defineOptions({ name: 'ChannelAiToolCall' })

const message = useMessage() // 消息弹窗

const loading = ref(true) // 列表的加载中
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<AiToolCall[]>([]) // 列表的数据
const total = ref(0) // 列表的总页数
const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  status: undefined,
  createTime: []
})
const queryFormRef = ref() // 搜索的表单
const exportLoading = ref(false) // 导出的加载中

/** 查询列表 */
const getList = async () => {
  loading.value = true
  try {
    const data = await AiToolCallApi.getAiToolCallPage(queryParams)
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
    const data = await AiToolCallApi.exportAiToolCall(queryParams)
    download.excel(data, 'AI受限工具调用及确认留痕.xls')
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
