<template>
  <!--
    左侧导航页：一个路由下面用左侧二级导航装若干个原独立页面。
    和 MergedTabsPage 的区别：页签太多（设置 10 项）时横向页签会换行/挤压，
    改成左导航后每一项都看得见，也不会出现「三层页签套娃」。

    九期 Phase 3：新版（liquid）下接入 useSpringPill —— 选中项背后一枚绝对定位的
    弹簧胶囊浮层，切换时用 transform + width/height 滑过去；classic 老版保持原样式。
  -->
  <div class="sidenav-page">
    <nav
      ref="navRef"
      class="sidenav-page__nav"
      :class="{ 'liquid-seg': isLiquid }"
      :data-glass="isLiquid ? 'card' : undefined"
    >
      <!-- 新版才有滑块浮层；老版不渲染，零污染 -->
      <i v-if="isLiquid" class="pill" aria-hidden="true"></i>
      <!-- 每项可以带一枚「待处理」角标（如财务的待开票 / 待查账条数），没角标就不占位 -->
      <div
        v-for="item in visibleTabs"
        :key="item.key"
        class="sidenav-page__item"
        :class="{ 'is-active': active === item.key, on: isLiquid && active === item.key }"
        @click="select(item.key)"
      >
        <span class="sidenav-page__label">{{ item.label }}</span>
        <span v-if="item.badge && item.badge() > 0" class="sidenav-page__badge">{{
          item.badge() > 99 ? '99+' : item.badge()
        }}</span>
        <!-- R-02：子页里的「一行轻提示」（如待补票号），收到所在项后面，不再压在整页头顶占半屏 -->
        <span v-if="item.hint && item.hint()" class="sidenav-page__hint" :title="item.hint()">{{
          item.hint()
        }}</span>
      </div>
    </nav>
    <div class="sidenav-page__body">
      <!-- v-for 与 v-if 不能写在同一元素上（lint 报错），用 template 包一层 -->
      <template v-if="active">
        <component :is="comp" v-for="(comp, index) in comps" :key="index" />
      </template>
    </div>
  </div>
</template>

<script setup lang="ts">
import type { Component } from 'vue'
import { checkPermi } from '@/utils/permission'
import { useUiEdition } from '@/hooks/web/useUiEdition'
import { useSpringPill } from '@/design/motion/useSpringPill'

defineOptions({ name: 'ChannelSideNavPage' })

const props = defineProps<{
  /** 每项：key + 标题 + 组件（用 defineAsyncComponent 按需加载）。一项可以装多个组件，依次往下排 */
  tabs: {
    key: string
    label: string
    comp: Component | Component[]
    perm?: string[]
    badge?: () => number
    /** 一行轻提示文字（如「3 张票未填票号」），在该项旁以小字显示 */
    hint?: () => string
  }[]
  /** 默认选中的项 */
  defaultTab?: string
}>()

const route = useRoute()
const { isLiquid } = useUiEdition()

/** 页签的权限过滤：没写 perm 的照常显示，写了的要求满足（如仅总控可见的「内部人力成本」） */
const visibleTabs = computed(() =>
  props.tabs.filter((tab) => !tab.perm?.length || checkPermi(tab.perm))
)

/** 认不出项（老链接指向已删的项、或当前账号无权限看到该项）就回默认项，别让内容区空着 */
const resolveTab = (key?: unknown) => {
  const visible = visibleTabs.value
  return visible.some((tab) => tab.key === key)
    ? String(key)
    : props.defaultTab && visible.some((tab) => tab.key === props.defaultTab)
      ? props.defaultTab
      : (visible[0]?.key ?? props.tabs[0]?.key ?? '')
}

const active = ref(resolveTab(route.query.tab))

const comps = computed<Component[]>(() => {
  const item = props.tabs.find((tab) => tab.key === active.value)
  if (!item) return []
  return Array.isArray(item.comp) ? item.comp : [item.comp]
})

const select = (key: string) => {
  active.value = key
}

// 页面被 keep-alive 缓存后，带着新 ?tab= 再进来不会重新 setup，这里跟着路由切
watch(
  () => route.query.tab,
  (tab) => {
    const next = resolveTab(tab)
    if (next && next !== active.value) {
      active.value = next
    }
  }
)

/** 弹簧胶囊：选中项变化 / 侧栏尺寸变化时把 .pill 滑到当前 .on 项上 */
const navRef = ref<HTMLElement | null>(null)
const { update, rebind } = useSpringPill(navRef, active)

/** 权限过滤会改变可见项数量（切账号 / 登录态变化）：当前页签若已不可见就回落默认页签，再重新绑定尺寸观察 */
watch(visibleTabs, () => {
  if (!visibleTabs.value.some((tab) => tab.key === active.value)) {
    const next = resolveTab(undefined)
    if (next && next !== active.value) {
      active.value = next
    }
  }
  nextTick(() => {
    update()
    rebind()
  })
})

/** 让外层（如财务容器页的今日待办看板）能切到指定子页 */
defineExpose({ select, current: active })
</script>

<style scoped>
/* 七期 A-09：设置 / 财务 / 合并页的左二级导航 —— Apple 侧栏式银雾栏 */
.sidenav-page {
  display: flex;
  gap: 16px;
  align-items: flex-start;
}

.sidenav-page__nav {
  position: sticky;
  top: 0;
  display: flex;
  flex: 0 0 152px;
  flex-direction: column;
  gap: 1px;
  padding: 4px;
}

.sidenav-page__item {
  position: relative;
  z-index: 1;
  display: flex;
  flex-wrap: wrap;
  gap: 2px 8px;
  align-items: center;
  justify-content: space-between;
  padding: 7px 10px;
  font-size: 14px;
  color: var(--el-text-color-regular);
  cursor: pointer;
  user-select: none;
  border-radius: 6px;
}

.sidenav-page__item:hover {
  color: var(--el-text-color-primary);
  background: var(--ap-bg-hover, var(--el-fill-color-light));
}

.sidenav-page__item.is-active {
  font-weight: 600;
  color: var(--ap-cobalt, var(--el-color-primary));
  background: var(--ap-cobalt-bg, var(--el-color-primary-light-9));
}

/* R-02：子页轻提示——不抢眼的小字，悬停看全句。
   独占第二行：与标签挤一行时会把「开票台账」压成「开票台 / 账」两行（e2e-full P1-6） */
.sidenav-page__label {
  white-space: nowrap;
}

.sidenav-page__hint {
  flex: 1 0 100%;
  order: 3;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 11px;
  font-weight: 400;
  color: var(--el-color-warning-dark-2);
}

.sidenav-page__item:not(.is-active) .sidenav-page__hint {
  color: var(--el-text-color-placeholder);
}

.sidenav-page__body {
  flex: 1;
  min-width: 0;
}

/* ------------------------------------------------------------------ */
/* 九期 Phase 3：新版弹簧胶囊左导航（classic 老版完全不受影响）        */
/* ------------------------------------------------------------------ */
html[data-ui-edition='liquid'] .sidenav-page__nav.liquid-seg {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 6px;
  background: transparent;
  border-radius: var(--r);
}

html[data-ui-edition='liquid'] .sidenav-page__nav.liquid-seg > .pill {
  position: absolute;
  top: 0;
  left: 0;
  z-index: 0;
  border-radius: var(--rc);
  background: var(--pill);
  box-shadow: var(--pillsh);
  pointer-events: none;
  transition:
    transform calc(440ms / var(--speed)) cubic-bezier(0.3, 1.1, 0.4, 1),
    width calc(440ms / var(--speed)) cubic-bezier(0.3, 1.1, 0.4, 1),
    height calc(300ms / var(--speed));
}

html[data-ui-edition='liquid'] .sidenav-page__nav.liquid-seg .sidenav-page__item {
  padding: 7px 10px;
  font-size: 13px;
  color: var(--tx2);
  background: transparent;
  border-radius: var(--rc);
}

html[data-ui-edition='liquid'] .sidenav-page__nav.liquid-seg .sidenav-page__item:hover {
  color: var(--tx);
  background: transparent;
}

html[data-ui-edition='liquid'] .sidenav-page__nav.liquid-seg .sidenav-page__item.is-active {
  color: var(--tx);
  background: transparent;
}

html[data-ui-edition='liquid'] .sidenav-page__nav.liquid-seg .sidenav-page__item.is-active.on {
  font-weight: 600;
  color: var(--tx);
}

/* 右侧主内容区：透明不遮挡底层光场（子卡片各自挂 data-glass 承担玻璃面） */
html[data-ui-edition='liquid'] .sidenav-page__body {
  background: transparent;
  border-radius: var(--r);
}

@media (prefers-reduced-motion: reduce) {
  html[data-ui-edition='liquid'] .sidenav-page__nav.liquid-seg > .pill {
    transition: none;
  }
}
</style>
