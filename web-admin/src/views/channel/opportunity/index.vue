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
      <el-form-item label="商机编码" prop="code">
        <el-input
          v-model="queryParams.code"
          placeholder="请输入商机编码"
          clearable
          @keyup.enter="handleQuery"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="商机名称" prop="name">
        <el-input
          v-model="queryParams.name"
          placeholder="请输入商机名称"
          clearable
          @keyup.enter="handleQuery"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="商机负责人" prop="ownerUserId">
        <UserSelect v-model="queryParams.ownerUserId" placeholder="请选择负责人" class="!w-240px" />
      </el-form-item>
      <el-form-item label="阶段" prop="stage" v-show="isExpand">
        <el-select v-model="queryParams.stage" placeholder="请选择阶段" clearable class="!w-240px">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_OPPORTUNITY_STAGE)"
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
      <el-form-item label="关注" prop="focus">
        <el-radio-group v-model="queryParams.focus">
          <el-radio-button value="">全部</el-radio-button>
          <el-radio-button v-if="hasDebtPermi" value="owed">有欠款</el-radio-button>
          <el-radio-button v-if="hasDebtPermi" value="stuck">卡住 30 天以上</el-radio-button>
          <el-radio-button v-if="hasDebtPermi" value="risk">高风险</el-radio-button>
          <el-radio-button value="clue">有待确认线索</el-radio-button>
        </el-radio-group>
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
          v-hasPermi="['channel:opportunity:create']"
        >
          <Icon icon="ep:plus" class="mr-5px" /> 新增
        </el-button>
        <el-button
          type="warning"
          plain
          @click="importRef.open()"
          v-hasPermi="['channel:opportunity:import']"
        >
          <Icon icon="ep:upload" class="mr-5px" /> 导入 Excel
        </el-button>
        <el-button type="warning" @click="aiImport" v-hasPermi="['channel:opportunity:import']">
          <Icon icon="ep:magic-stick" class="mr-5px" /> AI 导入
        </el-button>
        <input
          ref="fileInputRef"
          type="file"
          accept=".xlsx,.xls"
          style="display: none"
          @change="onFilePicked"
        />
        <el-button plain @click="batchRef.open()" v-hasPermi="['channel:opportunity:import']">
          <Icon icon="ep:clock" class="mr-5px" /> 导入记录
        </el-button>
        <el-button
          type="success"
          plain
          @click="handleExport"
          :loading="exportLoading"
          v-hasPermi="['channel:opportunity:export']"
        >
          <Icon icon="ep:download" class="mr-5px" /> 导出
        </el-button>
        <ChannelColumnSetting v-model="hidden" :columns="columnOptions" />
        <el-button
          type="danger"
          plain
          :disabled="selectedIds.length === 0"
          @click="handleDeleteBatch"
          v-hasPermi="['channel:opportunity:delete']"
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
      class="cursor-pointer"
      @selection-change="handleSelectionChange"
      @row-click="handleRowClick"
    >
      <el-table-column type="selection" width="50" />
      <el-table-column v-if="!isHidden('id')" label="编号" align="center" prop="id" width="80" />
      <el-table-column
        v-if="!isHidden('code')"
        label="商机编码"
        align="center"
        prop="code"
        width="150"
      />
      <el-table-column
        v-if="!isHidden('name')"
        label="商机名称"
        align="left"
        prop="name"
        min-width="160"
      />
      <el-table-column v-if="!isHidden('owner')" label="商机负责人" align="left" min-width="150">
        <template #default="scope">{{ userName(scope.row.ownerUserId) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('stage')"
        label="阶段"
        align="center"
        prop="stage"
        width="110"
      >
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_OPPORTUNITY_STAGE" :value="scope.row.stage" />
        </template>
      </el-table-column>
      <el-table-column v-if="!isHidden('chain')" label="业务链路" align="center" width="170">
        <template #default="scope">
          <ChainStatusCell :status="chainMap[scope.row.id]" />
        </template>
      </el-table-column>
      <el-table-column
        v-if="hasDebtPermi && !isHidden('owed')"
        label="欠款"
        align="right"
        width="130"
      >
        <template #default="scope">
          <el-button
            v-if="owedOf(scope.row.id) > 0"
            link
            type="danger"
            @click.stop="openDebt(scope.row)"
            >{{ formatWan(owedOf(scope.row.id)) }}</el-button
          >
          <span v-else class="opp-muted">—</span>
        </template>
      </el-table-column>
      <el-table-column
        v-if="hasDebtPermi && !isHidden('stuck')"
        label="卡了几天"
        align="center"
        width="130"
      >
        <template #default="scope">
          <span
            v-if="insightOf(scope.row.id)?.stuckDays"
            :class="stuckTone(insightOf(scope.row.id)?.stuckDays)"
          >
            {{ insightOf(scope.row.id)?.stuckDays }} 天
            <em class="opp-stuck-type">{{ stuckLabel(insightOf(scope.row.id)?.stuckType) }}</em>
          </span>
          <span v-else-if="insightOf(scope.row.id)?.devNeedRepo" class="opp-stuck-type">
            未挂仓库
          </span>
          <span v-else-if="insightOf(scope.row.id)?.devStaleDays" class="opp-stuck-type">
            开发停滞 {{ insightOf(scope.row.id)?.devStaleDays }} 天
          </span>
          <span v-else class="opp-muted">—</span>
        </template>
      </el-table-column>
      <el-table-column
        v-if="hasDebtPermi && !isHidden('risk')"
        label="风险"
        align="center"
        width="90"
      >
        <template #default="scope">
          <el-tooltip
            v-if="insightOf(scope.row.id)?.riskLevel"
            :content="insightOf(scope.row.id)?.riskReason || ''"
            placement="top"
          >
            <el-tag size="small" :type="riskTagType(insightOf(scope.row.id)?.riskLevel)">
              {{ riskLabel(insightOf(scope.row.id)?.riskLevel) }}
            </el-tag>
          </el-tooltip>
          <span v-else class="opp-muted">—</span>
        </template>
      </el-table-column>
      <el-table-column v-if="!isHidden('clue')" label="线索" align="center" width="90">
        <template #default="scope">
          <el-badge
            v-if="clueCountOf(scope.row.id) > 0"
            :value="clueCountOf(scope.row.id)"
            type="warning"
          >
            <el-button link type="primary" @click.stop="openClues(scope.row)">查看</el-button>
          </el-badge>
          <span v-else class="opp-muted">—</span>
        </template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('primaryChannelParty')"
        label="主渠道主体"
        align="left"
        min-width="150"
      >
        <template #default="scope">{{ partyName(scope.row.primaryChannelPartyId) }}</template>
      </el-table-column>
      <el-table-column
        v-if="!isHidden('customerBudget')"
        label="客户预算"
        align="right"
        prop="customerBudget"
        :formatter="amountFormatter"
        sortable
        min-width="120"
      />
      <el-table-column
        v-if="!isHidden('awardedAmount')"
        label="中标金额"
        align="right"
        prop="awardedAmount"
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
        v-if="!isHidden('lastFollowUpTime')"
        label="最后跟进时间"
        align="center"
        prop="lastFollowUpTime"
        :formatter="dateFormatter"
        width="180"
      />
      <el-table-column
        v-if="!isHidden('nextFollowUpTime')"
        label="下次跟进时间"
        align="center"
        prop="nextFollowUpTime"
        :formatter="dateFormatter"
        width="180"
      />
      <el-table-column
        v-if="!isHidden('nextAction')"
        label="下一步动作"
        align="left"
        prop="nextAction"
        min-width="160"
      />
      <el-table-column
        v-if="!isHidden('expectedSignDate')"
        label="预计签约日期"
        align="center"
        prop="expectedSignDate"
        :formatter="dateFormatter2"
        width="120"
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
          <el-button link type="primary" @click="openProjectDetail(scope.row.id)">详情</el-button>
          <el-button
            v-if="scope.row.stage === 'won'"
            link
            type="primary"
            @click="convertToProject(scope.row)"
            v-hasPermi="['channel:project:create']"
            >转项目</el-button
          >
          <el-button
            v-if="!['won', 'lost'].includes(scope.row.stage)"
            link
            type="primary"
            @click="openForm('update', scope.row.id)"
            v-hasPermi="['channel:opportunity:update']"
            >编辑</el-button
          >
          <el-dropdown
            trigger="click"
            v-hasPermi="[
              'channel:opportunity:change-stage',
              'channel:follow-up:create',
              'channel:opportunity:share',
              'channel:opportunity:relate',
              'channel:opportunity:delete'
            ]"
          >
            <el-button link type="primary"><Icon icon="ep:d-arrow-right" /> 更多</el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item
                  v-if="scope.row.stage !== 'won'"
                  @click="stageFormRef.open(scope.row.id)"
                  v-hasPermi="['channel:opportunity:change-stage']"
                >
                  {{ scope.row.stage === 'lost' ? '重新打开' : '变更阶段' }}
                </el-dropdown-item>
                <el-dropdown-item
                  @click="followUpFormRef.open('create', undefined, scope.row.id)"
                  v-hasPermi="['channel:follow-up:create']"
                >
                  记跟进
                </el-dropdown-item>
                <el-dropdown-item
                  @click="shareRef.open(scope.row)"
                  v-hasPermi="['channel:opportunity:share']"
                >
                  共享
                </el-dropdown-item>
                <el-dropdown-item
                  @click="partyLinkRef.open(scope.row)"
                  v-hasPermi="['channel:opportunity:relate']"
                >
                  关联参与方
                </el-dropdown-item>
                <el-dropdown-item
                  v-if="scope.row.stage === 'new'"
                  divided
                  class="text-[var(--el-color-danger)]"
                  @click="handleDelete(scope.row.id)"
                  v-hasPermi="['channel:opportunity:delete']"
                >
                  删除
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty :image-size="80" description="暂无商机数据" />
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

  <OpportunityForm ref="formRef" @success="getList" />
  <OpportunityStageForm ref="stageFormRef" @success="getList" />
  <FollowUpForm ref="followUpFormRef" @success="getList" />
  <OpportunityShareDialog ref="shareRef" @success="getList" />
  <OpportunityPartyLinkDialog ref="partyLinkRef" @success="getList" />
  <ExcelImportDialog ref="importRef" @success="getList" @records="batchRef.open()" />
  <ImportDraftDrawer ref="draftRef" @success="getList" />
  <ImportBatchDrawer ref="batchRef" @changed="getList" @draft="openDraft" />

  <!-- 商机转项目：先选里程碑模板，再生成交付里程碑 -->
  <el-dialog v-model="convertVisible" title="转为交付项目" width="420px" append-to-body>
    <div class="mb-12px text-13px text-[var(--el-text-color-secondary)]">
      按里程碑模板生成交付里程碑
    </div>
    <el-form label-position="top">
      <el-form-item label="里程碑模板">
        <el-select
          v-model="convertTemplateId"
          placeholder="请选择里程碑模板"
          clearable
          :loading="convertLoading"
          class="!w-full"
        >
          <el-option
            v-for="tpl in templateOptions"
            :key="tpl.id"
            :label="tpl.isDefault ? `${tpl.name}（默认）` : tpl.name"
            :value="tpl.id!"
          />
        </el-select>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="convertVisible = false">取消</el-button>
      <el-button type="primary" :loading="convertSubmitting" @click="confirmConvert">
        确认转换
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { CHANNEL_DATA_CHANGED } from '../components/agent/useAgentContext'
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import {
  dateFormatter,
  dateFormatter2,
  amountFormatter,
  formatWan
} from '../components/useChannelFormat'
import download from '@/utils/download'
import {
  OpportunityApi,
  Opportunity,
  OpportunityChainStatus,
  type OpportunityInsight
} from '@/api/channel/opportunity'
import { checkPermi } from '@/utils/permission'
import { useRouter } from 'vue-router'
import OpportunityForm from './OpportunityForm.vue'
import OpportunityStageForm from './OpportunityStageForm.vue'
import OpportunityShareDialog from './OpportunityShareDialog.vue'
import OpportunityPartyLinkDialog from './OpportunityPartyLinkDialog.vue'
import { openProjectDetail } from '../components/useOpenProject'
import ExcelImportDialog from './ExcelImportDialog.vue'
import ImportDraftDrawer from './ImportDraftDrawer.vue'
import { ImportDraftApi } from '@/api/channel/importdraft'
import { MilestoneTemplateApi, MilestoneTemplate } from '@/api/channel/milestonetemplate'
import ImportBatchDrawer from './ImportBatchDrawer.vue'
import FollowUpForm from '../followup/FollowUpForm.vue'
import UserSelect from '../components/UserSelect.vue'
import { useChannelNames } from '../components/useChannelNames'
import { useChannelTableHeight } from '../components/useChannelTableHeight'
import { useChannelColumns } from '../components/useChannelColumns'
import ChannelColumnSetting from '../components/ChannelColumnSetting.vue'
import ChainStatusCell from '../components/ChainStatusCell.vue'

/** 渠道商机 列表 */
defineOptions({ name: 'ChannelOpportunity' })

const message = useMessage() // 消息弹窗
const { userName, partyName, loadUsers, loadParties } = useChannelNames()
const { tableMaxHeight } = useChannelTableHeight() // 表格高度自适应
const { hidden, isHidden } = useChannelColumns() // 列显隐
const isExpand = ref(false) // 搜索区展开/收起
const hasDebtPermi = checkPermi(['channel:debt:query']) // 欠款/卡住/风险列需要欠款权限
const columnOptions = [
  { key: 'id', label: '编号' },
  { key: 'code', label: '商机编码' },
  { key: 'name', label: '商机名称' },
  { key: 'owner', label: '商机负责人' },
  { key: 'stage', label: '阶段' },
  { key: 'chain', label: '业务链路' },
  ...(hasDebtPermi
    ? [
        { key: 'owed', label: '欠款' },
        { key: 'stuck', label: '卡了几天' },
        { key: 'risk', label: '风险' }
      ]
    : []),
  { key: 'clue', label: '线索' },
  { key: 'primaryChannelParty', label: '主渠道主体' },
  { key: 'customerBudget', label: '客户预算' },
  { key: 'awardedAmount', label: '中标金额' },
  { key: 'currency', label: '币种' },
  { key: 'lastFollowUpTime', label: '最后跟进时间' },
  { key: 'nextFollowUpTime', label: '下次跟进时间' },
  { key: 'nextAction', label: '下一步动作' },
  { key: 'expectedSignDate', label: '预计签约日期' },
  { key: 'createTime', label: '创建时间' }
]

const loading = ref(true) // 列表的加载中
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<Opportunity[]>([]) // 列表的数据
const total = ref(0) // 列表的总页数
const selectedIds = ref<number[]>([]) // 选中的编号
const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  code: undefined,
  name: undefined as string | undefined,
  ownerUserId: undefined,
  stage: undefined as string | undefined,
  createTime: [],
  focus: ''
})
const queryFormRef = ref() // 搜索的表单
const exportLoading = ref(false) // 导出的加载中
const formRef = ref()
const stageFormRef = ref()
const followUpFormRef = ref()
const shareRef = ref()
const partyLinkRef = ref()
const importRef = ref()
const draftRef = ref()
const fileInputRef = ref<HTMLInputElement>()
/** AI 导入：上传后建草稿，打开确认抽屉 */
const aiImport = () => fileInputRef.value?.click()
const onFilePicked = async (event: Event) => {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return
  const draftId = await ImportDraftApi.create(file)
  input.value = ''
  draftRef.value?.open(draftId)
}
/** 从导入记录继续确认未提交的草稿 */
const openDraft = (draftId: number) => draftRef.value?.open(draftId)
const batchRef = ref()

/** 转项目确认框：选择里程碑模板 */
const LAST_TEMPLATE_KEY = 'channel_last_milestone_template'
const convertVisible = ref(false)
const convertLoading = ref(false)
const convertSubmitting = ref(false)
const convertRow = ref<any>()
const convertTemplateId = ref<number>()
const templateOptions = ref<MilestoneTemplate[]>([])

/** 查询列表 */
const getList = async () => {
  loading.value = true
  try {
    const data = await OpportunityApi.getOpportunityPage(queryParams)
    list.value = data.list
    total.value = data.total
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

/** 业务链路状态：列表加载后批量补齐，失败不影响列表 */
const chainMap = ref<Record<number, OpportunityChainStatus>>({})
const loadChainStatus = async (rows: Opportunity[]) => {
  const ids = rows.map((row) => row.id).filter((id): id is number => !!id)
  if (!ids.length) {
    chainMap.value = {}
    return
  }
  try {
    const data = await OpportunityApi.getChainStatus(ids)
    chainMap.value = Object.fromEntries((data || []).map((item) => [item.opportunityId, item]))
  } catch {
    chainMap.value = {}
  }
}
/** 洞察（欠款/卡了几天/风险/线索）：列表加载后批量补齐，失败留空不影响列表 */
const insightMap = ref<Record<number, OpportunityInsight>>({})
const loadInsight = async (rows: Opportunity[]) => {
  const ids = rows.map((row) => row.id).filter((id): id is number => !!id)
  if (!ids.length) {
    insightMap.value = {}
    return
  }
  try {
    const data = await OpportunityApi.getInsight(ids)
    insightMap.value = Object.fromEntries((data || []).map((item) => [item.opportunityId, item]))
  } catch {
    insightMap.value = {}
  }
}
watch(list, (rows) => {
  loadChainStatus(rows)
  loadInsight(rows)
})

const insightOf = (id?: number) => (id ? insightMap.value[id] : undefined)
const owedOf = (id?: number) => Number(insightOf(id)?.owedAmount ?? 0)
const clueCountOf = (id?: number) => Number(insightOf(id)?.pendingClues ?? 0)
const stuckLabel = (type?: string | null) =>
  type === 'unsigned_contract' ? '赢单未签' : type === 'signed_not_received' ? '签了没收完' : ''
const stuckTone = (days?: number | null) => {
  const value = Number(days ?? 0)
  return value >= 60 ? 'opp-danger' : value >= 30 ? 'opp-warning' : ''
}
const riskLabel = (level?: string | null) =>
  level === 'high' ? '高' : level === 'medium' ? '中' : level === 'low' ? '低' : ''
const riskTagType = (level?: string | null) =>
  level === 'high' ? 'danger' : level === 'medium' ? 'warning' : 'info'

const router = useRouter()
/** 欠款列：跳到「回款与欠款」的电信欠款页签，并定位到该渠道 */
const openDebt = (row: Opportunity) => {
  router.push({
    name: 'ChannelMoney',
    query: {
      tab: 'debt',
      ...(row.primaryChannelPartyId ? { channel: String(row.primaryChannelPartyId) } : {})
    }
  })
}
/** 线索列：打开详情抽屉的概览页签（线索卡片就在最上面） */
const openClues = (row: Opportunity) => openProjectDetail(row.id, { tab: 'overview' })

/** 搜索按钮操作 */
const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}

/** 重置按钮操作 */
const resetQuery = () => {
  queryFormRef.value.resetFields()
  queryParams.focus = ''
  handleQuery()
}

const openForm = (type: 'create' | 'update', id?: number) => formRef.value.open(type, id)

/** 商机转项目：先弹确认框选里程碑模板（幂等，已有项目直接返回） */
const convertToProject = async (row: any) => {
  convertRow.value = row
  convertVisible.value = true
  if (!templateOptions.value.length) {
    convertLoading.value = true
    try {
      templateOptions.value = (await MilestoneTemplateApi.getList()) ?? []
    } finally {
      convertLoading.value = false
    }
  }
  // 默认选中上次用过的模板；没有就选默认模板，再没有就选第一个
  const last = Number(localStorage.getItem(LAST_TEMPLATE_KEY))
  const exists = (id?: number) => id != null && templateOptions.value.some((tpl) => tpl.id === id)
  convertTemplateId.value = exists(last)
    ? last
    : (templateOptions.value.find((tpl) => tpl.isDefault)?.id ?? templateOptions.value[0]?.id)
}

/** 确认转换：带上所选模板 */
const confirmConvert = async () => {
  if (!convertRow.value) return
  convertSubmitting.value = true
  try {
    await OpportunityApi.convertToProject(convertRow.value.id, convertTemplateId.value)
    if (convertTemplateId.value != null) {
      localStorage.setItem(LAST_TEMPLATE_KEY, String(convertTemplateId.value))
    }
    message.success('已转为交付项目')
    convertVisible.value = false
    getList()
  } finally {
    convertSubmitting.value = false
  }
}

/** 行点击打开详情 */
const handleRowClick = (row: Opportunity, column: any) => {
  if (column?.type === 'selection' || column?.label === '操作') return
  openProjectDetail(row?.id)
}

const handleDelete = async (id: number) => {
  try {
    await message.dangerConfirm(
      '删除会连带删掉这条商机下的跟进、需求、方案、报价、合同、项目、里程碑、应收计划、到账、任务等全部记录，不可恢复，操作会记入系统日志。',
      { title: '删除这条商机（含其下全部关联记录）？', action: '连带删除' }
    )
    await OpportunityApi.deleteOpportunity(id, true)
    message.success('删除成功')
    await getList()
  } catch {}
}

/** 批量选择 */
const handleSelectionChange = (rows: Opportunity[]) => {
  selectedIds.value = rows.map((row) => row.id!).filter(Boolean)
}

/** 批量删除按钮操作 */
const handleDeleteBatch = async () => {
  if (!selectedIds.value.length) return
  try {
    await message.dangerConfirm(
      '删除会连带删掉这些商机下的跟进、需求、方案、报价、合同、项目、里程碑、应收计划、到账、任务等全部记录，不可恢复，操作会记入系统日志。',
      { title: `删除选中的 ${selectedIds.value.length} 条商机（含其下全部关联记录）？`, action: '连带删除' }
    )
  } catch {
    return
  }
  try {
    await Promise.all(selectedIds.value.map((id) => OpportunityApi.deleteOpportunity(id, true)))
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
    const data = await OpportunityApi.exportOpportunity(queryParams)
    download.excel(data, '渠道商机.xls')
  } catch {
    message.error('导出失败，请稍后重试')
  } finally {
    exportLoading.value = false
  }
}

/** 从全局搜索跳过来时带名称筛选 */
const applyRouteFilter = (fetch = true) => {
  const route = useRoute()
  let changed = false
  const name = route.query.name
  if (name && String(name) !== queryParams.name) {
    queryParams.name = String(name)
    queryParams.pageNo = 1
    changed = true
  }
  // 看板「商机阶段」点进来带的阶段
  const stage = route.query.stage
  if (stage && String(stage) !== queryParams.stage) {
    queryParams.stage = String(stage)
    queryParams.pageNo = 1
    changed = true
  }
  if (changed && fetch) {
    getList()
  }
  // 侧边栏「导入 Excel」是同一个页面挂在不同路由上（台账明细 › 商机 › 导入 Excel，路径以 /import 结尾），
  // 进来就把导入抽屉打开，不用再点一次
  if (route.path.endsWith('/import') && !route.query.name) {
    nextTick(() => importRef.value?.open())
  }
}

/** 初始化 **/
onMounted(async () => {
  applyRouteFilter(false)
  await Promise.all([loadUsers(), loadParties()])
  getList()
})

// 页面开了缓存：第二次跳过来不会再走 onMounted，这里补一次
onActivated(() => applyRouteFilter())

/** 业务助手写入数据后自动刷新 */
const refreshOnChange = () => getList()
onMounted(() => window.addEventListener(CHANNEL_DATA_CHANGED, refreshOnChange))
onUnmounted(() => window.removeEventListener(CHANNEL_DATA_CHANGED, refreshOnChange))
</script>

<style lang="scss" scoped>
.opp-muted {
  color: var(--el-text-color-placeholder);
}

.opp-danger {
  color: var(--el-color-danger);
}

.opp-warning {
  color: var(--el-color-warning);
}

.opp-stuck-type {
  margin-left: 2px;
  font-style: normal;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
