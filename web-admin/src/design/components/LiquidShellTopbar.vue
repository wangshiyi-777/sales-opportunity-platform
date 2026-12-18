<template>
  <header class="lg-top">
    <div class="lg-top__left">
      <span class="lg-top__crumb">
        <ChannelSvgIcon name="proj" :size="16" />
        <span>{{ route.meta?.title ? String(route.meta.title) : '经营工作台' }}</span>
      </span>
      <ChannelGlobalSearch v-if="isChannelRoute" color="var(--tx2)" />
      <RouterSearch v-else :is-modal="false" color="var(--tx2)" />
    </div>

    <div class="lg-top__right">
      <TenantVisit v-if="hasTenantVisitPermission" />
      <button
        v-if="showEntry"
        type="button"
        class="lg-top__btn"
        :title="canUseAgent ? '记一笔 / 助手' : '待确认收件'"
        @click="openAgent()"
      >
        <ChannelSvgIcon name="inbox" :size="16" />
        <span class="lg-top__btn-text">{{ canUseAgent ? '记一笔' : '收件' }}</span>
        <i v-if="inboxBadge > 0" class="lg-top__badge">
          {{ inboxBadge > 99 ? '99+' : inboxBadge }}
        </i>
      </button>

      <Message class="lg-top__msg" color="var(--tx2)" />

      <div ref="apBox" class="lg-top__ap">
        <button
          type="button"
          class="lg-top__icon"
          title="外观调节"
          :aria-expanded="appearanceOpen"
          @click="emit('update:appearanceOpen', !appearanceOpen)"
        >
          <ChannelSvgIcon name="sliders" :size="17" />
        </button>
        <AppearancePopover
          :model-value="appearanceOpen"
          @update:model-value="emit('update:appearanceOpen', $event)"
        />
      </div>

      <button
        type="button"
        class="lg-top__icon"
        :title="theme === 'dark' ? '切到日间' : '切到夜间'"
        @click="toggleDark"
      >
        <ChannelSvgIcon :name="theme === 'dark' ? 'sun' : 'moon'" :size="17" />
      </button>

      <button type="button" class="lg-top__btn" title="切回经典老版视图" @click="toClassic">
        <ChannelSvgIcon name="layers" :size="16" />
        <span class="lg-top__btn-text">经典老版</span>
      </button>

      <UserInfo />
    </div>
  </header>
</template>

<script setup lang="ts">
import type { RouteLocationNormalizedLoaded } from 'vue-router'
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { UserInfo } from '@/layout/components/UserInfo'
import { Message } from '@/layout/components/Message'
import TenantVisit from '@/layout/components/TenantVisit/index.vue'
import RouterSearch from '@/components/RouterSearch/index.vue'
import ChannelGlobalSearch from '@/views/channel/components/GlobalSearch.vue'
import ChannelSvgIcon from '../icons/ChannelSvgIcon.vue'
import AppearancePopover from './AppearancePopover.vue'

/**
 * 液态玻璃主壳层的轻量顶栏（从 LiquidShell.vue 机械抽出，结构与类名原样搬）：
 * 面包屑 + 全局搜索、租户切换、记一笔 / 收件、消息、外观调节、日/夜快切、经典老版、用户信息。
 * 状态与动作由父组件经 props / emits 注入。
 */
defineOptions({ name: 'LiquidShellTopbar' })

const props = defineProps<{
  route: RouteLocationNormalizedLoaded
  isChannelRoute: boolean
  hasTenantVisitPermission: boolean
  showEntry: boolean
  canUseAgent: boolean
  inboxBadge: number
  appearanceOpen: boolean
  theme: 'light' | 'dark'
  openAgent: () => void
  toggleDark: () => void
  toClassic: () => void
}>()
const emit = defineEmits<{ 'update:appearanceOpen': [value: boolean] }>()
void props

const apBox = ref<HTMLElement | null>(null)

/** 点浮层外面或按 Esc 就收起：面板没有自己的遮罩，不能一直挂在屏幕上挡事 */
const onDocPointerDown = (event: MouseEvent) => {
  if (!props.appearanceOpen) return
  const target = event.target as Node | null
  if (apBox.value && target && apBox.value.contains(target)) return
  emit('update:appearanceOpen', false)
}
const onDocKeydown = (event: KeyboardEvent) => {
  if (event.key === 'Escape' && props.appearanceOpen) emit('update:appearanceOpen', false)
}

onMounted(() => {
  document.addEventListener('mousedown', onDocPointerDown, true)
  document.addEventListener('keydown', onDocKeydown)
})
onBeforeUnmount(() => {
  document.removeEventListener('mousedown', onDocPointerDown, true)
  document.removeEventListener('keydown', onDocKeydown)
})
</script>

<style scoped>
.lg-top {
  position: relative;
  /* R1-06：助手抽屉从顶栏下方（top: --ap-top-h）开始悬浮，顶栏按钮始终露在外面可点 */
  z-index: 25;
  display: flex;
  flex: none;
  gap: 10px;
  align-items: center;
  justify-content: space-between;
  height: var(--ap-top-h, 56px);
  padding: 0 28px;
}

.lg-top__left,
.lg-top__right {
  display: flex;
  gap: 8px;
  align-items: center;
  min-width: 0;
}

.lg-top__crumb {
  display: inline-flex;
  gap: 7px;
  align-items: center;
  margin-right: 6px;
  font-size: 13.5px;
  color: var(--tx2);
  white-space: nowrap;
}

.lg-top__btn {
  display: inline-flex;
  gap: 7px;
  align-items: center;
  height: 34px;
  padding: 0 14px;
  font-family: inherit;
  font-size: 13.5px;
  font-weight: 500;
  color: var(--tx);
  white-space: nowrap;
  cursor: pointer;
  background: rgba(var(--gl), 0.72);
  border: 0;
  border-radius: 999px;
  box-shadow: inset 0 0 0 1px var(--line);
  transition:
    transform 0.16s cubic-bezier(0.2, 0.8, 0.2, 1),
    background 0.2s;
}

.lg-top__btn:hover {
  background: rgba(var(--gl), 0.96);
}

.lg-top__btn:active {
  transform: scale(0.97);
}

.lg-top__btn-text {
  font-size: 13px;
}

.lg-top__badge {
  min-width: 16px;
  height: 16px;
  padding: 0 5px;
  font-family: var(--mono);
  font-size: 10.5px;
  font-style: normal;
  line-height: 16px;
  color: var(--ink-ctl-tx);
  text-align: center;
  background: var(--ink-ctl);
  border-radius: 999px;
  font-variant-numeric: tabular-nums;
}

.lg-top__icon {
  display: grid;
  place-items: center;
  width: 34px;
  height: 34px;
  color: var(--tx2);
  cursor: pointer;
  background: rgba(var(--gl), 0.72);
  border: 0;
  border-radius: 999px;
  box-shadow: inset 0 0 0 1px var(--line);
  transition:
    transform 0.16s cubic-bezier(0.2, 0.8, 0.2, 1),
    background 0.2s,
    color 0.2s;
}

.lg-top__icon:hover {
  color: var(--tx);
  background: rgba(var(--gl), 0.96);
}

.lg-top__icon:active {
  transform: scale(0.94);
}

.lg-top__ap {
  position: relative;
}

.lg-top__msg {
  display: inline-flex;
  align-items: center;
}

@media (width <= 1200px) {
  .lg-top__btn-text {
    display: none;
  }

  .lg-top__crumb {
    display: none;
  }
}
</style>
