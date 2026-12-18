<script lang="tsx">
import { defineComponent, computed, onMounted, onBeforeUnmount } from 'vue'
import { Message } from '@/layout/components/Message'
import { Collapse } from '@/layout/components/Collapse'
import { UserInfo } from '@/layout/components/UserInfo'
import { Breadcrumb } from '@/layout/components/Breadcrumb'
import RouterSearch from '@/components/RouterSearch/index.vue'
import ChannelGlobalSearch from '@/views/channel/components/GlobalSearch.vue'
import { useAgentContext, CHANNEL_DATA_CHANGED } from '@/views/channel/components/agent/useAgentContext'
import { InboxApi } from '@/api/channel/inbox'
import { useRoute } from 'vue-router'
import TenantVisit from '@/layout/components/TenantVisit/index.vue'
import { useAppStore } from '@/store/modules/app'
import { useDesign } from '@/hooks/web/useDesign'
import { Icon } from '@/components/Icon'
import { checkPermi } from '@/utils/permission'
import { isHorizontalMenuLayout, isMixedNavLayout, isTwoColumnLayout } from '@/utils/layout'
import { useUiEdition } from '@/hooks/web/useUiEdition'
import { useLiquidAppearance } from '@/design/engine/useLiquidAppearance'

const { getPrefixCls, variables } = useDesign()

const prefixCls = getPrefixCls('tool-header')

const appStore = useAppStore()

// 面包屑
const breadcrumb = computed(() => appStore.getBreadcrumb)

// 折叠图标
const hamburger = computed(() => appStore.getHamburger)

// 搜索图片
const search = computed(() => appStore.search)

// 布局
const layout = computed(() => appStore.getLayout)

// 消息图标
const message = computed(() => appStore.getMessage)

/**
 * 九期 Phase 0：老版顶栏（仅 classic 版渲染）。
 * - 保留原有入口与顺序，一行不改；
 * - 「记一笔 / 助手」入口与日/夜切换改走外观引擎，保证与新版同一份日/夜状态；
 * - 额外给一枚「回到新版」入口，零 Emoji。
 */
const { isClassic, setEdition } = useUiEdition()
const { theme, toggleDark } = useLiquidAppearance()
const backToLiquid = () => setEdition('liquid')

// 租户切换权限
const hasTenantVisitPermission = computed(
  () => import.meta.env.VITE_APP_TENANT_ENABLE === 'true' && checkPermi(['system:tenant:visit'])
)

// 业务助手入口（原来悬浮在右下角，会盖住分页；现在放到顶栏）
const { openAgent } = useAgentContext()
const canUseAgent = computed(() => checkPermi(['channel:assistant:query']))
// 四期：没有助手权限但有收件权限的账号（纯研发/实施），顶栏只挂「待确认收件」
const canUseInbox = computed(() => checkPermi(['channel:inbox:query']))

/**
 * 四期：顶栏「待确认收件」角标。
 *
 * 收件菜单已从侧栏撤掉，若顶栏不给条数，员工在手机端记的东西回到电脑上就完全看不见了。
 * 这里只在有收件查看权时拉一次，抽屉里确认入库后通过 CHANNEL_DATA_CHANGED 事件刷新。
 */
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

export default defineComponent({
  name: 'ToolHeader',
  setup() {
    const route = useRoute()
    // 顶栏收件角标：挂载时拉一次，抽屉里确认入库 / 忽略后刷新
    onMounted(refreshInboxBadge)
    onBeforeUnmount(() => window.removeEventListener(CHANNEL_DATA_CHANGED, refreshInboxBadge))
    window.addEventListener(CHANNEL_DATA_CHANGED, refreshInboxBadge)
    // 渠道业务页面用「业务数据搜索」（搜商机/客户/渠道/合同），其它页面仍是菜单搜索
    const isChannelRoute = computed(() => route.path.startsWith('/channel'))
    const showSidebarControl = computed(
      () => !isHorizontalMenuLayout(layout.value) || isMixedNavLayout(layout.value)
    )
    const showBreadcrumb = computed(() => !isHorizontalMenuLayout(layout.value))

    return () => (
      <div
        id={`${variables.namespace}-tool-header`}
        class={[
          prefixCls,
          'h-[var(--top-tool-height)] relative px-[var(--top-tool-p-x)] flex items-center justify-between',
          'dark:bg-[var(--el-bg-color)]'
        ]}
      >
        {showSidebarControl.value || showBreadcrumb.value ? (
          <div class="h-full flex items-center">
            {showSidebarControl.value && hamburger.value && !isTwoColumnLayout(layout.value) ? (
              <Collapse class="custom-hover" color="var(--top-header-text-color)"></Collapse>
            ) : undefined}
            {showBreadcrumb.value && breadcrumb.value ? (
              <Breadcrumb class="lt-md:hidden"></Breadcrumb>
            ) : undefined}
          </div>
        ) : undefined}
        <div class="h-full flex items-center">
          {hasTenantVisitPermission.value ? <TenantVisit /> : undefined}
          {isChannelRoute.value ? (
            <ChannelGlobalSearch color="var(--top-header-text-color)" />
          ) : search.value ? (
            <RouterSearch isModal={false} color="var(--top-header-text-color)" />
          ) : undefined}
          {/* 四期：三合一入口（对话 + 记一笔 + 待确认收件），只在这两个能力任一存在时渲染 */}
          {canUseAgent.value ? (
            <div
              class="custom-hover tool-header__entry"
              title="记一笔 / 助手"
              onClick={() => openAgent()}
            >
              <Icon color="var(--top-header-text-color)" size={18} icon="ep:chat-dot-round" />
              <span class="tool-header__entry-text">记一笔 / 助手</span>
              {inboxBadge.value > 0 ? (
                <span class="tool-header__badge">{inboxBadge.value > 99 ? '99+' : inboxBadge.value}</span>
              ) : undefined}
            </div>
          ) : canUseInbox.value ? (
            <div
              class="custom-hover tool-header__entry"
              title="记一笔"
              onClick={() => openAgent()}
            >
              <Icon color="var(--top-header-text-color)" size={18} icon="ep:tray-in" />
              <span class="tool-header__entry-text">记一笔</span>
              {inboxBadge.value > 0 ? (
                <span class="tool-header__badge">{inboxBadge.value > 99 ? '99+' : inboxBadge.value}</span>
              ) : undefined}
            </div>
          ) : undefined}
          {message.value ? (
            <Message class="custom-hover" color="var(--top-header-text-color)"></Message>
          ) : undefined}
          {/* 九期 Phase 0：老版顶栏同样能日/夜快切与一键回到新版（零 Emoji） */}
          {isClassic.value ? (
            <div
              class="custom-hover tool-header__entry"
              title={theme.value === 'dark' ? '切到日间' : '切到夜间'}
              onClick={toggleDark}
            >
              <Icon
                color="var(--top-header-text-color)"
                size={18}
                icon={theme.value === 'dark' ? 'ep:sunny' : 'ep:moon'}
              />
              <span class="tool-header__entry-text">
                {theme.value === 'dark' ? '切到日间' : '切到夜间'}
              </span>
            </div>
          ) : undefined}
          {isClassic.value ? (
            <div class="custom-hover tool-header__entry" title="回到新版视图" onClick={backToLiquid}>
              <Icon color="var(--top-header-text-color)" size={18} icon="ep:refresh-left" />
              <span class="tool-header__entry-text">回到新版</span>
            </div>
          ) : undefined}
          <UserInfo></UserInfo>
        </div>
      </div>
    )
  }
})
</script>

<style lang="scss" scoped>
$prefix-cls: #{$namespace}-tool-header;

.#{$prefix-cls} {
  transition: left var(--transition-time-02);
}

/* 四期：记一笔 / 助手 入口（图标 + 文字；窄屏只留图标） */
.tool-header__entry {
  display: flex;
  gap: 6px;
  align-items: center;
  padding: 0 8px;
  cursor: pointer;
}

.tool-header__badge {
  min-width: 16px;
  padding: 0 4px;
  font-size: 11px;
  line-height: 16px;
  color: #fff;
  text-align: center;
  background: var(--el-color-danger);
  border-radius: 8px;
  font-variant-numeric: tabular-nums;
}

.tool-header__entry-text {
  font-size: 13px;
  white-space: nowrap;
}

@media (width <= 1200px) {
  .tool-header__badge {
  min-width: 16px;
  padding: 0 4px;
  font-size: 11px;
  line-height: 16px;
  color: #fff;
  text-align: center;
  background: var(--el-color-danger);
  border-radius: 8px;
  font-variant-numeric: tabular-nums;
}

.tool-header__entry-text {
    display: none;
  }
}
</style>
