<template>
  <!--
    合并页：一个路由下面用一层页签装若干个原独立页面（全站改版「6 个页面合成 1 个」的做法）。

    九期 Phase 3：新版（liquid）用「柔和玻璃分段导航栏」（.liquid-seg + 弹簧胶囊）替换
    下划线页签；classic 老版保持原生 el-tabs，零污染。两种形态的 ?tab= 行为完全一致。
  -->
  <div class="merged-page">
    <!-- 新版：玻璃分段导航 + 弹簧滑块 -->
    <template v-if="isLiquid">
      <nav ref="segRef" class="merged-page__seg liquid-seg" data-glass="card" role="tablist">
        <i class="pill" aria-hidden="true"></i>
        <button
          v-for="tab in visibleTabs"
          :key="tab.key"
          type="button"
          role="tab"
          :aria-selected="active === tab.key"
          :class="{ on: active === tab.key }"
          @click="pick(tab.key)"
        >
          {{ tab.label }}
        </button>
      </nav>
      <div class="merged-page__body">
        <component :is="currentComp" v-if="active" />
      </div>
    </template>

    <!-- 老版：原 el-tabs -->
    <el-tabs v-else v-model="active" class="merged-page__tabs" @tab-change="syncQuery">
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
import { useUiEdition } from '@/hooks/web/useUiEdition'
import { useSpringPill } from '@/design/motion/useSpringPill'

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
const { isLiquid } = useUiEdition()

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
    : visibleTabs.value.some((tab) => tab.key === props.defaultTab)
      ? String(props.defaultTab)
      : (visibleTabs.value[0]?.key ?? '')

// 支持 ?tab=xxx 直接落到某个页签（全局搜索、旧网址跳转都用得上）
const active = ref(resolveTab(route.query.tab))

/** 新版只挂载当前页签（与老版 el-tab-pane 的 v-if 同一口径） */
const currentComp = computed(() => visibleTabs.value.find((tab) => tab.key === active.value)?.comp)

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

/** 新版分段栏点击：切页签并同步 ?tab=（与老版 tab-change 完全同一口径） */
const pick = (key: string) => {
  if (key === active.value) return
  active.value = key
  syncQuery(key)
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

/** 新版分段栏的弹簧滑块：选中项变化 / 尺寸变化时滑到当前 .on 项上 */
const segRef = ref<HTMLElement | null>(null)
const { update, rebind } = useSpringPill(segRef, active)

watch(visibleTabs, () =>
  nextTick(() => {
    update()
    rebind()
  })
)
</script>

<style scoped>
.merged-page {
  padding: 0 12px;
}

.merged-page__tabs :deep(.el-tabs__header) {
  margin-bottom: 8px;
}

/* 新版：分段导航栏贴着内容区上沿，下面留 12px 呼吸位 */
.merged-page__seg {
  margin-bottom: 12px;
}

.merged-page__body {
  min-width: 0;
}

/* 新版：顶部玻璃分段栏与内容壳层响应 --r 与透明底（classic 老版零污染） */
html[data-ui-edition='liquid'] .merged-page__seg {
  padding: 6px;
  background: transparent;
  border-radius: var(--r);
}

html[data-ui-edition='liquid'] .merged-page__seg > button {
  border-radius: var(--rc);
}

html[data-ui-edition='liquid'] .merged-page__body {
  background: transparent;
  border-radius: var(--r);
}
</style>
