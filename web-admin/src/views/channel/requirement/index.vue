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
      <el-form-item label="类型" prop="kind">
        <el-select v-model="queryParams.kind" placeholder="请选择类型" clearable class="!w-240px">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_REQUIREMENT_KIND)"
            :key="dict.value"
            :label="dict.label"
            :value="dict.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="需求标题" prop="title">
        <el-input
          v-model="queryParams.title"
          placeholder="请输入需求或问题标题"
          clearable
          @keyup.enter="handleQuery"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="状态" prop="status" v-show="isExpand">
        <el-select v-model="queryParams.status" placeholder="请选择状态" clearable class="!w-240px">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_REQUIREMENT_STATUS)"
            :key="dict.value"
            :label="dict.label"
            :value="dict.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="确认负责人" prop="ownerUserId" v-show="isExpand">
        <UserSelect v-model="queryParams.ownerUserId" placeholder="请选择负责人" class="!w-240px" />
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
          v-hasPermi="['channel:requirement:create']"
        >
          <Icon icon="ep:plus" class="mr-5px" /> 新增
        </el-button>
        <el-button
          type="success"
          plain
          @click="handleExport"
          :loading="exportLoading"
          v-hasPermi="['channel:requirement:export']"
        >
          <Icon icon="ep:download" class="mr-5px" /> 导出
        </el-button>
        <ChannelColumnSetting v-model="hidden" :columns="columnOptions" />
        <el-button
          type="danger"
          plain
          :disabled="selectedIds.length === 0"
          @click="handleDeleteBatch"
          v-hasPermi="['channel:requirement:delete']"
        >
          <Icon icon="ep:delete" class="mr-5px" /> 批量删除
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
      :max-height="tableMaxHeight"
      @selection-change="handleSelectionChange"
    >
      <el-table-column type="selection" width="50" />
      <el-table-column v-if="!isHidden('id')" label="编号" align="center" prop="id" width="80" />
      <el-table-column
        v-if="!isHidden('opportunity')"
        label="所属商机"
        align="left"
        min-width="150"
      >
        <template #default="scope">{{ opportunityName(scope.row.opportunityId) }}</template>
      </el-table-column>
      <el-table-column v-if="!isHidden('kind')" label="类型" align="center" prop="kind" width="110">
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_REQUIREMENT_KIND" :value="scope.row.kind" />
        </template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('title')"
        label="需求标题"
        align="left"
        prop="title"
        min-width="160"
      />
      <el-table-column
        v-if="!isHidden('content')"
        label="详细内容"
        align="left"
        prop="content"
        min-width="200"
      />
      <el-table-column
        v-if="!isHidden('status')"
        label="状态"
        align="center"
        prop="status"
        width="110"
      >
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_REQUIREMENT_STATUS" :value="scope.row.status" />
          <!-- 待确认的需求/问题挂太久最容易烂尾：超过 3 天就说一句 -->
          <div v-if="waitingDays(scope.row) >= 3" class="req-waiting">
            待确认 {{ waitingDays(scope.row) }} 天
          </div>
        </template>
      </el-table-column>
      <el-table-column v-if="!isHidden('owner')" label="确认负责人" align="left" min-width="150">
        <template #default="scope">{{ userName(scope.row.ownerUserId) }}</template>
      </el-table-column>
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
        v-if="!isHidden('evidence')"
        label="确认依据"
        align="left"
        prop="confirmationEvidence"
        min-width="200"
      />
      <el-table-column
        v-if="!isHidden('attachment')"
        label="确认附件"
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
            link
            type="primary"
            @click="openForm('update', scope.row.id)"
            v-hasPermi="['channel:requirement:update']"
            >编辑</el-button
          >
          <el-button
            v-if="scope.row.status === 'pending'"
            link
            type="primary"
            @click="statusRef.open({ ...scope.row, name: scope.row.title })"
            v-hasPermi="['channel:requirement:confirm']"
            >确认</el-button
          >
          <el-button
            link
            type="danger"
            @click="handleDelete(scope.row.id)"
            v-hasPermi="['channel:requirement:delete']"
            >删除</el-button
          >
        </template>
      </el-table-column>
      <template #empty>
        <el-empty :image-size="80" description="暂无需求数据" />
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

  <RequirementForm ref="formRef" @success="getList" />
  <ChannelStatusDialog
    ref="statusRef"
    title="确认需求或问题"
    :dict-type="DICT_TYPE.CHANNEL_REQUIREMENT_STATUS"
    :transitions="{ pending: ['confirmed', 'rejected'] }"
    :require-evidence-for="['confirmed', 'rejected']"
    :api="confirmApi"
    @success="getList"
  />
</template>

<script setup lang="ts">
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { dateFormatter } from '../components/useChannelFormat'
import download from '@/utils/download'
import { RequirementApi, Requirement } from '@/api/channel/requirement'
import RequirementForm from './RequirementForm.vue'
import OpportunitySelect from '../components/OpportunitySelect.vue'
import UserSelect from '../components/UserSelect.vue'
import ChannelStatusDialog from '../components/ChannelStatusDialog.vue'
import ChannelAttachment from '../components/ChannelAttachment.vue'
import { useChannelNames } from '../components/useChannelNames'
import { useChannelTableHeight } from '../components/useChannelTableHeight'
import { useChannelColumns } from '../components/useChannelColumns'
import ChannelColumnSetting from '../components/ChannelColumnSetting.vue'

/** 需求与待确认问题 列表 */
defineOptions({ name: 'ChannelRequirement' })

const message = useMessage() // 消息弹窗
/** 待确认的需求 / 问题已经等了多少天；其它状态返回 0。3 天内不打扰，超过才显示 */
const waitingDays = (row: { createTime?: string | null; status?: string | null }): number => {
  if (!row.createTime || String(row.status ?? '') !== 'pending') return 0
  const at = new Date(row.createTime)
  if (Number.isNaN(at.getTime())) return 0
  return Math.max(0, Math.floor((Date.now() - at.getTime()) / 86_400_000))
}

const { userName, opportunityName, loadUsers, loadOpportunities } = useChannelNames()
const { tableMaxHeight } = useChannelTableHeight() // 表格高度自适应
const { hidden, isHidden } = useChannelColumns() // 列显隐
const isExpand = ref(false) // 搜索区展开/收起
const columnOptions = [
  { key: 'id', label: '编号' },
  { key: 'opportunity', label: '所属商机' },
  { key: 'kind', label: '类型' },
  { key: 'title', label: '需求标题' },
  { key: 'content', label: '详细内容' },
  { key: 'status', label: '状态' },
  { key: 'owner', label: '确认负责人' },
  { key: 'confirmedBy', label: '确认用户' },
  { key: 'confirmedTime', label: '确认时间' },
  { key: 'evidence', label: '确认依据' },
  { key: 'attachment', label: '确认附件' },
  { key: 'createTime', label: '创建时间' }
]

const confirmApi = (data: any) => RequirementApi.confirmRequirement(data)

const loading = ref(true) // 列表的加载中
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<Requirement[]>([]) // 列表的数据
const total = ref(0) // 列表的总页数
const selectedIds = ref<number[]>([]) // 选中的编号
const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  opportunityId: undefined,
  kind: undefined,
  title: undefined,
  status: undefined,
  ownerUserId: undefined,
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
    const data = await RequirementApi.getRequirementPage(queryParams)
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

const handleDelete = async (id: number) => {
  try {
    await message.dangerConfirm('删除后这条需求不可恢复。', {
      title: '删除这条需求？',
      action: '删除'
    })
    await RequirementApi.deleteRequirement(id)
    message.success('删除成功')
    await getList()
  } catch {}
}

/** 批量选择 */
const handleSelectionChange = (rows: Requirement[]) => {
  selectedIds.value = rows.map((row) => row.id!).filter(Boolean)
}

/** 批量删除按钮操作 */
const handleDeleteBatch = async () => {
  if (!selectedIds.value.length) return
  try {
    await message.dangerConfirm(`删除后这 ${selectedIds.value.length} 条需求不可恢复。`, {
      title: `删除选中的 ${selectedIds.value.length} 条需求？`,
      action: '删除'
    })
  } catch {
    return
  }
  try {
    await Promise.all(selectedIds.value.map((id) => RequirementApi.deleteRequirement(id)))
    message.success('删除成功')
    selectedIds.value = []
    await getList()
  } catch {
    message.error('批量删除失败，请稍后重试')
  }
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
    const data = await RequirementApi.exportRequirement(queryParams)
    download.excel(data, '需求与待确认问题.xls')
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
.req-waiting {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-color-warning-dark-2);
  font-variant-numeric: tabular-nums;
}
</style>
