<script lang="ts" setup>
/**
 * 经典老版提示条（liquid ⇄ classic 的回程入口）
 *
 * 切到「经典老版」时（html[data-ui-edition='classic']），全站左下角浮一条细胶囊：
 * 「当前是经典老版 · 回到新版」，点一下零刷新切回 LiquidGlass 新版。
 * liquid 模式下整条不渲染，不占任何版面。
 *
 * 切回时**保留当时的日/夜状态**（由 useLiquidAppearance 负责），不强行改回暗黑或日间。
 */
import { useUiEdition } from '@/hooks/web/useUiEdition'
import { useLiquidAppearance } from '@/design/engine/useLiquidAppearance'

defineOptions({ name: 'ClassicEditionBanner' })

const { isClassic } = useUiEdition()
const { toLiquid } = useLiquidAppearance()
</script>

<template>
  <button
    v-if="isClassic"
    type="button"
    class="classic-banner"
    title="切回 LiquidGlass 新版视图"
    @click="toLiquid"
  >
    <span class="classic-banner__dot"></span>
    <span class="classic-banner__text">经典老版</span>
    <span class="classic-banner__link">回到新版 ›</span>
  </button>
</template>

<style scoped>
/*
 * 老版提示胶囊固定在「左侧导航栏底部空白区」（宽 210px 那条，右边永远没有内容），
 * 既不挡列表文字、不盖右上角头像，也不遮挡任何行内点击。
 * 窄屏（<900px）侧栏收起时改成贴左下角，同样压在外面的空白处。
 */
.classic-banner {
  position: fixed;
  bottom: 16px;
  left: 14px;
  z-index: 2600;
  display: inline-flex;
  gap: 7px;
  align-items: center;
  max-width: 186px;
  height: 30px;
  padding: 0 11px;
  font-size: 12px;
  color: var(--el-color-primary);
  cursor: pointer;
  background: var(--el-bg-color-overlay, #fff);
  border: 1px solid var(--el-border-color);
  border-radius: 999px;
  box-shadow: 0 1px 3px rgb(16 24 40 / 8%);
}

.classic-banner__text,
.classic-banner__link {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.classic-banner__dot {
  flex: none;
  width: 5.5px;
  height: 5.5px;
  background: var(--el-color-primary);
  border-radius: 50%;
}

.classic-banner__link {
  flex: none;
  font-weight: 500;
}

.classic-banner:hover {
  background: var(--el-color-primary-light-9);
}
</style>
