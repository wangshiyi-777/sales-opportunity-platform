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
      <el-form-item label="商机编号" prop="opportunityId">
        <el-input-number
          v-model="queryParams.opportunityId"
          :controls="false"
          :min="1"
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
          type="primary"
          plain
          @click="openForm('create')"
          v-hasPermi="['channel:follow-up:create']"
        >
          <Icon icon="ep:plus" class="mr-5px" /> 新增
        </el-button>
        <el-button
          type="success"
          plain
          @click="handleExport"
          :loading="exportLoading"
          v-hasPermi="['channel:follow-up:export']"
        >
          <Icon icon="ep:download" class="mr-5px" /> 导出
        </el-button>
        <ChannelColumnSetting v-model="hidden" :columns="columnOptions" />
        <el-button
          type="danger"
          plain
          :disabled="selectedIds.length === 0"
          @click="handleDeleteBatch"
          v-hasPermi="['channel:follow-up:delete']"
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
      row-key="id"
      v-else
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
      <el-table-column v-if="!isHidden('author')" label="跟进人" align="left" min-width="150">
        <template #default="scope">{{ userName(scope.row.authorUserId) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('occurredTime')"
        label="实际跟进时间"
        align="center"
        prop="occurredTime"
        :formatter="dateFormatter"
        width="180"
      />
      <el-table-column
        v-if="!isHidden('method')"
        label="跟进方式"
        align="center"
        prop="method"
        width="110"
      >
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_FOLLOW_UP_METHOD" :value="scope.row.method" />
        </template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('contact')"
        label="联系人"
        align="left"
        prop="contactId"
        width="120"
      />
      <el-table-column
        v-if="!isHidden('content')"
        label="沟通内容"
        align="left"
        prop="content"
        min-width="200"
      />
      <el-table-column
        v-if="!isHidden('nextAction')"
        label="下一步动作"
        align="left"
        prop="nextAction"
        min-width="160"
      />
      <el-table-column
        v-if="!isHidden('nextFollowUpTime')"
        label="建议下次跟进时间"
        align="center"
        prop="nextFollowUpTime"
        width="180"
      >
        <template #default="scope">
          {{ scope.row.nextFollowUpTime || '-' }}
          <!-- 约好的跟进日已经过了：最该提醒的场景，一行红字比一个日期更有用 -->
          <div v-if="followLateDays(scope.row.nextFollowUpTime) > 0" class="fu-late">
            已过 {{ followLateDays(scope.row.nextFollowUpTime) }} 天
          </div>
        </template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('task')"
        label="关联待办"
        align="left"
        prop="taskId"
        width="120"
      />
      <el-table-column v-if="!isHidden('attachment')" label="附件" align="center" min-width="160">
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
            v-hasPermi="['channel:follow-up:update']"
            >编辑</el-button
          >
          <el-button
            link
            type="danger"
            @click="handleDelete(scope.row.id)"
            v-hasPermi="['channel:follow-up:delete']"
            >删除</el-button
          >
        </template>
      </el-table-column>
      <template #empty>
        <el-empty :image-size="80" description="暂无跟进记录" />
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

  <FollowUpForm ref="formRef" @success="getList" />
</template>

<script setup lang="ts">
import { DICT_TYPE } from '@/utils/dict'
import { dateFormatter } from '../components/useChannelFormat'
import download from '@/utils/download'
import { FollowUpApi, FollowUp } from '@/api/channel/followup'
import FollowUpForm from './FollowUpForm.vue'
import ChannelAttachment from '../components/ChannelAttachment.vue'
import { useChannelNames } from '../components/useChannelNames'
import { useChannelTableHeight } from '../components/useChannelTableHeight'
import { useChannelColumns } from '../components/useChannelColumns'
import ChannelColumnSetting from '../components/ChannelColumnSetting.vue'

/** 商机跟进记录 列表 */
defineOptions({ name: 'ChannelFollowUp' })

const message = useMessage()

/** 建议下次跟进时间离今天几天；没填或还在未来返回 0，只看逾期 */
const followLateDays = (value?: string | null): number => {
  if (!value) return 0
  const at = new Date(String(value).slice(0, 10) + 'T00:00:00')
  if (Number.isNaN(at.getTime())) return 0
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return Math.max(0, Math.floor((today.getTime() - at.getTime()) / 86_400_000))
} // 消息弹窗
const { opportunityName, userName, loadOpportunities, loadUsers } = useChannelNames() // 外键名称解析
const { tableMaxHeight } = useChannelTableHeight() // 表格高度自适应
const { hidden, isHidden } = useChannelColumns() // 列显隐
const columnOptions = [
  { key: 'id', label: '编号' },
  { key: 'opportunity', label: '所属商机' },
  { key: 'author', label: '跟进人' },
  { key: 'occurredTime', label: '实际跟进时间' },
  { key: 'method', label: '跟进方式' },
  { key: 'contact', label: '联系人' },
  { key: 'content', label: '沟通内容' },
  { key: 'nextAction', label: '下一步动作' },
  { key: 'nextFollowUpTime', label: '建议下次跟进时间' },
  { key: 'task', label: '关联待办' },
  { key: 'attachment', label: '附件' },
  { key: 'createTime', label: '创建时间' }
]

const loading = ref(true) // 列表的加载中
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<FollowUp[]>([]) // 列表的数据
const total = ref(0) // 列表的总页数
const selectedIds = ref<number[]>([]) // 选中的编号
const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  opportunityId: undefined,
  createTime: []
})
const queryFormRef = ref() // 搜索的表单
const exportLoading = ref(false) // 导出的加载中
const formRef = ref()

/** 查询列表 */
const getList = async () => {
  loading.value = true
  try {
    const data = await FollowUpApi.getFollowUpPage(queryParams)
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
    await message.dangerConfirm('删除后这条跟进记录不可恢复。', {
      title: '删除这条跟进记录？',
      action: '删除'
    })
    await FollowUpApi.deleteFollowUp(id)
    message.success('删除成功')
    await getList()
  } catch {}
}

/** 批量选择 */
const handleSelectionChange = (rows: FollowUp[]) => {
  selectedIds.value = rows.map((row) => row.id!).filter(Boolean)
}

/** 批量删除按钮操作 */
const handleDeleteBatch = async () => {
  if (!selectedIds.value.length) return
  try {
    await message.dangerConfirm(`删除后这 ${selectedIds.value.length} 条跟进记录不可恢复。`, {
      title: `删除选中的 ${selectedIds.value.length} 条跟进记录？`,
      action: '删除'
    })
  } catch {
    return
  }
  try {
    await Promise.all(selectedIds.value.map((id) => FollowUpApi.deleteFollowUp(id)))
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
    const data = await FollowUpApi.exportFollowUp(queryParams)
    download.excel(data, '商机跟进记录.xls')
  } catch {
    message.error('导出失败，请稍后重试')
  } finally {
    exportLoading.value = false
  }
}

/** 初始化 **/
onMounted(() => {
  loadOpportunities()
  loadUsers()
  getList()
})
</script>

<style lang="scss" scoped>
.fu-late {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-color-danger);
  font-variant-numeric: tabular-nums;
}
</style>
