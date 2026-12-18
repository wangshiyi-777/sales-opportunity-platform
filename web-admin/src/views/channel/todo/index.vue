<template>
  <ContentWrap>
    <MyDigestStrip v-if="!isClassic" />
    <div class="todo-head">
      <el-radio-group v-model="activeKind" size="small">
        <el-radio-button value="">全部（{{ risks.length }}）</el-radio-button>
        <el-radio-button v-for="item in chips" :key="item.kind" :value="item.kind">
          {{ item.label }}（{{ item.count }}）
        </el-radio-button>
      </el-radio-group>
      <div class="todo-head__right">
        <el-checkbox v-model="showSnoozed" @change="loadSnoozed">看已静默的</el-checkbox>
        <PushEndpointPopover v-if="!isClassic" />
        <RoleGroupPushPopover v-if="!isClassic && checkPermi(['channel:reminder-rule:update'])" />
        <el-button plain @click="settingsRef.open()"
          ><Icon icon="ep:setting" class="mr-5px" /> 提醒设置</el-button
        >
      </div>
    </div>

    <!-- 顺延过的待办在这里点完就不会马上回来：给一句「明天几点能看到它」，免得以为弄丢了 -->
    <div v-if="showSnoozed && snoozed.length" class="todo-snooze-hint">
      顺延或「不再提醒」的待办不会从列表消失，会在这里留着；到日子后自动回到上面的待办里。
    </div>
    <el-table v-if="showSnoozed" :data="snoozed" stripe>
      <el-table-column label="类型" width="160">
        <template #default="{ row }">
          {{ metaLabel(row.kind) }}
          <!-- 是哪一件事：满屏「还款承诺到期」看不出是哪家渠道、哪一期 -->
          <div v-if="row.title" class="todo-item__title-sub">{{ row.title }}</div>
          <div v-else-if="row.stale" class="todo-item__title-sub">情况已变（原标题找不回来了）</div>
        </template>
      </el-table-column>
      <el-table-column label="静默到" width="160">
        <template #default="{ row }">
          <!-- 顺延的会写明还剩几天；「不再提醒」是永久关掉，容易一关就忘，单独标一句 -->
          <template v-if="row.untilDate">
            {{ row.untilDate }}
            <span v-if="snoozeLeft(row.untilDate) !== null" class="todo-item__snooze">
              {{
                snoozeLeft(row.untilDate)! <= 0
                  ? '今天恢复'
                  : `${snoozeLeft(row.untilDate)} 天后恢复`
              }}
            </span>
          </template>
          <template v-else>
            <span class="todo-item__snooze is-forever">不再提醒</span>
          </template>
        </template>
      </el-table-column>
      <el-table-column label="操作" align="center" width="120">
        <template #default="{ row }">
          <el-button link type="primary" @click="resume(row)">恢复</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-skeleton v-else-if="firstLoading" :rows="8" animated />
    <div v-else v-loading="loading" class="todo-list">
      <el-empty v-if="!filtered.length" description="没有要处理的事，安心推进。" />
      <div v-for="(risk, index) in filtered" :key="index" class="todo-item">
        <el-tag size="small" :type="tagType(risk.kind) as any">{{ metaLabel(risk.kind) }}</el-tag>
        <div class="todo-item__body">
          <div class="todo-item__title">{{ risk.title }}</div>
          <div class="todo-item__meta">
            <span v-if="risk.dueTime">到期 {{ formatDateTime(risk.dueTime) }}</span>
            <span v-if="remainDays(risk.dueTime) !== null">
              {{
                remainDays(risk.dueTime)! < 0
                  ? `逾期 ${-remainDays(risk.dueTime)!} 天`
                  : `还剩 ${remainDays(risk.dueTime)} 天`
              }}
            </span>
            <!-- 和工作台一致：这单晾了多久、上次怎么联系的，逐条待办里也能看到 -->
            <span v-if="risk.daysSinceProgress != null && risk.daysSinceProgress >= 14"
              >{{ risk.daysSinceProgress }} 天没动</span
            >
            <span v-if="risk.lastTouchSummary">{{ risk.lastTouchSummary }}</span>
            <!-- 还差多少钱才收完：只给收款类（服务端算好的期次剩余），平时不占版面 -->
            <span v-if="outstanding(risk)" class="todo-item__amount"
              >还差 {{ formatWan(outstanding(risk)) }}</span
            >
          </div>
        </div>
        <el-button v-if="action(risk.kind)" link type="primary" @click="handleRisk(risk)">{{
          action(risk.kind)?.label
        }}</el-button>
        <el-dropdown @command="(cmd: string) => snooze(risk, cmd)">
          <el-button link size="small"
            >稍后 / 不再提醒<Icon icon="ep:arrow-down" class="ml-5px"
          /></el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="3">3 天后</el-dropdown-item>
              <el-dropdown-item command="7">7 天后</el-dropdown-item>
              <el-dropdown-item command="month">到月底</el-dropdown-item>
              <el-dropdown-item command="never" divided>不再提醒这件事</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
    </div>
  </ContentWrap>

  <TodoSettingsDrawer ref="settingsRef" @changed="load" />
  <CollectionLogDialog ref="collectionRef" @success="load" />
</template>

<script setup lang="ts">
import { TaskApi, type ChannelRisk } from '@/api/channel/task'
import { formatDateTime, formatWan } from '../components/useChannelFormat'
import { OpportunityApi } from '@/api/channel/opportunity'
import { RISK_ACTIONS, RISK_META, riskOutstanding } from '../components/riskActions'
import TodoSettingsDrawer from './TodoSettingsDrawer.vue'
import { openProjectDetail } from '../components/useOpenProject'
import CollectionLogDialog from '../debt/CollectionLogDialog.vue'
import { CHANNEL_DATA_CHANGED } from '../components/agent/useAgentContext'
import { useRouter } from 'vue-router'
import { useRoute } from 'vue-router'
import { useUiEdition } from '@/hooks/web/useUiEdition'
import { checkPermi } from '@/utils/permission'
import MyDigestStrip from './components/MyDigestStrip.vue'
import PushEndpointPopover from './components/PushEndpointPopover.vue'
import RoleGroupPushPopover from './components/RoleGroupPushPopover.vue'

defineOptions({ name: 'ChannelTodo' })

const message = useMessage()
const router = useRouter()
const route = useRoute()
/** 经典老版严禁渲染摘要条与推送浮层 */
const { isClassic } = useUiEdition()
const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const risks = ref<ChannelRisk[]>([])
/** 已静默的待办：带上被关掉那件事的标题（服务端按指纹反查），查不到时 stale=true */
interface SnoozedRisk {
  id: number
  kind: string
  untilDate?: string | null
  title?: string | null
  opportunityId?: number | null
  channelPartyId?: number | null
  stale?: boolean
}
const snoozed = ref<SnoozedRisk[]>([])
const activeKind = ref('')
const showSnoozed = ref(false)
const settingsRef = ref()
const collectionRef = ref()

const metaLabel = (kind?: string) => RISK_META[kind ?? '']?.label ?? kind ?? ''
const tagType = (kind?: string) => RISK_META[kind ?? '']?.tagType ?? 'info'
const action = (kind?: string) => RISK_ACTIONS[kind ?? '']
const outstanding = (risk: ChannelRisk) => riskOutstanding(risk.amount)
/** 顺延到哪天还有几天；解析不出来就不显示 */
const snoozeLeft = (untilDate?: string | null): number | null => {
  if (!untilDate) return null
  const target = new Date(`${untilDate}T00:00:00`)
  if (Number.isNaN(target.getTime())) return null
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return Math.round((target.getTime() - today.getTime()) / 86_400_000)
}
const chips = computed(() =>
  Object.keys(RISK_META)
    .map((kind) => ({
      kind,
      label: RISK_META[kind].label,
      count: risks.value.filter((r) => r.kind === kind).length
    }))
    .filter((item) => item.count > 0)
)
const filtered = computed(() =>
  activeKind.value ? risks.value.filter((risk) => risk.kind === activeKind.value) : risks.value
)
const remainDays = (due?: number | string | null) => {
  if (due === undefined || due === null || due === '') return null
  const diff = Math.ceil((new Date(due).getTime() - Date.now()) / 86400000)
  return Number.isNaN(diff) ? null : diff
}

const load = async () => {
  loading.value = true
  try {
    risks.value = (await TaskApi.getTaskRisks()) ?? []
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}
const loadSnoozed = async () => {
  if (!showSnoozed.value) return
  snoozed.value = (await TaskApi.snoozeList()) ?? []
}

const handleRisk = async (risk: ChannelRisk) => {
  const item = action(risk.kind)
  if (!item) return
  if (item.collection) {
    collectionRef.value?.open({
      channelPartyId: risk.channelPartyId ?? undefined,
      opportunityId: risk.opportunityId ?? undefined
    })
    return
  }
  if (!risk.opportunityId) {
    // 内部项目（没有商机）的研发类提醒：去代码仓库页看问题
    if (item.tab === 'dev') {
      router.push({ name: 'ChannelDevRepository' })
    }
    return
  }
  const opportunity = await OpportunityApi.getOpportunity(risk.opportunityId)
  openProjectDetail(opportunity?.id, { tab: item.tab, action: item.action })
}

const snooze = async (risk: ChannelRisk, command: string) => {
  let untilDate: string | null = null
  if (command === '3' || command === '7') {
    untilDate = new Date(Date.now() + Number(command) * 86400000).toISOString().slice(0, 10)
  } else if (command === 'month') {
    const now = new Date()
    untilDate = new Date(now.getFullYear(), now.getMonth() + 1, 0).toISOString().slice(0, 10)
  }
  await TaskApi.snooze({
    kind: risk.kind,
    opportunityId: risk.opportunityId ?? undefined,
    channelPartyId: risk.channelPartyId ?? undefined,
    fingerprint: risk.fingerprint ?? '',
    untilDate
  })
  message.success(command === 'never' ? '不再提醒这件事' : '已稍后提醒')
  load()
}
const resume = async (row: { id: number }) => {
  // 失败提示统一由请求层弹（含「不是你静默的」这类后端原因），这里只负责成功刷新
  const ok = await TaskApi.snoozeDelete(row.id)
    .then(() => true)
    .catch(() => false)
  if (ok) loadSnoozed()
}

const refreshOnChange = () => load()
/** 从摘要条点进来时带着 ?kind=xxx，直接落到对应类型 */
const applyKindFromQuery = () => {
  const kind = route.query.kind
  if (typeof kind === 'string' && kind) activeKind.value = kind
}
onMounted(async () => {
  applyKindFromQuery()
  await load()
  window.addEventListener(CHANNEL_DATA_CHANGED, refreshOnChange)
})
onUnmounted(() => window.removeEventListener(CHANNEL_DATA_CHANGED, refreshOnChange))
</script>

<style lang="scss" scoped>
.todo-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}

.todo-head__right {
  display: flex;
  align-items: center;
  gap: 12px;
}

.todo-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 0;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.todo-item__body {
  flex: 1;
}

.todo-item__title {
  font-weight: 500;
}

.todo-item__meta {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  display: flex;
  gap: 12px;
}

.todo-snooze-hint {
  margin-bottom: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.todo-item__title-sub {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.todo-item__snooze {
  margin-left: 4px;
  color: var(--el-text-color-secondary);
}

.todo-item__snooze.is-forever {
  color: var(--el-color-warning);
}

.todo-item__amount {
  font-variant-numeric: tabular-nums;
  color: var(--el-color-danger);
}
</style>
