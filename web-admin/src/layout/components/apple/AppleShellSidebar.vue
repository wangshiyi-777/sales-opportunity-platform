<script lang="ts">
export interface AppleNavItem {
  key: string
  label: string
  path: string
  icon: string
  perm?: string[]
  /** 是否算「当前项」：默认按 path 前缀匹配，个别页（合并页/详情页）给它自己的判断 */
  match?: (path: string) => boolean
  badge?: () => number
}
</script>

<script lang="ts" setup>
/**
 * 七期 A-02：PC 全局壳层 —— Cupertino 银雾/曜石无框带图标侧栏
 *
 * 设计取舍（照 docs/product/design-refs/ref-1a-*.png 左栏）：
 *   1. 只保留 6 个核心入口（工作台 / 项目 / 渠道 / 财务 / 复盘 / 设置），
 *      全部带 1.65px 统一直线图标与圆角浅钴蓝激活图标井，消除顶层重复的第二个「首页」；
 *   2. 底部双保险老版入口：①「系统与台账」展开面板（原 台账明细 / 系统管理 / 研发空间 全量菜单，
 *      直接用老 Menu 组件渲染，零菜单丢失）；② 顶栏「经典老版」一键切换；
 *   3. 当前用户身份微卡固定在底栏，不占导航高度。
 */
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { Menu } from '@/layout/components/Menu'
import ChIcon from '@/views/channel/components/ChIcon.vue'
import type { ChIconName } from '@/views/channel/components/ChIcon.vue'
import { checkPermi } from '@/utils/permission'
import { useUiEdition } from '@/hooks/web/useUiEdition'
import { useUserStore } from '@/store/modules/user'
import { MobileApi } from '@/api/channel/mobile'
import { CHANNEL_DATA_CHANGED } from '@/views/channel/components/agent/useAgentContext'
defineOptions({ name: 'AppleShellSidebar' })

const route = useRoute()
const router = useRouter()
const { isApple } = useUiEdition()
const userStore = useUserStore()

/** 传了 menus 就只渲染这批（原来是 App.vue 给页面单独挂的侧栏），不传则渲染完整壳层 */
const props = withDefaults(defineProps<{ menus?: AppRouteRecordRaw[] | null }>(), { menus: null })

const overviewOpen = ref(false)

/**
 * 八期 B-02：左栏 6 大主入口右侧的轻量实时计数徽标（对齐 ref-1a 左栏）。
 *
 * 只在挂载 / 业务数据变更（CHANNEL_DATA_CHANGED）时拉一次，不轮询；
 * 没数字的入口自动不显示角标，避免「0」这类噪音。
 */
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
    // 拉不到就完全不显示角标，不显示假数字
    navCounts.value = {}
  }
}

const countOf = (key: string): number => {
  if (key === 'workbench') return navCounts.value.dashboard ?? 0
  if (key === 'project') return navCounts.value.project ?? 0
  if (key === 'finance') return navCounts.value.finance ?? 0
  return 0
}

onMounted(refreshNavCounts)
window.addEventListener(CHANNEL_DATA_CHANGED, refreshNavCounts)

const CORE_NAV: AppleNavItem[] = [
  {
    key: 'workbench',
    label: '工作台',
    path: '/channel/workbench',
    icon: 'grid',
    match: (p) => p.startsWith('/channel/workbench')
  },
  {
    key: 'project',
    label: '项目',
    path: '/channel/project',
    icon: 'folder',
    match: (p) => p.startsWith('/channel/project')
  },
  // 渠道 = 渠道账（每个渠道一本账）。旧写法 /channel/accounts 在菜单重组后已无对应路由，点进去是 404
  {
    key: 'channel',
    label: '渠道',
    path: '/channel/ledger',
    icon: 'users',
    match: (p) =>
      p.startsWith('/channel/ledger') || p.startsWith('/channel/party') || p.startsWith('/channel/accounts')
  },
  {
    key: 'finance',
    label: '财务',
    path: '/channel/finance',
    icon: 'wallet',
    match: (p) =>
      p.startsWith('/channel/finance') ||
      p.startsWith('/channel/receivableledger') ||
      p.startsWith('/channel/ledger-detail/finance') ||
      p.startsWith('/channel/ledger-detail/receivable-ledger')
  },
  {
    key: 'review',
    label: '复盘',
    path: '/channel/review-board',
    icon: 'bar-chart',
    match: (p) =>
      p.startsWith('/channel/review') ||
      p.startsWith('/channel/project-risk') ||
      p.startsWith('/channel/ledger-detail/project-risk')
  },
  {
    key: 'settings',
    label: '设置',
    path: '/channel/settings',
    icon: 'sliders',
    match: (p) => p.startsWith('/channel/settings')
  }
]

const navItems = computed(() =>
  CORE_NAV.filter((item) => !item.perm?.length || checkPermi(item.perm))
)

const activeKey = computed(
  () => navItems.value.find((item) => item.match?.(route.path))?.key ?? ''
)

const isFullShell = computed(() => !props.menus)

const userName = computed(() => {
  const user = userStore.getUser as any
  return user?.nickname || user?.username || user?.mobile || '当前用户'
})

const go = (item: AppleNavItem) => {
  if (route.path === item.path) return
  router.push(item.path)
}

const toggleOverview = () => {
  overviewOpen.value = !overviewOpen.value
}

const closeOverviewOnRoute = () => {
  overviewOpen.value = false
}
watch(() => route.path, closeOverviewOnRoute)

onBeforeUnmount(() => {
  overviewOpen.value = false
  window.removeEventListener(CHANNEL_DATA_CHANGED, refreshNavCounts)
})

/** 只有真正的新版壳层才挂全局快捷键与侧栏；页面内挂的旧侧栏保持原样 */
defineExpose({ toggleOverview })
</script>

<template>
  <aside v-if="isApple" class="ap-side" :class="{ 'is-page-side': !isFullShell }">
    <!-- 品牌行：线性账本矢量徽章 + 标题 -->
    <div class="ap-side__brand" @click="go(navItems[0] ?? CORE_NAV[0])">
      <span class="ap-side__logo">
        <ChIcon name="brand-ledger" :size="15.5" />
      </span>
      <span class="ap-side__brand-text">
        <b>渠道商机账本</b>
        <i>商机 · 合同 · 回款</i>
      </span>
    </div>

    <div class="ap-side__section">经营主线</div>

    <nav class="ap-side__nav">
      <button
        v-for="item in navItems"
        :key="item.key"
        type="button"
        class="ap-side__item"
        :class="{ 'is-active': activeKey === item.key }"
        @click="go(item)"
      >
        <span class="ap-side__icon">
          <ChIcon :name="(item.icon as ChIconName)" :size="15" />
        </span>
        <span class="ap-side__label">{{ item.label }}</span>
        <span v-if="countOf(item.key) > 0" class="ap-side__badge">
          {{ countOf(item.key) > 99 ? '99+' : countOf(item.key) }}
        </span>
      </button>
    </nav>

    <div class="ap-side__spacer"></div>

    <!-- 双保险老版入口①：全量老菜单面板（台账明细 / 系统管理 / 研发空间） -->
    <div class="ap-side__overview">
      <button type="button" class="ap-side__overview-toggle" @click="toggleOverview">
        <span class="ap-side__icon is-soft">
          <ChIcon name="archive" :size="15" />
        </span>
        <span class="ap-side__overview-text">传统台账与系统菜单</span>
        <ChIcon
          name="chevron-down"
          :size="12"
          class="ap-side__overview-arrow"
          :class="{ 'is-open': overviewOpen }"
        />
      </button>

      <transition name="ap-side-fade">
        <div v-if="overviewOpen" class="ap-side__overview-panel">
          <div class="ap-side__overview-caption">
            原「台账明细 / 系统管理 / 研发空间」全部入口，一个不少
          </div>
          <Menu class="ap-legacy-menu" />
        </div>
      </transition>
    </div>

    <!-- 当前用户身份微卡（去重：顶栏已常驻「记一笔」与「经典老版」，侧栏底部不再重复摆两套） -->
    <div class="ap-side__foot">
      <div class="ap-side__user">
        <span class="ap-side__avatar">{{ userName.slice(0, 1) }}</span>
        <span class="ap-side__user-text">
          <b>{{ userName }}</b>
          <i>新版视图 · Apple 1A</i>
        </span>
      </div>
    </div>
  </aside>
</template>

<style scoped>
.ap-side {
  display: flex;
  flex-direction: column;
  width: 188px;
  height: 100%;
  padding: 10px 10px 12px;
  overflow: hidden;
  background: var(--ap-bg-shell);
}

.ap-side.is-page-side {
  width: 100%;
  background: transparent;
}

/* 品牌 */
.ap-side__brand {
  display: flex;
  gap: 9px;
  align-items: center;
  padding: 6px 6px 12px;
  cursor: pointer;
}

.ap-side__logo {
  display: inline-flex;
  flex: none;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  color: #fff;
  background: var(--ap-cobalt-btn);
  border-radius: 8px;
  box-shadow: var(--ap-shadow-primary);
}

.ap-side__brand-text {
  display: flex;
  flex-direction: column;
  min-width: 0;
  line-height: 1.25;
}

.ap-side__brand-text b {
  font-size: 13px;
  font-weight: 600;
  color: var(--ap-ink-1);
  letter-spacing: -0.01em;
}

.ap-side__brand-text i {
  font-size: 10.5px;
  font-style: normal;
  color: var(--ap-ink-3);
}

.ap-side__section {
  padding: 6px 10px;
  font-size: 10.5px;
  font-weight: 500;
  color: var(--ap-ink-3);
  letter-spacing: 0.04em;
}

/* 主导航 */
.ap-side__nav {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.ap-side__item {
  display: flex;
  gap: 8px;
  align-items: center;
  height: 33px;
  padding: 0 9px;
  font-size: 13px;
  color: var(--ap-ink-2);
  text-align: left;
  cursor: pointer;
  background: transparent;
  border: 0;
  border-radius: var(--ap-r-ctrl, 8px);
  transition:
    background-color 0.15s ease,
    color 0.15s ease,
    box-shadow 0.15s ease;
}

.ap-side__item:hover {
  color: var(--ap-ink-1);
  background: var(--ap-bg-hover);
}

.ap-side__icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 22px;
  height: 22px;
  color: var(--ap-ink-3);
  background: transparent;
  border-radius: 6px;
  transition:
    background-color 0.15s ease,
    color 0.15s ease;
}

.ap-side__item:hover .ap-side__icon {
  color: var(--ap-ink-2);
}

.ap-side__icon.is-soft {
  width: 22px;
  height: 22px;
  color: var(--ap-ink-3);
}

.ap-side__label {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ap-side__item.is-active {
  font-weight: 500;
  color: var(--ap-ink-1);
  background: var(--ap-bg-card);
  box-shadow: var(--ap-shadow-card);
}

.ap-side__item.is-active .ap-side__icon {
  color: var(--ap-cobalt);
  background: var(--ap-cobalt-bg);
}

.ap-side__badge {
  min-width: 18px;
  padding: 0 5px;
  font-family: var(--ap-font-num);
  font-size: 10.5px;
  font-variant-numeric: tabular-nums;
  line-height: 16px;
  color: var(--ap-ink-3);
  text-align: center;
  background: var(--ap-bg-subtle);
  border: 0.5px solid var(--ap-line-soft);
  border-radius: 999px;
}

.ap-side__item.is-active .ap-side__badge {
  color: var(--ap-cobalt);
  background: var(--ap-cobalt-bg);
  border-color: var(--ap-cobalt-bd);
}

.ap-side__spacer {
  flex: 1;
  min-height: 12px;
}

/* 老菜单折叠面板 */
.ap-side__overview {
  padding-top: 8px;
  border-top: 0.5px solid var(--ap-line);
}

.ap-side__overview-toggle {
  display: flex;
  gap: 8px;
  align-items: center;
  width: 100%;
  height: 30px;
  padding: 0 6px;
  font-size: 12px;
  color: var(--ap-ink-2);
  text-align: left;
  cursor: pointer;
  background: transparent;
  border: 0;
  border-radius: 8px;
}

.ap-side__overview-toggle:hover {
  background: var(--ap-bg-hover);
}

.ap-side__overview-text {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ap-side__overview-arrow {
  color: var(--ap-ink-4);
  transition: transform 0.18s ease;
}

.ap-side__overview-arrow.is-open {
  transform: rotate(180deg);
}

.ap-side__overview-panel {
  max-height: min(46vh, 460px);
  padding: 6px 4px 6px 8px;
  margin-top: 4px;
  overflow: auto;
  background: var(--ap-bg-card);
  border: 0.5px solid var(--ap-line);
  border-radius: 11px;
}

.ap-side__overview-caption {
  padding: 2px 6px 6px;
  font-size: 10.5px;
  line-height: 1.5;
  color: var(--ap-ink-3);
}

/* 老菜单本身收窄成极简文字树（Apple 模式里的「兼容树」），作用域只锁在本抽屉内部 */
.ap-side__overview-panel .ap-legacy-menu {
  --left-menu-bg-color: var(--ap-bg-card);
  --left-menu-bg-light-color: var(--ap-bg-card);
  --left-menu-bg-active-color: var(--ap-cobalt-bg);
  --left-menu-collapse-bg-active-color: var(--ap-cobalt-bg);
  --left-menu-text-color: var(--ap-ink-2);
  --left-menu-text-active-color: var(--ap-cobalt);
}

.ap-side__overview-panel :deep(.v-menu) {
  width: 100% !important;
  background: transparent !important;
  border-right: 0;
}

.ap-side__overview-panel :deep(.el-menu) {
  background: transparent !important;
  --el-menu-bg-color: var(--ap-bg-card);
  --el-menu-text-color: var(--ap-ink-2);
  --el-menu-active-color: var(--ap-cobalt);
  --el-menu-hover-bg-color: var(--ap-bg-hover);
}

.ap-side__overview-panel :deep(.el-menu-item),
.ap-side__overview-panel :deep(.el-sub-menu__title) {
  height: 30px;
  font-size: 12px;
  line-height: 30px;
  color: var(--ap-ink-2) !important;
  background: transparent !important;
  border-radius: 7px;
}

.ap-side__overview-panel :deep(.el-menu-item:hover),
.ap-side__overview-panel :deep(.el-sub-menu__title:hover) {
  color: var(--ap-ink-1) !important;
  background: var(--ap-bg-hover) !important;
}

.ap-side__overview-panel :deep(.el-menu-item.is-active) {
  color: var(--ap-cobalt) !important;
  background: var(--ap-cobalt-bg) !important;
}

.ap-side-fade-enter-active,
.ap-side-fade-leave-active {
  transition: opacity 0.16s ease;
}

.ap-side-fade-enter-from,
.ap-side-fade-leave-to {
  opacity: 0;
}

/* 底部身份卡与切换 */
.ap-side__foot {
  display: flex;
  flex-direction: column;
  gap: 7px;
  padding-top: 10px;
  margin-top: 10px;
  border-top: 0.5px solid var(--ap-line);
}

.ap-side__user {
  display: flex;
  gap: 8px;
  align-items: center;
  padding: 7px 8px;
  background: var(--ap-bg-card);
  border: 0;
  border-radius: 10px;
  box-shadow: var(--ap-shadow-card);
}

.ap-side__avatar {
  display: inline-flex;
  flex: none;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  font-size: 12px;
  font-weight: 500;
  color: var(--ap-cobalt);
  background: var(--ap-cobalt-bg);
  border-radius: 50%;
}

.ap-side__user-text {
  display: flex;
  flex-direction: column;
  min-width: 0;
  line-height: 1.3;
}

.ap-side__user-text b {
  overflow: hidden;
  font-size: 12px;
  font-weight: 500;
  color: var(--ap-ink-1);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ap-side__user-text i {
  font-size: 10.5px;
  font-style: normal;
  color: var(--ap-ink-3);
}
</style>
