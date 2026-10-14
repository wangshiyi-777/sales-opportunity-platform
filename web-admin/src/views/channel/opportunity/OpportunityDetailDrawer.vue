<template>
  <el-drawer
    v-model="drawerVisible"
    :title="opportunity ? `商机详情 · ${opportunity.name}` : '商机详情'"
    size="70%"
    @open="handleOpen"
  >
    <el-tabs v-model="activeTab" v-loading="loading">
      <el-tab-pane label="概览" name="overview">
        <div class="opp-summary">
          <div class="opp-card">
            <div class="opp-card__label">渠道/客户合同额</div>
            <div class="opp-card__value">{{ formatAmount(amounts?.upstreamContractAmount) }}</div>
          </div>
          <div class="opp-card">
            <div class="opp-card__label">本方合同额</div>
            <div class="opp-card__value">{{ formatAmount(amounts?.ownContractAmount) }}</div>
            <div v-if="amounts?.pendingOwnContractCount" class="opp-card__hint">
              另有 {{ amounts.pendingOwnContractCount }} 份待签
            </div>
          </div>
          <div class="opp-card">
            <div class="opp-card__label">应收合计</div>
            <div class="opp-card__value">{{ formatAmount(amounts?.receivableAmount) }}</div>
            <div v-if="Number(amounts?.unplannedAmount) > 0" class="opp-card__hint">
              未排计划 {{ formatAmount(amounts?.unplannedAmount, '') }}
            </div>
          </div>
          <div class="opp-card">
            <div class="opp-card__label">已收合计</div>
            <div class="opp-card__value text-[var(--el-color-success)]">
              {{ formatAmount(amounts?.receivedAmount) }}
            </div>
          </div>
          <div class="opp-card">
            <div class="opp-card__label">未收</div>
            <div
              class="opp-card__value"
              :class="{ 'text-[var(--el-color-danger)]': Number(amounts?.overdueAmount) > 0 }"
            >
              {{ formatAmount(amounts?.unpaidAmount) }}
            </div>
            <div v-if="Number(amounts?.overdueAmount) > 0" class="opp-card__hint is-danger">
              其中逾期 {{ formatAmount(amounts?.overdueAmount, '') }}
            </div>
          </div>
        </div>
        <div v-if="amounts?.confirmedQuoteVersionNo" class="opp-quote">
          <span class="opp-quote__title">确认报价 v{{ amounts.confirmedQuoteVersionNo }}</span>
          <span>我方成本 {{ formatAmount(amounts.quoteOurCostAmount, '') }}</span>
          <span>结算价 {{ formatAmount(amounts.quoteChannelSettlementAmount, '') }}</span>
          <span>对外价 {{ formatAmount(amounts.quoteChannelExternalAmount, '') }}</span>
        </div>
        <el-descriptions :column="2" border>
          <el-descriptions-item label="商机编码">{{ opportunity?.code }}</el-descriptions-item>
          <el-descriptions-item label="商机名称">{{ opportunity?.name }}</el-descriptions-item>
          <el-descriptions-item label="负责人">
            {{ userName(opportunity?.ownerUserId) }}
          </el-descriptions-item>
          <el-descriptions-item label="阶段">
            <dict-tag
              :type="DICT_TYPE.CHANNEL_OPPORTUNITY_STAGE"
              :value="opportunity?.stage ?? ''"
            />
          </el-descriptions-item>
          <el-descriptions-item label="主渠道主体">
            {{ partyName(opportunity?.primaryChannelPartyId) }}
          </el-descriptions-item>
          <el-descriptions-item label="来源">{{ opportunity?.source }}</el-descriptions-item>
          <el-descriptions-item label="客户预算">
            {{ formatAmount(opportunity?.customerBudget) }}
          </el-descriptions-item>
          <el-descriptions-item label="中标金额">
            {{ formatAmount(opportunity?.awardedAmount) }}
          </el-descriptions-item>
          <el-descriptions-item label="最后跟进时间">
            {{ formatDateTime(opportunity?.lastFollowUpTime) }}
          </el-descriptions-item>
          <el-descriptions-item label="下次跟进时间">
            {{ formatDateTime(opportunity?.nextFollowUpTime) }}
          </el-descriptions-item>
          <el-descriptions-item label="下一步动作">{{
            opportunity?.nextAction
          }}</el-descriptions-item>
          <el-descriptions-item label="预计签约日期">
            {{ opportunity?.expectedSignDate }}
          </el-descriptions-item>
          <el-descriptions-item label="关闭时间">
            {{ formatDateTime(opportunity?.closedTime) }}
          </el-descriptions-item>
          <el-descriptions-item label="关闭说明">{{
            opportunity?.closeReason
          }}</el-descriptions-item>
          <el-descriptions-item label="备注" :span="2">{{
            opportunity?.remark
          }}</el-descriptions-item>
        </el-descriptions>

        <el-divider content-position="left">参与方</el-divider>
        <el-table :data="parties" :stripe="true" size="small">
          <el-table-column label="主体" align="center" min-width="160">
            <template #default="scope">{{ partyName(scope.row.partyId) }}</template>
          </el-table-column>
          <el-table-column label="角色" align="center" prop="role">
            <template #default="scope">
              <dict-tag :type="DICT_TYPE.CHANNEL_OPPORTUNITY_PARTY_ROLE" :value="scope.row.role" />
            </template>
          </el-table-column>
          <el-table-column label="合作说明" align="center" prop="remark" min-width="180" />
        </el-table>

        <el-divider content-position="left">协作成员</el-divider>
        <el-table :data="members" :stripe="true" size="small">
          <el-table-column label="成员" align="center" min-width="120">
            <template #default="scope">{{ userName(scope.row.userId) }}</template>
          </el-table-column>
          <el-table-column label="访问级别" align="center" prop="accessLevel">
            <template #default="scope">
              <dict-tag
                :type="DICT_TYPE.CHANNEL_OPPORTUNITY_MEMBER_ACCESS_LEVEL"
                :value="scope.row.accessLevel"
              />
            </template>
          </el-table-column>
          <el-table-column
            label="授权时间"
            align="center"
            prop="grantedTime"
            :formatter="dateTimeFormatter"
            min-width="160"
          />
        </el-table>
      </el-tab-pane>

      <el-tab-pane :label="`跟进(${followups.length})`" name="followup">
        <el-table :data="followups" :stripe="true" size="small">
          <el-table-column
            label="跟进时间"
            align="center"
            prop="occurredTime"
            :formatter="dateTimeFormatter"
            min-width="160"
          />
          <el-table-column label="方式" align="center" prop="method">
            <template #default="scope">
              <dict-tag :type="DICT_TYPE.CHANNEL_FOLLOW_UP_METHOD" :value="scope.row.method" />
            </template>
          </el-table-column>
          <el-table-column label="跟进人" align="center" min-width="100">
            <template #default="scope">{{ userName(scope.row.authorUserId) }}</template>
          </el-table-column>
          <el-table-column label="沟通内容" align="center" prop="content" min-width="220" />
          <el-table-column label="下一步动作" align="center" prop="nextAction" min-width="160" />
        </el-table>
      </el-tab-pane>

      <el-tab-pane :label="`需求(${requirements.length})`" name="requirement">
        <el-table :data="requirements" :stripe="true" size="small">
          <el-table-column label="类型" align="center" prop="kind">
            <template #default="scope">
              <dict-tag :type="DICT_TYPE.CHANNEL_REQUIREMENT_KIND" :value="scope.row.kind" />
            </template>
          </el-table-column>
          <el-table-column label="标题" align="center" prop="title" min-width="200" />
          <el-table-column label="状态" align="center" prop="status">
            <template #default="scope">
              <dict-tag :type="DICT_TYPE.CHANNEL_REQUIREMENT_STATUS" :value="scope.row.status" />
            </template>
          </el-table-column>
          <el-table-column label="负责人" align="center" min-width="100">
            <template #default="scope">{{ userName(scope.row.ownerUserId) }}</template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane :label="`方案(${solutions.length})`" name="solution">
        <el-table :data="solutions" :stripe="true" size="small">
          <el-table-column label="版本" align="center" prop="versionNo" width="80" />
          <el-table-column label="标题" align="center" prop="title" min-width="200" />
          <el-table-column label="状态" align="center" prop="status">
            <template #default="scope">
              <dict-tag
                :type="DICT_TYPE.CHANNEL_SOLUTION_VERSION_STATUS"
                :value="scope.row.status"
              />
            </template>
          </el-table-column>
          <el-table-column
            label="发送时间"
            align="center"
            prop="sentTime"
            :formatter="dateTimeFormatter"
            min-width="160"
          />
          <el-table-column
            label="确认时间"
            align="center"
            prop="confirmedTime"
            :formatter="dateTimeFormatter"
            min-width="160"
          />
        </el-table>
      </el-tab-pane>

      <el-tab-pane :label="`报价(${quotes.length})`" name="quote">
        <el-table :data="quotes" :stripe="true" size="small">
          <el-table-column label="版本" align="center" prop="versionNo" width="80" />
          <el-table-column label="结算报价" align="center" prop="channelSettlementAmount">
            <template #default="scope">{{
              formatAmount(scope.row.channelSettlementAmount)
            }}</template>
          </el-table-column>
          <el-table-column label="对外报价" align="center" prop="channelExternalAmount">
            <template #default="scope">{{
              formatAmount(scope.row.channelExternalAmount)
            }}</template>
          </el-table-column>
          <el-table-column label="状态" align="center" prop="status">
            <template #default="scope">
              <dict-tag :type="DICT_TYPE.CHANNEL_QUOTE_VERSION_STATUS" :value="scope.row.status" />
            </template>
          </el-table-column>
          <el-table-column
            label="发送时间"
            align="center"
            prop="sentTime"
            :formatter="dateTimeFormatter"
            min-width="160"
          />
        </el-table>
      </el-tab-pane>

      <el-tab-pane :label="`合同(${contracts.length})`" name="contract">
        <el-table :data="contracts" :stripe="true" size="small">
          <el-table-column label="编码" align="center" prop="code" min-width="140" />
          <el-table-column label="名称" align="center" prop="name" min-width="180" />
          <el-table-column label="类型" align="center" prop="kind">
            <template #default="scope">
              <dict-tag :type="DICT_TYPE.CHANNEL_CONTRACT_KIND" :value="scope.row.kind" />
            </template>
          </el-table-column>
          <el-table-column label="状态" align="center" prop="status">
            <template #default="scope">
              <dict-tag :type="DICT_TYPE.CHANNEL_CONTRACT_STATUS" :value="scope.row.status" />
            </template>
          </el-table-column>
          <el-table-column label="金额" align="center" prop="amount">
            <template #default="scope">{{ formatAmount(scope.row.amount) }}</template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane :label="`变更(${changes.length})`" name="change">
        <el-table :data="changes" :stripe="true" size="small">
          <el-table-column label="编码" align="center" prop="code" min-width="140" />
          <el-table-column label="标题" align="center" prop="title" min-width="180" />
          <el-table-column label="状态" align="center" prop="status">
            <template #default="scope">
              <dict-tag :type="DICT_TYPE.CHANNEL_CHANGE_STATUS" :value="scope.row.status" />
            </template>
          </el-table-column>
          <el-table-column label="工期增减" align="center" prop="scheduleDeltaDays" />
          <el-table-column
            label="提出时间"
            align="center"
            prop="requestedTime"
            :formatter="dateTimeFormatter"
            min-width="160"
          />
        </el-table>
      </el-tab-pane>

      <el-tab-pane :label="`验收(${acceptances.length})`" name="acceptance">
        <el-table :data="acceptances" :stripe="true" size="small">
          <el-table-column label="名称" align="center" prop="name" min-width="180" />
          <el-table-column label="类型" align="center" prop="kind">
            <template #default="scope">
              <dict-tag :type="DICT_TYPE.CHANNEL_ACCEPTANCE_KIND" :value="scope.row.kind" />
            </template>
          </el-table-column>
          <el-table-column label="状态" align="center" prop="status">
            <template #default="scope">
              <dict-tag :type="DICT_TYPE.CHANNEL_ACCEPTANCE_STATUS" :value="scope.row.status" />
            </template>
          </el-table-column>
          <el-table-column
            label="实际验收时间"
            align="center"
            prop="completedTime"
            :formatter="dateTimeFormatter"
            min-width="160"
          />
        </el-table>
      </el-tab-pane>

      <el-tab-pane :label="`应收计划(${receivablePlans.length})`" name="receivable">
        <el-table :data="receivablePlans" :stripe="true" size="small">
          <el-table-column label="期次" align="center" prop="installmentNo" width="80" />
          <el-table-column label="名称" align="center" prop="name" min-width="180" />
          <el-table-column label="合同" align="center" min-width="160">
            <template #default="scope">{{ contractName(scope.row.contractId) }}</template>
          </el-table-column>
          <el-table-column label="金额" align="center" prop="amount">
            <template #default="scope">{{ formatAmount(scope.row.amount) }}</template>
          </el-table-column>
          <el-table-column label="状态" align="center" prop="status">
            <template #default="scope">
              <dict-tag
                :type="DICT_TYPE.CHANNEL_RECEIVABLE_PLAN_STATUS"
                :value="scope.row.status"
              />
            </template>
          </el-table-column>
          <el-table-column
            label="到期日"
            align="center"
            prop="dueDate"
            :formatter="dateFormatter2"
            min-width="120"
          />
        </el-table>
      </el-tab-pane>

      <el-tab-pane :label="`到账/核销(${receipts.length})`" name="receipt">
        <el-table :data="receipts" :stripe="true" size="small">
          <el-table-column label="编码" align="center" prop="code" min-width="140" />
          <el-table-column label="付款主体" align="center" min-width="140">
            <template #default="scope">{{ partyName(scope.row.payerPartyId) }}</template>
          </el-table-column>
          <el-table-column label="金额" align="center" prop="amount">
            <template #default="scope">{{ formatAmount(scope.row.amount) }}</template>
          </el-table-column>
          <el-table-column
            label="到账时间"
            align="center"
            prop="receivedTime"
            :formatter="dateTimeFormatter"
            min-width="160"
          />
          <el-table-column label="状态" align="center" prop="status">
            <template #default="scope">
              <dict-tag :type="DICT_TYPE.CHANNEL_RECEIPT_STATUS" :value="scope.row.status" />
            </template>
          </el-table-column>
        </el-table>

        <el-divider content-position="left">核销记录</el-divider>
        <el-table :data="allocations" :stripe="true" size="small">
          <el-table-column label="到账编码" align="center" min-width="140">
            <template #default="scope">{{ receiptCode(scope.row.receiptId) }}</template>
          </el-table-column>
          <el-table-column label="应收计划" align="center" min-width="160">
            <template #default="scope">{{
              receivablePlanName(scope.row.receivablePlanId)
            }}</template>
          </el-table-column>
          <el-table-column label="核销金额" align="center" prop="amount">
            <template #default="scope">{{ formatAmount(scope.row.amount) }}</template>
          </el-table-column>
          <el-table-column label="状态" align="center" prop="status">
            <template #default="scope">
              <dict-tag
                :type="DICT_TYPE.CHANNEL_RECEIPT_ALLOCATION_STATUS"
                :value="scope.row.status"
              />
            </template>
          </el-table-column>
          <el-table-column
            label="核销时间"
            align="center"
            prop="allocatedTime"
            :formatter="dateTimeFormatter"
            min-width="160"
          />
        </el-table>
      </el-tab-pane>

      <el-tab-pane :label="`时间线(${events.length})`" name="timeline">
        <div v-if="!events.length" class="pt-40px">
          <el-empty :image-size="90" description="暂无业务事件" />
        </div>
        <div v-else class="channel-timeline">
          <template v-for="group in eventGroups" :key="group.date">
            <div class="tl-date">{{ group.label }}</div>
            <div v-for="event in group.items" :key="event.id" class="tl-row">
              <div class="tl-time">{{ timeOf(event.occurredTime) }}</div>
              <div class="tl-axis">
                <span class="tl-node" :class="`is-${actionMeta(event).color}`">
                  <Icon :icon="actionMeta(event).icon" />
                </span>
              </div>
              <div class="tl-card">
                <div class="tl-head">
                  <el-tag :type="actionMeta(event).tagType" size="small" effect="light">
                    {{ actionMeta(event).label }}
                  </el-tag>
                  <span class="tl-summary">{{ event.summary }}</span>
                </div>
                <div v-if="statePairs(event).length" class="tl-states">
                  <span v-for="pair in statePairs(event)" :key="pair.label" class="tl-state">
                    <span class="tl-state-label">{{ pair.label }}</span>
                    <span class="tl-from">{{ pair.from }}</span>
                    <Icon icon="ep:right" class="tl-arrow" />
                    <span class="tl-to">{{ pair.to }}</span>
                  </span>
                </div>
                <div class="tl-meta">
                  <Icon icon="ep:user" class="mr-3px" />{{ userName(event.actorUserId) || '系统' }}
                  <span v-if="targetLabel(event.targetType)" class="tl-target">
                    {{ targetLabel(event.targetType) }}
                  </span>
                </div>
              </div>
            </div>
          </template>
        </div>
      </el-tab-pane>

      <el-tab-pane label="AI 助手" name="assistant">
        <div class="pt-10px">
          <el-divider content-position="left">跟进建议</el-divider>
          <el-button
            type="primary"
            :loading="aiLoading"
            v-hasPermi="['channel:assistant:query']"
            @click="loadAdvice"
          >
            <Icon icon="ep:magic-stick" class="mr-5px" /> 生成跟进建议
          </el-button>
          <div v-if="advice" class="mt-12px">
            <el-alert
              :closable="false"
              type="success"
              :title="`已生成（AI 运行编号 ${advice.runId}，可追溯）`"
              class="mb-10px"
            />
            <ul class="ai-highlights">
              <li v-for="(item, index) in advice.highlights" :key="index">{{ item }}</li>
            </ul>
          </div>

          <el-divider content-position="left">沟通纪要 → 需求草稿</el-divider>
          <el-input
            v-model="minutesText"
            type="textarea"
            :rows="4"
            placeholder="粘贴会议/沟通记录，自动提取需求、待确认问题与下一步动作"
          />
          <el-button
            type="primary"
            class="mt-8px"
            :loading="minutesLoading"
            v-hasPermi="['channel:assistant:query']"
            @click="extractMinutes"
          >
            提取
          </el-button>
          <div v-if="minutes" class="mt-12px">
            <div class="ai-sub">需求 / 待确认（勾选后采纳）</div>
            <el-checkbox-group v-model="adoptKeys">
              <div v-for="(n, i) in minutes.needs" :key="'n' + i">
                <el-checkbox :label="'need-' + i">{{ n.title }}</el-checkbox>
              </div>
              <div v-for="(q, i) in minutes.questions" :key="'q' + i">
                <el-checkbox :label="'q-' + i">[待确认] {{ q.title }}</el-checkbox>
              </div>
            </el-checkbox-group>
            <template v-if="minutes.nextActions.length">
              <div class="ai-sub mt-8px">下一步动作</div>
              <ul class="ai-highlights">
                <li v-for="(a, i) in minutes.nextActions" :key="i">{{ a }}</li>
              </ul>
            </template>
            <el-button
              type="success"
              class="mt-8px"
              :loading="adoptLoading"
              v-hasPermi="['channel:requirement:create']"
              @click="adoptMinutes"
            >
              采纳选中项为需求草稿
            </el-button>
          </div>

          <el-divider content-position="left">方案助手 → 方案草稿</el-divider>
          <el-button
            type="primary"
            :loading="solutionLoading"
            v-hasPermi="['channel:assistant:query']"
            @click="genSolution"
          >
            <Icon icon="ep:magic-stick" class="mr-5px" /> 生成方案草稿
          </el-button>
          <div v-if="solution" class="mt-12px">
            <div class="ai-sub">方案标题：{{ solution.title }}</div>
            <ul class="ai-highlights">
              <li v-for="(it, i) in solution.items" :key="i">{{ it.moduleName }} · {{ it.name }}</li>
            </ul>
            <el-button
              type="success"
              class="mt-8px"
              :loading="adoptSolLoading"
              v-hasPermi="['channel:solution-version:create']"
              @click="adoptSolutionDraft"
            >
              采纳为方案草稿
            </el-button>
          </div>

          <div class="text-12px text-[var(--el-text-color-secondary)] mt-14px">
            说明：AI 只读分析；需求/方案草稿需人工确认后才落库，操作全程留痕（ai_run / ai_tool_call）。
          </div>
        </div>
      </el-tab-pane>
    </el-tabs>
  </el-drawer>
</template>

<script setup lang="ts">
import { DICT_TYPE, getDictLabel } from '@/utils/dict'
import {
  formatAmount,
  formatDateTime,
  dateTimeFormatter,
  dateFormatter2
} from '../components/useChannelFormat'
import { OpportunityApi, Opportunity, OpportunityAmountSummary } from '@/api/channel/opportunity'
import { OpportunityPartyApi, OpportunityParty } from '@/api/channel/opportunityparty'
import { OpportunityMemberApi, OpportunityMember } from '@/api/channel/opportunitymember'
import { FollowUpApi, FollowUp } from '@/api/channel/followup'
import { RequirementApi, Requirement } from '@/api/channel/requirement'
import { SolutionVersionApi, SolutionVersion } from '@/api/channel/solutionversion'
import { QuoteVersionApi, QuoteVersion } from '@/api/channel/quoteversion'
import { ContractApi, Contract } from '@/api/channel/contract'
import { ProjectApi, Project } from '@/api/channel/project'
import { ChangeApi, Change } from '@/api/channel/change'
import { AcceptanceApi, Acceptance } from '@/api/channel/acceptance'
import { ReceivablePlanApi, ReceivablePlan } from '@/api/channel/receivableplan'
import { ReceiptApi, Receipt } from '@/api/channel/receipt'
import { ReceiptAllocationApi, ReceiptAllocation } from '@/api/channel/receiptallocation'
import { EventApi, Event } from '@/api/channel/event'
import {
  AssistantApi,
  AssistantResult,
  MeetingMinutesResult,
  SolutionDraftResult
} from '@/api/channel/assistant'
import { useChannelNames } from '../components/useChannelNames'

defineOptions({ name: 'ChannelOpportunityDetailDrawer' })

const drawerVisible = ref(false)
const loading = ref(false)
const activeTab = ref('overview')
const opportunity = ref<Opportunity>()
const parties = ref<OpportunityParty[]>([])
const members = ref<OpportunityMember[]>([])
const followups = ref<FollowUp[]>([])
const requirements = ref<Requirement[]>([])
const solutions = ref<SolutionVersion[]>([])
const quotes = ref<QuoteVersion[]>([])
const contracts = ref<Contract[]>([])
const changes = ref<Change[]>([])
const acceptances = ref<Acceptance[]>([])
const receivablePlans = ref<ReceivablePlan[]>([])
const receipts = ref<Receipt[]>([])
const allocations = ref<ReceiptAllocation[]>([])
const events = ref<Event[]>([])

const {
  userName,
  partyName,
  contractName,
  receiptCode,
  receivablePlanName,
  loadUsers,
  loadParties,
  loadContracts
} = useChannelNames()

/** 拉取全部分页数据（每页 200 条，直到取完），避免超过 100 条后时间线/财务数据被截断 */
const pageAll = async (
  apiFn: (params: any) => Promise<{ list: any[]; total: number }>,
  params: any
): Promise<any[]> => {
  const rows: any[] = []
  for (let pageNo = 1; pageNo <= 50; pageNo++) {
    const res = await apiFn({ pageNo, pageSize: 200, ...params })
    rows.push(...(res.list ?? []))
    if (!res.list?.length || rows.length >= (res.total ?? 0)) break
  }
  return rows
}

/** ===== 时间线展示辅助 ===== */
type ChannelTagType = 'primary' | 'success' | 'info' | 'warning' | 'danger'
const ACTION_META: Record<
  string,
  { label: string; color: string; tagType: ChannelTagType; icon: string }
> = {
  create: { label: '创建', color: 'primary', tagType: 'primary', icon: 'ep:plus' },
  save_draft: { label: '保存草稿', color: 'info', tagType: 'info', icon: 'ep:edit-pen' },
  change_stage: { label: '阶段变更', color: 'primary', tagType: 'primary', icon: 'ep:switch' },
  change_status: { label: '状态变更', color: 'warning', tagType: 'warning', icon: 'ep:refresh' },
  sign: { label: '合同签署', color: 'success', tagType: 'success', icon: 'ep:stamp' },
  confirm: { label: '确认', color: 'success', tagType: 'success', icon: 'ep:circle-check' },
  allocate: { label: '核销', color: 'success', tagType: 'success', icon: 'ep:money' },
  reverse: { label: '冲销', color: 'danger', tagType: 'danger', icon: 'ep:refresh-left' },
  link_party: { label: '关联参与方', color: 'info', tagType: 'info', icon: 'ep:connection' },
  link_relation: { label: '关联合同', color: 'info', tagType: 'info', icon: 'ep:link' },
  share: { label: '共享', color: 'info', tagType: 'info', icon: 'ep:share' },
  void: { label: '作废', color: 'danger', tagType: 'danger', icon: 'ep:circle-close' },
  delete: { label: '删除', color: 'danger', tagType: 'danger', icon: 'ep:delete' }
}
const actionMeta = (event: Event) =>
  ACTION_META[event.action ?? ''] ?? {
    label: event.action ?? '事件',
    color: 'info',
    tagType: 'info' as ChannelTagType,
    icon: 'ep:info-filled'
  }

const TARGET_LABEL: Record<string, string> = {
  opportunity: '商机',
  contract: '合同',
  project: '项目',
  change: '变更',
  acceptance: '验收',
  receivable_plan: '应收计划',
  receipt: '到账',
  receipt_allocation: '核销',
  requirement: '需求',
  solution_version: '方案',
  quote_version: '报价',
  follow_up: '跟进',
  contract_adjustment: '合同调整',
  task: '待办',
  party: '参与方'
}
const targetLabel = (targetType?: string) => (targetType ? TARGET_LABEL[targetType] ?? targetType : '')

const STATUS_DICT: Record<string, string> = {
  contract: 'channel_contract_status',
  project: 'channel_project_status',
  receipt: 'channel_receipt_status',
  receivable_plan: 'channel_receivable_plan_status',
  change: 'channel_change_status',
  acceptance: 'channel_acceptance_status',
  requirement: 'channel_requirement_status',
  solution_version: 'channel_solution_version_status',
  quote_version: 'channel_quote_version_status',
  contract_adjustment: 'channel_contract_adjustment_status',
  task: 'channel_task_status',
  receipt_allocation: 'channel_receipt_allocation_status'
}
const STATE_LABEL: Record<string, string> = {
  stage: '阶段',
  status: '状态',
  role: '角色',
  amount: '金额',
  partyId: '主体',
  contractId: '合同',
  kind: '类型'
}
const parseState = (json?: string | null): Record<string, any> => {
  if (!json) return {}
  try {
    const value = JSON.parse(json)
    return value && typeof value === 'object' ? value : {}
  } catch {
    return {}
  }
}
const friendlyValue = (key: string, value: any, targetType?: string): string => {
  if (value === null || value === undefined || value === '') return '-'
  if (key === 'stage') return getDictLabel('channel_opportunity_stage', value) || String(value)
  if (key === 'status')
    return getDictLabel(STATUS_DICT[targetType ?? ''] ?? '', value) || String(value)
  if (key === 'role') return getDictLabel('channel_opportunity_party_role', value) || String(value)
  if (key === 'amount') return formatAmount(value)
  if (key === 'partyId') return partyName(value)
  if (key === 'contractId') return contractName(value)
  return String(value)
}
const statePairs = (event: Event) => {
  const before = parseState(event.beforeState)
  const after = parseState(event.afterState)
  const keys = Array.from(new Set([...Object.keys(before), ...Object.keys(after)]))
  return keys
    .filter((key) => key !== 'reason' && !(/Id$/.test(key) && !STATE_LABEL[key]))
    .map((key) => ({
      label: STATE_LABEL[key] ?? key,
      from: friendlyValue(key, before[key], event.targetType),
      to: friendlyValue(key, after[key], event.targetType)
    }))
    .filter((pair) => !(pair.from === '-' && pair.to === '-'))
}

const toDate = (value?: string | number | null): Date | null => {
  if (value === null || value === undefined || value === '') return null
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? null : date
}
const timeOf = (value?: string | number | null) => {
  const date = toDate(value)
  if (!date) return ''
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${pad(date.getHours())}:${pad(date.getMinutes())}`
}
const dayOf = (value?: string | number | null) => {
  const date = toDate(value)
  if (!date) return '未知'
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}
const dayLabel = (day: string) => {
  const pad = (n: number) => String(n).padStart(2, '0')
  const now = new Date()
  const today = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
  const yest = new Date(now.getTime() - 86400000)
  const yesterday = `${yest.getFullYear()}-${pad(yest.getMonth() + 1)}-${pad(yest.getDate())}`
  if (day === today) return `今天 · ${day}`
  if (day === yesterday) return `昨天 · ${day}`
  return day
}
const eventGroups = computed(() => {
  const map = new Map<string, Event[]>()
  for (const event of events.value) {
    const day = dayOf(event.occurredTime)
    if (!map.has(day)) map.set(day, [])
    map.get(day)!.push(event)
  }
  return Array.from(map.entries())
    .sort((a, b) => b[0].localeCompare(a[0]))
    .map(([date, items]) => ({ date, label: dayLabel(date), items }))
})

const open = (row: Opportunity) => {
  opportunity.value = row
  activeTab.value = 'overview'
  drawerVisible.value = true
}

/** 概览关键金额：由后端统一口径计算（已签合同有效金额含调整；应收/已收/逾期与看板一致） */
const amounts = ref<OpportunityAmountSummary>()

/** AI 跟进建议（只读） */
const aiLoading = ref(false)
const advice = ref<AssistantResult>()
const loadAdvice = async () => {
  const id = opportunity.value?.id
  if (!id) return
  aiLoading.value = true
  try {
    advice.value = await AssistantApi.followUpAdvice(id)
  } finally {
    aiLoading.value = false
  }
}

/** AI 沟通纪要 → 需求草稿 */
const aiMessage = useMessage()
const minutesText = ref('')
const minutesLoading = ref(false)
const minutes = ref<MeetingMinutesResult>()
const adoptKeys = ref<string[]>([])
const adoptLoading = ref(false)
const extractMinutes = async () => {
  const id = opportunity.value?.id
  if (!id || !minutesText.value.trim()) return
  minutesLoading.value = true
  try {
    minutes.value = await AssistantApi.meetingMinutes({ opportunityId: id, text: minutesText.value })
    adoptKeys.value = [
      ...(minutes.value.needs || []).map((_, i) => 'need-' + i),
      ...(minutes.value.questions || []).map((_, i) => 'q-' + i)
    ]
  } finally {
    minutesLoading.value = false
  }
}
const adoptMinutes = async () => {
  const id = opportunity.value?.id
  if (!id || !minutes.value) return
  const items: { kind: string; title: string; content: string }[] = []
  ;(minutes.value.needs || []).forEach((n, i) => {
    if (adoptKeys.value.includes('need-' + i))
      items.push({ kind: 'requirement', title: n.title, content: n.content || n.title })
  })
  ;(minutes.value.questions || []).forEach((q, i) => {
    if (adoptKeys.value.includes('q-' + i))
      items.push({ kind: 'question', title: q.title, content: q.content || q.title })
  })
  if (!items.length) {
    aiMessage.warning('请选择要采纳的项')
    return
  }
  adoptLoading.value = true
  try {
    await AssistantApi.adoptRequirements({ runId: minutes.value.runId, opportunityId: id, items })
    aiMessage.success('已生成需求/问题草稿')
    minutes.value = undefined
  } finally {
    adoptLoading.value = false
  }
}

/** AI 方案助手 → 方案草稿 */
const solutionLoading = ref(false)
const solution = ref<SolutionDraftResult>()
const genSolution = async () => {
  const id = opportunity.value?.id
  if (!id) return
  solutionLoading.value = true
  try {
    solution.value = await AssistantApi.solutionDraft(id)
  } finally {
    solutionLoading.value = false
  }
}
const adoptSolLoading = ref(false)
const adoptSolutionDraft = async () => {
  const id = opportunity.value?.id
  if (!id || !solution.value) return
  adoptSolLoading.value = true
  try {
    await AssistantApi.adoptSolution({
      runId: solution.value.runId,
      opportunityId: id,
      title: solution.value.title,
      items: solution.value.items.map((item) => ({
        moduleName: item.moduleName || '通用',
        name: item.name,
        description: item.description
      }))
    })
    aiMessage.success('已生成方案草稿')
    solution.value = undefined
  } finally {
    adoptSolLoading.value = false
  }
}

const handleOpen = async () => {
  const id = opportunity.value?.id
  if (!id) return
  loading.value = true
  try {
    await Promise.all([loadUsers(), loadParties(), loadContracts()])
    amounts.value = undefined
    OpportunityApi.getAmountSummary(id).then((data) => (amounts.value = data))
    const [
      detail,
      partyList,
      memberList,
      followUpList,
      requirementList,
      solutionList,
      quoteList,
      contractList,
      projectList,
      receiptList,
      eventList
    ] = await Promise.all([
      OpportunityApi.getOpportunity(id),
      pageAll(OpportunityPartyApi.getOpportunityPartyPage, { opportunityId: id }),
      pageAll(OpportunityMemberApi.getOpportunityMemberPage, { opportunityId: id }),
      pageAll(FollowUpApi.getFollowUpPage, { opportunityId: id }),
      pageAll(RequirementApi.getRequirementPage, { opportunityId: id }),
      pageAll(SolutionVersionApi.getSolutionVersionPage, { opportunityId: id }),
      pageAll(QuoteVersionApi.getQuoteVersionPage, { opportunityId: id }),
      pageAll(ContractApi.getContractPage, { opportunityId: id }),
      pageAll(ProjectApi.getProjectPage, { opportunityId: id }),
      pageAll(ReceiptApi.getReceiptPage, { opportunityId: id }),
      pageAll(EventApi.getEventPage, { opportunityId: id })
    ])
    opportunity.value = detail
    parties.value = partyList
    members.value = memberList
    followups.value = followUpList
    requirements.value = requirementList
    solutions.value = solutionList
    quotes.value = quoteList
    contracts.value = contractList
    receipts.value = receiptList
    events.value = eventList

    const projectIds = (projectList as Project[]).map((project) => project.id).filter(Boolean)
    const changePages = await Promise.all(
      projectIds.map((projectId) => pageAll(ChangeApi.getChangePage, { projectId }))
    )
    changes.value = changePages.flat()
    const acceptancePages = await Promise.all(
      projectIds.map((projectId) => pageAll(AcceptanceApi.getAcceptancePage, { projectId }))
    )
    acceptances.value = acceptancePages.flat()

    const ownContractIds = (contractList as Contract[])
      .filter((contract) => contract.kind === 'own')
      .map((contract) => contract.id)
      .filter(Boolean)
    const planPages = await Promise.all(
      ownContractIds.map((contractId) =>
        pageAll(ReceivablePlanApi.getReceivablePlanPage, { contractId })
      )
    )
    receivablePlans.value = planPages.flat()

    const receiptIds = (receiptList as Receipt[]).map((receipt) => receipt.id).filter(Boolean)
    const allocationPages = await Promise.all(
      receiptIds.map((receiptId) =>
        pageAll(ReceiptAllocationApi.getReceiptAllocationPage, { receiptId })
      )
    )
    allocations.value = allocationPages.flat()

    events.value = [...events.value].sort(
      (a, b) => (toDate(b.occurredTime)?.getTime() ?? 0) - (toDate(a.occurredTime)?.getTime() ?? 0)
    )
  } finally {
    loading.value = false
  }
}

defineExpose({ open })
</script>

<style scoped>
.ai-sub {
  margin-bottom: 6px;
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-regular);
}

.ai-highlights {
  margin: 0;
  padding-left: 20px;
  line-height: 2;
}

.ai-highlights li {
  color: var(--el-text-color-primary);
}

.opp-card__hint {
  margin-top: 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.opp-card__hint.is-danger {
  color: var(--el-color-danger);
}

.opp-quote {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  margin-bottom: 12px;
  padding: 8px 12px;
  font-size: 13px;
  color: var(--el-text-color-regular);
  background: var(--el-fill-color-light);
  border-radius: 6px;
  font-variant-numeric: tabular-nums;
}

.opp-quote__title {
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.opp-summary {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(160px, 1fr));
  gap: 12px;
  margin-bottom: 16px;
}

.opp-card {
  padding: 14px 16px;
  background: var(--el-fill-color-light);
  border-radius: 8px;
}

.opp-card__label {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.opp-card__value {
  margin-top: 6px;
  font-size: 20px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.channel-timeline {
  padding: 4px 4px 20px;
}

.tl-date {
  margin: 16px 0 8px;
  padding-left: 4px;
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-regular);
}

.tl-date:first-child {
  margin-top: 4px;
}

.tl-row {
  display: flex;
  align-items: stretch;
  gap: 12px;
}

.tl-time {
  flex: none;
  width: 44px;
  padding-top: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.tl-axis {
  position: relative;
  display: flex;
  flex: none;
  justify-content: center;
  width: 20px;
}

.tl-axis::before {
  content: '';
  position: absolute;
  top: 0;
  bottom: 0;
  width: 2px;
  background: var(--el-border-color-lighter);
}

.tl-row:last-child .tl-axis::before {
  bottom: 50%;
}

.tl-node {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 20px;
  height: 20px;
  margin-top: 6px;
  font-size: 12px;
  color: #fff;
  background: var(--el-color-info);
  border-radius: 50%;
  box-shadow: 0 0 0 3px var(--el-bg-color);
}

.tl-node.is-primary {
  background: var(--el-color-primary);
}

.tl-node.is-success {
  background: var(--el-color-success);
}

.tl-node.is-warning {
  background: var(--el-color-warning);
}

.tl-node.is-danger {
  background: var(--el-color-danger);
}

.tl-card {
  flex: 1;
  margin-bottom: 12px;
  padding: 10px 12px;
  background: var(--el-fill-color-blank);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  transition:
    box-shadow 0.2s,
    border-color 0.2s;
}

.tl-card:hover {
  border-color: var(--el-color-primary-light-5);
  box-shadow: 0 2px 10px rgb(0 0 0 / 6%);
}

.tl-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.tl-summary {
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.tl-states {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 16px;
  margin-top: 8px;
}

.tl-state {
  display: inline-flex;
  align-items: center;
  font-size: 13px;
}

.tl-state-label {
  margin-right: 4px;
  color: var(--el-text-color-secondary);
}

.tl-from {
  color: var(--el-text-color-secondary);
  text-decoration: line-through;
}

.tl-arrow {
  margin: 0 4px;
  color: var(--el-text-color-placeholder);
}

.tl-to {
  font-weight: 600;
  color: var(--el-color-primary);
}

.tl-meta {
  display: flex;
  align-items: center;
  margin-top: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.tl-target {
  margin-left: 10px;
  padding: 1px 8px;
  color: var(--el-text-color-regular);
  background: var(--el-fill-color-light);
  border-radius: 10px;
}
</style>

