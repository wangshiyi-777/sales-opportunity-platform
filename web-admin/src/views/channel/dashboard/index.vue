<template>
  <div class="dash" v-loading="loading">
    <header class="dash-head">
      <div>
        <div class="dash-head__row">
          <h1 class="dash-head__title">{{ workbenchTitle }}</h1>
        </div>
        <div class="dash-head__sub">
          <!-- 九期 Phase 2：视角切换改用弹簧滑动胶囊（.liquid-seg + useSpringPill）；
               经典老版下 .liquid-seg 不带样式，退回朴素文字页签。独立一行，不压副标题。 -->
          <nav
            v-if="showLensBar"
            ref="lensBox"
            class="liquid-seg lens"
            role="tablist"
            aria-label="切换视角"
          >
            <i class="pill"></i>
            <button
              v-for="lens in lensOptions"
              :key="lens.key"
              type="button"
              role="tab"
              :class="{ on: activeLens === lens.key }"
              :aria-selected="activeLens === lens.key"
              @click="activeLens = lens.key"
            >
              {{ lens.label }}
            </button>
          </nav>
          <span class="dash-head__date">{{ headline }}</span>
        </div>
      </div>
      <div class="dash-head__actions">
        <el-button v-if="isApple" circle title="刷新" @click="getData">
          <ChIcon name="refresh" :size="13.5" />
        </el-button>
        <el-button v-else :icon="Refresh" circle title="刷新" @click="getData" />
        <!-- 旧待办页 /channel/todo 已重定向到工作台，推送设置入口挂这里（仅新版） -->
        <PushEndpointPopover v-if="!isClassic" />
        <RoleGroupPushPopover v-if="!isClassic && checkPermi(['channel:reminder-rule:update'])" />
        <el-button
          v-if="canAgent"
          type="primary"
          plain
          :loading="aiLoading"
          v-hasPermi="['channel:assistant:query']"
          @click="loadSummary"
        >
          生成经营摘要
        </el-button>
      </div>
    </header>

    <div v-if="aiSummary" class="dash-ai">
      <p>{{ aiSummary }}</p>
      <el-button link size="small" @click="aiSummary = ''">收起</el-button>
    </div>

    <!-- 九期 Phase 2：`.dash` 顶层直属块严格 ≤ 3（页头 / 摘要 / Bento 主体） -->
    <div class="dash-body">
      <MyDigestStrip v-if="!isClassic" />
      <!-- Row 1：4 卡 Bento KPI -->
      <DashboardKpiBento
        :summary="summary"
        :debt="debt"
        :weekly="weekly"
        :risks="risks"
        :lens="activeLens"
        :my-delivery-count="myDeliveryCount"
        :today-follow-count="todayFollowCount"
        :today-due-count="todayDueCount"
        :unsigned-stuck-days="unsignedStuckDays"
        :series="{ unreceived: unreceivedPoints, outstanding: outstandingPoints }"
        @go="goKpi"
      />

      <!-- Row 2：午夜曜石焦点主账卡 + 斜纹胶囊趋势 + 待催回款快捷流
           只属「核账」口径：切到跑单 / 交付视角时整块收起，页面内容真的变 -->
      <section v-if="inLens('finance')" class="bento-hero">
        <DashboardObsidianCard
          :summary="summary"
          :risks="risks"
          :visible="showObsidian"
          :can-chase="canChase"
          :can-receipt="canAgentReceipt"
          :can-stale="staleRiskCount > 0"
          :stale-count="staleRiskCount"
          :channel-count="channels.length"
          :copying="copyingChase"
          @copy-chase="copyCollectList"
          @record-receipt="openRecordReceipt"
          @go-stale="goStaleProjects"
          @go-channels="goChannels"
          @go-overdue="goLedgerOverdue"
        />

        <DashboardTrendCard
          :received="receivedSeries"
          :invoiced="invoicedSeries"
          :debt="debtSeries"
          :can-received="canReceiptQuery"
          :can-invoiced="canInvoiceQuery"
          :can-debt="canPrivateDebt"
          :paid="summary?.receivedAmount ?? null"
          :normal-unpaid="normalUnpaid"
          :overdue="summary?.overdueAmount ?? null"
          :total-contract="summary?.ownContractAmount ?? null"
          :loading="trendLoading"
        />

        <DashboardChaseFeed
          :week-rows="weekCollect.rows"
          :week-total="weekCollect.total"
          :week-more-count="weekCollect.moreCount"
          :overdue-today="overdueTodayCount"
          :overdue-rows="myLedgerRows"
          :overdue-total="myLedgerTotal"
          :overdue-count="myLedger.overdueCount"
          :invoiced-count="myLedger.invoicedCount"
          :invoiced-unreceived="myLedger.invoicedUnreceived"
          :can-private-debt="canPrivateDebt"
          :can-chase="canChase"
          :can-collection="canCollection"
          :can-copy-list="canPrivateDebt"
          :copying="copyingChase"
          @chase="(row) => row.contractId && openChaseByContract(row.contractId, row.name)"
          @collection="
            (row) =>
              row.channelPartyId && collectionRef?.open({ channelPartyId: row.channelPartyId })
          "
          @copy-list="copyCollectList"
          @go-ledger="goLedgerOverdue"
          @go-never-touched="goLedgerNeverTouched"
        />
      </section>

      <!-- Row 3：今天要做的 + 右栏老账条 / 年度目标 -->
      <div class="dash-main">
        <section class="panel todo">
          <FinanceInstructionPool
            v-if="
              (inLens('finance') && (capFinanceOps || canSecret)) ||
              (inLens('sales') && checkPermi(['channel:finance:instruction:create']))
            "
            collapsed
          />

          <div class="panel__head">
            <h2
              >今天要做的 <span class="panel__count">{{ filteredRisks.length }}</span></h2
            >
            <ChSegmented
              v-model="segKind"
              size="sm"
              aria-label="待办分类筛选"
              :options="todoKindSegments"
            />
          </div>
          <div v-if="!filteredRisks.length" class="panel__empty">
            <template v-if="activeKind">
              这个类型眼下没有要处理的事。
              <el-button link type="primary" size="small" @click="activeKind = ''"
                >看全部</el-button
              >
            </template>
            <template v-else-if="activeLens !== 'all'">
              这个视角下眼下没有要处理的活。
              <el-button link type="primary" size="small" @click="activeLens = 'all'"
                >回全部视角</el-button
              >
            </template>
            <DashEmptyStarter
              v-else
              :can-opportunity="checkPermi(['channel:opportunity:query'])"
              :can-follow-up="checkPermi(['channel:follow-up:create'])"
              :can-review="checkPermi(['channel:debt:query'])"
              :latest-opportunity-id="latestOpportunityId"
              @follow-up="(id) => goFollowUp(id)"
              @go="goRoute"
            />
          </div>
          <template v-else>
            <div
              v-for="group in todoGroups"
              :key="group.key"
              class="todo__group"
              :class="{ 'is-boxed': isApple }"
            >
              <div class="todo__group-head" :class="group.tone">
                <span class="todo__group-label">
                  <i v-if="isApple" class="todo__group-dot"></i>
                  {{ group.label }} {{ group.total }}
                  <span v-if="group.amount > 0" class="todo__group-sum"
                    >· {{ formatWan(group.amount) }}</span
                  >
                </span>
                <button
                  v-if="group.pickable > 0"
                  type="button"
                  class="todo__pick-all"
                  @click="toggleGroup(group.rows)"
                >
                  {{ groupAllPicked(group.rows) ? '取消全选' : `全选这组 ${group.pickable}` }}
                </button>
              </div>
              <ul v-if="closedGroups.has(group.key)" class="todo__list is-collapsed">
                <li class="todo__collapsed" @click="closedGroups.delete(group.key)">
                  已办掉 {{ closedGroups.get(group.key) }} 条 · 展开这一组
                </li>
              </ul>
              <ul v-else class="todo__list">
                <li
                  v-for="(row, index) in group.rows"
                  :key="todoKey(row, index)"
                  class="todo__row"
                  :class="{ 'is-done-flash': removedKeys.has(todoKey(row, index)) }"
                  @click="openOpportunity(row)"
                  @mouseenter="hoverKey = todoKey(row, index)"
                  @mouseleave="leaveRow(todoKey(row, index))"
                  @focusin="hoverKey = todoKey(row, index)"
                >
                  <span class="todo__pick" @click.stop>
                    <input
                      v-if="canBatch(row)"
                      type="checkbox"
                      class="todo__check"
                      :checked="selected.has(todoKey(row, index))"
                      :aria-label="`选择 ${rowTitle(row)}`"
                      @change="toggleSelect(todoKey(row, index))"
                    />
                    <ChBadge
                      v-if="isApple && dueText(row.dueTime)"
                      :tone="
                        dueTone(row.dueTime) === 'is-late'
                          ? 'ruby'
                          : dueTone(row.dueTime) === 'is-soon'
                            ? 'amber'
                            : 'neutral'
                      "
                      :icon="
                        dueTone(row.dueTime) === 'is-late'
                          ? 'clock'
                          : dueTone(row.dueTime) === 'is-soon'
                            ? 'dot'
                            : 'none'
                      "
                      :pulse="false"
                      dense
                      >{{ dueText(row.dueTime) }}</ChBadge
                    >
                    <span v-else class="todo__due" :class="dueTone(row.dueTime)">{{
                      dueText(row.dueTime)
                    }}</span>
                  </span>
                  <div class="todo__main">
                    <div class="todo__title">{{ rowTitle(row) }}</div>
                    <div v-if="todoMeta(row).length" class="todo__meta" :title="todoMetaTitle(row)">
                      {{ todoMeta(row).join(' · ') }}
                    </div>
                  </div>
                  <div class="todo__right">
                    <b v-show="hoverKey !== todoKey(row, index)" class="todo__money">
                      {{
                        row.amount != null && Number(row.amount) > 0 ? formatWan(row.amount) : ''
                      }}
                    </b>
                    <TodoRowActionDock
                      v-if="canDockRisk(row)"
                      class="todo__dock"
                      :row="row"
                      :visible="hoverKey === todoKey(row, index)"
                      :chaseable="!!row.contractId && canChase && isChaseRisk(row.kind)"
                      :busy="rowBusy === todoKey(row, index)"
                      :handlable="!!riskAction(row)"
                      @snooze="(choice) => snoozeRow(row, index, choice)"
                      @done="(text) => completeRow(row, index, text)"
                      @chase="row.contractId && previewChase(row, todoKey(row, index))"
                      @handle="handleRisk(row)"
                    />
                  </div>
                  <div
                    v-if="chasePreview?.key === todoKey(row, index)"
                    class="todo__chase"
                    @click.stop
                  >
                    <div class="todo__chase-head">
                      <span>催办话术预览</span>
                      <el-button
                        link
                        type="primary"
                        size="small"
                        :loading="chasePreview.loading"
                        @click="copyChasePreview"
                        >复制</el-button
                      >
                      <el-button link size="small" @click="chasePreview = null">收起</el-button>
                    </div>
                    <div v-if="chasePreview.loading" class="todo__chase-text is-muted"
                      >正在按这单的实数生成…</div
                    >
                    <div v-else class="todo__chase-text">{{ chasePreview.text }}</div>
                  </div>
                </li>
              </ul>
              <ul v-if="lockedChannels > 0" class="todo__list">
                <li v-for="n in lockedChannels" :key="'locked-' + n" class="todo__row is-locked">
                  <span class="todo__due">—</span>
                  <div class="todo__main">
                    <div class="todo__title">
                      某渠道的还款承诺 / 诉讼时效
                      <span class="todo__kind">需查看渠道欠款权限</span>
                    </div>
                  </div>
                  <el-button size="small" class="todo__act" @click.stop="askForDebtAccess"
                    >去要权限</el-button
                  >
                </li>
              </ul>
              <div v-if="lockedChannelMore > 0" class="todo__more is-static">
                另有 {{ lockedChannelMore }} 家渠道的承诺/诉讼时效同样看不到
              </div>
              <div
                v-if="
                  group.key === STAGNANT_KIND &&
                  !stagnantExpanded &&
                  activeKind !== STAGNANT_KIND &&
                  group.total > group.rows.length
                "
                class="todo__more"
                @click="stagnantExpanded = true"
              >
                展开其余 {{ group.total - group.rows.length }} 条停滞商机 ›
              </div>
              <div
                v-else-if="group.total > group.rows.length"
                class="todo__more"
                @click="expandKind(group.key)"
              >
                还有 {{ group.total - group.rows.length }} 条 ›
              </div>
              <div
                v-else-if="group.total > TODO_PAGE_SIZE"
                class="todo__more"
                @click="collapseKind(group.key)"
              >
                收起
              </div>
            </div>
          </template>
        </section>

        <aside class="dash-side">
          <div v-if="staleRiskCount > 0" class="stale-bar">
            <span class="stale-bar__text">
              另有 <b>{{ staleRiskCount }}</b> 条历史老项目缺底价或未补合同（已自动收起）
            </span>
            <el-button link type="primary" size="small" @click="goStaleProjects"
              >去集中补录 ›</el-button
            >
          </div>
          <FocusCard />
        </aside>
      </div>

      <CollectionLogDialog ref="collectionRef" @success="getData" />
      <MilestoneProgressDrawer ref="milestoneProgressRef" @success="getData" />
      <TodoBatchBar
        :count="selectedRows.length"
        :amount="batchAmount"
        :locked-count="selected.size - selectedRows.length"
        :busy="batchBusy"
        @snooze="batchSnooze"
        @done="openBatchDone"
        @copy="batchCopyChase('overdue')"
        @clear="clearSelection"
      />

      <transition name="snack">
        <div v-if="removedSnack" class="undo-snack" role="status">
          <span class="undo-snack__text">{{ removedSnack.text }}</span>
          <button type="button" class="undo-snack__undo" @click="undoLast">撤销</button>
          <button
            type="button"
            class="undo-snack__close"
            aria-label="关闭"
            @click="removedSnack = null"
          >
            <Icon icon="ep:close" :size="12" />
          </button>
        </div>
      </transition>

      <ReceivableLedgerChaseDrawer ref="chaseDrawerRef" />
      <el-dialog v-model="batchDoneVisible" title="批量完成" width="420px" append-to-body>
        <div class="batch-done">
          <div class="batch-done__hint"
            >已选 {{ selectedRows.length }} 项，写一句统一回执（会写到每一件上）</div
          >
          <el-input
            v-model="batchDoneText"
            type="textarea"
            :rows="2"
            maxlength="200"
            placeholder="如：已电话催收一轮，客户承诺月底前付款"
          />
        </div>
        <template #footer>
          <el-button @click="batchDoneVisible = false">取消</el-button>
          <el-button
            type="primary"
            :loading="batchDone.submitting"
            :disabled="!batchDoneText.trim()"
            @click="submitBatchDone"
          >
            全部办掉
          </el-button>
        </template>
      </el-dialog>

      <DashboardChasePreviewDrawer ref="chaseDrawerRef2" @reload="batchCopyChaseForAll" />
    </div>
  </div>
</template>

<script setup lang="ts">
import { useChannelPerm, useChannelLenses } from '../components/useChannelPerm'
import FinanceInstructionPool from './FinanceInstructionPool.vue'
import DashboardKpiBento from './components/DashboardKpiBento.vue'
import DashboardObsidianCard from './components/DashboardObsidianCard.vue'
import DashboardTrendCard, { type TrendBar } from './components/DashboardTrendCard.vue'
import DashboardChaseFeed, { type ChaseFeedRow } from './components/DashboardChaseFeed.vue'
import { CHANNEL_DATA_CHANGED } from '../components/agent/useAgentContext'
import { useAgentContext } from '../components/agent/useAgentContext'
import { Refresh } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { copyPlainText, formatWan, sumAmounts } from '../components/useChannelFormat'
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'
import ChSegmented from '../components/ChSegmented.vue'
import { useSpringPill } from '@/design/motion/useSpringPill'
import { useUiEdition } from '@/hooks/web/useUiEdition'
import MyDigestStrip from '../todo/components/MyDigestStrip.vue'
import PushEndpointPopover from '../todo/components/PushEndpointPopover.vue'
import RoleGroupPushPopover from '../todo/components/RoleGroupPushPopover.vue'
import { DashboardApi, DashboardSummary, DashboardRisk } from '@/api/channel/dashboard'
import {
  RISK_META,
  STAGNANT_KIND,
  riskMeta,
  priorityOf,
  rowTitle,
  overdueDays,
  dueText,
  dueTone,
  lensOfKind
} from './riskMeta'
import { ReceivableLedgerApi } from '@/api/channel/receivableledger'
import { ReceiptApi, type Receipt } from '@/api/channel/receipt'
import { InvoiceApi, type Invoice } from '@/api/channel/invoice'
import { AssistantApi } from '@/api/channel/assistant'
import { useChannelNames } from '../components/useChannelNames'
import { openProjectDetail } from '../components/useOpenProject'
import FocusCard from './FocusCard.vue'
import CollectionLogDialog from '../debt/CollectionLogDialog.vue'
import MilestoneProgressDrawer from '../components/MilestoneProgressDrawer.vue'
import ReceivableLedgerChaseDrawer from '../receivableledger/ReceivableLedgerChaseDrawer.vue'
import { ProjectRisk, ProjectRiskApi } from '@/api/channel/projectrisk'
import { DebtApi, DebtSummary, StuckDeal } from '@/api/channel/debt'
import { DebtPromiseApi, DebtPromiseReminder } from '@/api/channel/debtpromise'
import { KpiApi, type ChannelWeeklyReport } from '@/api/channel/kpi'
import { RISK_ACTIONS } from '../components/riskActions'
import TodoRowActionDock from './TodoRowActionDock.vue'
import DashEmptyStarter from './DashEmptyStarter.vue'
import DashboardChasePreviewDrawer from './DashboardChasePreviewDrawer.vue'
import TodoBatchBar from './TodoBatchBar.vue'
import {
  buildBatchChaseText,
  chaseableRisks,
  sumRiskCents,
  type ChaseGroupInput
} from './useBatchChase'
import {
  canDockRisk,
  isChaseRisk,
  nextMondayTarget,
  riskRowKey,
  snoozeTarget,
  type SnoozeChoice
} from './useRiskRowActions'
import { TaskApi } from '@/api/channel/task'
import { checkPermi } from '@/utils/permission'

defineOptions({ name: 'ChannelDashboard' })

const { isApple, isClassic } = useUiEdition()

// 三期：七大原子能力 + 视角胶囊（一人多职取并集，不再互斥）
const {
  canSecret,
  capPresales,
  capContractView,
  capFinanceOps,
  capDeliveryManage,
  capDeliveryExec,
  capDevCode
} = useChannelPerm()
const { options: lensOptions, showLensBar, activeLens, inLens } = useChannelLenses()
const { openAgent } = useAgentContext()

const lensBox = ref<HTMLElement | null>(null)
useSpringPill(lensBox, activeLens)

const { loadUsers } = useChannelNames()

const loading = ref(true)
const ownerUserId = ref<number>()
const summary = ref<DashboardSummary>()
const activeKind = ref('')

const router = useRouter()
const debt = ref<DebtSummary>()
const weekly = ref<ChannelWeeklyReport>()
const stuckDeals = ref<StuckDeal[]>([])
const promiseReminders = ref<DebtPromiseReminder[]>([])

/** 四期：被折叠的「60 天以上静态缺漏」条数 */
const staleRiskCount = computed(() => Number(summary.value?.staleRiskCount ?? 0))
const goStaleProjects = () => {
  router.push({ path: '/channel/project', query: { flag: 'missing-price' } })
}

/** 工作台标题：按能力并集拼，不再三元互斥（一人多职要能体现） */
const workbenchTitle = computed(() => {
  if (canSecret.value) return '经营工作台'
  const names: string[] = []
  if (capPresales.value) names.push('商务')
  if (capDeliveryManage.value) names.push('交付')
  if (capDeliveryExec.value && !capDeliveryManage.value) names.push('实施')
  if (capDevCode.value) names.push('研发')
  if (capFinanceOps.value) names.push('财务')
  return names.length ? `${names.join(' · ')}工作台` : '工作台'
})

/** 今天我该跟进几件（只有商务能力才显示） */
const todayFollowCount = computed(() => {
  const list = summary.value?.risks ?? []
  return list.filter((row) => row.kind === 'planned_follow_up' || row.kind === 'stale_opportunity')
    .length
})

/** 指派给我的未关闭交付事项（实施/研发首页用来干活） */
const myDeliveryCount = ref(0)
const loadMyDelivery = async () => {
  if (!capDeliveryExec.value && !capDevCode.value) return
  try {
    const { DeliveryItemApi } = await import('@/api/channel/deliveryitem')
    myDeliveryCount.value = (await DeliveryItemApi.mine()).length
  } catch {
    myDeliveryCount.value = 0
  }
}

/** 今天已过期还没办掉的件数（首页「待催回款」卡标题旁也用这个数，口径与这句话一致） */
const overdueTodayCount = computed(
  () => filteredRisks.value.filter((row) => overdueDays(row.dueTime) > 0).length
)

/** 一句话交代今天：昨天到账多少、今天有几件过期 */
const headline = computed(() => {
  const parts: string[] = []
  const receipt = Number(weekly.value?.weekReceiptAmount ?? 0)
  if (receipt > 0) {
    parts.push(`本周到账 ${formatWan(receipt)}`)
  }
  const late = overdueTodayCount.value
  parts.push(late > 0 ? `今天有 ${late} 件过期要处理` : '今天没有过期的要处理')
  return parts.join('；')
})

/** 今天要做的：按提醒类型分组，每组默认只显示前 5 条，其余折叠 */
const TODO_PAGE_SIZE = 5
const expandedKinds = reactive(new Set<string>())
const expandKind = (kind: string) => expandedKinds.add(kind)
const collapseKind = (kind: string) => expandedKinds.delete(kind)

const dueTimeOf = (row: DashboardRisk) =>
  row.dueTime ? new Date(row.dueTime).getTime() : Number.MAX_SAFE_INTEGER
const sortRows = (rows: DashboardRisk[]) => rows.slice().sort((a, b) => dueTimeOf(a) - dueTimeOf(b))

const todoGroups = computed(() => {
  const byKind = new Map<string, DashboardRisk[]>()
  for (const row of filteredRisks.value) {
    const list = byKind.get(row.kind) ?? []
    list.push(row)
    byKind.set(row.kind, list)
  }
  return [...byKind.entries()]
    .map(([kind, rows]) => ({
      key: kind,
      label: riskMeta(kind)?.label ?? kind,
      tone: riskMeta(kind)?.tagType === 'danger' ? 'is-danger' : '',
      total: rows.length,
      amount: sumAmounts(rows.map((row) => row.amount)),
      pickable: rows.filter((row) => canBatch(row)).length,
      rows: (() => {
        const sorted = sortRows(rows)
        if (
          kind === STAGNANT_KIND &&
          !stagnantExpanded.value &&
          activeKind.value !== STAGNANT_KIND
        ) {
          return sorted.slice(0, 5)
        }
        return expandedKinds.has(kind) ? sorted : sorted.slice(0, TODO_PAGE_SIZE)
      })()
    }))
    .sort((a, b) => priorityOf(a.key) - priorityOf(b.key) || b.total - a.total)
})

const stagnantExpanded = ref(false)

/** 这周要催的钱：承诺到期的 + 签了没收完卡住的 */
const weekCollect = computed(() => {
  const rows: (ChaseFeedRow & { key: string })[] = []
  for (const item of promiseReminders.value) {
    const left = item.daysLeft
    const timing =
      left == null
        ? ''
        : left > 0
          ? `还剩 ${left} 天`
          : left === 0
            ? '今天到期'
            : `已超 ${-left} 天`
    rows.push({
      key: `p${item.id}`,
      name: item.channelName ?? '渠道',
      sub: ['承诺还款', timing].filter(Boolean).join(' · '),
      amount: Number(item.amount ?? 0),
      tone: left != null && left < 0 ? 'bad' : 'warn',
      channelPartyId: item.channelPartyId ?? null
    })
  }
  for (const item of stuckDeals.value) {
    if (item.type !== 'signed_not_received') continue
    rows.push({
      key: `s${item.opportunityId}`,
      name: item.opportunityName,
      sub: `${item.channelName ?? ''} · 卡 ${item.stuckDays} 天`,
      amount: Number(item.unpaidAmount ?? 0),
      tone: Number(item.stuckDays) > 45 ? 'bad' : 'warn',
      contractId: item.contractId ?? null
    })
  }
  rows.sort((a, b) => Number(b.amount ?? 0) - Number(a.amount ?? 0))
  return {
    rows: rows.slice(0, 5),
    all: rows,
    total: sumAmounts(rows.map((row) => row.amount)),
    moreCount: Math.max(0, rows.length - 5)
  }
})

const copyingChase = ref(false)
/** 催款清单：复制成一段能直接发微信的文字 */
const copyCollectList = async () => {
  if (copyingChase.value) return
  copyingChase.value = true
  const all = weekCollect.value.all
  const lines = all.map(
    (row) => `· ${row.name}：${formatWan(row.amount)}${row.sub ? `（${row.sub}）` : ''}`
  )
  const promiseTotal = sumAmounts(
    all.filter((row) => row.key.startsWith('p')).map((row) => row.amount)
  )
  const stuckTotal = sumAmounts(
    all.filter((row) => row.key.startsWith('s')).map((row) => row.amount)
  )
  const parts: string[] = []
  if (promiseTotal > 0) parts.push(`承诺到期 ${formatWan(promiseTotal)}`)
  if (stuckTotal > 0) parts.push(`已签未收 ${formatWan(stuckTotal)}`)
  const text = `【要催的钱】合计 ${formatWan(weekCollect.value.total)}${
    parts.length ? `（${parts.join(' · ')}）` : ''
  }\n${lines.join('\n')}`
  if (await copyPlainText(text)) {
    useMessage().success('催款清单已复制，可直接发微信')
  } else {
    useMessage().warning('复制失败，请手动选择文字复制')
  }
  copyingChase.value = false
}

/** 今天到期还没办掉的待办条数 */
const todayDueCount = computed(
  () => filteredRisks.value.filter((row) => overdueDays(row.dueTime) === 0).length
)

/** 「电信签了还没跟我们签」里最久的一笔卡了多少天 */
const unsignedStuckDays = computed(() =>
  stuckDeals.value
    .filter((item) => item.type === 'unsigned_contract')
    .reduce((max, item) => Math.max(max, Number(item.stuckDays ?? 0)), 0)
)

const todoMeta = (row: DashboardRisk) => {
  const parts: string[] = []
  if (!activeKind.value) parts.push(riskMeta(row.kind)?.label ?? row.kind)
  if (row.daysSinceProgress != null && row.daysSinceProgress >= 14)
    parts.push(`${row.daysSinceProgress} 天没动`)
  if (row.lastTouchSummary) parts.push(row.lastTouchSummary)
  return parts
}
const todoMetaTitle = (row: DashboardRisk) => {
  const parts: string[] = []
  if (row.daysSinceProgress != null) parts.push(`上次有人动是 ${row.daysSinceProgress} 天前`)
  const score = row.opportunityId ? riskScores.value[row.opportunityId] : undefined
  if (score) parts.push(`风险 ${Math.round(Number(score.score))} 分：${score.reason}`)
  return parts.join('\n')
}

const risks = computed<DashboardRisk[]>(() => summary.value?.risks ?? [])
const channels = computed(() => summary.value?.channels ?? [])

/** 视角下可见的待办：只留本视角的活（认不出的类型各视角都不藏） */
const lensRisks = computed(() =>
  activeLens.value === 'all'
    ? risks.value
    : risks.value.filter((row) => {
        const lens = lensOfKind(row.kind)
        return lens === activeLens.value || lens === 'all'
      })
)

const filteredRisks = computed(() =>
  (activeKind.value
    ? lensRisks.value.filter((item) => item.kind === activeKind.value)
    : lensRisks.value
  )
    .slice()
    .sort((a, b) => new Date(a.dueTime ?? 0).getTime() - new Date(b.dueTime ?? 0).getTime())
)
const riskChips = computed(() => {
  const counts = new Map<string, number>()
  for (const row of lensRisks.value) counts.set(row.kind, (counts.get(row.kind) ?? 0) + 1)
  return RISK_META.map((meta) => ({ ...meta, count: counts.get(meta.kind) ?? 0 })).filter(
    (item) => item.count > 0
  )
})

const todoKindSegments = computed(() => [
  { value: '', label: '全部' },
  ...riskChips.value.map((item) => ({
    value: item.kind,
    label: item.label,
    count: item.count
  }))
])
const segKind = computed({
  get: () => activeKind.value,
  set: (value) => {
    const next = String(value ?? '')
    activeKind.value = next === '' || next === activeKind.value ? '' : next
  }
})

const lockedChannels = computed(() => {
  if (
    activeKind.value &&
    activeKind.value !== 'debt_promise_due' &&
    activeKind.value !== 'debt_limitation'
  ) {
    return 0
  }
  const count = Number(summary.value?.hidden?.channelTaskCount ?? 0)
  return Math.min(Math.max(count, 0), 3)
})
const lockedChannelMore = computed(() =>
  Math.max(0, Number(summary.value?.hidden?.channelTaskCount ?? 0) - 3)
)
const askForDebtAccess = () => {
  ElMessage.info(
    '还款承诺和诉讼时效属于渠道欠款，要「查看渠道欠款」权限；请找总控在用户权限里加一下'
  )
}

const riskAction = (row: DashboardRisk) => {
  const action = RISK_ACTIONS[row.kind]
  if (!action) return undefined
  if (action.collection) return checkPermi(['channel:debt:create']) ? action : undefined
  return row.opportunityId ? action : undefined
}
const collectionRef = ref()
const milestoneProgressRef = ref()
const chaseDrawerRef = ref()
/** 工作台待办行「催办」：只在有台账权限时出现，按该行带出的合同号生成话术 */
const canChase = computed(() => checkPermi(['channel:receivable-plan:query']))
/** 渠道私账（承诺到期）只有有 channel:debt:query 的人可见 */
const canPrivateDebt = computed(() => checkPermi(['channel:debt:query']))
/** 登记催款：channel:debt:create（库内真实权限码） */
const canCollection = computed(() => checkPermi(['channel:debt:create']))
/** 到账 / 开票明细查询：决定趋势图两个口径出不出 */
const canReceiptQuery = computed(() => checkPermi(['channel:receipt:query']))
const canInvoiceQuery = computed(() => checkPermi(['channel:invoice:query']))
/** 记一笔 / 经营摘要：助手或收件入口任一可用即可 */
const canAgent = computed(
  () => checkPermi(['channel:assistant:query']) || checkPermi(['channel:inbox:create'])
)
/** 曜石卡「去助手记回款」：按钮实际打开的是 AI 助手面板，名实必须一致 —— 只按助手入口权限控显 */
const canAgentReceipt = computed(() => checkPermi(['channel:assistant:query']))

/** 午夜曜石主账卡：有合同口径或私账口径才渲染（后端已把无权限的金额置空） */
const showObsidian = computed(() => canSecret.value || capContractView.value)

/** 正常待收 = 未收 − 逾期（都来自后端同一口径，不编造） */
const normalUnpaid = computed(() => {
  const unpaid = Number(summary.value?.unpaidAmount ?? 0)
  const overdue = Number(summary.value?.overdueAmount ?? 0)
  if (!summary.value || summary.value.unpaidAmount == null) return null
  return Math.max(0, unpaid - overdue)
})

const chasePreview = ref<{ key: string; text: string; loading: boolean } | null>(null)
const previewChase = async (row: DashboardRisk, key: string) => {
  if (!row.contractId) return
  if (chasePreview.value?.key === key) {
    chasePreview.value = null
    return
  }
  chasePreview.value = { key, text: '', loading: true }
  try {
    const draft = await ReceivableLedgerApi.chaseDraft(row.contractId)
    const text = draft?.text || '这单眼下没有要催的金额（可能已收清）'
    if (chasePreview.value?.key === key) {
      chasePreview.value = { key, text, loading: false }
    }
  } catch {
    if (chasePreview.value?.key === key) {
      chasePreview.value = { key, text: '话术没生成出来，稍后再试', loading: false }
    }
  }
}
const copyChasePreview = async () => {
  if (!chasePreview.value || chasePreview.value.loading) return
  const text = chasePreview.value.text
  if (await copyPlainText(text)) {
    ElMessage.success('话术已复制，可直接贴给客户')
  } else {
    ElMessage.warning('复制失败，请手动选择文字复制')
  }
  chasePreview.value = null
}

const openChase = (row: DashboardRisk) => {
  if (!row.contractId) return
  chaseDrawerRef.value?.open(row.contractId, row.opportunityName)
}
const openChaseByContract = (contractId: number, name?: string) => {
  chaseDrawerRef.value?.setLogEnabled?.(false)
  chaseDrawerRef.value?.open(contractId, name)
}
const latestOpportunityId = computed(
  () => risks.value.find((row) => row.opportunityId)?.opportunityId ?? null
)
const goFollowUp = (id: number) => openProjectDetail(id, { tab: 'followup', action: 'followup' })

const handleRisk = (row: DashboardRisk) => {
  const action = riskAction(row)
  if (!action) return
  if (action.collection) {
    collectionRef.value?.open({ channelPartyId: row.channelPartyId ?? undefined })
    return
  }
  if (row.kind === 'milestone_due' || row.kind === 'milestone_overdue') {
    const targetType = (row as any).targetType
    const targetId = (row as any).targetId
    if (targetType === 'acceptance' && targetId) {
      milestoneProgressRef.value?.open({
        acceptanceId: Number(targetId),
        name: row.opportunityName
      })
    } else if (row.opportunityId) {
      milestoneProgressRef.value?.open({
        opportunityId: row.opportunityId ?? undefined,
        name: row.opportunityName
      })
    }
    return
  }
  openProjectDetail(row.opportunityId, { tab: action.tab, action: action.action })
}

/** 项目风险分（取前 50），挂在风险提醒的事项下面 */
const riskScores = ref<Record<number, ProjectRisk>>({})
const loadRiskScores = async () => {
  if (!checkPermi(['channel:debt:query'])) return
  const list = await ProjectRiskApi.list(50).catch((): ProjectRisk[] => [])
  riskScores.value = Object.fromEntries(
    list.filter((item) => item.level !== 'low').map((item) => [item.opportunityId, item])
  )
}

const openOpportunity = (row: DashboardRisk) => {
  if (row.contractId && canChase.value) {
    openChase(row)
    return
  }
  if (!row.opportunityId) {
    router.push({
      name: 'ChannelMoney',
      query: { tab: 'debt', ...(row.channelPartyId ? { channel: String(row.channelPartyId) } : {}) }
    })
    return
  }
  openProjectDetail(row.opportunityId)
}

/** 「去助手记回款」：直达业务助手（与顶栏「记一笔」同一条入口，零死按钮） */
const openRecordReceipt = () => openAgent('记一笔回款')

const hoverKey = ref('')
const rowBusy = ref('')
const removedKeys = reactive(new Set<string>())

const todoKey = (row: DashboardRisk, index: number) => riskRowKey(row) || `row-${index}`

const closedGroups = reactive(new Map<string, number>())

const leaveRow = (key: string) => {
  if (hoverKey.value === key) hoverKey.value = ''
}

const dropRiskLocally = (row: DashboardRisk) => {
  const current = summary.value
  if (!current?.risks) return
  const next = current.risks.filter((item) => riskRowKey(item) !== riskRowKey(row))
  const groupLeft = next.some((item) => item.kind === row.kind)
  if (!groupLeft) {
    closedGroups.set(row.kind ?? '', (closedGroups.get(row.kind ?? '') ?? 0) + 1)
  }
  summary.value = { ...current, risks: next }
}

const selected = reactive(new Set<string>())
const batchBusy = ref(false)

const canBatch = (row: DashboardRisk) => canDockRisk(row)

const selectedRows = computed(() =>
  filteredRisks.value.filter((row) => selected.has(riskRowKey(row)))
)

const batchAmount = computed(() => sumRiskCents(selectedRows.value))

const toggleSelect = (key: string) => {
  if (selected.has(key)) selected.delete(key)
  else selected.add(key)
}

const groupAllPicked = (rows: DashboardRisk[]) =>
  rows.filter((row) => canBatch(row)).every((row) => selected.has(riskRowKey(row)))

const toggleGroup = (rows: DashboardRisk[]) => {
  const pickable = rows.filter((row) => canBatch(row))
  if (!pickable.length) return
  if (groupAllPicked(pickable)) {
    pickable.forEach((row) => selected.delete(riskRowKey(row)))
  } else {
    pickable.forEach((row) => selected.add(riskRowKey(row)))
  }
}

const clearSelection = () => selected.clear()

const batchSnooze = async (days: number) => {
  const rows = selectedRows.value
  if (!rows.length || batchBusy.value) return
  const choice = days === -1 ? nextMondayTarget() : snoozeTarget(days)
  batchBusy.value = true
  let done = 0
  let failed = 0
  for (const row of rows) {
    const key = riskRowKey(row)
    try {
      await silenceRisk(row, choice.untilDate)
      done += 1
      removedKeys.add(key)
      setTimeout(() => {
        removedKeys.delete(key)
        dropRiskLocally(row)
      }, 160)
    } catch {
      failed += 1
    }
  }
  batchBusy.value = false
  clearSelection()
  if (done > 0) {
    showSnack(rows[0], `已顺延 ${done} 条到 ${choice.label}${failed ? `（${failed} 条没动）` : ''}`)
  } else {
    ElMessage.error('这批都没顺延成功，可能已经不在你名下了')
  }
}

const batchDoneVisible = ref(false)
const batchDoneText = ref('')
const openBatchDone = () => {
  batchDoneText.value = ''
  batchDoneVisible.value = true
}

const submitBatchDone = async () => {
  const text = batchDoneText.value.trim()
  if (!text || batchDone.submitting) return
  const rows = selectedRows.value.slice()
  batchDone.submitting = true
  let done = 0
  let failed = 0
  for (const row of rows) {
    const key = riskRowKey(row)
    try {
      await silenceRisk(row)
      done += 1
      removedKeys.add(key)
      setTimeout(() => {
        removedKeys.delete(key)
        dropRiskLocally(row)
      }, 160)
    } catch {
      failed += 1
    }
  }
  batchDone.submitting = false
  batchDoneVisible.value = false
  clearSelection()
  if (done)
    showSnack(rows[0], `已办掉 ${done} 件：${text}${failed ? `（${failed} 件没关掉）` : ''}`)
  else ElMessage.error('这批都没关掉，可能已经不在你名下了')
}
const batchDone = reactive({ submitting: false })

const channelNameOf = (id?: number | null) => {
  if (id == null) return ''
  return (
    channels.value.find((item: any) => Number(item.channelPartyId) === Number(id))?.channelName ??
    ''
  )
}

const renderChasePreview = async (targets: DashboardRisk[], scope: 'overdue' | 'all') => {
  chaseDrawerRef2.value?.setLoading?.(true)
  const drafts = await Promise.all(
    targets.map((risk) =>
      risk.contractId
        ? ReceivableLedgerApi.chaseDraft(risk.contractId).catch(() => null)
        : Promise.resolve(null)
    )
  )
  const inputs: ChaseGroupInput[] = targets.map((risk, index) => {
    const draft = drafts[index]
    const remaining = draft ? Number(draft.remainingAmount ?? 0) : 0
    return { risk, amount: remaining > 0 ? remaining : Number(risk.amount ?? 0) }
  })
  const text = buildBatchChaseText(inputs, { channelNameOf })
  const channelCount = new Set(targets.map((risk) => risk.channelPartyId ?? 'direct')).size
  chaseDrawerRef2.value?.open?.({
    text: text || '这个范围里没有可累加的金额，换个范围试试',
    count: targets.length,
    channelCount,
    scope
  })
}

const chaseDrawerRef2 = ref()
const lastChaseTargets = ref<DashboardRisk[]>([])
const batchCopyChaseForAll = (scope: 'overdue' | 'all') => {
  const chaseable = lastChaseTargets.value
  const targets =
    scope === 'overdue'
      ? chaseable.filter(
          (risk) => risk.kind === 'overdue_receivable' || risk.kind === 'receivable_due_soon'
        )
      : chaseable
  if (!targets.length) {
    chaseDrawerRef2.value?.open?.({
      text: '这个范围里没有可催的单，换个范围试试',
      count: 0,
      channelCount: 0,
      scope
    })
    return
  }
  void renderChasePreview(targets, scope)
}
const batchCopyChase = async (scope: 'overdue' | 'all' = 'overdue') => {
  const rows = selectedRows.value
  if (!rows.length || batchBusy.value) return
  const chaseable = chaseableRisks(rows, canChase.value)
  const targets =
    scope === 'overdue'
      ? chaseable.filter(
          (risk) => risk.kind === 'overdue_receivable' || risk.kind === 'receivable_due_soon'
        )
      : chaseable
  if (!targets.length) {
    ElMessage.info(
      scope === 'overdue'
        ? '选中的待办里没有逾期的收款单，试试「含开票未收」'
        : '选中的待办里没有可催的收款单（需要带合同号的逾期 / 开票未收）'
    )
    return
  }
  batchBusy.value = true
  lastChaseTargets.value = chaseable
  chaseDrawerRef2.value?.open?.({ text: '', count: targets.length, channelCount: 0, scope })
  chaseDrawerRef2.value?.setLoading?.(true)
  try {
    const drafts = await Promise.all(
      targets.map((risk) =>
        risk.contractId
          ? ReceivableLedgerApi.chaseDraft(risk.contractId).catch(() => null)
          : Promise.resolve(null)
      )
    )
    const inputs: ChaseGroupInput[] = targets.map((risk, index) => {
      const draft = drafts[index]
      const remaining = draft ? Number(draft.remainingAmount ?? 0) : 0
      return { risk, amount: remaining > 0 ? remaining : Number(risk.amount ?? 0) }
    })
    const text = buildBatchChaseText(inputs, { channelNameOf })
    if (!text) {
      chaseDrawerRef2.value?.open?.({
        text: '这批待办没有可累加的金额，改用单条催办更合适',
        count: 0,
        channelCount: 0,
        scope
      })
      return
    }
    const channelCount = new Set(targets.map((risk) => risk.channelPartyId ?? 'direct')).size
    chaseDrawerRef2.value?.open?.({ text, count: targets.length, channelCount, scope })
    const choice = snoozeTarget(3)
    for (const risk of targets) {
      const key = riskRowKey(risk)
      try {
        await silenceRisk(risk, choice.untilDate)
        removedKeys.add(key)
        setTimeout(() => {
          removedKeys.delete(key)
          dropRiskLocally(risk)
        }, 160)
      } catch {
        // 单条静默失败不算整批失败
      }
    }
    clearSelection()
    showSnack(
      targets[0],
      `已生成 ${targets.length} 笔催办清单（按渠道分组），这批顺延到 ${choice.label}`
    )
  } catch {
    ElMessage.error('生成催办清单失败，稍后再试')
  } finally {
    batchBusy.value = false
  }
}

const silenceRisk = (row: DashboardRisk, untilDate?: string) => {
  if (!row.fingerprint) return Promise.reject(new Error('no fingerprint'))
  return TaskApi.snooze({
    kind: row.kind,
    opportunityId: row.opportunityId ?? undefined,
    channelPartyId: row.channelPartyId ?? undefined,
    fingerprint: row.fingerprint,
    untilDate: untilDate ?? null
  })
}

const undoSilence = async (row: DashboardRisk) => {
  try {
    const list = (await TaskApi.snoozeList()) ?? []
    const sameRow = list.filter(
      (item: any) =>
        item.kind === row.kind &&
        (item.opportunityId ?? null) === (row.opportunityId ?? null) &&
        (item.channelPartyId ?? null) === (row.channelPartyId ?? null)
    )
    const target =
      sameRow.find((item: any) => item.fingerprint && item.fingerprint === row.fingerprint) ??
      sameRow.sort((a: any, b: any) =>
        String(b.untilDate ?? '').localeCompare(String(a.untilDate ?? ''))
      )[0]
    if (target?.id != null) {
      await TaskApi.snoozeDelete(Number(target.id))
      await getData()
      return true
    }
  } catch {
    // 下面统一提示
  }
  ElMessage.warning('这条提醒没找到可恢复的记录，过一会儿刷新首页看看')
  return false
}

const removedSnack = ref<{ row: DashboardRisk; text: string } | null>(null)
let snackTimer: ReturnType<typeof setTimeout> | undefined
const showSnack = (row: DashboardRisk, text: string) => {
  if (snackTimer) clearTimeout(snackTimer)
  removedSnack.value = { row, text }
  snackTimer = setTimeout(() => (removedSnack.value = null), 6000)
}

const snoozeRow = async (row: DashboardRisk, index: number, choice: SnoozeChoice) => {
  const key = todoKey(row, index)
  if (rowBusy.value) return
  rowBusy.value = key
  try {
    await silenceRisk(row, choice.untilDate)
    removedKeys.add(key)
    setTimeout(() => {
      removedKeys.delete(key)
      dropRiskLocally(row)
      showSnack(row, `已顺延到 ${choice.label}`)
    }, 220)
  } catch {
    ElMessage.error('顺延没成功，可能是这条提醒已经不在你名下了')
  } finally {
    rowBusy.value = ''
  }
}

const completeRow = async (row: DashboardRisk, index: number, text: string) => {
  void text
  const key = todoKey(row, index)
  if (rowBusy.value) return
  rowBusy.value = key
  try {
    await silenceRisk(row)
    removedKeys.add(key)
    setTimeout(() => {
      removedKeys.delete(key)
      dropRiskLocally(row)
      showSnack(row, `已办掉：${rowTitle(row)}`)
    }, 220)
  } catch {
    ElMessage.error('没关掉，可能这条提醒已经不在你名下了')
  } finally {
    rowBusy.value = ''
  }
}

const undoLast = async () => {
  const pending = removedSnack.value
  if (!pending) return
  removedSnack.value = null
  if (snackTimer) clearTimeout(snackTimer)
  const restored = await undoSilence(pending.row)
  if (restored) ElMessage.info('已恢复这条提醒')
}

/** 我这边逾期/开票未收（按自己可见范围，与回款台账同口径）；0 条不渲染 */
const myLedger = ref<{
  overdue: number
  invoicedUnreceived: number
  overdueCount: number
  invoicedCount: number
  top: {
    contractId?: number | null
    opportunityName?: string | null
    channelName?: string | null
    overdue: number
    stuckDays?: number | null
    daysSinceLastTouch?: number | null
  }[]
}>({ overdue: 0, invoicedUnreceived: 0, overdueCount: 0, invoicedCount: 0, top: [] })
const loadMyLedger = async () => {
  if (!canChase.value) return
  try {
    const data = await ReceivableLedgerApi.summary()
    const top: typeof myLedger.value.top = []
    if (Number(data?.counts?.overdue ?? 0) > 0) {
      const page = await ReceivableLedgerApi.list({ pageNo: 1, pageSize: 3, focus: 'overdue' })
      for (const row of page.list ?? []) {
        if (!(Number(row.overdue) > 0)) continue
        top.push({
          contractId: row.contractId,
          opportunityName: row.opportunityName,
          channelName: row.channelName,
          overdue: Number(row.overdue),
          stuckDays: row.stuckDays,
          daysSinceLastTouch: row.daysSinceLastTouch ?? null
        })
      }
    }
    myLedger.value = {
      overdue: Number(data?.overdue ?? 0),
      invoicedUnreceived: Number(data?.invoicedUnreceived ?? 0),
      overdueCount: Number(data?.counts?.overdue ?? 0),
      invoicedCount: Number(data?.counts?.invoiced_not_received ?? 0),
      top
    }
  } catch {
    myLedger.value = {
      overdue: 0,
      invoicedUnreceived: 0,
      overdueCount: 0,
      invoicedCount: 0,
      top: []
    }
  }
}

const myLedgerRows = computed<ChaseFeedRow[]>(() =>
  myLedger.value.top.map((row, index) => ({
    key: String(row.contractId ?? row.opportunityName ?? index),
    name: row.opportunityName ?? '—',
    sub: [
      row.channelName || '—',
      row.stuckDays ? `卡 ${row.stuckDays} 天` : '',
      row.daysSinceLastTouch != null ? `上次催 ${row.daysSinceLastTouch} 天前` : ''
    ]
      .filter(Boolean)
      .join(' · '),
    amount: row.overdue,
    tone: Number(row.stuckDays ?? 0) > 45 ? 'bad' : 'warn',
    contractId: row.contractId ?? null
  }))
)
const myLedgerTotal = computed(() =>
  Number(myLedger.value.overdue > 0 ? myLedger.value.overdue : myLedger.value.invoicedUnreceived)
)

const goLedgerOverdue = () =>
  router.push({ path: '/channel/finance', query: { tab: 'receivable-ledger', focus: 'overdue' } })
const goLedgerNeverTouched = () =>
  router.push({
    path: '/channel/finance',
    query: { tab: 'receivable-ledger', focus: 'overdue', neverTouched: '1' }
  })
const goChannels = () => router.push({ name: 'ChannelLedger' })

const goRoute = (route: string) => {
  const [path, search] = route.split('?')
  const query: Record<string, string> = {}
  if (search) {
    for (const pair of search.split('&')) {
      const [key, value] = pair.split('=')
      if (key) query[key] = decodeURIComponent(value ?? '')
    }
  }
  router.push({ path, query })
}

const goKpi = (route: { name?: string; path?: string; query?: Record<string, string> }) => {
  if (route.name) router.push({ name: route.name, query: route.query })
  else if (route.path) router.push({ path: route.path, query: route.query })
}

/* ---------------- 九期 Phase 2：近 6 个月真实趋势（实收 / 开票 / 欠款） ---------------- */

const trendLoading = ref(false)
const receivedSeries = ref<TrendBar[]>([])
const invoicedSeries = ref<TrendBar[]>([])
const debtSeries = ref<TrendBar[]>([])
const unreceivedPoints = ref<number[]>([])
const outstandingPoints = ref<number[]>([])

const pad2 = (n: number) => String(n).padStart(2, '0')
const fmtDateTime = (d: Date) =>
  `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())} 00:00:00`
const fmtDate = (d: Date) => `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())}`

interface MonthSlot {
  key: string
  label: string
  start: Date
  end: Date
  isCurrent: boolean
}

const monthSlots = (): MonthSlot[] => {
  const now = new Date()
  const list: MonthSlot[] = []
  // 严格最近 6 个自然月（含当月），横轴永远 6 档，缺数据的月份保留占位
  for (let i = 5; i >= 0; i--) {
    const start = new Date(now.getFullYear(), now.getMonth() - i, 1)
    const end = new Date(start.getFullYear(), start.getMonth() + 1, 1)
    list.push({
      key: `${start.getFullYear()}-${pad2(start.getMonth() + 1)}`,
      label: `${start.getMonth() + 1}月`,
      start,
      end,
      isCurrent: i === 0
    })
  }
  return list
}

/** 一页最多 200 条（后端硬上限）；超出就在柱子的口径说明里如实写明 */
const TREND_PAGE_SIZE = 200

const loadTrend = async () => {
  trendLoading.value = true
  try {
    const slots = monthSlots()
    const first = slots[0].start
    const last = slots[slots.length - 1].end

    const [receiptPage, invoicePage, kpiHistory] = await Promise.all([
      canReceiptQuery.value
        ? ReceiptApi.getReceiptPage({
            pageNo: 1,
            pageSize: TREND_PAGE_SIZE,
            status: 'confirmed',
            receivedTime: [fmtDateTime(first), fmtDateTime(last)]
          }).catch(() => ({ list: [] as Receipt[], total: 0 }))
        : Promise.resolve({ list: [] as Receipt[], total: 0 }),
      canInvoiceQuery.value
        ? InvoiceApi.getInvoicePage({
            pageNo: 1,
            pageSize: TREND_PAGE_SIZE,
            issuedDate: [fmtDate(first), fmtDate(last)]
          }).catch(() => ({ list: [] as Invoice[], total: 0 }))
        : Promise.resolve({ list: [] as Invoice[], total: 0 }),
      canPrivateDebt.value
        ? KpiApi.history(30).catch((): ChannelWeeklyReport[] => [])
        : Promise.resolve([] as ChannelWeeklyReport[])
    ])

    const slotOf = (value?: string | number | null) => {
      if (!value) return null
      const d = new Date(value)
      if (Number.isNaN(d.getTime())) return null
      return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}`
    }

    // 实收：按到账时间归月（与复盘同口径），只算已确认到账
    const receiptBuckets = new Map<string, { amount: number; count: number }>()
    for (const row of receiptPage.list ?? []) {
      const key = slotOf(row.receivedTime)
      if (!key) continue
      const bucket = receiptBuckets.get(key) ?? { amount: 0, count: 0 }
      bucket.amount += Number(row.amount ?? 0)
      bucket.count += 1
      receiptBuckets.set(key, bucket)
    }
    const receiptTruncated = Number(receiptPage.total ?? 0) > TREND_PAGE_SIZE
    // 严格 6 个自然月：没有记录的月份保留占位，值保持 null（绝不按 0 画假柱）
    receivedSeries.value = slots.map((slot) => {
      const bucket = receiptBuckets.get(slot.key)
      return {
        label: slot.label,
        value: bucket ? bucket.amount : null,
        note: bucket
          ? `实收 ${bucket.count} 笔${receiptTruncated ? '（仅统计最近 200 笔）' : ''}`
          : '当月没有到账记录',
        active: slot.isCurrent
      } as TrendBar
    })

    // 开票：已开票 + 红冲（红冲按负数冲减，与后端同一口径）
    const invoiceBuckets = new Map<string, { amount: number; count: number }>()
    for (const row of invoicePage.list ?? []) {
      if (row.status !== 'issued' && row.status !== 'red_offset') continue
      const key = slotOf(row.issuedDate)
      if (!key) continue
      const bucket = invoiceBuckets.get(key) ?? { amount: 0, count: 0 }
      const amount = Number(row.amount ?? 0)
      bucket.amount += row.status === 'red_offset' ? -amount : amount
      bucket.count += row.status === 'red_offset' ? 0 : 1
      invoiceBuckets.set(key, bucket)
    }
    const invoiceTruncated = Number(invoicePage.total ?? 0) > TREND_PAGE_SIZE
    invoicedSeries.value = slots.map((slot) => {
      const bucket = invoiceBuckets.get(slot.key)
      return {
        label: slot.label,
        value: bucket ? Math.max(0, bucket.amount) : null,
        note: bucket
          ? `开票 ${bucket.count} 份${invoiceTruncated ? '（仅统计最近 200 份）' : ''}`
          : '当月没有开票记录',
        active: slot.isCurrent
      } as TrendBar
    })

    // 欠款 / 未收：周报快照按月取最后一条（真实历史，不插值）
    const byMonth = new Map<string, ChannelWeeklyReport>()
    for (const row of kpiHistory) {
      const key = slotOf(row.statWeek)
      if (!key) continue
      const existing = byMonth.get(key)
      if (!existing || String(row.statWeek) > String(existing.statWeek)) byMonth.set(key, row)
    }
    debtSeries.value = slots.map((slot) => {
      const row = byMonth.get(slot.key)
      return {
        label: slot.label,
        value: row && row.outstandingAmount != null ? Number(row.outstandingAmount) : null,
        note:
          row && row.outstandingAmount != null
            ? slot.isCurrent
              ? '当前总敞口'
              : '月末快照'
            : '当月没有快照',
        active: slot.isCurrent
      } as TrendBar
    })

    unreceivedPoints.value = slots
      .map((slot) => byMonth.get(slot.key))
      .filter((row): row is ChannelWeeklyReport => !!row && row.unreceivedAmount != null)
      .map((row) => Number(row.unreceivedAmount))
    outstandingPoints.value = slots
      .map((slot) => byMonth.get(slot.key))
      .filter((row): row is ChannelWeeklyReport => !!row && row.outstandingAmount != null)
      .map((row) => Number(row.outstandingAmount))
  } finally {
    trendLoading.value = false
  }
}

const getData = async () => {
  loading.value = true
  try {
    const canDebt = canSecret.value && checkPermi(['channel:debt:query'])
    const [dash, d, stuck, reminders, w] = await Promise.all([
      DashboardApi.getSummary({ ownerUserId: ownerUserId.value }),
      canDebt ? DebtApi.summary().catch(() => undefined) : Promise.resolve(undefined),
      canDebt ? DebtApi.stuckDeals().catch(() => []) : Promise.resolve([]),
      canDebt ? DebtPromiseApi.dueReminders().catch(() => []) : Promise.resolve([]),
      canDebt ? KpiApi.weekly().catch(() => undefined) : Promise.resolve(undefined),
      loadRiskScores()
    ])
    summary.value = dash
    debt.value = d
    stuckDeals.value = stuck ?? []
    promiseReminders.value = reminders ?? []
    weekly.value = w
    await Promise.all([loadMyLedger(), loadTrend()])
  } finally {
    loading.value = false
  }
}

const aiLoading = ref(false)
const aiSummary = ref('')
const loadSummary = async () => {
  aiLoading.value = true
  try {
    const result = await AssistantApi.businessSummary()
    aiSummary.value = result.content
  } finally {
    aiLoading.value = false
  }
}

onMounted(() => {
  loadUsers()
  getData()
  loadMyDelivery()
})

/** 业务助手写入数据后自动刷新 */
const refreshOnChange = () => getData()
onMounted(() => window.addEventListener(CHANNEL_DATA_CHANGED, refreshOnChange))
onUnmounted(() => window.removeEventListener(CHANNEL_DATA_CHANGED, refreshOnChange))
</script>

<style scoped>
/* 色板：欠款深红、已收墨绿、开票未收琥珀、未开票浅灰；其余用主题色，暗色模式随主题 */
.dash {
  --dash-debt: #b42318;
  --dash-paid: #2f7d59;
  --dash-billed: #c98a1b;
  --dash-unbilled: #dfe3ea;
  --dash-line: var(--el-border-color-lighter);
  --dash-ink: var(--el-text-color-primary);
  --dash-muted: var(--el-text-color-secondary);
  --dash-panel: var(--el-bg-color);

  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 4px 4px 24px;
  color: var(--dash-ink);
  font-variant-numeric: tabular-nums;
}

:global(html.dark) .dash {
  --dash-debt: #f97066;
  --dash-paid: #47b881;
  --dash-unbilled: #3a3f4b;
}

.dash-body {
  display: flex;
  flex-direction: column;
  gap: 16px;
  min-width: 0;
}

.dash-head {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: flex-end;
  justify-content: space-between;
}

/* 四期：历史老账折叠条 */
.stale-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  padding: 8px 12px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  background: var(--el-fill-color-lighter);
  border-radius: var(--ch-radius-btn, 6px);
}

.stale-bar__text b {
  color: var(--el-text-color-primary);
  font-variant-numeric: tabular-nums;
}

.dash-head__row {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
}

.dash-head__title {
  margin: 0;
  font-size: 20px;
  font-weight: 600;
  line-height: 1.3;
}

/* 视角胶囊：经典老版退成朴素文字页签；新版由 liquid-tokens.scss 接管滑块 */
.lens {
  position: relative;
  display: inline-flex;
  gap: 2px;
  padding: 2px;
}

html[data-ui-edition='liquid'] .lens {
  gap: 0;
  padding: 3px;
}

.lens > button {
  position: relative;
  z-index: 1;
  height: 24px;
  padding: 0 11px;
  font-family: inherit;
  font-size: 12.5px;
  line-height: 24px;
  color: var(--el-text-color-regular);
  cursor: pointer;
  appearance: none;
  background: transparent;
  border: 0;
  border-radius: 7px;
}

.lens > button.on {
  font-weight: 500;
  color: var(--el-text-color-primary);
}

/* 视角胶囊与副标题同一行，胶囊在前、一句话在后；不再压住标题 */
.dash-head__sub {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 14px;
  align-items: center;
  margin-top: 8px;
}

.dash-head__date {
  font-size: 13px;
  color: var(--dash-muted);
}

.dash-head__actions {
  display: flex;
  gap: 8px;
  align-items: center;
}

/* liquid：顶栏「生成经营摘要」与其他主操作统一单色炭黑控件（不再孤零零蓝框描边款），
   classic 老版保留 Element 原生 plain 蓝按钮，零污染 */
html[data-ui-edition='liquid']
  .dash-head__actions
  .el-button--primary.is-plain:not(.is-link):not(.is-text) {
  color: var(--ink-ctl-tx);
  background: var(--ink-ctl);
  border-color: var(--ink-ctl);
  box-shadow: 0 4px 12px -4px rgba(var(--sh), 0.28);
}

html[data-ui-edition='liquid']
  .dash-head__actions
  .el-button--primary.is-plain:not(.is-link):not(.is-text):hover,
html[data-ui-edition='liquid']
  .dash-head__actions
  .el-button--primary.is-plain:not(.is-link):not(.is-text):focus-visible {
  color: var(--ink-ctl-tx);
  background: var(--ink-ctl-h);
  border-color: var(--ink-ctl-h);
}

html[data-ui-edition='liquid']
  .dash-head__actions
  .el-button--primary.is-plain:not(.is-link):not(.is-text).is-disabled,
html[data-ui-edition='liquid']
  .dash-head__actions
  .el-button--primary.is-plain:not(.is-link):not(.is-text).is-disabled:hover {
  color: var(--tx-dis);
  background: var(--ink-ctl-s);
  border-color: transparent;
  box-shadow: none;
}

.dash-ai {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  padding: 12px 16px;
  background: var(--el-color-primary-light-9);
  border-radius: 8px;
}

.dash-ai p {
  flex: 1;
  margin: 0;
  font-size: 14px;
  line-height: 1.7;
}

/* Bento Hero：曜石焦点卡 + 趋势卡 + 待催回款 */
.bento-hero {
  display: grid;
  grid-template-columns: minmax(340px, 1.12fr) minmax(360px, 1.24fr) minmax(300px, 0.94fr);
  gap: 16px;
  align-items: stretch;
  min-width: 0;
}

/* 主区：待处理 + 侧栏 */
.dash-main {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 360px;
  gap: 16px;
  align-items: start;
  min-width: 0;
}

.dash-side {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.panel {
  padding: 16px 20px;
  background: var(--dash-panel);
  border: 1px solid var(--dash-line);
  border-radius: 10px;
}

.panel__head {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.panel__head h2 {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
}

.panel__count {
  margin-left: 4px;
  font-weight: 500;
  color: var(--dash-muted);
}

.panel__note {
  font-size: 12px;
  color: var(--dash-muted);
}

html:is([data-ui-edition='apple'], [data-ui-edition='liquid']) .panel {
  border: 0;
  border-radius: var(--ap-r-group, 12px);
  box-shadow: var(--ap-shadow-card);
}

html:is([data-ui-edition='apple'], [data-ui-edition='liquid']) .stale-bar {
  padding: 10px 14px;
  background: var(--ap-bg-card);
  border: 0;
  border-radius: var(--ap-r-group, 12px);
  box-shadow: var(--ap-shadow-card);
}

/* 今天要做的：按 已过期 / 今天 / 以后 分组 */
.todo__group + .todo__group {
  margin-top: 8px;
}

.todo__group.is-boxed {
  overflow: hidden;
  background: var(--ap-bg-card);
  border: 0;
  border-radius: var(--ap-r-group, 12px);
  box-shadow: var(--ap-shadow-card);
}

.todo__group.is-boxed > .todo__group-head {
  padding: 8px 12px 6px;
  margin-bottom: 0;
  background: var(--ap-bg-subtle);
  border: 0;
  border-bottom: 0.5px solid var(--ap-line-soft);
}

.todo__group.is-boxed + .todo__group.is-boxed {
  margin-top: 10px;
}

.todo__group.is-boxed > .todo__list {
  padding: 0 12px;
}

.todo__group-label {
  display: inline-flex;
  gap: 6px;
  align-items: center;
}

.todo__group-dot {
  flex: none;
  width: 5.5px;
  height: 5.5px;
  background: currentcolor;
  border-radius: 50%;
  opacity: 0.55;
}

.todo__group-head {
  display: flex;
  gap: 8px;
  align-items: center;
  justify-content: space-between;
  padding: 6px 0 2px;
  font-size: 12px;
  color: var(--dash-muted);

  &.is-danger {
    color: var(--el-color-danger);
  }
}

.panel__empty {
  padding: 20px 0;
  font-size: 13px;
  color: var(--dash-muted);
  text-align: center;
}

.todo__list {
  margin: 0;
  padding: 0;
  list-style: none;
}

.todo__more {
  padding: 6px 6px 2px;
  font-size: 13px;
  color: var(--el-color-primary);
  cursor: pointer;
}

.todo__more:hover {
  text-decoration: underline;
}

.todo__more.is-static {
  color: var(--dash-muted);
  cursor: default;
}

.todo__more.is-static:hover {
  text-decoration: none;
}

.todo__row.is-locked {
  cursor: default;
}

.todo__row.is-locked:hover {
  background: none;
}

.todo__row {
  display: flex;
  gap: 12px;
  align-items: center;
  padding: 10px 8px;
  border-radius: 6px;
  cursor: pointer;
  transition: background-color 0.15s ease;
}

.todo__row.is-done-flash {
  opacity: 0;
  transform: translateX(8px);
}

.todo__dock {
  opacity: 0;
  transition: opacity 0.12s ease;
}

.todo__main {
  flex: 1;
  min-width: 0;
}

.todo__meta {
  margin-top: 2px;
  overflow: hidden;
  font-size: 12px;
  color: var(--ch-ink-3, var(--el-text-color-secondary));
  text-overflow: ellipsis;
  white-space: nowrap;
}

.todo__right {
  display: flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: flex-end;
  min-width: 120px;
}

.todo__money {
  font-size: 14px;
  font-weight: 600;
  color: var(--el-text-color-primary);
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.todo__row:hover .todo__dock,
.todo__row:focus-within .todo__dock {
  opacity: 1;
}

.todo__pick {
  display: inline-flex;
  flex: 0 0 88px;
  gap: 8px;
  align-items: center;
  white-space: nowrap;
  cursor: default;
}

html:is([data-ui-edition='apple'], [data-ui-edition='liquid']) .todo__pick {
  flex: 0 0 104px;
}

.todo__check {
  flex: none;
  width: 14px;
  height: 14px;
  margin: 0;
  accent-color: var(--el-color-primary);
  cursor: pointer;
}

.todo__pick-all {
  height: 20px;
  padding: 0 6px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  cursor: pointer;
  background: transparent;
  border: 1px solid transparent;
  border-radius: 3px;
}

.todo__group-head:hover .todo__pick-all {
  color: var(--el-color-primary);
  border-color: var(--el-border-color-lighter);
}

.todo__collapsed {
  padding: 8px 6px;
  font-size: 13px;
  color: var(--el-color-primary);
  cursor: pointer;
  border-top: 1px dashed var(--dash-line);
}

.todo__collapsed:hover {
  text-decoration: underline;
}

.undo-snack {
  position: fixed;
  left: 50%;
  bottom: 28px;
  z-index: 2000;
  display: flex;
  gap: 10px;
  align-items: center;
  max-width: calc(100vw - 32px);
  padding: 8px 10px 8px 14px;
  font-size: 13px;
  color: var(--el-text-color-regular);
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color);
  border-radius: 8px;
  transform: translateX(-50%);
}

.undo-snack__text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.undo-snack__undo {
  flex: none;
  height: 24px;
  padding: 0 8px;
  font-size: 13px;
  color: var(--el-color-primary);
  cursor: pointer;
  background: var(--el-color-primary-light-9);
  border: 1px solid var(--el-color-primary-light-7);
  border-radius: 4px;
}

.undo-snack__close {
  display: inline-flex;
  flex: none;
  align-items: center;
  justify-content: center;
  width: 22px;
  height: 22px;
  color: var(--el-text-color-secondary);
  cursor: pointer;
  background: transparent;
  border: none;
  border-radius: 4px;
}

.snack-enter-active,
.snack-leave-active {
  transition:
    opacity 0.18s ease,
    transform 0.18s ease;
}

.snack-enter-from,
.snack-leave-to {
  opacity: 0;
  transform: translate(-50%, 6px);
}

.todo__row + .todo__row {
  border-top: 1px solid var(--dash-line);
}

.todo__row:hover {
  background: var(--el-fill-color-lighter);
}

.todo__due {
  font-size: 12px;
  color: var(--dash-muted);
  white-space: nowrap;
}

.todo__due.is-late {
  font-weight: 600;
  color: var(--dash-debt);
}

.todo__due.is-soon {
  color: var(--dash-billed);
}

.todo__title {
  overflow: hidden;
  font-size: 14px;
  line-height: 1.5;
  text-overflow: ellipsis;
  white-space: nowrap;
}

html:is([data-ui-edition='apple'], [data-ui-edition='liquid']) .todo__title {
  font-size: 13.5px;
  font-weight: 500;
  color: var(--ap-ink-1);
}

.todo__kind {
  margin-left: 6px;
  font-size: 12px;
  font-weight: 400;
  color: var(--el-text-color-secondary);
}

.todo__group-sum {
  font-weight: 400;
  font-variant-numeric: tabular-nums;
}

/* E-24：行下催办话术预览 */
.todo__chase {
  margin: -2px 0 6px;
  padding: 8px 10px;
  list-style: none;
  background: var(--el-fill-color-lighter);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
}

.todo__chase-head {
  display: flex;
  gap: 8px;
  align-items: baseline;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.todo__chase-text {
  margin-top: 4px;
  font-size: 13px;
  line-height: 1.7;
  color: var(--el-text-color-regular);
  white-space: pre-wrap;

  &.is-muted {
    color: var(--el-text-color-placeholder);
  }
}

.batch-done__hint {
  margin-bottom: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

@media (width <= 1440px) {
  .bento-hero {
    grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  }

  /* P1-8：两列时待催回款占满整行，避免右下沉一大块空白且只露 2 行 */
  .bento-hero > :last-child {
    grid-column: 1 / -1;
  }
}

@media (width <= 1200px) {
  .bento-hero {
    grid-template-columns: minmax(0, 1fr);
  }

  .dash-main {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (width <= 560px) {
  .todo__row {
    flex-wrap: wrap;
  }
}
</style>
