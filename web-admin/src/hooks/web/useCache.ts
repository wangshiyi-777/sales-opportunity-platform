/**
 * 配置浏览器本地存储的方式，可直接存储对象数组。
 */

import WebStorageCache from 'web-storage-cache'

type CacheType = 'localStorage' | 'sessionStorage'

/**
 * 九期 Phase 0：新老版视图模式在 localStorage 里的裸键名（index.html 首屏脚本同口径）。
 *
 * 九期把默认新版标识从 'apple' 升级为 'liquid'；历史缓存里存着 'apple' 的老用户
 * 一律归一化为 'liquid'（同一个新版视图，只是换皮），'classic' 经典老版零改动。
 */
export const UI_EDITION_STORAGE_KEY = 'CHANNEL_UI_EDITION'

export type UiEdition = 'liquid' | 'classic'

export const CACHE_KEY = {  // 用户相关
  ROLE_ROUTERS: 'roleRouters',
  USER: 'user',
  VisitTenantId: 'visitTenantId',
  // 系统设置
  IS_DARK: 'isDark',
  LANG: 'lang',
  THEME: 'theme',
  LAYOUT: 'layout',
  DICT_CACHE: 'dictCache',
  // 登录表单
  LoginForm: 'loginForm',
  TenantId: 'tenantId'
}

export const useCache = (type: CacheType = 'localStorage') => {
  const wsCache: WebStorageCache = new WebStorageCache({
    storage: type
  })

  return {
    wsCache
  }
}

/**
 * 七期 A-01：新老版模式直接读写原生 localStorage（键名 CHANNEL_UI_EDITION）。
 * 不用 wsCache 是因为 index.html 的首屏内联脚本必须先于打包产物读到它，两边要共用同一个裸键。
 */
export const readUiEditionRaw = (): UiEdition => {
  try {
    const raw = localStorage.getItem(UI_EDITION_STORAGE_KEY)
    return raw === 'classic' ? 'classic' : 'liquid'
  } catch {
    return 'liquid'
  }
}

export const writeUiEditionRaw = (value: UiEdition) => {
  try {
    localStorage.setItem(UI_EDITION_STORAGE_KEY, value)
  } catch {
    // 隐私模式下写不进去就仅保留内存态
  }
}

export const deleteUserCache = () => {
  const { wsCache } = useCache()
  wsCache.delete(CACHE_KEY.USER)
  wsCache.delete(CACHE_KEY.ROLE_ROUTERS)
  wsCache.delete(CACHE_KEY.VisitTenantId)
  // 注意，不要清理 LoginForm 登录表单
}
