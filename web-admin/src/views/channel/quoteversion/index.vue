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
      <el-form-item label="状态" prop="status">
        <el-select v-model="queryParams.status" placeholder="请选择状态" clearable class="!w-240px">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_QUOTE_VERSION_STATUS)"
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
          v-hasPermi="['channel:quote-version:create']"
        >
          <Icon icon="ep:plus" class="mr-5px" /> 新增草稿
        </el-button>
        <el-button
          type="success"
          plain
          @click="handleExport"
          :loading="exportLoading"
          v-hasPermi="['channel:quote-version:export']"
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
        v-if="!isHidden('solutionVersion')"
        label="对应方案版本"
        align="center"
        min-width="150"
      >
        <template #default="scope">{{
          solutionVersionLabel(scope.row.solutionVersionId)
        }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('channelParty')"
        label="面向渠道主体"
        align="left"
        min-width="150"
      >
        <template #default="scope">{{ partyName(scope.row.channelPartyId) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('versionNo')"
        label="版本号"
        align="center"
        prop="versionNo"
        width="120"
      />
      <el-table-column
        v-if="!isHidden('status')"
        label="状态"
        align="center"
        prop="status"
        width="110"
      >
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_QUOTE_VERSION_STATUS" :value="scope.row.status" />
          <!-- 发出去 7 天还没回音：报价等越久越容易黄，副行点一句 -->
          <div v-if="noFeedbackDays(scope.row) >= 7" class="ver-no-feedback">
            发出 {{ noFeedbackDays(scope.row) }} 天无反馈
          </div>
        </template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('ourCost')"
        label="我方成本"
        align="right"
        prop="ourCostAmount"
        :formatter="amountFormatter"
        sortable
        min-width="120"
      />
      <el-table-column
        v-if="!isHidden('settlementAmount')"
        label="结算报价"
        align="right"
        prop="channelSettlementAmount"
        :formatter="amountFormatter"
        sortable
        min-width="120"
      />
      <el-table-column
        v-if="!isHidden('externalAmount')"
        label="对外报价"
        align="right"
        prop="channelExternalAmount"
        :formatter="amountFormatter"
        sortable
        min-width="120"
      />
      <el-table-column
        v-if="!isHidden('currency')"
        label="币种"
        align="center"
        prop="currency"
        width="110"
      />
      <el-table-column
        v-if="!isHidden('validUntil')"
        label="报价有效期"
        align="center"
        prop="validUntil"
        :formatter="dateFormatter2"
        width="120"
      />
      <el-table-column
        v-if="!isHidden('sentTime')"
        label="发送时间"
        align="center"
        prop="sentTime"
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
        label="报价附件"
        align="right"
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
            v-hasPermi="['channel:quote-version:update']"
            >编辑</el-button
          >
          <el-button
            v-if="!['superseded'].includes(scope.row.status)"
            link
            type="primary"
            @click="statusRef.open({ ...scope.row, name: `报价 v${scope.row.versionNo}` })"
            v-hasPermi="['channel:quote-version:change-status']"
            >状态迁移</el-button
          >
        </template>
      </el-table-column>
      <template #empty>
        <el-empty :image-size="80" description="暂无报价版本" />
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

  <QuoteForm ref="formRef" @success="getList" />
  <ChannelStatusDialog
    ref="statusRef"
    title="报价版本状态迁移"
    :dict-type="DICT_TYPE.CHANNEL_QUOTE_VERSION_STATUS"
    :transitions="{ draft: ['sent'], sent: ['confirmed', 'rejected'] }"
    :require-evidence-for="['confirmed', 'rejected']"
    :api="statusApi"
    @success="getList"
  />
</template>

<script setup lang="ts">
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { dateFormatter, dateFormatter2, amountFormatter } from '../components/useChannelFormat'
import download from '@/utils/download'
import { QuoteVersionApi, QuoteVersion } from '@/api/channel/quoteversion'
import QuoteForm from './QuoteForm.vue'
import OpportunitySelect from '../components/OpportunitySelect.vue'
import ChannelStatusDialog from '../components/ChannelStatusDialog.vue'
import ChannelAttachment from '../components/ChannelAttachment.vue'
import { useChannelNames } from '../components/useChannelNames'
import { useChannelTableHeight } from '../components/useChannelTableHeight'
import { useChannelColumns } from '../components/useChannelColumns'
import ChannelColumnSetting from '../components/ChannelColumnSetting.vue'

/** 分层报价版本 列表 */
defineOptions({ name: 'ChannelQuoteVersion' })

const message = useMessage() // 消息弹窗
// 已发出且仍在「已发送」状态的报价，发出到现在几天；其它状态或解析不出返回 0
const noFeedbackDays = (row: { sentTime?: string | null; status?: string | null }): number => {
  if (!row.sentTime || String(row.status ?? '') !== 'sent') return 0
  const at = new Date(row.sentTime)
  if (Number.isNaN(at.getTime())) return 0
  return Math.max(0, Math.floor((Date.now() - at.getTime()) / 86_400_000))
}

const {
  userName,
  partyName,
  opportunityName,
  solutionVersionLabel,
  loadUsers,
  loadParties,
  loadOpportunities,
  loadSolutions
} = useChannelNames()

const statusApi = (data: any) => QuoteVersionApi.changeQuoteStatus(data)

const loading = ref(true) // 列表的加载中
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<QuoteVersion[]>([]) // 列表的数据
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
const formRef = ref()
const statusRef = ref()

const { tableMaxHeight } = useChannelTableHeight()
const { hidden, isHidden } = useChannelColumns([
  'validUntil',
  'confirmedBy',
  'attachment',
  'createTime'
])
const columnOptions = [
  { key: 'id', label: '编号' },
  { key: 'opportunity', label: '所属商机' },
  { key: 'solutionVersion', label: '对应方案版本' },
  { key: 'channelParty', label: '面向渠道主体' },
  { key: 'versionNo', label: '版本号' },
  { key: 'status', label: '状态' },
  { key: 'ourCost', label: '我方成本' },
  { key: 'settlementAmount', label: '结算报价' },
  { key: 'externalAmount', label: '对外报价' },
  { key: 'currency', label: '币种' },
  { key: 'validUntil', label: '报价有效期' },
  { key: 'sentTime', label: '发送时间' },
  { key: 'confirmedBy', label: '确认用户' },
  { key: 'confirmedTime', label: '确认时间' },
  { key: 'attachment', label: '报价附件' },
  { key: 'createTime', label: '创建时间' }
]

/** 查询列表 */
const getList = async () => {
  loading.value = true
  try {
    const data = await QuoteVersionApi.getQuoteVersionPage(queryParams)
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
    const data = await QuoteVersionApi.exportQuoteVersion(queryParams)
    download.excel(data, '分层报价版本.xls')
  } catch {
    message.error('导出失败，请稍后重试')
  } finally {
    exportLoading.value = false
  }
}

/** 初始化 **/
onMounted(async () => {
  await Promise.all([loadUsers(), loadParties(), loadOpportunities(), loadSolutions()])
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
