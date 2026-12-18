<script lang="tsx">
import { computed, defineComponent, unref } from 'vue'
import { useAppStore } from '@/store/modules/app'
import { Backtop } from '@/components/Backtop'
import { Setting } from '@/layout/components/Setting'
import { useRenderLayout } from './components/useRenderLayout'
import { useUiEdition } from '@/hooks/web/useUiEdition'
import { useDesign } from '@/hooks/web/useDesign'
import { getLayoutRenderMode } from '@/utils/layout'
import ChannelAgentPanel from '@/views/channel/components/agent/ChannelAgentPanel.vue'
import ClassicEditionBanner from './components/apple/ClassicEditionBanner.vue'
import LiquidCanvasLayer from '@/design/engine/LiquidCanvasLayer.vue'
import LiquidShell from '@/design/components/LiquidShell.vue'

const { getPrefixCls } = useDesign()

const prefixCls = getPrefixCls('layout')

const appStore = useAppStore()

// 是否是移动端
const mobile = computed(() => appStore.getMobile)

// 菜单折叠
const collapse = computed(() => appStore.getCollapse)

const layout = computed(() => appStore.getLayout)

/**
 * 九期 Phase 0：liquid 走「WebGL 光场画布 + 液态玻璃壳层」；
 * classic 100% 保持原 useRenderLayout() 老版布局，一行不改。
 */
const { isLiquid } = useUiEdition()

// 多页签关闭时，把页签高度归零，避免各布局里的 calc(100% - top-tool - tags-view) 留出空白
const tagsViewHeight = computed(() => (appStore.getTagsView ? undefined : '0px'))

const handleClickOutside = () => {
  appStore.setCollapse(true)
}

const renderClassicLayout = () => {
  switch (getLayoutRenderMode(unref(layout))) {
    case 'classic':
      const { renderClassic } = useRenderLayout()
      return renderClassic()
    case 'topLeft':
      const { renderTopLeft } = useRenderLayout()
      return renderTopLeft()
    case 'top':
      const { renderTop } = useRenderLayout()
      return renderTop()
    case 'cutMenu':
      const { renderCutMenu } = useRenderLayout()
      return renderCutMenu()
    default:
      break
  }
}

export default defineComponent({
  name: 'Layout',
  setup() {
    return () => (
      <section
        class={[
          prefixCls,
          `${prefixCls}__${layout.value}`,
          `${prefixCls}__${getLayoutRenderMode(layout.value)}`,
          'w-[100%] h-[100%] relative'
        ]}
        style={tagsViewHeight.value ? `--tags-view-height: ${tagsViewHeight.value}` : undefined}
      >
        {mobile.value && !collapse.value ? (
          <div
            class="absolute left-0 top-0 z-99 h-full w-full bg-[var(--el-color-black)] opacity-30"
            onClick={handleClickOutside}
          ></div>
        ) : undefined}

        {unref(isLiquid) ? (
          <>
            {/* 单实例 WebGL 光场画布：切回 classic 时立即 destroy 并隐藏 */}
            <LiquidCanvasLayer />
            <LiquidShell />
          </>
        ) : (
          renderClassicLayout()
        )}

        {/* 回到顶部只认经典版的滚动容器；新版壳层没有这个容器，ElBacktop 挂载时会抛错，
            开发态下这个错误会打断同一批次其它组件的 mounted（商机列表因此一直转骨架） */}
        {unref(isLiquid) ? undefined : <Backtop></Backtop>}

        <Setting></Setting>

        <ChannelAgentPanel></ChannelAgentPanel>

        {/* 切回经典老版时左下角留一枚「回到新版」细胶囊，随时可切回 */}
        <ClassicEditionBanner />
      </section>
    )
  }
})
</script>

<style lang="scss" scoped>
$prefix-cls: #{$namespace}-layout;

.#{$prefix-cls} {
  background-color: var(--app-content-bg-color);
}
</style>
