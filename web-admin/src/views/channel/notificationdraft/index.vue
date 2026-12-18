<template>
  <ContentWrap>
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
      <el-form-item label="状态" prop="status">
        <el-select v-model="queryParams.status" placeholder="请选择状态" clearable class="!w-240px">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_NOTIFICATION_DRAFT_STATUS)"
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
          type="primary"
          plain
          @click="openForm('create')"
          v-hasPermi="['channel:notification-draft:create']"
        >
          <Icon icon="ep:plus" class="mr-5px" /> 新增草稿
        </el-button>
        <el-button
          type="success"
          plain
          @click="handleExport"
          :loading="exportLoading"
          v-hasPermi="['channel:notification-draft:export']"
        >
          <Icon icon="ep:download" class="mr-5px" /> 导出
        </el-button>
        <ChannelColumnSetting v-model="hidden" :columns="columnOptions" />
      </el-form-item>
    </el-form>
  </ContentWrap>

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
      <template #empty>
        <el-empty :image-size="80" description="暂无外部消息草稿" />
      </template>
      <el-table-column
        v-if="!isHidden('opportunity')"
        label="所属商机"
        align="left"
        min-width="150"
      >
        <template #default="scope">{{ opportunityName(scope.row.opportunityId) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('channel')"
        label="发送渠道"
        align="center"
        prop="channel"
        width="110"
      />
      <el-table-column v-if="!isHidden('recipient')" label="收件人" align="left" min-width="160">
        <template #default="scope">{{ scope.row.recipientSnapshot }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('content')"
        label="消息正文"
        align="left"
        prop="content"
        min-width="220"
      />
      <el-table-column
        v-if="!isHidden('status')"
        label="状态"
        align="center"
        prop="status"
        width="110"
      >
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_NOTIFICATION_DRAFT_STATUS" :value="scope.row.status" />
          <!-- 发送失败时把后端给的原因挂在这里，不用点进去才看得到 -->
          <div v-if="scope.row.status === 'failed' && scope.row.errorSummary" class="notify-error">
            {{ scope.row.errorSummary }}
          </div>
        </template>
      </el-table-column>
      <el-table-column v-if="!isHidden('approvedBy')" label="确认人" align="left" width="120">
        <template #default="scope">{{ userName(scope.row.approvedBy) || '—' }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('approvedTime')"
        label="确认时间"
        align="center"
        prop="approvedTime"
        :formatter="dateFormatter"
        width="180px"
      />
      <el-table-column
        v-if="!isHidden('sentTime')"
        label="发送时间"
        align="center"
        prop="sentTime"
        :formatter="dateFormatter"
        width="180px"
      />
      <el-table-column label="操作" align="center" fixed="right" min-width="180">
        <template #default="scope">
          <el-button
            v-if="scope.row.status === 'draft'"
            link
            type="primary"
            @click="openForm('update', scope.row.id)"
            v-hasPermi="['channel:notification-draft:update']"
            >编辑</el-button
          >
          <el-button
            v-if="scope.row.status === 'draft'"
            link
            type="success"
            @click="statusRef.open(scope.row, 'approved')"
            v-hasPermi="['channel:notification-draft:approve']"
            >批准</el-button
          >
          <el-button
            v-if="scope.row.status === 'approved'"
            link
            type="primary"
            @click="statusRef.open(scope.row, 'sent')"
            v-hasPermi="['channel:notification-draft:send']"
            >登记已发送</el-button
          >
          <el-button
            v-if="['draft', 'approved'].includes(scope.row.status)"
            link
            type="danger"
            @click="statusRef.open(scope.row, 'cancelled')"
            v-hasPermi="['channel:notification-draft:update']"
            >取消</el-button
          >
        </template>
      </el-table-column>
    </el-table>
    <Pagination
      :total="total"
      v-model:page="queryParams.pageNo"
      v-model:limit="queryParams.pageSize"
      @pagination="getList"
    />
  </ContentWrap>

  <NotificationDraftForm ref="formRef" @success="getList" />
  <ChannelStatusDialog
    ref="statusRef"
    title="外部消息状态迁移"
    :dict-type="DICT_TYPE.CHANNEL_NOTIFICATION_DRAFT_STATUS"
    :transitions="{ draft: ['approved', 'cancelled'], approved: ['sent', 'cancelled'] }"
    :require-reason-for="['cancelled']"
    :api="statusApi"
    @success="getList"
  />
</template>

<script setup lang="ts">
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { dateFormatter } from '@/utils/formatTime'
import download from '@/utils/download'
import { NotificationDraftApi, NotificationDraft } from '@/api/channel/notificationdraft'
import OpportunitySelect from '../components/OpportunitySelect.vue'
import NotificationDraftForm from './NotificationDraftForm.vue'
import ChannelStatusDialog from '../components/ChannelStatusDialog.vue'
import ChannelColumnSetting from '../components/ChannelColumnSetting.vue'
import { useChannelTableHeight } from '../components/useChannelTableHeight'
import { useChannelColumns } from '../components/useChannelColumns'
import { useChannelNames } from '../components/useChannelNames'

defineOptions({ name: 'ChannelNotificationDraft' })

const message = useMessage()
const { opportunityName, userName, loadOpportunities, loadUsers } = useChannelNames()
const { tableMaxHeight } = useChannelTableHeight()
const { hidden, isHidden } = useChannelColumns(['approvedTime'])

const columnOptions = [
  { key: 'opportunity', label: '所属商机' },
  { key: 'channel', label: '发送渠道' },
  { key: 'recipient', label: '收件人' },
  { key: 'content', label: '消息正文' },
  { key: 'status', label: '状态' },
  { key: 'approvedBy', label: '确认人' },
  { key: 'approvedTime', label: '确认时间' },
  { key: 'sentTime', label: '发送时间' }
]

const loading = ref(true)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<NotificationDraft[]>([])
const total = ref(0)
const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  opportunityId: undefined,
  status: undefined,
  createTime: []
})
const queryFormRef = ref()
const exportLoading = ref(false)

const getList = async () => {
  loading.value = true
  try {
    const data = await NotificationDraftApi.getNotificationDraftPage(queryParams)
    list.value = data.list
    total.value = data.total
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}
const resetQuery = () => {
  queryFormRef.value.resetFields()
  handleQuery()
}

const formRef = ref()
const openForm = (type: string, id?: number) => formRef.value.open(type, id)

const statusRef = ref()
const statusApi = (data: any) => NotificationDraftApi.changeNotificationDraftStatus(data)

const handleExport = async () => {
  try {
    await message.exportConfirm()
  } catch {
    return
  }
  exportLoading.value = true
  try {
    const data = await NotificationDraftApi.exportNotificationDraft(queryParams)
    download.excel(data, '待人工确认的外部消息.xls')
  } catch {
    message.error('导出失败，请稍后重试')
  } finally {
    exportLoading.value = false
  }
}

onMounted(() => {
  loadOpportunities()
  loadUsers()
  getList()
})
</script>

<style scoped>
.notify-error {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-color-danger);
  line-height: 1.5;
}
</style>
