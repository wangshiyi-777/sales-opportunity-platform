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
      <el-form-item label="功能或费用名称快照" prop="name">
        <el-input
          v-model="queryParams.name"
          placeholder="请输入功能或费用名称快照"
          clearable
          @keyup.enter="handleQuery"
          class="!w-240px"
        />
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
          v-hasPermi="['channel:quote-item:export']"
        >
          <Icon icon="ep:download" class="mr-5px" /> 导出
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
    >
      <el-table-column label="编号" align="center" prop="id" />
      <el-table-column label="报价版本编号" align="center" prop="quoteVersionId" />
      <el-table-column label="对应功能明细，费用项可为空" align="center" prop="solutionItemId" />
      <el-table-column label="报价内明细序号" align="center" prop="itemNo" />
      <el-table-column label="功能或费用名称快照" align="center" prop="name" />
      <el-table-column label="报价范围快照" align="center" prop="description" />
      <el-table-column
        label="本项我方成本估算"
        align="center"
        prop="ourCostAmount"
        :formatter="amountFormatter"
        sortable
      />
      <el-table-column
        label="本项给渠道结算报价"
        align="center"
        prop="channelSettlementAmount"
        :formatter="amountFormatter"
        sortable
      />
      <el-table-column
        label="本项渠道对外报价，未知为空"
        align="center"
        prop="channelExternalAmount"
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
import { dateFormatter, amountFormatter } from '../components/useChannelFormat'
import download from '@/utils/download'
import { QuoteItemApi, QuoteItem } from '@/api/channel/quoteitem'

/** 分层报价明细快照 列表 */
defineOptions({ name: 'ChannelQuoteItem' })

const message = useMessage() // 消息弹窗

const loading = ref(true) // 列表的加载中
const list = ref<QuoteItem[]>([]) // 列表的数据
const total = ref(0) // 列表的总页数
const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  name: undefined,
  createTime: []
})
const queryFormRef = ref() // 搜索的表单
const exportLoading = ref(false) // 导出的加载中

/** 查询列表 */
const getList = async () => {
  loading.value = true
  try {
    const data = await QuoteItemApi.getQuoteItemPage(queryParams)
    list.value = data.list
    total.value = data.total
  } finally {
    loading.value = false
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
    const data = await QuoteItemApi.exportQuoteItem(queryParams)
    download.excel(data, '分层报价明细快照.xls')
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
