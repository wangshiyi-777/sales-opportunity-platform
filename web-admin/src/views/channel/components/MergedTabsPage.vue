<template>
  <!-- 合并页：一个路由下面用一层页签装若干个原独立页面（全站改版「6 个页面合成 1 个」的做法） -->
  <div class="merged-page">
    <el-tabs v-model="active" class="merged-page__tabs" @tab-change="syncQuery">
      <el-tab-pane v-for="tab in visibleTabs" :key="tab.key" :label="tab.label" :name="tab.key">
        <component :is="tab.comp" v-if="active === tab.key" />
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup lang="ts">
import type { Component } from 'vue'
import { checkPermi } from '@/utils/permission'
import { useChannelPerm } from './useChannelPerm'

defineOptions({ name: 'ChannelMergedTabsPage' })

const props = defineProps<{
  /**
   * 每个页签：key + 标题 + 组件（用 defineAsyncComponent 按需加载）。
   *
   * perm：进入这个页签需要的权限码；不写表示所有人都能看。
   * secret：只有需要「老板私账」级别的页签才写 true（与 useChannelPerm.canSecret 同口径）。
   */
  tabs: { key: string; label: string; comp: Component; perm?: string[]; secret?: boolean }[]
  /** 默认选中的页签 */
  defaultTab?: string
}>()

const route = useRoute()
const { canSecret } = useChannelPerm()

/**
 * 四期（W-11）：合并页原来不分权限，10 个合并页都会把「电信欠款」这类私账页签亮出来，
 * 没权限的人一进来就落在第一个页签上，直接 403。
 * 这里与 SideNavPage 同一口径：按 perm / secret 过滤，过滤完再决定落哪个页签。
 */
const visibleTabs = computed(() =>
  props.tabs.filter((tab) => {
    if (tab.secret && !canSecret.value) return false
    return !tab.perm?.length || checkPermi(tab.perm)
  })
)

/** 认不出页签（老链接指向已删的页签 / 没权限的页签）就回默认页签，别让内容区空着 */
const resolveTab = (key?: unknown) =>
  visibleTabs.value.some((tab) => tab.key === key)
    ? String(key)
    : (visibleTabs.value.some((tab) => tab.key === props.defaultTab)
        ? String(props.defaultTab)
        : (visibleTabs.value[0]?.key ?? ''))

// 支持 ?tab=xxx 直接落到某个页签（全局搜索、旧网址跳转都用得上）
const active = ref(resolveTab(route.query.tab))

const router = useRouter()
/**
 * 手动切页签时把 ?tab= 同步到地址栏：
 * useChannelColumns 的存储键是按「路由 + 页签」拼的（W-2），
 * 不同步 query 的话三个页签仍会共用一份列设置。
 */
const syncQuery = (key: string | number) => {
  const next = String(key)
  if (String(route.query.tab ?? '') === next) return
  router.replace({ path: route.path, query: { ...route.query, tab: next } })
}

/** 权限变化（登录用户切换）后，当前页签可能已不可见，回落到第一个可见页签 */
watch(visibleTabs, () => {
  if (!visibleTabs.value.some((tab) => tab.key === active.value)) {
    active.value = visibleTabs.value[0]?.key ?? ''
  }
})

// 页面被 keep-alive 缓存后，带着新 ?tab= 再进来不会重新 setup，
// 这里跟着路由把页签切过去（例如「欠款列」跳到本页的电信欠款页签）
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
.merged-page {
  padding: 0 12px;
}

.merged-page__tabs :deep(.el-tabs__header) {
  margin-bottom: 8px;
}
</style>
