<template>
  <!--
    左侧导航页：一个路由下面用左侧二级导航装若干个原独立页面。
    和 MergedTabsPage 的区别：页签太多（设置 10 项）时横向页签会换行/挤压，
    改成左导航后每一项都看得见，也不会出现「三层页签套娃」。
  -->
  <div class="sidenav-page">
    <nav class="sidenav-page__nav">
      <div
        v-for="item in tabs"
        :key="item.key"
        class="sidenav-page__item"
        :class="{ 'is-active': active === item.key }"
        @click="select(item.key)"
      >
        {{ item.label }}
      </div>
    </nav>
    <div class="sidenav-page__body">
      <component :is="comp" v-for="(comp, index) in comps" :key="index" v-if="active" />
    </div>
  </div>
</template>

<script setup lang="ts">
import type { Component } from 'vue'

defineOptions({ name: 'ChannelSideNavPage' })

const props = defineProps<{
  /** 每项：key + 标题 + 组件（用 defineAsyncComponent 按需加载）。一项可以装多个组件，依次往下排 */
  tabs: { key: string; label: string; comp: Component | Component[] }[]
  /** 默认选中的项 */
  defaultTab?: string
}>()

const route = useRoute()

/** 认不出项（老链接指向已删的项）就回默认项，别让内容区空着 */
const resolveTab = (key?: unknown) =>
  props.tabs.some((tab) => tab.key === key)
    ? String(key)
    : (props.defaultTab ?? props.tabs[0]?.key ?? '')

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
</script>

<style scoped>
.sidenav-page {
  display: flex;
  gap: 16px;
  align-items: flex-start;
}

.sidenav-page__nav {
  flex: 0 0 150px;
  display: flex;
  flex-direction: column;
  gap: 2px;
  position: sticky;
  top: 0;
}

.sidenav-page__item {
  padding: 8px 12px;
  border-radius: 6px;
  font-size: 14px;
  color: var(--el-text-color-regular);
  cursor: pointer;
  user-select: none;
}

.sidenav-page__item:hover {
  background: var(--el-fill-color-light);
}

.sidenav-page__item.is-active {
  background: var(--el-color-primary-light-9);
  color: var(--el-color-primary);
  font-weight: 600;
}

.sidenav-page__body {
  flex: 1;
  min-width: 0;
}
</style>
