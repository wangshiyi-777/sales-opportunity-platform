import router from './router'
import type { LocationQueryRaw, RouteRecordRaw } from 'vue-router'
import { isRelogin } from '@/config/axios/service'
import { getAccessToken, removeToken } from '@/utils/auth'
import { useTitle } from '@/hooks/web/useTitle'
import { useNProgress } from '@/hooks/web/useNProgress'
import { usePageLoading } from '@/hooks/web/usePageLoading'
import { useDictStoreWithOut } from '@/store/modules/dict'
import { useUserStoreWithOut } from '@/store/modules/user'
import { usePermissionStoreWithOut } from '@/store/modules/permission'
import { parseRouteLocation } from '@/utils/routeParams'
import { resolveLegacyChannelRoute } from '@/router/legacyChannelRoutes'
import { resolveLegacyLeafRoute } from '@/router/legacyLeafRoutes'

const { start, done } = useNProgress()

const { loadStart, loadDone } = usePageLoading()

// 路由不重定向白名单
const whiteList = [
  '/login',
  '/social-login',
  '/auth-redirect',
  '/bind',
  '/register',
  '/oauthLogin/gitee'
]

const channelHome = (roles: string[]) => {
  // 四期（W-25）：七个标准角色里原来漏了商务主管（channel_sales_mgr）与现场实施（channel_impl），
  // 这两个角色登录后落到框架自带首页，看不到渠道业务。现在七个角色都能落到工作台。
  if (
    roles.some((role) =>
      [
        'channel_boss',
        'channel_sales_mgr',
        'channel_sales',
        'channel_pm',
        'channel_impl',
        'channel_finance'
      ].includes(role)
    )
  ) {
    return '/channel/workbench'
  }
  return roles.includes('channel_dev') ? '/dev-space/dev-repository' : undefined
}

// 路由加载前
router.beforeEach(async (to, from, next) => {
  start()
  loadStart()
  // 菜单分组重组后，旧网址跳到新网址（收藏夹/历史链接还能用）；
  // 合并页的旧网址会带上 ?tab=xxx，直接落到对应页签
  const legacy = resolveLegacyChannelRoute(to.path)
  if (legacy) {
    next({ path: legacy.path, query: { ...to.query, ...legacy.query }, replace: true })
    return
  }
  // 平铺旧菜单留下的叶子路径（合同 / 到账 / 核销 …）也接到新位置，别让书签落到 404
  const leaf = resolveLegacyLeafRoute(to.path)
  if (leaf) {
    const [leafPath, search] = leaf.split('?')
    const query: LocationQueryRaw = { ...to.query }
    if (search) {
      search.split('&').forEach((pair) => {
        const [key, value] = pair.split('=')
        if (key) query[key] = decodeURIComponent(value ?? '')
      })
    }
    next({ path: leafPath, query, replace: true })
    return
  }
  if (getAccessToken()) {
    if (to.path === '/login') {
      next({ path: '/' })
    } else {
      const dictStore = useDictStoreWithOut()
      const userStore = useUserStoreWithOut()
      const permissionStore = usePermissionStoreWithOut()
      // 异步加载字典
      // 另外，间接 issue：https://gitee.com/channel-sales/channel-sales-web/issues/ID9FLI
      if (!dictStore.getIsSetDict) {
        dictStore.setDictMap().then()
      }
      if (!userStore.getIsSetUser) {
        isRelogin.show = true
        try {
          await userStore.setUserInfoAction()
        } catch (error) {
          // 四期（W-13）：原来失败时 isRelogin.show 停在 true，
          // 之后再也不弹「重新登录」，页面就卡在白屏。这里复位后交给登录页。
          isRelogin.show = false
          removeToken()
          next({ path: '/login' })
          return
        }
        isRelogin.show = false
        // 后端过滤菜单
        await permissionStore.generateRoutes()
        permissionStore.getAddRouters.forEach((route) => {
          router.addRoute(route as unknown as RouteRecordRaw) // 动态添加可访问路由表
        })
        const redirectPath = from.query.redirect
        // 修复跳转时不带参数的问题
        const requested = typeof redirectPath === 'string' ? redirectPath : to.fullPath
        const defaultLanding = ['/', '/index'].includes(requested) ? channelHome(userStore.getRoles) : undefined
        const redirect = defaultLanding ?? requested
        const redirectLocation = parseRouteLocation(redirect)
        const nextData =
          to.fullPath === redirect
            ? { ...to, replace: true }
            : { ...redirectLocation, replace: true }
        next(nextData)
      } else {
        const defaultLanding = ['/', '/index'].includes(to.path) ? channelHome(userStore.getRoles) : undefined
        if (defaultLanding) next({ path: defaultLanding, replace: true })
        else next()
      }
    }
  } else {
    // 对外分享页（/share/<token>）不需要登录
    if (whiteList.indexOf(to.path) !== -1 || to.path.startsWith('/share/')) {
      next()
    } else {
      next(`/login?redirect=${encodeURIComponent(to.fullPath)}`) // 否则全部重定向到登录页
    }
  }
})

router.afterEach((to) => {
  useTitle(to?.meta?.title as string)
  done() // 结束Progress
  loadDone()
})
