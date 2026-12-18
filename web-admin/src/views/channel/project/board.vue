<template>
  <ContentWrap>
    <!-- P-05：抬头与阶段页签合成一行（左下划线页签 + 右上新建项目），省掉首屏 44px 空白 -->
    <div class="board-head">
      <div ref="tabsRef" class="board-tabs" :class="{ 'liquid-seg': isApple }">
        <i v-if="isApple" class="pill" aria-hidden="true"></i>
        <button
          v-for="tab in visibleTabs"
          :key="tab.key"
          class="board-tab"
          :class="{ 'is-active': query.tab === tab.key, on: isApple && query.tab === tab.key }"
          @click="switchTab(tab.key)"
        >
          {{ tab.label }}
          <span class="board-tab__count">{{ counts[tab.key] ?? 0 }}</span>
          <span
            v-if="canContract && tab.key === 'collecting' && counts.overdue"
            class="board-tab__badge"
            >逾期 {{ counts.overdue }}</span
          >
        </button>
      </div>
      <el-button
        type="primary"
        size="small"
        class="board-head__new"
        @click="openForm('create')"
        v-hasPermi="['channel:opportunity:create']"
      >
        <Icon icon="ep:plus" class="mr-5px" /> 新建项目
      </el-button>
    </div>

    <!-- 筛选条（R-02：作战预设、筛选、搜索、密度、快捷键全收进这一行） -->
    <div class="board-filters">
      <!-- E-20：高频作战预设（带实时条数、刷新后仍在）；没有权限的预设直接不出现 -->
      <template v-if="visiblePresets.length">
        <button
          v-for="preset in visiblePresets"
          :key="preset.key"
          type="button"
          class="preset"
          :class="{ 'is-active': activePreset === preset.key }"
          :title="preset.hint"
          @click="applyPreset(preset)"
        >
          {{ preset.label }}
          <span v-if="preset.count != null" class="preset__count">{{ preset.count }}</span>
        </button>
        <span class="board-filters__sep"></span>
      </template>
      <!-- 三期：卡点与金额相关，纯交付/研发不显示 -->
      <button
        v-if="capSecret || capPresales || capContractView"
        class="board-chip"
        :class="{ 'is-active': query.flag === 'stuck' }"
        @click="toggleFlag('stuck')"
      >
        卡住 30 天以上
      </button>
      <button
        class="board-chip"
        v-if="canSecret"
        :class="{ 'is-active': query.flag === 'missing-price' }"
        @click="toggleFlag('missing-price')"
      >
        缺价格
      </button>
      <button
        class="board-chip"
        :class="{ 'is-active': !!query.milestoneOverdue }"
        @click="toggleMilestoneOverdue"
      >
        里程碑超期
      </button>
      <button
        v-if="canPresales"
        class="board-chip"
        :class="{ 'is-active': query.flag === 'follow-today' }"
        @click="toggleFlag('follow-today')"
        >今日待跟进</button
      >
      <el-select
        v-if="canPresales"
        v-model="query.channelPartyId"
        placeholder="按渠道"
        clearable
        filterable
        class="!w-160px"
        @change="reload"
      >
        <el-option v-for="item in channels" :key="item.id" :label="item.name" :value="item.id!" />
      </el-select>
      <el-input
        v-model="query.keyword"
        :placeholder="searchPlaceholder"
        clearable
        class="board-filters__search ml-auto"
        @keyup.enter="reload"
        @clear="reload"
      >
        <template #prefix><Icon icon="ep:search" /></template>
      </el-input>
      <!-- E-49：命名视图 + E-63：紧凑 / 舒适，都收在这一行右端 -->
      <BoardSavedViews v-model="savedViewName" :state="viewState" @apply="applySavedView" />
      <div class="board-density">
        <button
          type="button"
          :class="{ 'is-active': !compact }"
          title="舒适：显示渠道、里程碑等副信息"
          @click="density = 'comfortable'"
          >舒适</button
        >
        <button
          type="button"
          :class="{ 'is-active': compact }"
          title="紧凑：隐藏副信息，一屏多看几行"
          @click="density = 'compact'"
          >紧凑</button
        >
      </div>
      <!-- P-05：快捷键速查收成 28px 方形按钮，替换掉表格下方两大行灰字说明 -->
      <button
        type="button"
        class="board-help"
        title="看键盘快捷键（按 ?）"
        @click="shortcutsVisible = true"
      >
        ?
      </button>
    </div>

    <!-- E-80：跨页勾着的单 -->
    <BoardKeepSelection
      :ids="keepIds"
      :restorable="restorableIds.length"
      @restore="restoreKeep"
      @clear="clearKeep"
    />

    <!-- 列表 -->
    <div class="board-split">
      <div
        class="board-table-wrap"
        :class="{ cd: isApple }"
        :data-glass="isApple ? 'table' : undefined"
      >
        <el-skeleton v-if="firstLoading" :rows="8" animated class="mt-10px" />
        <el-table
          v-else
          v-loading="loading"
          :data="rows"
          class="board-table ch-table"
          :class="{ 'is-compact': compact }"
          row-key="opportunityId"
          ref="tableRef"
          :row-class-name="rowClassName"
          @selection-change="onKeepSelection"
          @row-click="openPeek"
        >
          <!-- E-80：勾选跨页保持（本机记忆，按会话 key 区分） -->
          <el-table-column type="selection" width="40" reserve-selection />
          <!-- P-04：右栏速览打开时左表自动收成 3 列目录（项目 / 阶段 / 合同与已收），避免 8 列挤扁 -->
          <el-table-column label="项目" :min-width="isSplitOpen ? 200 : isApple ? 186 : 210">
            <template #default="{ row }">
              <!-- 点名字 = 进整页详情；点行空白处 = 右侧速览（两者分开，避免误触） -->
              <div
                class="proj-name"
                :class="{ 'is-peeked': peekRowId === row.opportunityId }"
                @click.stop="openDetail(row)"
                >{{ row.name }}</div
              >
              <!-- E-70：行内换负责人（可写行才有下拉，其余只显示名字） -->
              <BoardOwnerPicker
                v-if="!compact"
                class="proj-owner"
                :row="row"
                :writable="row.canWriteCommercial === true"
                @changed="(name, version) => onOwnerChanged(row, name, version)"
              />
              <!-- 三期：有售前权看渠道+客户；只有客户联系方式能力（实施/PM）时只看最终客户 -->
              <div v-if="canPresales && !compact" class="proj-sub">
                {{ row.channelName || '未指定渠道'
                }}<template v-if="row.customerName"> · {{ row.customerName }}</template>
              </div>
              <div v-else-if="capCustomerContact && row.customerName && !compact" class="proj-sub">
                {{ row.customerName }}
              </div>
            </template>
          </el-table-column>

          <el-table-column label="阶段" :min-width="isSplitOpen ? 160 : isApple ? 180 : 168">
            <template #header>
              <span>阶段</span>
              <el-tooltip
                content="四格依次是：谈 · 签 · 交付 · 收。绿 = 做完，蓝 = 进行中，橙 = 卡住，红 = 逾期或延期"
                placement="top"
              >
                <Icon icon="ep:info-filled" class="ml-4px proj-muted" />
              </el-tooltip>
            </template>
            <template #default="{ row }">
              <div v-if="!isApple" class="segments">
                <span
                  v-for="step in visibleSegments"
                  :key="step.key"
                  class="segment"
                  :class="'is-' + (row.segments?.[step.key] ?? 'todo')"
                  :title="step.label"
                ></span>
              </div>
              <div v-else class="stage-pill" :class="stagePillTone(row)">
                <ChIcon :name="stageRingName(row)" :progress="stageRingProgress(row)" :size="12" />
                <span class="stage-pill__text">{{ stageText(row, capPresales) }}</span>
              </div>
              <div class="stage-text">
                <!-- E-53：可写的行直接给「推进到下一阶段」，不用进详情 -->
                <BoardStageAdvance
                  :row="row"
                  :writable="row.canWriteCommercial === true"
                  @advanced="onStageAdvanced(row, $event)"
                />
              </div>
              <div v-if="row.currentMilestone && !compact" class="stage-milestone">
                {{ row.currentMilestone }}
                <span v-if="Number(row.milestoneOverdueDays) > 0" class="is-danger">
                  · 超期 {{ row.milestoneOverdueDays }} 天
                </span>
              </div>
            </template>
          </el-table-column>

          <!--
        E-04：合同 / 开票 / 实收 三段微刻度条。
        金额仍在上面右对齐等宽显示，刻度条压在金额下方，一眼扫全表就能看出「签了没开票」与「开票没回款」。
        只在本行没被脱敏（contractAmount != null）时出现；NULL 不当 0 画空条。
      -->
          <el-table-column
            v-if="canContract"
            label="合同 / 已收"
            :width="isApple ? 144 : 146"
            align="right"
          >
            <template #default="{ row }">
              <div class="money-cell">
                <div class="money-cell__row">
                  <span v-if="Number(row.contractAmount) > 0" class="money-cell__amount">
                    {{ formatWan(row.contractAmount) }}
                  </span>
                  <span v-else-if="canPresales && estimateOf(row)" class="proj-muted">
                    预计 {{ formatWan(estimateOf(row)!.expected) }}
                  </span>
                  <span v-else class="proj-muted">—</span>
                  <span v-if="Number(row.contractAmount) > 0" class="money-cell__sep">/</span>
                  <span
                    v-if="Number(row.contractAmount) > 0"
                    class="money-cell__amount"
                    :class="receivedTone(row)"
                    >{{ formatWan(row.receivedAmount) }}</span
                  >
                </div>
                <ContractMicroBar :row="row" />
              </div>
            </template>
          </el-table-column>

          <el-table-column
            v-if="canSecret && !isSplitOpen && !isTight"
            label="还欠"
            :width="isApple ? 84 : 92"
            align="right"
          >
            <template #default="{ row }">
              <span v-if="Number(row.owedAmount) > 0" class="proj-owed">
                {{ formatWan(row.owedAmount) }}
              </span>
              <span v-else class="proj-muted">—</span>
            </template>
          </el-table-column>

          <el-table-column
            v-if="!isSplitOpen"
            label="卡在哪"
            :width="isApple ? 140 : 150"
            show-overflow-tooltip
          >
            <template #default="{ row }">
              <span
                v-if="stuckOf(row)"
                class="stuck proj-ellipsis"
                :class="'is-' + stuckOf(row)!.tone"
              >
                {{ tidyAmounts(stuckOf(row)!.text) }}
              </span>
              <span v-else class="proj-muted">—</span>
            </template>
          </el-table-column>

          <el-table-column
            v-if="canPresales && !isSplitOpen && !isTight"
            label="最近跟进"
            :width="isApple ? 86 : 92"
          >
            <template #default="{ row }">
              <span v-if="row.lastFollowUpTime">{{ formatFollowDate(row.lastFollowUpTime) }}</span>
              <span v-else class="proj-muted">—</span>
            </template>
          </el-table-column>

          <el-table-column
            v-if="!isSplitOpen"
            label="下一步 / 计划跟进"
            :width="isApple ? 160 : 176"
          >
            <template #default="{ row }">
              <InlineFollowCell
                :row="row"
                :writable="row.canWriteCommercial === true"
                @saved="onQuickFollowSaved"
              />
            </template>
          </el-table-column>

          <!--
        四期：操作按钮同时看「全局功能权限」和「本行许可位」。
        兼职人员（商务+实施）看同事的单子时，自己只是交付成员，后端会给 canWriteCommercial=false，
        这里就不该再亮「记跟进 / 立项派单 / 记催款」，否则点下去必然 403。
      -->
          <el-table-column
            v-if="!isSplitOpen && showOpsColumn"
            label="操作"
            :width="isApple ? 100 : 100"
            align="center"
            :fixed="isApple ? false : 'right'"
          >
            <template #default="{ row }">
              <el-button
                v-if="
                  ['talking', 'pending_contract'].includes(row.tab) &&
                  row.canWriteCommercial === true
                "
                v-hasPermi="['channel:follow-up:create']"
                link
                type="primary"
                @click.stop="openAction(row, 'followup', 'followup')"
                >记跟进</el-button
              >
              <!-- 四期：已定待补合同的主动作是「录合同」，不是立项 -->
              <el-button
                v-if="row.tab === 'pending_contract' && row.canWriteCommercial === true"
                v-hasPermi="['channel:contract:create']"
                link
                type="primary"
                @click.stop="openAction(row, 'contract')"
                >录合同</el-button
              >
              <el-button
                v-if="row.tab === 'signed' && !row.projectCount && row.canWriteCommercial === true"
                v-hasPermi="['channel:project:assign']"
                link
                type="primary"
                @click.stop="setupRef.open(row.opportunityId)"
                >立项派单</el-button
              >
              <el-button
                v-if="
                  row.tab === 'collecting' &&
                  (row.canWriteCommercial === true || row.canWriteFinance === true) &&
                  checkPermi(['channel:invoice:create'])
                "
                link
                type="primary"
                @click.stop="openAction(row, 'receivable')"
                >开票 / 核销</el-button
              >
              <el-button
                v-else-if="
                  row.tab === 'collecting' &&
                  (row.canWriteCommercial === true || row.canWriteFinance === true)
                "
                v-hasPermi="['channel:collection:manage']"
                link
                type="primary"
                @click.stop="openAction(row, 'receivable')"
                >记催款</el-button
              >
              <el-button
                link
                type="primary"
                size="small"
                v-if="
                  row.projectCount &&
                  !['settled', 'lost'].includes(row.tab) &&
                  row.canManageProject === true
                "
                v-hasPermi="['channel:acceptance:create']"
                @click.stop="openMilestoneProgress(row)"
              >
                更新进度
              </el-button>
            </template>
          </el-table-column>

          <template #empty>
            <el-empty description="这个视图下还没有项目" :image-size="90" />
          </template>
        </el-table>
      </div>

      <!-- E-03：右侧无遮罩速览。点行空白处打开；点项目名照样进整页详情 -->
      <el-drawer
        v-if="isNarrowScreen"
        :model-value="!!peekRowId"
        size="92%"
        :with-header="false"
        @close="closePeek"
      >
        <ProjectQuickPeekDrawer
          v-if="peekRowId"
          :row="peekRow"
          :position="peekPosition"
          :in-drawer="true"
          :can-prev="peekIndex > 0 || query.pageNo > 1"
          :can-next="peekIndex < rows.length - 1 || query.pageNo * query.pageSize < total"
          @close="closePeek"
          @open="(id) => id && router.push({ path: '/channel/project/detail', query: { id } })"
          @step="stepPeek"
          @saved="onPeekSaved"
        />
      </el-drawer>
      <ProjectQuickPeekDrawer
        v-else-if="peekRowId"
        :row="peekRow"
        :position="peekPosition"
        :can-prev="peekIndex > 0 || query.pageNo > 1"
        :can-next="peekIndex < rows.length - 1 || query.pageNo * query.pageSize < total"
        @close="closePeek"
        @open="(id) => id && router.push({ path: '/channel/project/detail', query: { id } })"
        @step="stepPeek"
        @saved="onPeekSaved"
      />
    </div>

    <el-pagination
      v-if="total > 0"
      v-model:current-page="query.pageNo"
      v-model:page-size="query.pageSize"
      :total="total"
      :page-sizes="[20, 50, 100]"
      layout="total, sizes, prev, pager, next"
      class="mt-12px justify-end"
      @current-change="load"
      @size-change="reload"
    />

    <el-dialog v-model="shortcutsVisible" title="键盘快捷键" width="400px" append-to-body>
      <div v-if="chordPending === 'g'" class="chord-hint">G 已按下：再按 T / C / D / S 跳阶段</div>
      <div class="shortcut-list">
        <div v-for="item in boardShortcuts" :key="item.keys" class="shortcut-list__row">
          <kbd class="shortcut-list__key">{{ item.keys }}</kbd>
          <span>{{ item.text }}</span>
        </div>
      </div>
    </el-dialog>

    <ProjectSetupWizardDrawer ref="setupRef" @success="reload" />
    <OpportunityForm ref="formRef" @success="reload" />
    <MilestoneProgressDrawer ref="milestoneProgressRef" @success="reload" />
  </ContentWrap>
</template>

<script setup lang="ts">
import { checkPermi } from '@/utils/permission'
import { ElMessage } from 'element-plus'
import ProjectSetupWizardDrawer from './ProjectSetupWizardDrawer.vue'
import { useChannelPerm } from '../components/useChannelPerm'
import { formatWan } from '../components/useChannelFormat'
import { tidyAmounts } from '../components/useMoneyText'
import {
  TABS,
  SEGMENTS,
  stageRingProgress,
  stageRingName,
  stagePillTone,
  stageText,
  estimateOf,
  stuckOf,
  formatFollowDate,
  receivedTone
} from './boardHelpers'
import { ProjectApi, ProjectBoardRow } from '@/api/channel/project'
import { PartyApi, Party } from '@/api/channel/party'
import OpportunityForm from '../opportunity/OpportunityForm.vue'
import MilestoneProgressDrawer from '../components/MilestoneProgressDrawer.vue'
import InlineFollowCell from './InlineFollowCell.vue'
import ProjectQuickPeekDrawer from './ProjectQuickPeekDrawer.vue'
import ContractMicroBar from './ContractMicroBar.vue'
import BoardSavedViews from './BoardSavedViews.vue'
import BoardStageAdvance from './BoardStageAdvance.vue'
import BoardOwnerPicker from './BoardOwnerPicker.vue'
import BoardKeepSelection from './BoardKeepSelection.vue'
import ChIcon from '../components/ChIcon.vue'
import { useUiEdition } from '@/hooks/web/useUiEdition'
import { useSpringPill } from '@/design/motion/useSpringPill'
import { applyQuickFollowPatch } from './useInlineFollow'
import { FOCUS_BOARD_SEARCH } from '../components/command/useCommandPalette'
import { useWindowSize } from '@vueuse/core'

/**
 * 项目列表（新方案主入口）。
 *
 * 一个商机就是一个项目：从线索一直到收完钱。原来的商机、合同、交付项目、应收合成这一张表，
 * 按阶段切成「在谈 / 已签待交付 / 交付中 / 待收款 / 已结清 / 丢单」几个视图。
 * 口径见后端 ChannelProjectBoardService。
 */
defineOptions({ name: 'ChannelProjectBoard' })

const { isApple } = useUiEdition()

const {
  capPresales,
  capContractView,
  capFinanceOps,
  capSecret,
  capCustomerContact,
  capDeliveryManage,
  capDeliveryExec,
  capDevCode,
  canSecret,
  canPresales,
  canContract
} = useChannelPerm()

const setupRef = ref()
const router = useRouter()
const route = useRoute()

/** 点开一行 = 进项目详情（从线索到收完钱一页到底） */

const openAction = (row: ProjectBoardRow, tab: string, action?: string) =>
  router.push({ path: '/channel/project/detail', query: { id: row.opportunityId, tab, action } })

const query = reactive({
  tab: 'all',
  flag: undefined as string | undefined,
  channelPartyId: undefined as number | undefined,
  keyword: '',
  milestoneOverdue: undefined as boolean | undefined,
  /** E-20：作战预设用到的两个参数（后端已支持） */
  mine: false as boolean | undefined,
  overdueOnly: undefined as boolean | undefined,
  pageNo: 1,
  pageSize: 20
})

const loading = ref(false)
const firstLoading = ref(true)

const rows = ref<ProjectBoardRow[]>([])
const counts = ref<Record<string, number>>({})
const total = ref(0)
const channels = ref<Party[]>([])

const formRef = ref()

// 四期（W-6）：请求序号。切页签 / 搜索时快慢请求乱序返回会把列表覆盖成旧结果。
let loadSeq = 0

const load = async () => {
  const seq = ++loadSeq
  loading.value = true
  try {
    const result = await ProjectApi.getBoard({ ...query })
    if (seq !== loadSeq) return
    rows.value = result.rows || []
    counts.value = result.counts || {}
    total.value = result.total || 0
  } finally {
    if (seq === loadSeq) loading.value = false
    firstLoading.value = false
  }
}

const reload = () => {
  query.pageNo = 1
  load()
}

const switchTab = (tab: string) => {
  query.tab = tab
  reload()
}

/**
 * 九期 Phase 3：阶段页签的弹簧胶囊（仅新版渲染 .pill，老版不渲染）。
 * 选中项切换 / 页签数量变化（权限过滤）时把胶囊滑到当前项上。
 */
const tabsRef = ref<HTMLElement | null>(null)
const { update: updateTabPill, rebind: rebindTabPill } = useSpringPill(
  tabsRef,
  computed(() => query.tab)
)

const toggleFlag = (flag: string) => {
  query.flag = query.flag === flag ? undefined : flag
  reload()
}

// ---------------------------------------------------------------- E-63 列宽密度

/**
 * 紧凑 / 舒适（本机记忆）。紧凑态：
 *  - 隐藏项目名下的渠道·客户副标题、阶段下的当前里程碑小字；
 *  - 阶段条收窄、行内边距更小，一屏能多看几行。
 * 只影响展示，不改任何数据或权限。
 */
const DENSITY_KEY = 'channel-board-density-v1'
const density = ref<'comfortable' | 'compact'>(
  (localStorage.getItem(DENSITY_KEY) as 'comfortable' | 'compact') || 'comfortable'
)
watch(density, (value) => localStorage.setItem(DENSITY_KEY, value))
const compact = computed(() => density.value === 'compact')

// ---------------------------------------------------------------- E-53 行内推进阶段

/**
 * 推进成功后只补当前行：阶段文字 + 谈那一格变成「做完」。
 * 不整表重拉——重拉会让列表滚回顶部、也更慢。
 */
// ---------------------------------------------------------------- E-80 跨页勾选保持

/**
 * 勾哪些单存在本机（localStorage），key 带上「页面会话」：
 * 同一组筛选条件回来还是同一批；换筛选条件就是另一批，不互相污染。
 * 原本表格没有勾选列——这里为了让「翻页回头批量处理」真正省事才加上。
 */
/** 直接借表格现有的 ref（tableRef）做勾选回填，不额外再挂一个 ref */

const tableRef = ref()
const KEEP_KEY = 'channel-board-keep-selection-v1'
const keepIds = ref<number[]>(loadKeep())

function loadKeep(): number[] {
  try {
    const raw = localStorage.getItem(KEEP_KEY)
    const parsed = raw ? JSON.parse(raw) : []
    return Array.isArray(parsed) ? parsed.filter((item) => typeof item === 'number') : []
  } catch {
    return []
  }
}
watch(keepIds, (ids) => localStorage.setItem(KEEP_KEY, JSON.stringify(ids)), { deep: true })

/** 当前视图里还在的那几条 */
const restorableIds = computed(() =>
  rows.value.filter((row) => keepIds.value.includes(row.opportunityId))
)

/** 只把当前页勾到的合进来；取消勾选就从记忆里去掉 */
const onKeepSelection = (picked: ProjectBoardRow[]) => {
  const pageIds = new Set(rows.value.map((row) => row.opportunityId))
  const pickedIds = new Set(picked.map((row) => row.opportunityId))
  const kept = keepIds.value.filter((id) => !pageIds.has(id))
  keepIds.value = [...kept, ...pageIds].filter((id) => !pageIds.has(id) || pickedIds.has(id))
}

/** 一键带回：把还在当前视图里的几行重新勾上 */
const restoreKeep = () => {
  if (!rows.value.length) return
  nextTick(() => {
    for (const row of rows.value) {
      if (keepIds.value.includes(row.opportunityId)) tableRef.value?.toggleRowSelection?.(row, true)
    }
  })
}

const clearKeep = () => {
  keepIds.value = []
  tableRef.value?.clearSelection?.()
}

/** E-70：换完负责人，直接改本行显示，不等整页刷新 */
const onOwnerChanged = (row: ProjectBoardRow, ownerName: string, lockVersion?: number | null) => {
  row.ownerName = ownerName
  if (lockVersion) row.lockVersion = lockVersion
}
const onStageAdvanced = (row: ProjectBoardRow, payload: { stage: string; label: string }) => {
  row.stage = payload.stage
  row.stageLabel = payload.label
  if (row.segments) row.segments = { ...row.segments, talk: 'done' }
  ElMessage.success(`已推进到「${payload.label}」`)
}

// ---------------------------------------------------------------- E-49 保存视图

/** 当前套用的视图名（空 = 未套用；仅本机记忆） */
const savedViewName = ref('')
/** 给保存视图的当前状态快照 */
const viewState = computed(() => ({
  tab: query.tab,
  flag: query.flag,
  channelPartyId: query.channelPartyId,
  keyword: query.keyword,
  milestoneOverdue: query.milestoneOverdue,
  mine: query.mine,
  overdueOnly: query.overdueOnly
}))

/** 套用视图：把状态灌回 query 再重拉（不覆盖分页之外的东西） */
const applySavedView = (state: {
  tab: string
  flag?: string
  channelPartyId?: number
  keyword: string
  milestoneOverdue?: boolean
  mine?: boolean
  overdueOnly?: boolean
}) => {
  query.tab = state.tab || 'all'
  query.flag = state.flag
  query.channelPartyId = state.channelPartyId
  query.keyword = state.keyword ?? ''
  query.milestoneOverdue = state.milestoneOverdue
  query.mine = state.mine
  query.overdueOnly = state.overdueOnly
  // 预设胶囊的选中态跟着视图走：重叠的预设标亮，其余熄灭
  activePreset.value = state.overdueOnly
    ? 'overdue'
    : state.flag === 'stale-follow'
      ? 'stale'
      : state.flag === 'big-deal'
        ? 'big'
        : state.mine
          ? 'mine'
          : ''
  reload()
}

// ---------------------------------------------------------------- E-20 作战预设

/**
 * 四个高频预设，全部落成看板已有的筛选参数：
 *  - mine：只看我负责（query.mine）
 *  - overdue：逾期待催收 = 待收款页签（有合同权才出现）
 *  - stale：超 14 天未跟进（后端 flag=stale-follow）
 *  - big：大额重点单（后端 flag=big-deal，金额阈值由后端定）
 *
 * 选中的预设存 localStorage：明天打开还是这一屏。
 */
const PRESET_KEY = 'channel-board-preset-v1'

interface Preset {
  key: string
  label: string
  hint: string
  /** 需要的能力，缺一个就不出现 */
  needs?: string[]
  apply: () => void
}

const activePreset = ref<string>(localStorage.getItem(PRESET_KEY) ?? '')

const PRESETS: Preset[] = [
  {
    key: 'mine',
    label: '只看我负责',
    hint: '只列我是负责人的单',
    apply: () => {
      query.mine = !query.mine
    }
  },
  {
    key: 'overdue',
    label: '逾期待催收',
    hint: '已签合同、过了约定日期还没收的钱',
    needs: ['channel:finance:contract'],
    apply: () => {
      const on = query.tab !== 'collecting' || !query.overdueOnly
      query.tab = on ? 'collecting' : 'all'
      query.overdueOnly = on
    }
  },
  {
    key: 'stale',
    label: '超 14 天未跟进',
    hint: '两周没人碰过的单子，最怕烂在手里',
    needs: ['channel:finance:presales'],
    apply: () => {
      query.flag = query.flag === 'stale-follow' ? undefined : 'stale-follow'
    }
  },
  {
    key: 'big',
    label: '大额重点单',
    hint: '合同额排前列的单子，先盯这些',
    apply: () => {
      query.flag = query.flag === 'big-deal' ? undefined : 'big-deal'
    }
  }
]

const visiblePresets = computed(() =>
  PRESETS.filter(
    (preset) =>
      !preset.needs?.length ||
      preset.needs.some((perm) =>
        perm === 'channel:finance:contract'
          ? capContractView.value
          : perm === 'channel:finance:presales'
            ? capPresales.value
            : checkPermi([perm])
      )
  ).map((preset) => ({
    ...preset,
    // 条数用当前 counts 里对应的口径；我的 / 大额没有单独计数就不显示数字
    count:
      preset.key === 'overdue'
        ? (counts.value.overdue ?? 0)
        : preset.key === 'stale'
          ? (counts.value.stale ?? 0)
          : preset.key === 'big'
            ? (counts.value.big ?? 0)
            : null
  }))
)

const applyPreset = (preset: Preset) => {
  const turningOn = activePreset.value !== preset.key
  // 先清掉上一个预设留下的标记，再应用新的
  if (activePreset.value && activePreset.value !== preset.key) resetPreset(activePreset.value)
  preset.apply()
  activePreset.value = turningOn ? preset.key : ''
  localStorage.setItem(PRESET_KEY, activePreset.value)
  reload()
}

/** 关掉某个预设留下的查询参数 */
const resetPreset = (key: string) => {
  if (key === 'mine') query.mine = false
  if (key === 'overdue') query.overdueOnly = false
  if (key === 'stale' || key === 'big') query.flag = undefined
}

/** 只看里程碑超期的行 */
const toggleMilestoneOverdue = () => {
  query.milestoneOverdue = query.milestoneOverdue ? undefined : true
  reload()
}

/**
 * 三期 §3.3：阶段视图按能力过滤。
 *  - 在谈 / 丢单：只有售前可见（财务、PM、实施、研发看不到这两个售前 Tab）
 *  - 已签待交付：售前 / 交付管理 / 财务经办
 *  - 交付中：售前 / 交付管理 / 交付执行 / 研发
 *  - 待收款 / 已结清：需要合同查看能力
 */
const TAB_RULES: Record<string, () => boolean> = {
  all: () => true,
  talking: () => capPresales.value,
  pending_contract: () => capPresales.value || capContractView.value || capFinanceOps.value,
  lost: () => capPresales.value,
  signed: () => capPresales.value || capDeliveryManage.value || capFinanceOps.value,
  delivering: () =>
    capPresales.value || capDeliveryManage.value || capDeliveryExec.value || capDevCode.value,
  collecting: () => capContractView.value,
  settled: () => capContractView.value
}

const visibleTabs = computed(() => TABS.filter((tab) => TAB_RULES[tab.key]?.() ?? true))

/** 页签数量变化（权限过滤 / 登录人切换）后重新绑定胶囊尺寸观察并对齐位置 */
watch(visibleTabs, () =>
  nextTick(() => {
    updateTabPill()
    rebindTabPill()
  })
)

/** 三期 §3.3：搜索框文案按能力（没售前权就别提「渠道」） */
const searchPlaceholder = computed(() => {
  if (capPresales.value) return '搜索项目 / 客户'
  if (capCustomerContact.value) return '搜索项目 / 客户'
  return '搜索项目名称'
})
const visibleSegments = computed(() =>
  SEGMENTS.filter((step) => {
    if (step.key === 'talk') return capPresales.value
    if (step.key === 'sign' || step.key === 'collect') return capContractView.value
    return true
  })
)

/**
 * 三期 §3.3：打开页面自动落到「该角色的核心业务 Tab」。
 * 纯交付/研发默认交付中，纯财务默认待收款，售前保持全部。
 */
let firstTabResolved = false
watch(
  visibleTabs,
  (tabs) => {
    const keys = tabs.map((tab) => tab.key)
    if (keys.includes(query.tab)) return
    const preferred = capPresales.value
      ? 'all'
      : capFinanceOps.value && !capDeliveryManage.value
        ? 'collecting'
        : capDeliveryExec.value || capDevCode.value
          ? 'delivering'
          : keys[0]
    query.tab = keys.includes(preferred) ? preferred : (keys[0] ?? 'all')
    // 四期（W-6）：首屏由 onMounted 统一请求一次；这里只在「角色切换导致页签变化」时才刷新，
    // 原来 immediate:true 会和 onMounted 各请求一遍。
    if (firstTabResolved) reload()
    firstTabResolved = true
  },
  { immediate: true }
)

const loadChannels = async () => {
  if (!canPresales.value) return
  try {
    const page = await PartyApi.getPartyPage({ pageNo: 1, pageSize: 200 })
    channels.value = (page.list || []).filter((item) => item.kind === 'channel')
  } catch {
    channels.value = []
  }
}

const openForm = (type: 'create' | 'update', id?: number) => formRef.value?.open(type, id)

/** 更新进度：按商机找到本项目，打开里程碑进度抽屉（取不到就退回项目详情交付页签） */
const milestoneProgressRef = ref()
const openMilestoneProgress = (row: ProjectBoardRow) => {
  milestoneProgressRef.value?.open({ opportunityId: row.opportunityId, name: row.name })
}

// ---------------------------------------------------------------- 右侧速览 + J/K 切单

const peekRowId = ref<number | null>(null)
/** 窄屏（< 1100px）不并排收列，改用抽屉；宽度变化实时跟随 */
const { width: windowWidth } = useWindowSize()
const isNarrowScreen = computed(() => (windowWidth.value ?? 1440) < 1100)
/** 分栏打开：只有宽屏且选中某一行才算，这时左表收成 3 列 */
const isSplitOpen = computed(() => !!peekRowId.value && !isNarrowScreen.value)
/** V-01：中屏（< 1280）收起「还欠 / 最近跟进」两列，保证「下一步」与操作列完整可见 */
const isTight = computed(() => (windowWidth.value ?? 1440) < 1280)
/** 表格 ref 提前声明：E-80 勾选回填要借它（下方 P-04 分栏逻辑也用） */
const peekIndex = computed(() =>
  rows.value.findIndex((row) => row.opportunityId === peekRowId.value)
)
const peekRow = computed<ProjectBoardRow | null>(() => rows.value[peekIndex.value] ?? null)
const peekPosition = computed(() => ({
  index: Math.max(peekIndex.value, 0),
  total: rows.value.length
}))

const rowClassName = ({ row }: { row: ProjectBoardRow }) =>
  row.opportunityId === peekRowId.value ? 'board-row is-peeked' : 'board-row'

/** 点行空白处：打开 / 切换右侧速览，并把命中行高亮出来 */
const openPeek = (row: ProjectBoardRow) => {
  peekRowId.value = row.opportunityId
  tableRef.value?.setCurrentRow?.(row)
}

const closePeek = () => {
  peekRowId.value = null
  tableRef.value?.setCurrentRow?.(undefined)
}

/** J / ↓ 下一单，K / ↑ 上一单；到头了就换页（不离开筛选条件） */
const stepPeek = async (delta: number) => {
  const current = peekIndex.value
  if (current < 0) return
  const next = rows.value[current + delta]
  if (next) {
    openPeek(next)
    nextTick(() => scrollToPeeked())
    return
  }
  const nextPage = query.pageNo + delta
  const pageCount = Math.max(1, Math.ceil(total.value / query.pageSize))
  if (nextPage < 1 || nextPage > pageCount) return
  query.pageNo = nextPage
  await load()
  const landing = delta > 0 ? rows.value[0] : rows.value[rows.value.length - 1]
  if (landing) {
    openPeek(landing)
    nextTick(() => scrollToPeeked())
  }
}

/** 切到的那一行滚进可视区，列表滚动条位置其余不变 */
const scrollToPeeked = () => {
  const el = document.querySelector<HTMLElement>('.board-table .board-row.is-peeked')
  el?.scrollIntoView({ block: 'nearest' })
}

/** 速览里记了一句跟进：刷新右侧，同时把列表的「最近跟进」也换成今天 */
const onPeekSaved = (payload: { opportunityId: number; content: string }) => {
  const index = rows.value.findIndex((row) => row.opportunityId === payload.opportunityId)
  if (index >= 0) {
    rows.value[index] = { ...rows.value[index], lastFollowUpTime: Date.now() }
  }
}

/**
 * 看板快捷键：J / ↓ 下一单、K / ↑ 上一单、Esc 关速览、/ 聚焦搜索、N 新建、Ctrl/⌘K 命令台、? 速查。
 * 输入框、弹层里一律不响应，免得打字打到一半被切走。
 */
/**
 * E-22 看板键盘流：
 *   J/K 切单（速览打开时）、Shift+J/K 跨页切单、Enter 打开速览那一单的整页详情、
 *   G 开头连按 T/C/D/S 跳阶段页签（T 在谈、C 待收款、D 交付中、S 已结清，没有就忽略）、
 *   Esc 先关速览、再清预设；? 弹出速查。输入框 / 弹层里一律不响应。
 */
const CHORD_TIMEOUT = 900
let chordTimer: ReturnType<typeof setTimeout> | undefined
const chordPending = ref('')

const jumpTab = (key: string) => {
  const MEMBERS: Record<string, string[]> = {
    t: ['talking'],
    c: ['collecting'],
    d: ['delivering', 'signed'],
    s: ['settled']
  }
  const keys = MEMBERS[key] ?? []
  const target = visibleTabs.value.find((tab) => keys.includes(tab.key))
  if (!target) return false
  switchTab(target.key)
  return true
}

const onBoardKeydown = (event: KeyboardEvent) => {
  if (event.metaKey || event.ctrlKey || event.altKey) return
  const target = event.target as HTMLElement | null
  const typing =
    !!target &&
    (target.tagName === 'INPUT' ||
      target.tagName === 'TEXTAREA' ||
      target.isContentEditable ||
      !!target.closest('.el-dialog, .el-drawer, .el-picker-panel, .el-select-dropdown'))
  if (typing) return
  const key = event.key
  const lower = key.toLowerCase()

  // G 之后的一键：跳阶段页签
  if (chordPending.value === 'g') {
    clearTimeout(chordTimer)
    chordPending.value = ''
    if ('tcds'.includes(lower)) {
      event.preventDefault()
      jumpTab(lower)
      return
    }
  }

  if (key === 'g' || key === 'G') {
    event.preventDefault()
    chordPending.value = 'g'
    chordTimer = setTimeout(() => (chordPending.value = ''), CHORD_TIMEOUT)
    return
  }

  if (
    key === 'j' ||
    key === 'J' ||
    key === 'ArrowDown' ||
    key === 'k' ||
    key === 'K' ||
    key === 'ArrowUp'
  ) {
    event.preventDefault()
    if (!peekRowId.value) return
    const delta = key === 'j' || key === 'J' || key === 'ArrowDown' ? 1 : -1
    if (event.shiftKey) {
      // Shift + J/K：直接跨页，不用按到底再翻
      stepPeekPage(delta)
      return
    }
    stepPeek(delta)
  } else if (key === 'Enter' && peekRowId.value) {
    event.preventDefault()
    router.push({ path: '/channel/project/detail', query: { id: peekRowId.value } })
  } else if (key === 'Escape') {
    event.preventDefault()
    if (peekRowId.value) {
      closePeek()
    } else if (activePreset.value) {
      resetPreset(activePreset.value)
      activePreset.value = ''
      localStorage.setItem(PRESET_KEY, '')
      reload()
    }
  } else if (key === '/' || (lower === 'n' && checkPermi(['channel:opportunity:create']))) {
    event.preventDefault()
    if (key === '/') focusSearch()
    else openForm('create')
  } else if (lower === 'p') {
    const big = visiblePresets.value.find((preset) => preset.key === 'big')
    if (big) {
      event.preventDefault()
      applyPreset(big)
    }
  } else if (key === '?') {
    event.preventDefault()
    shortcutsVisible.value = true
  }
}

/** Shift + J/K：整页翻（并落在新页的第一/最后一行上） */
const stepPeekPage = (delta: number) => {
  const pageCount = Math.max(1, Math.ceil(total.value / query.pageSize))
  const nextPage = query.pageNo + delta
  if (nextPage < 1 || nextPage > pageCount) return
  query.pageNo = nextPage
  load().then(() => {
    const landing = delta > 0 ? rows.value[0] : rows.value[rows.value.length - 1]
    if (landing) {
      openPeek(landing)
      nextTick(() => scrollToPeeked())
    }
  })
}

const shortcutsVisible = ref(false)
const boardShortcuts = computed(() => [
  { keys: 'J / ↓', text: '下一单（速览打开时）' },
  { keys: 'K / ↑', text: '上一单（速览打开时）' },
  { keys: 'Shift + J / K', text: '整页翻上 / 下一批' },
  { keys: 'Enter', text: '打开速览那一单的整页详情' },
  { keys: 'G 再 T / C / D / S', text: '跳到在谈 / 待收款 / 交付中 / 已结清' },
  { keys: 'Esc', text: '先关速览，再清掉作战预设' },
  { keys: '/', text: '聚焦搜索' },
  { keys: 'P', text: '切「大额重点单」预设' },
  { keys: 'N', text: checkPermi(['channel:opportunity:create']) ? '新建项目' : '（无权限）' },
  { keys: isMac ? '⌘K' : 'Ctrl K', text: '打开命令台' },
  { keys: '?', text: '看这张速查' }
])
const isMac = /Mac|iPhone|iPad/.test(navigator.platform || navigator.userAgent)

/**
 * 行内直改「下一步 / 计划跟进」保存成功：只补当前行，不整表重拉。
 * 整表重拉会把列表滚动条和分页跳回去，商务连改三行就得重新找位置。
 */
const onQuickFollowSaved = (payload: {
  opportunityId: number
  nextAction: string | null
  nextFollowUpDate: string | null
}) => {
  applyQuickFollowPatch(rows.value, payload.opportunityId, payload)
  ElMessage.success('已保存，顺手记了一条跟进')
}

/** 点开一行 = 进项目详情（从线索到收完钱一页到底） */
const openDetail = (row: ProjectBoardRow) => {
  router.push({ path: '/channel/project/detail', query: { id: row.opportunityId } })
}

onMounted(() => {
  loadChannels()
  load()
  // 命令台跳过来时带 action=create：看板自己把建单抽屉打开，不必再让用户找按钮
  if (String(route.query.action ?? '') === 'create') {
    const { action: _action, focus: _focus, ...rest } = route.query
    router.replace({ path: route.path, query: rest })
    nextTick(() => openForm('create'))
  }
  if (String(route.query.focus ?? '') === '1') {
    nextTick(() => {
      const input = document.querySelector<HTMLInputElement>('.board-filters .el-input__inner')
      input?.focus()
    })
  }
  // 命令台「跳到逾期未收」：跳过来后由事件把焦点交给搜索框
  window.addEventListener(FOCUS_BOARD_SEARCH, focusSearch)
  window.addEventListener('keydown', onBoardKeydown)
})

const focusSearch = () => {
  const input = document.querySelector<HTMLInputElement>('.board-filters .el-input__inner')
  input?.focus()
}

onUnmounted(() => {
  window.removeEventListener(FOCUS_BOARD_SEARCH, focusSearch)
  window.removeEventListener('keydown', onBoardKeydown)
})

/** P1-12：整页都是已结清（无任何可写动作）时，操作列整列为空就干脆隐藏 */
const showOpsColumn = computed(() => rows.value.some((r: any) => r.tab !== 'settled'))
</script>

<style scoped lang="scss">
/* P-05：一行抬头 —— 左：下划线页签；右：新建项目 */
.board-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  border-bottom: 1px solid var(--el-border-color-lighter);

  &__new {
    flex: none;
    height: 30px;
    margin-bottom: 6px;
  }
}

/* E-63：紧凑 / 舒适切换 + 紧凑态收行高（R-02：收进筛选条右端） */
.board-density {
  display: inline-flex;
  gap: 2px;
  padding: 2px;
  background: var(--el-fill-color-light);
  border-radius: 6px;

  button {
    height: 22px;
    padding: 0 8px;
    font-size: 12px;
    color: var(--el-text-color-regular);
    background: transparent;
    border: none;
    border-radius: 4px;
    cursor: pointer;

    &.is-active {
      color: var(--el-color-primary);
      background: var(--el-bg-color);
      font-weight: 500;
    }
  }
}

.board-table.is-compact {
  :deep(.el-table__cell) {
    padding: 5px 0;
  }

  :deep(th.el-table__cell) {
    height: 32px;
    padding: 4px 0;
  }

  .segments {
    width: 140px;
  }
}

/* V-01：页签单行，放不下就横向滚动，绝不折成两行 */
.board-tabs {
  display: flex;
  flex-wrap: nowrap;
  align-items: center;
  gap: 2px;
  min-width: 0;
  overflow-x: auto;
  scrollbar-width: none;

  &::-webkit-scrollbar {
    display: none;
  }
}

.board-tab {
  position: relative;
  height: 38px;
  padding: 0 12px;
  font-size: 14px;
  color: var(--el-text-color-regular);
  background: none;
  border: none;
  border-bottom: 2px solid transparent;
  cursor: pointer;

  &:hover {
    color: var(--el-color-primary);
  }

  &.is-active {
    color: var(--el-color-primary);
    font-weight: 600;
    border-bottom-color: var(--el-color-primary);
  }
  &__count {
    margin-left: 4px;
    font-variant-numeric: tabular-nums;
    color: var(--el-text-color-secondary);
  }

  &__badge {
    margin-left: 6px;
    padding: 0 6px;
    font-size: 12px;
    line-height: 18px;
    color: var(--el-color-danger);
    background: var(--el-color-danger-light-9);
    border-radius: 9px;
  }
}

/* E-20：作战预设胶囊（带条数），R-02：不再单占一行，与筛选同排 */
.preset {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 26px;
  padding: 0 10px;
  font-size: 12px;
  color: var(--el-text-color-regular);
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 13px;
  cursor: pointer;
  white-space: nowrap;

  &:hover {
    color: var(--el-color-primary);
    border-color: var(--el-color-primary-light-5);
  }

  &.is-active {
    color: var(--el-color-primary);
    background: var(--el-color-primary-light-9);
    border-color: var(--el-color-primary-light-5);
  }

  &__count {
    font-size: 11px;
    line-height: 16px;
    padding: 0 5px;
    border-radius: 8px;
    color: var(--el-text-color-secondary);
    background: var(--el-fill-color-light);
    font-variant-numeric: tabular-nums;
  }

  &.is-active &__count {
    color: var(--el-color-primary);
    background: var(--el-bg-color);
  }
}

/* P-04：经典老版筛选行保持 HEAD 观感——单行不换行、放不下时横向滚动且隐藏滚动条 */
.board-filters {
  display: flex;
  flex-wrap: nowrap;
  align-items: center;
  gap: 6px;
  margin: 8px 0 10px;
  overflow-x: auto;
  scrollbar-width: none;

  &::-webkit-scrollbar {
    display: none;
  }

  > * {
    flex: none;
  }

  :deep(.el-select__wrapper),
  :deep(.el-input__wrapper) {
    min-height: 30px;
    border-radius: 6px;
  }

  &__label {
    font-size: 13px;
    color: var(--el-text-color-secondary);
  }
}

/* 新版：筛选行 1440px 放不下时允许换行，右端搜索不被裁切（仅 liquid） */
html[data-ui-edition='liquid'] .board-filters {
  flex-wrap: wrap;
  overflow-x: visible;
}

/* P-05：筛选控件统一 30px 高、6px 圆角；选中用 1px 主色边 + 浅蓝底，不再用圆滚滚药丸 */
.board-chip {
  height: 30px;
  padding: 0 12px;
  font-size: 13px;
  color: var(--el-text-color-regular);
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  cursor: pointer;

  &:hover {
    color: var(--el-color-primary);
    border-color: var(--el-color-primary-light-5);
  }

  &.is-active {
    color: var(--el-color-primary);
    background: var(--el-color-primary-light-9);
    border-color: var(--el-color-primary);
  }
}

.board-help {
  flex: none;
  width: 28px;
  height: 28px;
  font-size: 14px;
  color: var(--el-text-color-secondary);
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  cursor: pointer;

  &:hover {
    color: var(--el-color-primary);
    border-color: var(--el-color-primary-light-5);
  }
}

.board-table {
  :deep(.el-table__row) {
    cursor: pointer;
  }

  /* V-01 复评：固定列左边界改用 1px 细线 + 极浅投影，不再用深灰硬线 */
  :deep(.el-table-fixed-column--right.is-first-column::before),
  :deep(.el-table-fixed-column--right.is-last-column::after) {
    box-shadow: none;
  }

  :deep(.el-table-fixed-column--right) {
    border-left: 1px solid var(--el-border-color-lighter);
  }
}

/* V-01 复评：搜索框默认 168px（1440px 下不再把右端裁掉），放得下时给足 200px */
.board-filters__search {
  width: 200px;
  flex: none;
}

/* 新版：窄屏先收成 168px，1600px 以上再给足 200px（仅 liquid，老版固定 200px） */
html[data-ui-edition='liquid'] .board-filters__search {
  width: 168px;

  @media (width >= 1600px) {
    width: 200px;
  }
}

.proj-name {
  font-weight: 600;
  color: var(--el-color-primary);
}

.proj-owner {
  margin: 2px 0 3px;
}

.proj-sub {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.segments {
  display: flex;
  gap: 3px;
  width: 180px;
  max-width: 100%;
}

.segment {
  flex: 1;
  height: 6px;
  border-radius: 3px;
  background: var(--el-fill-color-dark);

  &.is-done {
    background: var(--el-color-success);
  }

  &.is-doing {
    background: var(--el-color-primary);
  }

  &.is-stuck {
    background: var(--el-color-danger);
  }
}

/* 七期 A-05：阶段胶囊（微进度环 + 0.5px 丝绒描边，22px 高） */
.stage-pill {
  display: inline-flex;
  gap: 5px;
  align-items: center;
  max-width: 100%;
  height: 22px;
  padding: 0 8.5px;
  font-size: 11.5px;
  font-weight: 500;
  line-height: 1;
  border: 0.5px solid transparent;
  border-radius: 999px;
}

.stage-pill__text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.stage-pill.is-cobalt {
  color: var(--ap-cobalt, var(--el-color-primary));
  background: var(--ap-cobalt-bg, var(--el-color-primary-light-9));
  border-color: var(--ap-cobalt-bd, transparent);
}

.stage-pill.is-amber {
  color: var(--ap-amber, var(--el-color-warning-dark-2));
  background: var(--ap-amber-bg, var(--el-color-warning-light-9));
  border-color: var(--ap-amber-bd, transparent);
}

.stage-pill.is-emerald {
  color: var(--ap-emerald, var(--el-color-success-dark-2));
  background: var(--ap-emerald-bg, var(--el-color-success-light-9));
  border-color: var(--ap-emerald-bd, transparent);
}

.stage-pill.is-ruby {
  color: var(--ap-ruby, var(--el-color-danger));
  background: var(--ap-ruby-bg, var(--el-color-danger-light-9));
  border-color: var(--ap-ruby-bd, transparent);
}

.stage-text {
  margin-top: 4px;
  font-size: 12px;
  color: var(--el-text-color-regular);
}

.stage-milestone {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.stuck {
  font-size: 13px;

  &.is-danger {
    color: var(--el-color-danger);
  }

  &.is-warning {
    color: var(--el-color-warning-dark-2);
  }

  &.is-muted {
    color: var(--el-text-color-secondary);
  }
}

.is-danger {
  color: var(--el-color-danger);
}

.next-action {
  font-size: 13px;
}

.next-date {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

/* E-03：列表 + 右侧速览并排；窄屏只留列表（点行直接进详情） */
.board-split {
  display: flex;
  align-items: flex-start;
  gap: 12px;

  .board-table-wrap {
    flex: 1;
    min-width: 0;
  }

  .board-table,
  .el-skeleton {
    flex: 1;
    min-width: 0;
  }
}

/* P-04：右栏速览固定 440px、吸附一屏内独立滚动 */
.board-split :deep(.peek) {
  flex: 0 0 440px;
  position: sticky;
  top: 12px;
  max-height: calc(100vh - 110px);
  overflow-y: auto;
}

.chord-hint {
  margin-bottom: 8px;
  padding: 4px 8px;
  font-size: 12px;
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  border-radius: 4px;
}

.chord-hint + .shortcut-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.shortcut-list__row {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 13px;
  color: var(--el-text-color-regular);
}

.shortcut-list__key {
  min-width: 64px;
  padding: 0 6px;
  font-family: inherit;
  font-size: 12px;
  line-height: 20px;
  text-align: center;
  color: var(--el-text-color-secondary);
  background: var(--el-fill-color-light);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 4px;
}

/* 列表收敛：三列钱各自右对齐；「卡在哪」一行省略 */
.proj-muted {
  color: var(--el-text-color-secondary);
}

.proj-received {
  color: var(--el-color-success);
}

/* E-04：金额 + 刻度条上下叠；金额仍右对齐、等宽数字；给刻度条留一点空气 */
.money-cell {
  display: flex;
  flex-direction: column;
  align-items: stretch;
  gap: 2px;

  &__row {
    display: flex;
    align-items: baseline;
    justify-content: flex-end;
    gap: 2px;
    font-size: 13px;
    font-variant-numeric: tabular-nums;
    white-space: nowrap;
  }

  &__amount {
    color: var(--el-text-color-primary);

    &.is-ok {
      color: var(--el-color-success);
    }

    &.is-danger {
      color: var(--el-color-danger);
    }
  }

  &__sep {
    color: var(--el-text-color-placeholder);
  }
}

.proj-owed {
  color: var(--el-color-danger);
}

/* V-01：中文不许被压成一字一行的竖排；一律单行省略，完整内容走 tooltip */
.stage-text,
.stage-milestone,
.stuck,
.next-action {
  display: block;
  max-width: 100%;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* R1-09：新版「卡在哪」允许折两行，不再把半句话截成省略号（经典老版保持单行省略不变） */
html[data-ui-edition='liquid'] .el-table .cell .stuck {
  display: -webkit-box;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
  line-height: 1.35;
  white-space: normal;
  overflow: hidden;
}

.proj-ellipsis {
  display: inline-block;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* R-02：预设与后面的筛选之间的细分隔 */
.board-filters__sep {
  width: 1px;
  height: 16px;
  background: var(--el-border-color-lighter);
}

/* ------------------------------------------------------------------ */
/* 九期 Phase 3：项目看板 LiquidGlass 令牌体系（classic 老版零污染）    */
/* ------------------------------------------------------------------ */

/* 抬头：页签改柔和玻璃分段栏 + 弹簧胶囊，不再用下划线 */
html[data-ui-edition='liquid'] .board-head {
  border-bottom: 0;
}

html[data-ui-edition='liquid'] .board-tabs.liquid-seg {
  position: relative;
  gap: 2px;
  padding: 3px;
  overflow-x: auto;
  background: var(--trk);
  border-radius: 10px;
}

html[data-ui-edition='liquid'] .board-tabs.liquid-seg > .pill {
  position: absolute;
  top: 0;
  left: 0;
  z-index: 0;
  border-radius: 8px;
  background: var(--pill);
  box-shadow: var(--pillsh);
  pointer-events: none;
  transition:
    transform calc(440ms / var(--speed)) cubic-bezier(0.3, 1.1, 0.4, 1),
    width calc(440ms / var(--speed)) cubic-bezier(0.3, 1.1, 0.4, 1),
    height calc(300ms / var(--speed));
}

html[data-ui-edition='liquid'] .board-tabs.liquid-seg .board-tab {
  z-index: 1;
  flex: none;
  height: 30px;
  padding: 0 12px;
  font-size: 13px;
  font-weight: 500;
  color: var(--tx2);
  white-space: nowrap;
  border-bottom: 0;
  border-radius: 8px;
}

html[data-ui-edition='liquid'] .board-tabs.liquid-seg .board-tab:hover {
  color: var(--tx);
}

html[data-ui-edition='liquid'] .board-tabs.liquid-seg .board-tab.is-active {
  font-weight: 600;
  color: var(--tx);
  border-bottom-color: transparent;
}

html[data-ui-edition='liquid'] .board-tabs.liquid-seg .board-tab__count {
  color: var(--tx3);
}

html[data-ui-edition='liquid'] .board-tabs.liquid-seg .board-tab__badge {
  color: var(--bad);
  background: var(--bad-s);
}

/* 筛选条：芯片走单色描边 + 浅槽，不再是蓝底药丸 */
html[data-ui-edition='liquid'] .board-chip,
html[data-ui-edition='liquid'] .preset,
html[data-ui-edition='liquid'] .board-help {
  color: var(--tx2);
  background: var(--inp-bg);
  border: 1px solid var(--line2);
  border-radius: var(--rc);
}

html[data-ui-edition='liquid'] .board-chip:hover,
html[data-ui-edition='liquid'] .preset:hover,
html[data-ui-edition='liquid'] .board-help:hover {
  color: var(--tx);
  border-color: var(--ink-ctl);
}

html[data-ui-edition='liquid'] .board-chip.is-active,
html[data-ui-edition='liquid'] .preset.is-active {
  color: var(--tx);
  background: var(--ink-ctl-s2);
  border-color: var(--ink-ctl);
}

html[data-ui-edition='liquid'] .preset__count {
  color: var(--tx3);
  background: var(--trk);
}

html[data-ui-edition='liquid'] .preset.is-active .preset__count {
  color: var(--ink-ctl-tx);
  background: var(--ink-ctl);
}

/* 密度切换：浅槽 + 单色选中 */
html[data-ui-edition='liquid'] .board-density {
  background: var(--trk);
  border-radius: 8px;
}

html[data-ui-edition='liquid'] .board-density button {
  color: var(--tx2);
  border-radius: 6px;
}

html[data-ui-edition='liquid'] .board-density button.is-active {
  font-weight: 600;
  color: var(--tx);
  background: var(--pill);
  box-shadow: var(--pillsh);
}

/* 表格：文字色与分隔线统一走 LiquidGlass 令牌；金额等宽右对齐 */
html[data-ui-edition='liquid'] .board-table :deep(.cell) {
  color: var(--tx);
}

html[data-ui-edition='liquid'] .board-table :deep(th.el-table__cell .cell) {
  color: var(--tx3);
  white-space: nowrap;
}

html[data-ui-edition='liquid'] .proj-name {
  font-weight: 600;
  color: var(--tx);
}

html[data-ui-edition='liquid'] .proj-sub,
html[data-ui-edition='liquid'] .stage-milestone,
html[data-ui-edition='liquid'] .proj-muted {
  color: var(--tx3);
}

html[data-ui-edition='liquid'] .money-cell__row,
html[data-ui-edition='liquid'] .money-cell__amount,
html[data-ui-edition='liquid'] .proj-owed {
  font-variant-numeric: tabular-nums;
  font-feature-settings: 'tnum' 1;
}

html[data-ui-edition='liquid'] .money-cell__amount {
  color: var(--tx);
}

html[data-ui-edition='liquid'] .money-cell__amount.is-ok {
  color: var(--ok);
}

html[data-ui-edition='liquid'] .money-cell__amount.is-danger,
html[data-ui-edition='liquid'] .proj-owed {
  color: var(--bad);
}

/* 阶段胶囊：单色 / 语义分层，不套高饱和底色 */
html[data-ui-edition='liquid'] .stage-pill {
  border: 0;
}

html[data-ui-edition='liquid'] .stage-pill.is-cobalt {
  color: var(--ac);
  background: var(--ac-s);
}

html[data-ui-edition='liquid'] .stage-pill.is-amber {
  color: var(--warn);
  background: var(--warn-s);
}

html[data-ui-edition='liquid'] .stage-pill.is-emerald {
  color: var(--ok);
  background: var(--ok-s);
}

html[data-ui-edition='liquid'] .stage-pill.is-ruby {
  color: var(--bad);
  background: var(--bad-s);
}

html[data-ui-edition='liquid'] .stage-text {
  color: var(--tx2);
}

html[data-ui-edition='liquid'] .stuck.is-danger,
html[data-ui-edition='liquid'] .is-danger {
  color: var(--bad);
}

html[data-ui-edition='liquid'] .stuck.is-warning {
  color: var(--warn);
}

html[data-ui-edition='liquid'] .stuck.is-muted {
  color: var(--tx3);
}

/* 主表格外容器：新版挂 data-glass="table" + .cd 承担低折射高可读玻璃底，圆角走 --r */
html[data-ui-edition='liquid'] .board-table-wrap {
  background: transparent;
  border-radius: var(--r);
}

@media (prefers-reduced-motion: reduce) {
  html[data-ui-edition='liquid'] .board-tabs.liquid-seg > .pill {
    transition: none;
  }
}
</style>
