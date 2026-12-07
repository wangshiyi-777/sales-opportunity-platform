<template>
  <ContentWrap>
    <!-- E-27：状态流一体筛选带（带本页条数），点一下筛到对应状态 -->
    <ContractStatusFlow :status="queryParams.status" :counts="statusCounts" @pick="pickStatus" />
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
      <el-form-item label="内部合同编码" prop="code">
        <el-input
          v-model="queryParams.code"
          placeholder="请输入内部合同编码"
          clearable
          @keyup.enter="handleQuery"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="合同名称" prop="name">
        <el-input
          v-model="queryParams.name"
          placeholder="请输入合同名称"
          clearable
          @keyup.enter="handleQuery"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item v-show="isExpand" label="类型" prop="kind">
        <el-select v-model="queryParams.kind" placeholder="请选择类型" clearable class="!w-240px">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_CONTRACT_KIND)"
            :key="dict.value"
            :label="dict.label"
            :value="dict.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item v-show="isExpand" label="合同负责人" prop="ownerUserId">
        <UserSelect v-model="queryParams.ownerUserId" placeholder="请选择负责人" class="!w-240px" />
      </el-form-item>
      <el-form-item v-show="isExpand" label="状态" prop="status">
        <el-select v-model="queryParams.status" placeholder="请选择状态" clearable class="!w-240px">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_CONTRACT_STATUS)"
            :key="dict.value"
            :label="dict.label"
            :value="dict.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item v-show="isExpand" label="创建时间" prop="createTime">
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
          v-hasPermi="['channel:contract:create']"
        >
          <Icon icon="ep:plus" class="mr-5px" /> 新增
        </el-button>
        <el-button
          type="success"
          plain
          @click="handleExport"
          :loading="exportLoading"
          v-hasPermi="['channel:contract:export']"
        >
          <Icon icon="ep:download" class="mr-5px" /> 导出
        </el-button>
        <el-button
          type="danger"
          plain
          :disabled="selectedIds.length === 0"
          @click="handleDeleteBatch"
          v-hasPermi="['channel:contract:delete']"
        >
          <Icon icon="ep:delete" class="mr-5px" /> 批量删除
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
      <el-table-column
        v-if="!isHidden('code')"
        label="内部合同编码"
        align="center"
        prop="code"
        width="150"
      />
      <el-table-column
        v-if="!isHidden('externalNo')"
        label="对方合同编号"
        align="center"
        prop="externalNo"
        width="150"
      />
      <el-table-column
        v-if="!isHidden('name')"
        label="合同名称"
        align="left"
        prop="name"
        min-width="160"
      />
      <el-table-column v-if="!isHidden('kind')" label="类型" align="center" prop="kind" width="110">
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_CONTRACT_KIND" :value="scope.row.kind" />
        </template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('quoteVersion')"
        label="对应报价版本"
        align="right"
        min-width="150"
      >
        <template #default="scope">{{ quoteVersionLabel(scope.row.quoteVersionId) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('settlementChannel')"
        label="金额归属渠道"
        align="center"
        min-width="150"
      >
        <template #default="scope">{{ partyName(scope.row.settlementChannelPartyId) }}</template>
      </el-table-column>
      <el-table-column v-if="!isHidden('owner')" label="合同负责人" align="left" min-width="150">
        <template #default="scope">{{ userName(scope.row.ownerUserId) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('status')"
        label="状态"
        align="center"
        prop="status"
        width="110"
      >
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_CONTRACT_STATUS" :value="scope.row.status" />
        </template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('amount')"
        label="合同总额"
        align="right"
        prop="amount"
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
        v-if="!isHidden('signDueDate')"
        label="预期签署截止"
        align="center"
        prop="signDueDate"
        :formatter="dateFormatter2"
        width="120"
      />
      <el-table-column
        v-if="!isHidden('signedDate')"
        label="实际签署日期"
        align="center"
        prop="signedDate"
        :formatter="dateFormatter2"
        width="120"
      />
      <el-table-column
        v-if="!isHidden('effectiveDate')"
        label="生效日期"
        align="center"
        prop="effectiveDate"
        :formatter="dateFormatter2"
        width="120"
      />
      <el-table-column v-if="!isHidden('endDate')" label="约定到期日期" align="center" width="120">
        <template #default="scope">
          {{ scope.row.endDate || '-' }}
          <!-- 已签的合同到期了还没续/没终止，是实打实的风险；终止的合同不再提醒 -->
          <el-tag
            v-if="expiredDays(scope.row) > 0"
            type="danger"
            size="small"
            class="ml-4px"
            :title="`合同 ${scope.row.endDate} 到期，已过 ${expiredDays(scope.row)} 天`"
            >已到期 {{ expiredDays(scope.row) }} 天</el-tag
          >
          <!-- 快到期也要先说：续签和收尾都要提前安排，等到过期再提醒就晚了 -->
          <el-tag
            v-else-if="dueSoonDays(scope.row) !== null"
            type="warning"
            size="small"
            class="ml-4px"
            :title="`合同 ${scope.row.endDate} 到期，还有 ${dueSoonDays(scope.row)} 天`"
            >{{ dueSoonDays(scope.row) === 0 ? '今天到期' : `${dueSoonDays(scope.row)} 天后到期` }}</el-tag
          >
        </template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('remark')"
        label="合同备注"
        align="left"
        prop="remark"
        min-width="200"
      />
      <el-table-column
        v-if="!isHidden('attachment')"
        label="合同附件"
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
          <!-- E-27：草稿 / 待签署的本方合同，直接补签署日转已签（硬校验仍走状态机） -->
          <el-button
            v-if="canQuickSign(scope.row)"
            link
            type="warning"
            @click.stop="openQuickSign(scope.row)"
            v-hasPermi="['channel:contract:change-status']"
            >补签署日</el-button
          >
          <el-button
            link
            type="primary"
            @click="openForm('update', scope.row.id)"
            v-hasPermi="['channel:contract:update']"
            >编辑</el-button
          >
          <el-dropdown
            trigger="click"
            v-hasPermi="[
              'channel:contract:change-status',
              'channel:contract:update',
              'channel:contract:relate',
              'channel:contract:delete'
            ]"
          >
            <el-button link type="primary"><Icon icon="ep:d-arrow-right" /> 更多</el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item
                  @click="statusRef.open(scope.row)"
                  v-hasPermi="['channel:contract:change-status']"
                >
                  状态迁移
                </el-dropdown-item>
                <el-dropdown-item
                  @click="partyRef.open(scope.row)"
                  v-hasPermi="['channel:contract:update']"
                >
                  关联参与方
                </el-dropdown-item>
                <el-dropdown-item
                  @click="relationRef.open(scope.row)"
                  v-hasPermi="['channel:contract:relate']"
                >
                  关联关系
                </el-dropdown-item>
                <el-dropdown-item
                  divided
                  class="text-[var(--el-color-danger)]"
                  @click="handleDelete(scope.row.id)"
                  v-hasPermi="['channel:contract:delete']"
                >
                  删除
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty :image-size="80" description="暂无合同数据" />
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

  <ContractForm ref="formRef" @success="getList" />
  <ContractStatusDialog ref="statusRef" @success="getList" />

  <!-- E-27：行内补签署日并转已签 -->
  <el-dialog v-model="quickSignVisible" title="补签署日并转为已签" width="420px" append-to-body>
    <div class="quick-sign">
      <div class="quick-sign__name">{{ quickSignTarget?.name }}</div>
      <el-form label-position="top">
        <el-form-item label="签署日期" required>
          <el-date-picker
            v-model="quickSignDate"
            type="date"
            value-format="YYYY-MM-DD"
            :disabled-date="(d: Date) => d.getTime() > Date.now()"
            class="!w-full"
          />
        </el-form-item>
      </el-form>
      <div class="quick-sign__hint">
        转签会校验合同金额、签署附件与签约主体，缺一项会退回；缺附件的去「编辑」里上传后保存。
      </div>
    </div>
    <template #footer>
      <el-button @click="quickSignVisible = false">取消</el-button>
      <el-button type="primary" :loading="quickSignSaving" @click="submitQuickSign">确认转为已签</el-button>
    </template>
  </el-dialog>
  <ContractLinkPartyDialog ref="partyRef" @success="getList" />
  <ContractLinkRelationDialog ref="relationRef" @success="getList" />
</template>

<script setup lang="ts">
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { dateFormatter, dateFormatter2, amountFormatter } from '../components/useChannelFormat'
import download from '@/utils/download'
import { ContractApi, Contract } from '@/api/channel/contract'
import ContractForm from './ContractForm.vue'
import ContractStatusDialog from './ContractStatusDialog.vue'
import ContractStatusFlow from './ContractStatusFlow.vue'
import { ContractQuickSignApi } from './useQuickSign'
import { ElMessage } from 'element-plus'
import ContractLinkPartyDialog from './ContractLinkPartyDialog.vue'
import ContractLinkRelationDialog from './ContractLinkRelationDialog.vue'
import OpportunitySelect from '../components/OpportunitySelect.vue'
import UserSelect from '../components/UserSelect.vue'
import ChannelAttachment from '../components/ChannelAttachment.vue'
import { useChannelNames } from '../components/useChannelNames'

/**
 * 已签的合同过了约定到期日就是逾期：几天没续、没终止，等于裸奔（按年合同同样是 signed）。
 * 草稿 / 待签 / 已终止不提醒（还没生效或已经收口），没填到期日也不提醒。
 */
const expiredDays = (row: Contract): number => {
  if (!row.endDate || String(row.status ?? '') !== 'signed') return 0
  const due = new Date(`${String(row.endDate).slice(0, 10)}T00:00:00`)
  if (Number.isNaN(due.getTime())) return 0
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  const days = Math.floor((today.getTime() - due.getTime()) / 86_400_000)
  return days > 0 ? days : 0
}
/** 已签合同的到期日还剩几天：只在 60 天内（含今天）给提示，再远不打扰；已过期交给 expiredDays */
const dueSoonDays = (row: Contract): number | null => {
  if (!row.endDate || String(row.status ?? '') !== 'signed') return null
  const due = new Date(`${String(row.endDate).slice(0, 10)}T00:00:00`)
  if (Number.isNaN(due.getTime())) return null
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  const days = Math.round((due.getTime() - today.getTime()) / 86_400_000)
  return days >= 0 && days <= 60 ? days : null
}
import { useChannelTableHeight } from '../components/useChannelTableHeight'
import { useChannelColumns } from '../components/useChannelColumns'
import ChannelColumnSetting from '../components/ChannelColumnSetting.vue'

/** 上游与本方合同 列表 */
defineOptions({ name: 'ChannelContract' })

const message = useMessage() // 消息弹窗
const {
  userName,
  partyName,
  opportunityName,
  quoteVersionLabel,
  loadUsers,
  loadParties,
  loadOpportunities,
  loadQuotes
} = useChannelNames()

const loading = ref(true) // 列表的加载中
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<Contract[]>([]) // 列表的数据
const total = ref(0) // 列表的总页数
const selectedIds = ref<number[]>([]) // 选中的编号
const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  opportunityId: undefined,
  code: undefined,
  name: undefined as string | undefined,
  kind: undefined,
  ownerUserId: undefined,
  status: undefined as string | undefined,
  createTime: []
})
const queryFormRef = ref() // 搜索的表单
const exportLoading = ref(false) // 导出的加载中
const formRef = ref()
const statusRef = ref()
const partyRef = ref()
const relationRef = ref()

const { tableMaxHeight } = useChannelTableHeight()
const { hidden, isHidden } = useChannelColumns(['externalNo', 'remark', 'attachment', 'createTime'])
const columnOptions = [
  { key: 'id', label: '编号' },
  { key: 'opportunity', label: '所属商机' },
  { key: 'code', label: '内部合同编码' },
  { key: 'externalNo', label: '对方合同编号' },
  { key: 'name', label: '合同名称' },
  { key: 'kind', label: '类型' },
  { key: 'quoteVersion', label: '对应报价版本' },
  { key: 'settlementChannel', label: '金额归属渠道' },
  { key: 'owner', label: '合同负责人' },
  { key: 'status', label: '状态' },
  { key: 'amount', label: '合同总额' },
  { key: 'currency', label: '币种' },
  { key: 'signDueDate', label: '预期签署截止' },
  { key: 'signedDate', label: '实际签署日期' },
  { key: 'effectiveDate', label: '生效日期' },
  { key: 'endDate', label: '约定到期日期' },
  { key: 'remark', label: '合同备注' },
  { key: 'attachment', label: '合同附件' },
  { key: 'createTime', label: '创建时间' }
]
const isExpand = ref(false)

/** 查询列表 */
// ---------------------------------------------------------------- E-27 状态带 + 快签

const statusCounts = computed(() => {
  const counts: Record<string, number> = {}
  for (const row of list.value ?? []) {
    const key = String(row.status ?? '')
    counts[key] = (counts[key] ?? 0) + 1
  }
  return counts
})

const pickStatus = (status: string) => {
  queryParams.status = status || undefined
  queryParams.pageNo = 1
  getList()
}

/** 只有本方、且还没签（草稿 / 待签署）的合同给「补签署日」 */
const canQuickSign = (row: Contract) => row.kind === 'own' && ['draft', 'pending_sign'].includes(String(row.status ?? ''))

const quickSignVisible = ref(false)
const quickSignSaving = ref(false)
const quickSignTarget = ref<Contract>()
const quickSignDate = ref<string>()
const openQuickSign = (row: Contract) => {
  quickSignTarget.value = row
  const today = new Date()
  quickSignDate.value = `${today.getFullYear()}-${String(today.getMonth() + 1).padStart(2, '0')}-${String(today.getDate()).padStart(2, '0')}`
  quickSignVisible.value = true
}
const submitQuickSign = async () => {
  if (!quickSignTarget.value?.id || !quickSignDate.value) return
  quickSignSaving.value = true
  try {
    await ContractQuickSignApi.signNow({ id: quickSignTarget.value.id, signedDate: quickSignDate.value })
    ElMessage.success('已转为已签')
    quickSignVisible.value = false
    await getList()
  } catch {
    // 缺附件 / 缺主体时请求层会弹后端原因，这里不再覆盖
  } finally {
    quickSignSaving.value = false
  }
}

const getList = async () => {
  loading.value = true
  try {
    const data = await ContractApi.getContractPage(queryParams)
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
    await message.dangerConfirm('删除后这条合同不可恢复。', {
      title: '删除这条合同？',
      action: '删除'
    })
    await ContractApi.deleteContract(id)
    message.success('删除成功')
    await getList()
  } catch {}
}

/** 批量选择 */
const handleSelectionChange = (rows: Contract[]) => {
  selectedIds.value = rows.map((row) => row.id!).filter(Boolean)
}

/** 批量删除按钮操作 */
const handleDeleteBatch = async () => {
  if (!selectedIds.value.length) return
  try {
    await message.dangerConfirm(`删除后这 ${selectedIds.value.length} 条合同不可恢复。`, {
      title: `删除选中的 ${selectedIds.value.length} 条合同？`,
      action: '删除'
    })
  } catch {
    return
  }
  try {
    await Promise.all(selectedIds.value.map((id) => ContractApi.deleteContract(id)))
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
    const data = await ContractApi.exportContract(queryParams)
    download.excel(data, '上游与本方合同.xls')
  } catch {
    message.error('导出失败，请稍后重试')
  } finally {
    exportLoading.value = false
  }
}


/** 从全局搜索跳过来时带名称筛选 */
const applyRouteFilter = (fetch = true) => {
  const name = useRoute().query.name
  if (name && String(name) !== queryParams.name) {
    queryParams.name = String(name)
    queryParams.pageNo = 1
    if (fetch) {
      getList()
    }
  }
}

/** 初始化 **/
onMounted(async () => {
  applyRouteFilter(false)
  await Promise.all([loadUsers(), loadParties(), loadOpportunities(), loadQuotes()])
  getList()
})

// 页面开了缓存：第二次跳过来不会再走 onMounted，这里补一次
onActivated(() => applyRouteFilter())
</script>
