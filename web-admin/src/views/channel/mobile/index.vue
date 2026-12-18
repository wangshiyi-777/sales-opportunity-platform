<template>
  <div class="m">
    <!-- 顶部：问候语 + 右上角头像（「我的」收到这里） -->
    <header class="m-top">
      <div class="m-top__text">
        <b>{{ greeting }}</b>
        <span>{{ today }}</span>
      </div>
      <button type="button" class="m-avatar" aria-label="我的" @click="meVisible = true">
        {{ avatarText }}
      </button>
    </header>

    <div class="m-body" v-loading="loading">
      <!-- 首页 -->
      <template v-if="tab === 'home'">
        <!-- 记一笔：点开就是助手的记账输入 -->
        <button type="button" class="m-note" @click="openAgent()">
          <Icon icon="ep:edit-pen" class="m-note__icon" />
          <span class="m-note__text">记一笔：回款、还款、承诺、成本…一句话交给助手</span>
        </button>

        <!-- 四个数：本方合同 / 已收 / 未收 / 逾期 -->
        <div class="m-cards">
          <div class="m-card">
            <span>本方合同</span><b>{{ formatWan(summary?.ownContractAmount) }}</b>
          </div>
          <div class="m-card">
            <span>已收</span><b class="is-success">{{ formatWan(summary?.receivedAmount) }}</b>
          </div>
          <div class="m-card">
            <span>未收</span><b>{{ formatWan(summary?.unpaidAmount) }}</b>
          </div>
          <div class="m-card" :class="{ 'is-warn': Number(home?.overdueCount) > 0 }">
            <span>逾期</span><b>{{ home?.overdueCount ?? 0 }}</b>
          </div>
        </div>

        <!-- 今天要做的：按类型分组，每组默认 5 条 -->
        <div class="m-section-title">
          今天要做的 <span class="m-count">{{ tasks.length }}</span>
        </div>
        <div v-if="tasks.length === 0" class="m-empty">没有要处理的事，安心推进。</div>
        <div v-for="group in taskGroups" :key="group.key" class="m-group">
          <div class="m-group__head">{{ group.label }} {{ group.total }}</div>
          <div
            v-for="(item, index) in group.rows"
            :key="`${group.key}-${index}`"
            class="m-row"
            @click="openProject(item.opportunityId)"
          >
            <div class="m-row__main">
              <div class="m-row__title">{{ taskTitle(item) }}</div>
              <div class="m-row__sub">{{ taskSub(item) }}</div>
            </div>
            <span v-if="item.dueTime" class="m-row__date">{{ formatDateTime(item.dueTime) }}</span>
            <Icon icon="ep:arrow-right" class="m-row__arrow" />
          </div>
          <div
            v-if="group.total > group.rows.length"
            class="m-more"
            @click="expandKind(group.key)"
          >
            还有 {{ group.total - group.rows.length }} 条
          </div>
        </div>
      </template>

      <!-- 项目 -->
      <template v-else-if="tab === 'projects'">
        <el-input v-model="keyword" placeholder="搜项目、客户、渠道" clearable class="m-search">
          <template #prefix><Icon icon="ep:search" /></template>
        </el-input>
        <div v-if="filteredProjects.length === 0" class="m-empty">没有项目</div>
        <div
          v-for="item in filteredProjects"
          :key="item.id"
          class="m-row"
          @click="openProject(item.id)"
        >
          <div class="m-row__main">
            <div class="m-row__title">{{ item.name }}</div>
            <div class="m-row__sub">
              合同 {{ formatWan(item.ownContractAmount) }} · 已收
              {{ formatWan(item.receivedAmount) }} · 未收
              <span :class="{ 'is-danger': Number(item.unpaidAmount) > 0 }">
                {{ formatWan(item.unpaidAmount) }}
              </span>
            </div>
          </div>
          <Icon icon="ep:arrow-right" class="m-row__arrow" />
        </div>
      </template>

      <!-- 渠道 -->
      <template v-else-if="tab === 'ledger'">
        <div class="m-section-title">共欠 {{ formatWan(channelTotal) }}</div>
        <div
          v-for="item in channels"
          :key="item.channelPartyId ?? 0"
          class="m-row"
          @click="openLedger(item.channelPartyId)"
        >
          <div class="m-row__main">
            <div class="m-row__title">{{ item.channelName || '未指定渠道' }}</div>
            <div class="m-row__sub">
              {{ item.projectCount }} 个项目 · 已收 {{ formatWan(item.receivedAmount) }}
            </div>
          </div>
          <b class="m-row__amount">{{ formatWan(item.outstandingAmount) }}</b>
        </div>
      </template>
    </div>

    <!-- 底部四个入口：首页 / 项目 / 渠道 / 助手 -->
    <nav class="m-tabs">
      <div
        v-for="item in TABS"
        :key="item.key"
        class="m-tab"
        :class="{ 'is-active': tab === item.key }"
        @click="switchTab(item.key)"
      >
        <Icon :icon="item.icon" />
        <span>{{ item.label }}</span>
      </div>
    </nav>

    <!-- 我的：从右上角头像进入 -->
    <el-drawer v-model="meVisible" title="我的" size="78%" direction="rtl">
      <div class="m-me">
        <div class="m-me__name">{{ displayName }}</div>
        <div class="m-me__sub">渠道商机管理平台</div>
      </div>
      <div class="m-row" @click="go('/channel/settings')">
        <div class="m-row__main"><div class="m-row__title">设置</div></div>
        <Icon icon="ep:arrow-right" class="m-row__arrow" />
      </div>
      <div class="m-row" @click="go('/channel/project')">
        <div class="m-row__main"><div class="m-row__title">电脑版项目管理</div></div>
        <Icon icon="ep:arrow-right" class="m-row__arrow" />
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
// 手机端只有 /m/ 这个 H5；PC 里这份旧的手机页（菜单已隐藏）只做跳转，不再渲染，
// 避免旧书签在电脑上打开一个底部栏盖住左栏的半成品页（e2e-full v4 P1-10）
window.location.replace('/m/')

import { formatWan, formatDateTime, sumAmounts } from '../components/useChannelFormat'
import { MobileApi, MobileHome, MobileProject, MobileTask } from '@/api/channel/mobile'
import { DebtApi, DebtSummary } from '@/api/channel/debt'
import { DashboardApi, DashboardSummary } from '@/api/channel/dashboard'
import { RISK_META } from '../components/riskActions'
import { useAgentContext } from '../components/agent/useAgentContext'
import { useUserStore } from '@/store/modules/user'

/**
 * 手机版（web-admin 的窄屏入口）。
 *
 * 干净的窄屏页面：顶栏只留问候语和右上角头像（我的），
 * 底部四个入口：首页 / 项目 / 渠道 / 助手。
 * 数字走 /channel/mobile/* 与欠款接口，口径和电脑版一致。
 */
defineOptions({ name: 'ChannelMobile' })

const router = useRouter()
const userStore = useUserStore()
const { openAgent } = useAgentContext()

const TABS = [
  { key: 'home', label: '首页', icon: 'ep:home-filled' },
  { key: 'projects', label: '项目', icon: 'ep:folder-opened' },
  { key: 'ledger', label: '渠道', icon: 'ep:notebook' },
  { key: 'assistant', label: '助手', icon: 'ep:chat-dot-round' }
] as const

type TabKey = 'home' | 'projects' | 'ledger'

const tab = ref<TabKey>('home')
const loading = ref(false)
const home = ref<MobileHome>()
const summary = ref<DashboardSummary>()
const projects = ref<MobileProject[]>([])
const channels = ref<DebtSummary[]>([])
const keyword = ref('')
const meVisible = ref(false)

const displayName = computed(() => userStore.getUser.nickname || '我')
const avatarText = computed(() => displayName.value.slice(0, 1))

const WEEK = ['日', '一', '二', '三', '四', '五', '六']
const greeting = computed(() => {
  const hour = new Date().getHours()
  const part = hour < 6 ? '凌晨好' : hour < 12 ? '早上好' : hour < 18 ? '下午好' : '晚上好'
  return `${part}，${displayName.value}`
})
const today = computed(() => {
  const d = new Date()
  return `${d.getMonth() + 1} 月 ${d.getDate()} 日 周${WEEK[d.getDay()]}`
})

const tasks = computed<MobileTask[]>(() => home.value?.tasks ?? [])
// 按分累加：多行渠道合计与类型里的小计要对得上
const channelTotal = computed(() => sumAmounts(channels.value.map((item) => item.outstandingAmount)))
const filteredProjects = computed(() => {
  const key = keyword.value.trim().toLowerCase()
  if (!key) return projects.value
  return projects.value.filter(
    (item) =>
      item.name?.toLowerCase().includes(key) ||
      item.opportunityName?.toLowerCase().includes(key)
  )
})

const kindLabel = (kind?: string) => (kind && RISK_META[kind]?.label) || '待办'

/** 今天要做的：按提醒类型分组，每组默认只显示前 5 条，其余折叠 */
const TODO_PAGE_SIZE = 5
const expandedKinds = reactive(new Set<string>())
const expandKind = (kind: string) => expandedKinds.add(kind)

const taskGroups = computed(() => {
  const byKind = new Map<string, MobileTask[]>()
  for (const item of tasks.value) {
    const kind = item.kind || 'other'
    const list = byKind.get(kind) ?? []
    list.push(item)
    byKind.set(kind, list)
  }
  return [...byKind.entries()]
    .map(([kind, rows]) => ({
      key: kind,
      label: kindLabel(kind),
      total: rows.length,
      rows: expandedKinds.has(kind) ? rows : rows.slice(0, TODO_PAGE_SIZE)
    }))
    .sort((a, b) => b.total - a.total)
})

/** 主标题写项目名；渠道级提醒没有项目名，去掉「类型：」前缀当主体 */
const taskTitle = (item: MobileTask) =>
  item.opportunityName || item.title?.replace(/^[^：:]{2,12}[：:]/, '') || item.title || '待办'

const DAY = 24 * 3600 * 1000
const dueDaysText = (due?: number | null) => {
  if (!due) return ''
  const days = Math.floor((Date.now() - Number(due)) / DAY)
  return days > 0 ? `${days} 天` : days === 0 ? '今天' : `${-days} 天后`
}

/** 副标题：类型 + 距到期多久，例如「本方合同未签 · 47 天」 */
const taskSub = (item: MobileTask) => {
  const days = dueDaysText(item.dueTime)
  return days ? `${kindLabel(item.kind)} · ${days}` : kindLabel(item.kind)
}

const openProject = (opportunityId?: number | null) => {
  if (opportunityId) {
    router.push({ path: '/channel/project/detail', query: { id: opportunityId } })
  }
}
const openLedger = (channelPartyId?: number | null) => {
  router.push({ path: '/channel/ledger', query: channelPartyId ? { channel: String(channelPartyId) } : {} })
}
const go = (path: string) => {
  meVisible.value = false
  router.push(path)
}

const load = async () => {
  loading.value = true
  try {
    const [homeData, projectList, channelList, dash] = await Promise.all([
      MobileApi.home().catch(() => undefined),
      MobileApi.projects().catch(() => []),
      DebtApi.byChannel().catch(() => []),
      DashboardApi.getSummary().catch(() => undefined)
    ])
    home.value = homeData
    summary.value = dash
    projects.value = projectList ?? []
    channels.value = channelList ?? []
  } finally {
    loading.value = false
  }
}

const switchTab = (key: (typeof TABS)[number]['key']) => {
  if (key === 'assistant') {
    openAgent()
    return
  }
  tab.value = key
}

onMounted(() => {
  document.body.classList.add('channel-mobile-page')
  load()
})
onBeforeUnmount(() => {
  document.body.classList.remove('channel-mobile-page')
})
</script>

<style scoped lang="scss">
.m {
  min-height: 100%;
  padding: 0 14px 72px;
}

.m-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 0 10px;

  &__text {
    display: flex;
    flex-direction: column;
    gap: 2px;

    b {
      font-size: 18px;
    }

    span {
      font-size: 12px;
      color: var(--el-text-color-secondary);
    }
  }
}

.m-avatar {
  flex-shrink: 0;
  width: 36px;
  height: 36px;
  font-size: 15px;
  font-weight: 600;
  color: var(--el-color-primary);
  cursor: pointer;
  background: var(--el-color-primary-light-9);
  border: 0;
  border-radius: 50%;
}

.m-note {
  display: flex;
  gap: 8px;
  align-items: center;
  width: 100%;
  padding: 11px 12px;
  margin-bottom: 12px;
  font: inherit;
  font-size: 13px;
  color: var(--el-text-color-secondary);
  text-align: left;
  cursor: pointer;
  background: var(--el-fill-color-light);
  border: 0;
  border-radius: 10px;

  &__icon {
    color: var(--el-color-primary);
  }

  &__text {
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
  }
}

.m-cards {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
  margin-bottom: 14px;
}

.m-card {
  padding: 10px 12px;
  background: var(--el-fill-color-lighter);
  border-radius: 8px;

  &.is-warn {
    background: var(--el-color-danger-light-9);
  }

  span {
    display: block;
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }

  b {
    display: block;
    margin-top: 4px;
    font-size: 17px;
    font-variant-numeric: tabular-nums;

    &.is-success {
      color: var(--el-color-success);
    }
  }
}

.m-section-title {
  padding: 6px 0;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.m-count {
  color: var(--el-text-color-placeholder);
}

.m-search {
  margin-bottom: 10px;
}

.m-group {
  margin-bottom: 8px;

  &__head {
    padding: 6px 0 2px;
    font-size: 12px;
    font-weight: 600;
    color: var(--el-text-color-regular);
  }
}

.m-more {
  padding: 8px 0;
  font-size: 13px;
  color: var(--el-color-primary);
  cursor: pointer;
}

.m-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 0;
  border-bottom: 1px solid var(--el-border-color-lighter);

  &__main {
    flex: 1;
    min-width: 0;
  }

  &__title {
    font-size: 15px;
  }

  &__sub {
    margin-top: 3px;
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }

  &__date {
    flex-shrink: 0;
    font-size: 12px;
    color: var(--el-text-color-placeholder);
  }

  &__arrow {
    flex-shrink: 0;
    color: var(--el-text-color-placeholder);
  }

  &__amount {
    flex-shrink: 0;
    font-variant-numeric: tabular-nums;
    color: var(--el-color-danger);
  }
}

.m-empty {
  padding: 24px 0;
  font-size: 13px;
  color: var(--el-text-color-secondary);
  text-align: center;
}

.m-me {
  padding: 4px 0 18px;

  &__name {
    font-size: 18px;
    font-weight: 600;
  }

  &__sub {
    margin-top: 4px;
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }
}

.m-tabs {
  position: fixed;
  right: 0;
  bottom: 0;
  left: 0;
  z-index: 10;
  display: flex;
  background: var(--el-bg-color);
  border-top: 1px solid var(--el-border-color-lighter);
}

.m-tab {
  display: flex;
  flex: 1;
  flex-direction: column;
  align-items: center;
  gap: 2px;
  padding: 8px 0 6px;
  font-size: 11px;
  color: var(--el-text-color-secondary);
  cursor: pointer;

  &.is-active {
    color: var(--el-color-primary);
  }
}

.is-danger {
  color: var(--el-color-danger);
}

.is-success {
  color: var(--el-color-success);
}
</style>

<!-- 手机版：隐藏不属于窄屏页面的框架（顶栏、页签栏、回到顶部），
     只在进入本页面时生效（onMounted 给 body 加类，离开时移除）。 -->
<style lang="scss">
body.channel-mobile-page {
  --top-tool-height: 0px;
  --tags-view-height: 0px;
  --app-content-padding: 0px;

  .v-tool-header,
  .v-tags-view,
  .v-backtop-backtop {
    display: none !important;
  }
}
</style>
