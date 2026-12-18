import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { usePermissionStore } from '@/store/modules/permission'
import { pathResolve } from '@/utils/routerHelper'
import type { ChannelSvgIconName } from '../icons/channelSvgIcon'
import { matchCoreNavKey } from './liquidNavMatch'

/** 液态玻璃左栏一项（路径与匹配口径与 AppleShellSidebar 完全同源，零路由改动） */
export interface NavItem {
  key: string
  label: string
  path: string
  icon: ChannelSvgIconName
  match: (path: string) => boolean
}

/** 研发空间子项 */
export interface DevSpaceItem {
  key: string
  label: string
  path: string
  icon: ChannelSvgIconName
}

/** 6 大主入口：路径与匹配口径与 AppleShellSidebar 完全同源，零路由改动 */
export const CORE_NAV: NavItem[] = [
  {
    key: 'workbench',
    label: '工作台',
    path: '/channel/workbench',
    icon: 'dash',
    match: (p) => matchCoreNavKey(p) === 'workbench'
  },
  {
    key: 'project',
    label: '项目',
    path: '/channel/project',
    icon: 'proj',
    match: (p) => matchCoreNavKey(p) === 'project'
  },
  {
    key: 'channel',
    label: '渠道',
    path: '/channel/ledger',
    icon: 'chan',
    match: (p) => matchCoreNavKey(p) === 'channel'
  },
  {
    key: 'finance',
    label: '财务',
    path: '/channel/finance',
    icon: 'fin',
    match: (p) => matchCoreNavKey(p) === 'finance'
  },
  {
    key: 'review',
    label: '复盘',
    path: '/channel/review-board',
    icon: 'rev',
    match: (p) => matchCoreNavKey(p) === 'review'
  },
  {
    key: 'settings',
    label: '设置',
    path: '/channel/settings',
    icon: 'set',
    match: (p) => matchCoreNavKey(p) === 'settings'
  }
]

/**
 * 液态玻璃主壳层的左栏导航数据（从 LiquidShell.vue 机械抽出）：
 * 6 大主入口 + 研发空间分组 + 「传统台账与系统菜单」旧入口兜底。
 * 导航不膨胀：严禁新增一级菜单（与 AppleShellSidebar 同源路径与匹配）。
 */
export const useLiquidNav = () => {
  const route = useRoute()
  const permissionStore = usePermissionStore()

  const activeKey = computed(() => CORE_NAV.find((item) => item.match(route.path))?.key ?? '')

  const devSpaceIcon = (path: string): ChannelSvgIconName => {
    if (path.includes('setting')) return 'sliders'
    if (path.includes('log')) return 'doc'
    return 'layers'
  }
  const devSpaceItems = computed<DevSpaceItem[]>(() => {
    const routers = (permissionStore.getRouters || []) as any[]
    const devRoot = routers.find((r) => r?.path === '/dev-space' || r?.meta?.title === '研发空间')
    if (!devRoot || !Array.isArray(devRoot.children)) return []
    return devRoot.children
      .filter((c: any) => c && !c.meta?.hidden && c.meta?.title)
      .map((c: any) => {
        const childPath = String(c.path || '').replace(/^\/+/, '')
        const fullPath = childPath.startsWith('dev-space/')
          ? `/${childPath}`
          : `/dev-space/${childPath}`
        return {
          key: childPath || String(c.name || c.meta.title),
          label: String(c.meta.title),
          path: fullPath,
          icon: devSpaceIcon(childPath)
        }
      })
  })
  const activeDevKey = computed(
    () => devSpaceItems.value.find((item) => route.path.startsWith(item.path))?.key ?? ''
  )

  /**
   * F-33：「传统台账与系统菜单」只保留新版左栏里没有的旧入口（台账明细 / 系统管理等）。
   * 主导航（工作台/项目/渠道/财务/复盘/设置）与上方研发空间分组已经能到的，一律不在这里重复出现，
   * 否则同一页出现两个入口、还夹着重复的「首页」。经典老版 Menu 不受影响（那段走另一套侧栏）。
   *
   * 注意：后端菜单子节点的 path 是相对父级的（如 ledger-detail），必须先 pathResolve 成绝对路径再比对，
   * 否则嵌套子项会漏判、在旧面板里重复出现。
   */
  const CORE_TOP_PATHS = [
    '/',
    '/index',
    '/channel/workbench',
    '/channel/project',
    '/channel/ledger',
    '/channel/finance',
    '/channel/review-board',
    '/channel/settings'
  ]
  const DEV_SPACE_PATHS = ['/dev-space']
  const isCoveredByMainNav = (fullPath: string) =>
    CORE_TOP_PATHS.some(
      (base) => fullPath === base || (base !== '/' && fullPath.startsWith(`${base}/`))
    ) || DEV_SPACE_PATHS.some((base) => fullPath === base || fullPath.startsWith(`${base}/`))
  const pruneLegacyRouters = (
    routers: AppRouteRecordRaw[],
    parentPath = '/'
  ): AppRouteRecordRaw[] => {
    const out: AppRouteRecordRaw[] = []
    for (const route of routers) {
      if (route.meta?.hidden) continue
      const rawPath = String(route.path || '')
      // 后端子节点 path 是相对父级的；path 为空的叶子落在父路径本身，只要父路径没被主导航覆盖就保留
      const fullPath =
        rawPath.startsWith('/') || !rawPath
          ? rawPath || parentPath
          : pathResolve(parentPath, rawPath)
      if (!route.children?.length) {
        // 空 path 的默认叶子（router-helper 折叠进来的默认页）不算多余入口，跟随父路径是否可见
        if (isCoveredByMainNav(fullPath)) continue
        out.push(route)
        continue
      }
      // 目录本身被主导航覆盖时，整棵子树不再重复列出
      if (isCoveredByMainNav(fullPath)) continue
      const children = pruneLegacyRouters(route.children, fullPath)
      // 目录下子项都被主栏覆盖了，这一层就整个不显示
      if (!children.length) continue
      out.push({ ...route, children })
    }
    return out
  }
  const legacyRouters = computed(() =>
    pruneLegacyRouters((permissionStore.getRouters || []) as AppRouteRecordRaw[])
  )

  /** 唯一弹簧胶囊的全局激活键：覆盖经营主线 + 研发空间；跳到系统菜单等其它路由时为空，胶囊自动隐藏 */
  const anyActiveKey = computed(() => {
    if (activeKey.value) return `core:${activeKey.value}`
    if (activeDevKey.value) return `dev:${activeDevKey.value}`
    return ''
  })

  return {
    CORE_NAV,
    activeKey,
    devSpaceItems,
    activeDevKey,
    legacyRouters,
    anyActiveKey
  }
}
