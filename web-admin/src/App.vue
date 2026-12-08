<script lang="ts" setup>
import { isDark } from '@/utils/is'
import { useAppStore } from '@/store/modules/app'
import { useDesign } from '@/hooks/web/useDesign'
import { CACHE_KEY, useCache } from '@/hooks/web/useCache'
import routerSearch from '@/components/RouterSearch/index.vue'
import { initUiEdition, useUiEdition } from '@/hooks/web/useUiEdition'

defineOptions({ name: 'APP' })

const { getPrefixCls } = useDesign()
const prefixCls = getPrefixCls('app')
const appStore = useAppStore()
const currentSize = computed(() => appStore.getCurrentSize)
const greyMode = computed(() => appStore.getGreyMode)
const { wsCache } = useCache()
const { isApple } = useUiEdition()

/**
 * 七期 A-01：先把新老版模式挂到 <html data-ui-edition>。
 * 新版（apple）以亮色银雾为主舞台，没存过主题就先给亮色；老版（classic）保持原深蓝侧栏。
 */
initUiEdition()

// 根据浏览器当前主题设置系统主题色
const setDefaultTheme = () => {
  let isDarkTheme = wsCache.get(CACHE_KEY.IS_DARK)
  if (isDarkTheme === null) {
    isDarkTheme = isDark()
  }
  appStore.setIsDark(isDarkTheme)
}
setDefaultTheme()
</script>
<template>
  <ConfigGlobal :size="currentSize">
    <div class="ap-app" :class="{ 'ap-app--apple': isApple }">
      <RouterView :class="greyMode ? `${prefixCls}-grey-mode` : ''" />
      <routerSearch />
    </div>
  </ConfigGlobal>
</template>
<style lang="scss">
$prefix-cls: #{$namespace}-app;

.size {
  width: 100%;
  height: 100%;
}

html,
body {
  @extend .size;

  padding: 0 !important;
  margin: 0;
  overflow: hidden;

  #app {
    @extend .size;
  }
}

/* 七期 A-02：resize 监听（移动端判断）需要 #app 这一层参与尺寸传导 */
.ap-app {
  width: 100%;
  height: 100%;
}

html[data-ui-edition='apple'] {
  #app {
    background: var(--ap-bg-shell);
  }
}

.#{$prefix-cls}-grey-mode {
  filter: grayscale(100%);
}
</style>
