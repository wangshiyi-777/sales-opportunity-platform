import type { App } from 'vue'
import { useUserStore } from '@/store/modules/user'

const { t } = useI18n() // 国际化

/** 判断权限的指令 directive */
export function hasPermi(app: App<Element>) {
  app.directive('hasPermi', (el, binding) => {
    const { value } = binding

    if (value && value instanceof Array && value.length > 0) {
      const hasPermissions = hasPermission(value)

      if (!hasPermissions) {
        el.parentNode && el.parentNode.removeChild(el)
      }
    } else {
      throw new Error(t('permission.hasPermission'))
    }
  })
}

/** 判断权限的方法 function
 * 注意：必须在调用时再取 store。模块加载时（Pinia 尚未安装）取到的实例是空的，
 * 会导致任何位置的 checkPermi() 恒为 false——「随手丢」按钮不显示就是这么来的。
 */
const all_permission = '*:*:*'
export const hasPermission = (permission: string[]) => {
  const userStore = useUserStore()
  const permissions = userStore?.permissions
  if (!permissions) return false
  return permissions.has(all_permission) || permission.some((p) => permissions.has(p))
}
