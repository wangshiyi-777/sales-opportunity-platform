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
      <el-form-item label="规则编码" prop="code">
        <el-input
          v-model="queryParams.code"
          placeholder="请输入规则编码"
          clearable
          @keyup.enter="handleQuery"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="规则名称" prop="name">
        <el-input
          v-model="queryParams.name"
          placeholder="请输入规则名称"
          clearable
          @keyup.enter="handleQuery"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="类型" prop="kind">
        <el-select v-model="queryParams.kind" placeholder="请选择类型" clearable class="!w-240px">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_REMINDER_RULE_KIND)"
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
          :default-time="[new Date('1 00:00:00'), new Date('1 23:59:59')]"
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
          v-hasPermi="['channel:reminder-rule:create']"
        >
          <Icon icon="ep:plus" class="mr-5px" /> 新增
        </el-button>
        <el-button
          type="success"
          plain
          @click="handleExport"
          :loading="exportLoading"
          v-hasPermi="['channel:reminder-rule:export']"
        >
          <Icon icon="ep:download" class="mr-5px" /> 导出
        </el-button>
        <ChannelColumnSetting v-model="hidden" :columns="columnOptions" />
        <el-button
          type="danger"
          plain
          :disabled="selectedIds.length === 0"
          @click="handleDeleteBatch"
          v-hasPermi="['channel:reminder-rule:delete']"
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
        v-if="!isHidden('code')"
        label="规则编码"
        align="center"
        prop="code"
        min-width="180"
      />
      <el-table-column
        v-if="!isHidden('name')"
        label="规则名称"
        align="left"
        prop="name"
        min-width="160"
      />
      <el-table-column
        v-if="!isHidden('kind')"
        label="类型"
        align="center"
        prop="kind"
        min-width="140"
      >
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_REMINDER_RULE_KIND" :value="scope.row.kind" />
        </template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('enabled')"
        label="是否启用"
        align="center"
        prop="enabled"
        width="110"
      >
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_BOOLEAN" :value="scope.row.enabled" />
        </template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('thresholdDays')"
        label="阈值天数"
        align="center"
        prop="thresholdDays"
        width="120"
      />
      <el-table-column
        v-if="!isHidden('repeatIntervalDays')"
        label="持续风险再次提醒间隔天数"
        align="center"
        prop="repeatIntervalDays"
        min-width="160"
      />
      <el-table-column
        v-if="!isHidden('notifyChannels')"
        label="通知渠道"
        align="center"
        prop="notifyChannels"
        min-width="160"
      >
        <template #default="scope">
          <el-tag
            v-for="channel in parseNotifyChannels(scope.row.notifyChannels)"
            :key="channel"
            class="mr-5px"
            size="small"
          >
            {{ notifyChannelLabel(channel) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('parameters')"
        label="附加规则参数"
        align="left"
        prop="parameters"
        min-width="160"
      >
        <template #default="scope">
          <div v-if="parseParameters(scope.row.parameters).length">
            <div v-for="item in parseParameters(scope.row.parameters)" :key="item.key">
              {{ item.key }}：{{ item.value }}
            </div>
          </div>
          <span v-else class="text-gray-400">-</span>
        </template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('remark')"
        label="规则说明"
        align="left"
        prop="remark"
        min-width="200"
      />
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
            v-hasPermi="['channel:reminder-rule:update']"
          >
            编辑
          </el-button>
          <el-button
            link
            type="danger"
            @click="handleDelete(scope.row.id)"
            v-hasPermi="['channel:reminder-rule:delete']"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty :image-size="80" description="暂无提醒规则" />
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

  <!-- 表单弹窗：添加/修改 -->
  <ReminderRuleForm ref="formRef" @success="getList" />
</template>

<script setup lang="ts">
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { dateFormatter } from '@/utils/formatTime'
import download from '@/utils/download'
import { ReminderRuleApi, ReminderRule } from '@/api/channel/reminderrule'
import ReminderRuleForm from './ReminderRuleForm.vue'
import { useChannelTableHeight } from '../components/useChannelTableHeight'
import { useChannelColumns } from '../components/useChannelColumns'
import ChannelColumnSetting from '../components/ChannelColumnSetting.vue'

/** 租户业务提醒规则 列表 */
defineOptions({ name: 'ChannelReminderRule' })

const message = useMessage() // 消息弹窗
const { t } = useI18n() // 国际化
const { tableMaxHeight } = useChannelTableHeight() // 表格高度自适应
const { hidden, isHidden } = useChannelColumns() // 列显隐
const isExpand = ref(false) // 搜索区展开/收起
const columnOptions = [
  { key: 'id', label: '编号' },
  { key: 'code', label: '规则编码' },
  { key: 'name', label: '规则名称' },
  { key: 'kind', label: '类型' },
  { key: 'enabled', label: '是否启用' },
  { key: 'thresholdDays', label: '阈值天数' },
  { key: 'repeatIntervalDays', label: '持续风险再次提醒间隔天数' },
  { key: 'notifyChannels', label: '通知渠道' },
  { key: 'parameters', label: '附加规则参数' },
  { key: 'remark', label: '规则说明' },
  { key: 'createTime', label: '创建时间' }
]

const notifyChannelLabels: Record<string, string> = {
  internal_task: '站内待办',
  email: '邮件',
  sms: '短信',
  webhook: '回调'
}
const notifyChannelLabel = (channel: string) => notifyChannelLabels[channel] ?? channel

/** 解析通知渠道 JSON 数组 */
const parseNotifyChannels = (value?: string | null): string[] => {
  if (!value) return []
  try {
    const parsed = JSON.parse(value)
    if (Array.isArray(parsed)) return parsed.map(String)
  } catch {
    return value
      .split(',')
      .map((item) => item.trim())
      .filter(Boolean)
  }
  return []
}

/** 解析附加参数 JSON 对象 */
const parseParameters = (value?: string | null): Array<{ key: string; value: string }> => {
  if (!value) return []
  try {
    const parsed = JSON.parse(value)
    if (parsed && typeof parsed === 'object' && !Array.isArray(parsed)) {
      return Object.entries(parsed).map(([key, val]) => ({
        key,
        value: typeof val === 'string' ? val : JSON.stringify(val)
      }))
    }
  } catch {
    return []
  }
  return []
}

const loading = ref(true) // 列表的加载中
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<ReminderRule[]>([]) // 列表的数据
const total = ref(0) // 列表的总页数
const selectedIds = ref<number[]>([]) // 选中的编号
const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  code: undefined,
  name: undefined,
  kind: undefined,
  createTime: []
})
const queryFormRef = ref() // 搜索的表单
const exportLoading = ref(false) // 导出的加载中

/** 查询列表 */
const getList = async () => {
  loading.value = true
  try {
    const data = await ReminderRuleApi.getReminderRulePage(queryParams)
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

/** 添加/修改操作 */
const formRef = ref()
const openForm = (type: string, id?: number) => {
  formRef.value.open(type, id)
}

/** 删除按钮操作 */
const handleDelete = async (id: number) => {
  try {
    // 删除的二次确认
    await message.dangerConfirm('删除后这条提醒规则不可恢复。', {
      title: '删除这条提醒规则？',
      action: '删除'
    })
    // 发起删除
    await ReminderRuleApi.deleteReminderRule(id)
    message.success(t('common.delSuccess'))
    // 刷新列表
    await getList()
  } catch {}
}

/** 批量选择 */
const handleSelectionChange = (rows: ReminderRule[]) => {
  selectedIds.value = rows.map((row) => row.id!).filter(Boolean)
}

/** 批量删除按钮操作 */
const handleDeleteBatch = async () => {
  if (!selectedIds.value.length) return
  try {
    await message.dangerConfirm(`删除后这 ${selectedIds.value.length} 条提醒规则不可恢复。`, {
      title: `删除选中的 ${selectedIds.value.length} 条提醒规则？`,
      action: '删除'
    })
  } catch {
    return
  }
  try {
    await Promise.all(selectedIds.value.map((id) => ReminderRuleApi.deleteReminderRule(id)))
    message.success(t('common.delSuccess'))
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
    const data = await ReminderRuleApi.exportReminderRule(queryParams)
    download.excel(data, '租户业务提醒规则.xls')
  } catch {
    message.error('导出失败，请稍后重试')
  } finally {
    exportLoading.value = false
  }
}

/** 初始化 **/
onMounted(() => {
  getList()
})
</script>
