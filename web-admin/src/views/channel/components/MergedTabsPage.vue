<template>
  <!-- 合并页：一个路由下面用一层页签装若干个原独立页面（全站改版「6 个页面合成 1 个」的做法） -->
  <div class="merged-page">
    <el-tabs v-model="active" class="merged-page__tabs">
      <el-tab-pane v-for="tab in tabs" :key="tab.key" :label="tab.label" :name="tab.key">
        <component :is="tab.comp" v-if="active === tab.key" />
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup lang="ts">
import type { Component } from 'vue'

defineOptions({ name: 'ChannelMergedTabsPage' })

const props = defineProps<{
  /** 每个页签：key + 标题 + 组件（用 defineAsyncComponent 按需加载） */
  tabs: { key: string; label: string; comp: Component }[]
  /** 默认选中的页签 */
  defaultTab?: string
}>()

const route = useRoute()

/** 认不出页签（老链接指向已删的页签）就回默认页签，别让内容区空着 */
const resolveTab = (key?: unknown) =>
  props.tabs.some((tab) => tab.key === key)
    ? String(key)
    : (props.defaultTab ?? props.tabs[0]?.key ?? '')

// 支持 ?tab=xxx 直接落到某个页签（全局搜索、旧网址跳转都用得上）
const active = ref(resolveTab(route.query.tab))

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
