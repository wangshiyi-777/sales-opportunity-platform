<script lang="ts" setup>
/**
 * 七期 A-01 / A-02：经典老版提示条
 *
 * 切到「经典老版」时（html[data-ui-edition='classic']），全站右上角浮一条细胶囊：
 * 「当前是经典老版 · 回到新版视图」，点一下零刷新切回 Apple 1A/1B。
 * Apple 模式下整条不渲染，不占任何版面。
 */
import { useUiEdition } from '@/hooks/web/useUiEdition'

defineOptions({ name: 'ClassicEditionBanner' })

const { isClassic, setEdition } = useUiEdition()

const backToApple = () => setEdition('apple')
</script>

<template>
  <button
    v-if="isClassic"
    type="button"
    class="classic-banner"
    title="切回 Apple 新版视图"
    @click="backToApple"
  >
    <span class="classic-banner__dot"></span>
    当前是经典老版
    <span class="classic-banner__link">回到新版视图 ›</span>
  </button>
</template>

<style scoped>
.classic-banner {
  position: fixed;
  /*
   * 七期：贴屏幕底边居中（离底 14px），只压在外面的空白处；
   * 不占顶栏、不挡页面标题、不盖右上角头像与返回键。
   */
  bottom: 14px;
  left: 50%;
  transform: translateX(-50%);
  z-index: 2600;
  display: inline-flex;
  gap: 7px;
  align-items: center;
  height: 28px;
  padding: 0 11px;
  font-size: 12px;
  color: var(--el-color-primary);
  cursor: pointer;
  background: var(--el-bg-color-overlay, #fff);
  border: 1px solid var(--el-border-color);
  border-radius: 999px;
  box-shadow: 0 1px 3px rgb(16 24 40 / 8%);
}



.classic-banner__dot {
  width: 5.5px;
  height: 5.5px;
  background: var(--el-color-primary);
  border-radius: 50%;
}

.classic-banner__link {
  font-weight: 500;
}

.classic-banner:hover {
  background: var(--el-color-primary-light-9);
}
</style>
