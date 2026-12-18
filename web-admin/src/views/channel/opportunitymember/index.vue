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
      <el-form-item label="商机编号" prop="opportunityId">
        <el-input-number
          v-model="queryParams.opportunityId"
          :controls="false"
          :min="1"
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
          v-hasPermi="['channel:opportunity-member:export']"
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
      <el-table-column label="商机" align="left" min-width="150">
        <template #default="scope">{{ opportunityName(scope.row.opportunityId) || '—' }}</template>
      </el-table-column>
      <el-table-column label="协作用户" align="left" min-width="120">
        <template #default="scope">{{ userName(scope.row.userId) || '—' }}</template>
      </el-table-column>
      <el-table-column label="访问级别" align="center" prop="accessLevel">
        <template #default="scope">
          <dict-tag
            :type="DICT_TYPE.CHANNEL_OPPORTUNITY_MEMBER_ACCESS_LEVEL"
            :value="scope.row.accessLevel"
          />
        </template>
      </el-table-column>
      <el-table-column label="授权人" align="left" min-width="120">
        <template #default="scope">{{ userName(scope.row.grantedBy) || '—' }}</template>
      </el-table-column>
      <el-table-column
        label="授权时间"
        align="center"
        prop="grantedTime"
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
import { DICT_TYPE } from '@/utils/dict'
import { dateFormatter } from '@/utils/formatTime'
import download from '@/utils/download'
import { OpportunityMemberApi, OpportunityMember } from '@/api/channel/opportunitymember'
import { useChannelNames } from '../components/useChannelNames'

/** 商机协作成员授权 列表 */
defineOptions({ name: 'ChannelOpportunityMember' })

const message = useMessage() // 消息弹窗
const { opportunityName, userName, loadUsers } = useChannelNames()

const loading = ref(true) // 列表的加载中
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<OpportunityMember[]>([]) // 列表的数据
const total = ref(0) // 列表的总页数
const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  opportunityId: undefined,
  createTime: []
})
const queryFormRef = ref() // 搜索的表单
const exportLoading = ref(false) // 导出的加载中

/** 查询列表 */
const getList = async () => {
  loading.value = true
  try {
    const data = await OpportunityMemberApi.getOpportunityMemberPage(queryParams)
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
    const data = await OpportunityMemberApi.exportOpportunityMember(queryParams)
    download.excel(data, '商机协作成员授权.xls')
  } catch {
  } finally {
    exportLoading.value = false
  }
}

/** 初始化 **/
onMounted(() => {
  loadUsers()
  getList()
})
</script>
