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
      <el-form-item label="所属商机" prop="opportunityId">
        <OpportunitySelect
          v-model="queryParams.opportunityId"
          placeholder="搜索商机名称"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="方案标题" prop="title">
        <el-input
          v-model="queryParams.title"
          placeholder="请输入方案标题"
          clearable
          @keyup.enter="handleQuery"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="状态" prop="status">
        <el-select v-model="queryParams.status" placeholder="请选择状态" clearable class="!w-240px">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_SOLUTION_VERSION_STATUS)"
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
        <el-button
          type="primary"
          plain
          @click="openForm('create')"
          v-hasPermi="['channel:solution-version:create']"
        >
          <Icon icon="ep:plus" class="mr-5px" /> 新增草稿
        </el-button>
        <el-button
          type="success"
          plain
          @click="handleExport"
          :loading="exportLoading"
          v-hasPermi="['channel:solution-version:export']"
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
      <el-table-column
        v-if="!isHidden('opportunity')"
        label="所属商机"
        align="left"
        min-width="150"
      >
        <template #default="scope">{{ opportunityName(scope.row.opportunityId) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('versionNo')"
        label="版本号"
        align="center"
        prop="versionNo"
        width="120"
      />
      <el-table-column
        v-if="!isHidden('title')"
        label="方案标题"
        align="left"
        prop="title"
        min-width="160"
      />
      <el-table-column
        v-if="!isHidden('status')"
        label="状态"
        align="center"
        prop="status"
        width="110"
      >
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_SOLUTION_VERSION_STATUS" :value="scope.row.status" />
          <!-- 发出去 7 天还没回音：方案等越久越容易黄，与报价列表同一口径 -->
          <div v-if="noFeedbackDays(scope.row) >= 7" class="ver-no-feedback">
            发出 {{ noFeedbackDays(scope.row) }} 天无反馈
          </div>
        </template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('sentTime')"
        label="发送时间"
        align="center"
        prop="sentTime"
        :formatter="dateFormatter"
        width="180"
      />
      <el-table-column
        v-if="!isHidden('feedbackDueTime')"
        label="反馈截止时间"
        align="center"
        prop="feedbackDueTime"
        :formatter="dateFormatter"
        width="180"
      />
      <el-table-column
        v-if="!isHidden('confirmedBy')"
        label="确认用户"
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
        label="方案附件"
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
            v-if="scope.row.status === 'draft'"
            link
            type="primary"
            @click="openForm('update', scope.row.id)"
            v-hasPermi="['channel:solution-version:update']"
            >编辑</el-button
          >
          <el-button
            v-if="!['superseded'].includes(scope.row.status)"
            link
            type="primary"
            @click="statusRef.open({ ...scope.row, name: scope.row.title })"
            v-hasPermi="['channel:solution-version:change-status']"
            >状态迁移</el-button
          >
        </template>
      </el-table-column>
      <template #empty>
        <el-empty :image-size="80" description="暂无方案版本" />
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

  <SolutionForm ref="formRef" @success="getList" />
  <ChannelStatusDialog
    ref="statusRef"
    title="方案版本状态迁移"
    :dict-type="DICT_TYPE.CHANNEL_SOLUTION_VERSION_STATUS"
    :transitions="{ draft: ['sent'], sent: ['confirmed', 'rejected'] }"
    :require-evidence-for="['confirmed', 'rejected']"
    :api="statusApi"
    @success="getList"
  />
</template>

<script setup lang="ts">
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { dateFormatter } from '../components/useChannelFormat'
import download from '@/utils/download'
import { SolutionVersionApi, SolutionVersion } from '@/api/channel/solutionversion'
import SolutionForm from './SolutionForm.vue'
import OpportunitySelect from '../components/OpportunitySelect.vue'
import ChannelStatusDialog from '../components/ChannelStatusDialog.vue'
import ChannelAttachment from '../components/ChannelAttachment.vue'
import { useChannelNames } from '../components/useChannelNames'
import { useChannelTableHeight } from '../components/useChannelTableHeight'
import { useChannelColumns } from '../components/useChannelColumns'
import ChannelColumnSetting from '../components/ChannelColumnSetting.vue'

/** 方案及功能清单版本 列表 */
defineOptions({ name: 'ChannelSolutionVersion' })

// 已发出且仍在「已发送」状态的方案，发出到现在几天；其它状态或解析不出返回 0
const noFeedbackDays = (row: { sentTime?: string | null; status?: string | null }): number => {
  if (!row.sentTime || String(row.status ?? '') !== 'sent') return 0
  const at = new Date(row.sentTime)
  if (Number.isNaN(at.getTime())) return 0
  return Math.max(0, Math.floor((Date.now() - at.getTime()) / 86_400_000))
}

const message = useMessage() // 消息弹窗
const { userName, opportunityName, loadUsers, loadOpportunities } = useChannelNames()
const { tableMaxHeight } = useChannelTableHeight() // 表格高度自适应
const { hidden, isHidden } = useChannelColumns() // 列显隐
const isExpand = ref(false) // 搜索区展开/收起
const columnOptions = [
  { key: 'id', label: '编号' },
  { key: 'opportunity', label: '所属商机' },
  { key: 'versionNo', label: '版本号' },
  { key: 'title', label: '方案标题' },
  { key: 'status', label: '状态' },
  { key: 'sentTime', label: '发送时间' },
  { key: 'feedbackDueTime', label: '反馈截止时间' },
  { key: 'confirmedBy', label: '确认用户' },
  { key: 'confirmedTime', label: '确认时间' },
  { key: 'attachment', label: '方案附件' },
  { key: 'createTime', label: '创建时间' }
]

const statusApi = (data: any) => SolutionVersionApi.changeSolutionStatus(data)

const loading = ref(true) // 列表的加载中
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<SolutionVersion[]>([]) // 列表的数据
const total = ref(0) // 列表的总页数
const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  opportunityId: undefined,
  title: undefined,
  status: undefined,
  createTime: []
})
const queryFormRef = ref() // 搜索的表单
const exportLoading = ref(false) // 导出的加载中
const formRef = ref()
const statusRef = ref()

/** 查询列表 */
const getList = async () => {
  loading.value = true
  try {
    const data = await SolutionVersionApi.getSolutionVersionPage(queryParams)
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
    const data = await SolutionVersionApi.exportSolutionVersion(queryParams)
    download.excel(data, '方案及功能清单版本.xls')
  } catch {
    message.error('导出失败，请稍后重试')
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

<style lang="scss" scoped>
.ver-no-feedback {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-color-warning-dark-2);
  font-variant-numeric: tabular-nums;
}
</style>
