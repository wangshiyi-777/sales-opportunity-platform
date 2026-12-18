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
          v-hasPermi="['channel:quote-item:export']"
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
      <el-table-column label="报价版本编号" align="right" prop="quoteVersionId" />
      <el-table-column label="对应功能明细" align="left" prop="solutionItemId" />
      <el-table-column label="报价内明细序号" align="right" prop="itemNo" />
      <el-table-column label="功能或费用名称快照" align="left" prop="name" />
      <el-table-column label="报价范围快照" align="right" prop="description" />
      <el-table-column
        label="我方成本"
        align="right"
        prop="ourCostAmount"
        :formatter="amountFormatter"
        sortable
        min-width="140"
      />
      <el-table-column
        label="渠道结算价"
        align="right"
        prop="channelSettlementAmount"
        :formatter="amountFormatter"
        sortable
        min-width="140"
      />
      <el-table-column label="渠道对外报价" align="right" prop="channelExternalAmount" />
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
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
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
