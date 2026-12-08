/**
 * 七期 A-02：`apple` 模式下的全局壳层
 *
 * 结构：左侧银雾/曜石侧栏（AppleShellSidebar）+ 右侧 15px 同心圆角悬浮主舞台。
 * 主舞台内部：顶栏（AppleToolHeader）→ 多页签（复用老 TagsView，已被全局皮肤接管）→ 内容区。
 * 老版布局（classic / topLeft / top / cutMenu）一行未改，切回即原样。
 */
import { computed } from 'vue'
import { useAppStore } from '@/store/modules/app'
import { TagsView } from '@/layout/components/TagsView'
import AppView from './AppView.vue'
import AppleShellSidebar from './apple/AppleShellSidebar.vue'
import AppleToolHeader from './apple/AppleToolHeader.vue'
import { ElScrollbar } from 'element-plus'
import { useUiEdition } from '@/hooks/web/useUiEdition'

export const useRenderAppleLayout = () => {
  const appStore = useAppStore()
  const { setEdition } = useUiEdition()

  const pageLoading = computed(() => appStore.getPageLoading)
  const tagsView = computed(() => appStore.getTagsView)
  const fixedHeader = computed(() => appStore.getFixedHeader)

  const enterClassic = () => setEdition('classic')

  /**
   * 页面内自挂「旧侧栏」的路由（menus 有值）：
   * 不套完整壳层，只给一条极简新版顶栏（含日夜 / 切回老版）+ 悬浮舞台内容区。
   */
  const renderPageShell = (menus: AppRouteRecordRaw[], title?: string) => {
    return (
      <div class="ap-shell ap-shell--page">
        <main class="ap-stage">
          <AppleToolHeader menus={menus} title={title} />
          <ElScrollbar v-loading={pageLoading.value} class="ap-stage__scroll">
            <AppView />
          </ElScrollbar>
        </main>
      </div>
    )
  }

  const renderApple = () => {
    return (
      <div class="ap-shell">
        <AppleShellSidebar onOpen-classic={enterClassic} />
        <main class="ap-stage">
          <AppleToolHeader />
          {tagsView.value ? <TagsView class="ap-stage__tags" /> : undefined}
          <ElScrollbar
            v-loading={pageLoading.value}
            class={[
              'ap-stage__scroll',
              { 'ap-stage__scroll--fixed': fixedHeader.value && tagsView.value }
            ]}
          >
            <AppView />
          </ElScrollbar>
        </main>
      </div>
    )
  }

  return {
    renderApple,
    renderPageShell
  }
}
