<script lang="ts" setup>
/**
 * 九期 Phase 0 · 液态玻璃主壳层
 *
 * 结构（对齐定稿原型）：左栏（[data-glass="sidebar"]，可折叠 + 弹簧胶囊）→ 主列
 * （轻量顶栏 + #main-scroll 滚动容器）。
 *
 * 复用既有真实权限菜单过滤与入口口径：
 *   - 6 大主入口：工作台 / 项目 / 渠道 / 财务 / 复盘 / 设置（与 AppleShellSidebar 同源路径与 match）；
 *   - 「传统台账与系统菜单」展开面板直接用老 Menu 组件渲染，零菜单丢失；
 *   - 顶栏：GlobalSearch、记一笔 / 助手（inboxBadge）、消息、用户信息、外观调节、日/夜快切、经典老版。
 *
 * 导航不膨胀：严禁新增一级菜单。
 */
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AppView from '@/layout/components/AppView.vue'
import { InboxApi } from '@/api/channel/inbox'
import { MobileApi } from '@/api/channel/mobile'
import { checkPermi } from '@/utils/permission'
import { useUserStore } from '@/store/modules/user'
import {
  useAgentContext,
  CHANNEL_DATA_CHANGED
} from '@/views/channel/components/agent/useAgentContext'
import LiquidShellSidebar from './LiquidShellSidebar.vue'
import LiquidShellTopbar from './LiquidShellTopbar.vue'
import { useLiquidAppearance } from '../engine/useLiquidAppearance'
import { useSpringPill } from '../motion/useSpringPill'
import { useLiquidNav } from './useLiquidNav'

defineOptions({ name: 'LiquidShell' })

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const { openAgent } = useAgentContext()
const { theme, toggleDark, toClassic } = useLiquidAppearance()

const collapsed = ref(false)
const overviewOpen = ref(false)
const appearanceOpen = ref(false)

const navBox = ref<HTMLElement | null>(null)
const { CORE_NAV, activeKey, devSpaceItems, activeDevKey, legacyRouters, anyActiveKey } =
  useLiquidNav()
useSpringPill(navBox, anyActiveKey)

const goPath = (path: string) => {
  if (route.path === path) return
  router.push(path)
}

/* ---------------- 左栏轻量实时计数（拉不到就不显示，绝不显示假数字） ---------------- */
type NavCountKey = 'dashboard' | 'project' | 'finance'
const navCounts = ref<Partial<Record<NavCountKey, number>>>({})
const refreshNavCounts = async () => {
  try {
    const data = await MobileApi.navCounts()
    navCounts.value = {
      dashboard: Number(data?.dashboard) || 0,
      project: Number(data?.project) || 0,
      finance: Number(data?.finance) || 0
    }
  } catch {
    navCounts.value = {}
  }
}
const countOf = (key: string): number => {
  if (key === 'workbench') return navCounts.value.dashboard ?? 0
  if (key === 'project') return navCounts.value.project ?? 0
  if (key === 'finance') return navCounts.value.finance ?? 0
  return 0
}

/* ---------------- 顶栏：记一笔 / 助手 + 待确认收件角标 ---------------- */
const canUseAgent = computed(() => checkPermi(['channel:assistant:query']))
const canUseInbox = computed(() => checkPermi(['channel:inbox:query']))
const showEntry = computed(() => canUseAgent.value || canUseInbox.value)

const inboxBadge = ref(0)
const refreshInboxBadge = async () => {
  if (!canUseInbox.value) {
    inboxBadge.value = 0
    return
  }
  try {
    const list = await InboxApi.list('pending_confirm')
    inboxBadge.value = list?.length ?? 0
  } catch {
    inboxBadge.value = 0
  }
}

const isChannelRoute = computed(() => route.path.startsWith('/channel'))

// 与老版 ToolHeader 同口径：仅租户开启且有 system:tenant:visit 权限时显示租户切换
const hasTenantVisitPermission = computed(
  () => import.meta.env.VITE_APP_TENANT_ENABLE === 'true' && checkPermi(['system:tenant:visit'])
)

const userName = computed(() => {
  const user = userStore.getUser as any
  return user?.nickname || user?.username || user?.mobile || '当前用户'
})

const go = (item: { path: string }) => {
  if (route.path === item.path) return
  router.push(item.path)
}

watch(
  () => route.path,
  () => {
    overviewOpen.value = false
    appearanceOpen.value = false
  }
)

onMounted(() => {
  refreshNavCounts()
  refreshInboxBadge()
  window.addEventListener(CHANNEL_DATA_CHANGED, refreshNavCounts)
  window.addEventListener(CHANNEL_DATA_CHANGED, refreshInboxBadge)
})

onBeforeUnmount(() => {
  window.removeEventListener(CHANNEL_DATA_CHANGED, refreshNavCounts)
  window.removeEventListener(CHANNEL_DATA_CHANGED, refreshInboxBadge)
})
</script>

<template>
  <div class="lg-shell" :class="{ 'is-collapsed': collapsed }">
    <!-- 左栏：通透侧栏，透出环境光层次 -->
    <LiquidShellSidebar
      :core-nav="CORE_NAV"
      :route="route"
      :nav-box="navBox"
      :collapsed="collapsed"
      :any-active-key="anyActiveKey"
      :active-key="activeKey"
      :active-dev-key="activeDevKey"
      :dev-space-items="devSpaceItems"
      :legacy-routers="legacyRouters"
      :overview-open="overviewOpen"
      :user-name="userName"
      :count-of="countOf"
      @go="go"
      @go-path="goPath"
      @update:nav-box="(el) => (navBox = el)"
      @update:collapsed="(v) => (collapsed = v)"
      @update:overview-open="(v) => (overviewOpen = v)"
    />

    <!-- 主列：轻量顶栏 + 滚动容器（#main-scroll 是引擎的滚动裁剪区） -->
    <main class="lg-main">
      <LiquidShellTopbar
        :route="route"
        :is-channel-route="isChannelRoute"
        :has-tenant-visit-permission="hasTenantVisitPermission"
        :show-entry="showEntry"
        :can-use-agent="canUseAgent"
        :inbox-badge="inboxBadge"
        :appearance-open="appearanceOpen"
        :theme="theme"
        :open-agent="openAgent"
        :toggle-dark="toggleDark"
        :to-classic="toClassic"
        @update:appearance-open="(v) => (appearanceOpen = v)"
      />

      <div id="main-scroll" class="lg-scroll">
        <AppView />
      </div>
    </main>
  </div>
</template>

<style scoped>
.lg-shell {
  position: fixed;
  inset: 0;
  z-index: 1;
  display: flex;
  font-family: var(--ff);
  color: var(--tx);
}

.lg-main {
  position: relative;
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
  overflow: hidden;
}

.lg-scroll {
  flex: 1;
  min-height: 0;
  padding: 4px 28px 32px;
  overflow-x: hidden;
  overflow-y: auto;
  scrollbar-width: thin;
}

.lg-scroll :deep(> section) {
  padding: 0;
  background: transparent;
}
</style>

<style>
/* 传统台账与系统菜单（老 Menu 组件在 left panel 内，scoped 作用不到，这里用全局选择器保持原样） */
.lg-side__panel .v-menu {
  width: 100% !important;
  background: transparent !important;
  border-right: 0;
}

.lg-side__panel .el-menu,
.lg-side__panel .el-menu--inline {
  background: transparent !important;
  background-color: transparent !important;
  border-right: 0 !important;
}

.lg-side__panel .el-menu-item,
.lg-side__panel .el-sub-menu__title {
  height: 32px;
  margin: 1px 0;
  font-size: 12.5px;
  line-height: 32px;
  color: var(--tx2) !important;
  background: transparent !important;
  background-color: transparent !important;
  border-radius: 8px;
}

.lg-side__panel .el-menu-item:hover,
.lg-side__panel .el-sub-menu__title:hover {
  color: var(--tx) !important;
  background: var(--hov) !important;
  background-color: var(--hov) !important;
}

.lg-side__panel .el-sub-menu.is-active > .el-sub-menu__title {
  font-weight: 600;
  color: var(--tx) !important;
  background: transparent !important;
}

.lg-side__panel .el-menu-item.is-active {
  font-weight: 600;
  color: var(--tx) !important;
  background: var(--pill) !important;
  background-color: var(--pill) !important;
  box-shadow:
    inset 0 1px 0 var(--pill-hi),
    inset 0 0 0 1px var(--pill-rim);
}

/* 传统台账与系统菜单：老 Menu 在左栏 lg-side__panel 内，scoped 作用不到，用全局选择器保持原样 */
.lg-side__panel .v-menu {
  width: 100% !important;
  background: transparent !important;
  border-right: 0;
}

.lg-side__panel .el-menu,
.lg-side__panel .el-menu--inline {
  background: transparent !important;
  background-color: transparent !important;
  border-right: 0 !important;
}

.lg-side__panel .el-menu-item,
.lg-side__panel .el-sub-menu__title {
  height: 32px;
  margin: 1px 0;
  font-size: 12.5px;
  line-height: 32px;
  color: var(--tx2) !important;
  background: transparent !important;
  background-color: transparent !important;
  border-radius: 8px;
}

.lg-side__panel .el-menu-item:hover,
.lg-side__panel .el-sub-menu__title:hover {
  color: var(--tx) !important;
  background: var(--hov) !important;
  background-color: var(--hov) !important;
}

.lg-side__panel .el-sub-menu.is-active > .el-sub-menu__title {
  font-weight: 600;
  color: var(--tx) !important;
  background: transparent !important;
}

.lg-side__panel .el-menu-item.is-active {
  font-weight: 600;
  color: var(--tx) !important;
  background: var(--pill) !important;
  background-color: var(--pill) !important;
  box-shadow:
    inset 0 1px 0 var(--pill-hi),
    inset 0 0 0 1px var(--pill-rim);
}
</style>
