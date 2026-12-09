<script lang="tsx">
/**
 * 七期 A-02：新版视图顶栏
 *
 * 照 ref-1a-*.png 顶栏：柔和凹槽 ⌘K 搜索框（左）→ 收件箱飘着钴蓝胶囊数字（中右）
 * → 太阳/月亮日夜切换 → 「经典老版 ⇄ 新版视图」切换胶囊 → 用户头像。
 * 新版只保留这几个高频入口，其余（站内信、租户切换、面包屑）留给老版，避免再次膨胀。
 */
import { defineComponent, computed, onMounted, onBeforeUnmount } from 'vue'
import { useRoute } from 'vue-router'
import { useAppStore } from '@/store/modules/app'
import { useUiEdition } from '@/hooks/web/useUiEdition'
import { useAgentContext, CHANNEL_DATA_CHANGED } from '@/views/channel/components/agent/useAgentContext'
import { InboxApi } from '@/api/channel/inbox'
import { checkPermi } from '@/utils/permission'
import ChannelGlobalSearch from '@/views/channel/components/GlobalSearch.vue'
import ChIcon from '@/views/channel/components/ChIcon.vue'
import { UserInfo } from '@/layout/components/UserInfo'

export default defineComponent({
  name: 'AppleToolHeader',
  props: {
    menus: {
      type: Array as () => AppRouteRecordRaw[] | null,
      default: null
    },
    /** 页面自挂旧侧栏时，用页面自己的标题做上下文（route.meta.title 未必存在） */
    title: {
      type: String,
      default: ''
    }
  },
  setup(props) {
    const appStore = useAppStore()
    const route = useRoute()
    const { toggleEdition } = useUiEdition()
    const { openAgent } = useAgentContext()

    const isDark = computed(() => appStore.getIsDark)
    const toggleDark = () => appStore.setIsDark(!isDark.value)

    const canUseAgent = computed(() => checkPermi(['channel:assistant:query']))
    const canUseInbox = computed(() => checkPermi(['channel:inbox:query']))
    const showEntry = computed(() => canUseAgent.value || canUseInbox.value)

    const isChannelRoute = computed(() => route.path.startsWith('/channel'))
    const isFullShell = computed(() => !props.menus)

    /** 收件待确认条数：确认入库/忽略后靠 CHANNEL_DATA_CHANGED 刷新 */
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

    onMounted(refreshInboxBadge)
    onBeforeUnmount(() => window.removeEventListener(CHANNEL_DATA_CHANGED, refreshInboxBadge))
    window.addEventListener(CHANNEL_DATA_CHANGED, refreshInboxBadge)

    return () => (
      <header class="ap-top">
        <div class="ap-top__left">
          {isFullShell.value ? (
            <span class="ap-top__ctx">
              <ChIcon name="folder" size={13} />
              <span>{props.title || (route.meta?.title ? String(route.meta.title) : '经营工作台')}</span>
            </span>
          ) : undefined}
          {isChannelRoute.value ? <ChannelGlobalSearch color="var(--ap-ink-2)" /> : undefined}
        </div>

        <div class="ap-top__right">
          {showEntry.value ? (
            <button
              type="button"
              class="ap-top__well ap-top__entry"
              title={canUseAgent.value ? '记一笔 / 助手' : '待确认收件'}
              onClick={() => openAgent()}
            >
              <ChIcon name={canUseAgent.value ? 'inbox' : 'inbox'} size={15} />
              <span>{canUseAgent.value ? '记一笔' : '收件'}</span>
              {inboxBadge.value > 0 ? (
                <i class="ap-top__badge">{inboxBadge.value > 99 ? '99+' : inboxBadge.value}</i>
              ) : undefined}
            </button>
          ) : undefined}

          <button
            type="button"
            class="ap-top__icon-btn"
            title={isDark.value ? '切到日间' : '切到夜间'}
            onClick={toggleDark}
          >
            <ChIcon name={isDark.value ? 'sun' : 'moon'} size={16} />
          </button>

          <button type="button" class="ap-top__edition" title="切回经典老版视图" onClick={toggleEdition}>
            <ChIcon name="layers" size={14} />
            <span>经典老版</span>
          </button>

          <UserInfo />
        </div>
      </header>
    )
  }
})
</script>

<style scoped>
.ap-top {
  display: flex;
  flex: none;
  align-items: center;
  justify-content: space-between;
  height: 44px;
  padding: 0 12px 0 14px;
  background: var(--ap-bg-stage);
  border-bottom: 0.5px solid var(--ap-line);
}

.ap-top__left,
.ap-top__right {
  display: flex;
  gap: 8px;
  align-items: center;
  min-width: 0;
}

.ap-top__ctx {
  display: inline-flex;
  gap: 6px;
  align-items: center;
  padding-right: 6px;
  font-size: 12.5px;
  color: var(--ap-ink-3);
  white-space: nowrap;
}

/* 顶栏右侧动作键：统一 28px 陶瓷白徽章按钮与微阴影 */
.ap-top__well {
  display: inline-flex;
  gap: 6px;
  align-items: center;
  height: 28px;
  padding: 0 10px;
  font-size: 12px;
  font-weight: 500;
  color: var(--ap-ink-1);
  background: var(--ap-bg-card);
  border: 0.5px solid var(--ap-line-strong);
  border-radius: var(--ap-r-ctrl, 8px);
  box-shadow: var(--ap-shadow-ctrl);
  transition:
    background-color 0.14s ease,
    border-color 0.14s ease,
    color 0.14s ease;
}

.ap-top__entry {
  cursor: pointer;
}

.ap-top__entry:hover {
  color: var(--ap-ink-1);
  background: var(--ap-bg-subtle);
}

.ap-top__badge {
  min-width: 16px;
  height: 16px;
  padding: 0 5px;
  font-family: var(--ap-font-num);
  font-size: 10.5px;
  font-style: normal;
  line-height: 16px;
  color: #fff;
  text-align: center;
  background: var(--ap-cobalt-btn);
  border-radius: 999px;
}

.ap-top__icon-btn {
  position: relative;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  padding: 0;
  color: var(--ap-ink-2);
  cursor: pointer;
  background: var(--ap-bg-card);
  border: 0.5px solid var(--ap-line-strong);
  border-radius: var(--ap-r-ctrl, 8px);
  outline: none;
  box-shadow: var(--ap-shadow-ctrl);
  transition:
    background-color 0.14s ease,
    color 0.14s ease;
}

/* 顶栏压到 44px 后，图标键本体 28px，用伪元素把可点区域撑到 36px */
.ap-top__icon-btn::before {
  position: absolute;
  width: 36px;
  height: 36px;
  content: '';
}

.ap-top__icon-btn:focus-visible {
  box-shadow: 0 0 0 2px var(--ap-cobalt-bd);
}

.ap-top__icon-btn:hover {
  color: var(--ap-ink-1);
  background: var(--ap-bg-subtle);
}

.ap-top__edition {
  display: inline-flex;
  gap: 5px;
  align-items: center;
  height: 28px;
  padding: 0 10px;
  font-size: 12px;
  font-weight: 500;
  color: var(--ap-ink-2);
  cursor: pointer;
  background: var(--ap-bg-card);
  border: 0.5px solid var(--ap-line-strong);
  border-radius: var(--ap-r-ctrl, 8px);
  outline: none;
  box-shadow: var(--ap-shadow-ctrl);
  transition:
    background-color 0.14s ease,
    color 0.14s ease,
    border-color 0.14s ease;
}

.ap-top__edition:hover {
  color: var(--ap-cobalt);
  background: var(--ap-bg-subtle);
  border-color: var(--ap-cobalt-bd);
}
</style>
