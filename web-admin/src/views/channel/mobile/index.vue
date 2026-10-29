<template>
  <div class="m">
    <!-- 顶部：当前这一屏在哪儿 -->
    <header class="m-head">
      <b>{{ current.label }}</b>
      <span v-if="current.hint" class="m-head__hint">{{ current.hint }}</span>
    </header>

    <div class="m-body" v-loading="loading">
      <!-- 首页：我负责的金额 + 我的待办 -->
      <template v-if="tab === 'home'">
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
          <div class="m-card" :class="{ 'is-warn': Number(summary?.overdueAmount) > 0 }">
            <span>逾期</span><b>{{ formatWan(summary?.overdueAmount) }}</b>
          </div>
        </div>

        <div class="m-section-title">我的待办 {{ tasks.length }}</div>
        <div v-if="tasks.length === 0" class="m-empty">没有要处理的事</div>
        <div
          v-for="item in tasks"
          :key="item.id"
          class="m-row"
          @click="openProject(item.opportunityId)"
        >
          <div class="m-row__main">
            <div class="m-row__title">{{ item.title }}</div>
            <div class="m-row__sub">
              {{ item.opportunityName || '渠道事项' }}<template v-if="item.dueTime">
                · {{ dueText(item.dueTime) }}</template>
            </div>
          </div>
          <Icon icon="ep:arrow-right" class="m-row__arrow" />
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

      <!-- 我的 -->
      <template v-else>
        <div class="m-me">
          <div class="m-me__name">{{ userStore.getUser.nickname || '我' }}</div>
          <div class="m-me__sub">{{ userStore.getUser.id ? '#' + userStore.getUser.id : '' }}</div>
        </div>
        <div class="m-row" @click="router.push('/channel/settings')">
          <div class="m-row__main"><div class="m-row__title">设置</div></div>
          <Icon icon="ep:arrow-right" class="m-row__arrow" />
        </div>
        <div class="m-row" @click="router.push('/channel/project')">
          <div class="m-row__main"><div class="m-row__title">电脑版项目管理</div></div>
          <Icon icon="ep:arrow-right" class="m-row__arrow" />
        </div>
      </template>
    </div>

    <!-- 底部四个入口 -->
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
  </div>
</template>

<script setup lang="ts">
import { formatWan } from '../components/useChannelFormat'
import { MobileApi, MobileHome, MobileProject, MobileTask } from '@/api/channel/mobile'
import { DebtApi, DebtSummary } from '@/api/channel/debt'
import { DashboardApi, DashboardSummary } from '@/api/channel/dashboard'
import { useUserStore } from '@/store/modules/user'

/**
 * 手机版（web-admin 的窄屏入口）。
 *
 * 底部四个入口：首页 / 项目 / 渠道 / 我的。
 * 数字走 /channel/mobile/* 与欠款接口，口径和电脑版一致。
 */
defineOptions({ name: 'ChannelMobile' })

const router = useRouter()
const userStore = useUserStore()

const TABS = [
  { key: 'home', label: '首页', icon: 'ep:home-filled', hint: '金额总览与我的待办' },
  { key: 'projects', label: '项目', icon: 'ep:folder-opened', hint: '一个商机就是一个项目' },
  { key: 'ledger', label: '渠道', icon: 'ep:notebook', hint: '每个渠道一本账' },
  { key: 'me', label: '我的', icon: 'ep:user', hint: '' }
] as const

const tab = ref<(typeof TABS)[number]['key']>('home')
const loading = ref(false)
const home = ref<MobileHome>()
const summary = ref<DashboardSummary>()
const projects = ref<MobileProject[]>([])
const channels = ref<DebtSummary[]>([])
const keyword = ref('')

const current = computed(() => TABS.find((item) => item.key === tab.value) ?? TABS[0])
const tasks = computed<MobileTask[]>(() => home.value?.tasks ?? [])
const channelTotal = computed(() =>
  channels.value.reduce((sum, item) => sum + Number(item.outstandingAmount ?? 0), 0)
)
const filteredProjects = computed(() => {
  const key = keyword.value.trim().toLowerCase()
  if (!key) return projects.value
  return projects.value.filter(
    (item) =>
      item.name?.toLowerCase().includes(key) ||
      item.opportunityName?.toLowerCase().includes(key)
  )
})

const dueText = (due?: number | null) => {
  if (!due) return ''
  const days = Math.floor((Date.now() - Number(due)) / (24 * 3600 * 1000))
  return days > 0 ? `超 ${days} 天` : days === 0 ? '今天' : `${-days} 天后`
}

const openProject = (opportunityId?: number | null) => {
  if (opportunityId) {
    router.push({ path: '/channel/project/detail', query: { id: opportunityId } })
  }
}
const openLedger = (channelPartyId?: number | null) => {
  router.push({ path: '/channel/ledger', query: channelPartyId ? { channel: String(channelPartyId) } : {} })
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
  tab.value = key
}

onMounted(load)
</script>

<style scoped lang="scss">
.m {
  min-height: 100%;
  padding-bottom: 64px;
}

.m-head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  padding: 4px 0 12px;

  b {
    font-size: 18px;
  }

  &__hint {
    font-size: 12px;
    color: var(--el-text-color-secondary);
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

.m-search {
  margin-bottom: 10px;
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
  padding: 14px 0 18px;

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
