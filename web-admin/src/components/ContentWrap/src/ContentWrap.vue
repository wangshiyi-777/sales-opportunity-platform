<script lang="ts" setup>
import { propTypes } from '@/utils/propTypes'
import { useDesign } from '@/hooks/web/useDesign'
import { useUiEdition } from '@/hooks/web/useUiEdition'

defineOptions({ name: 'ContentWrap' })

const { getPrefixCls } = useDesign()

const prefixCls = getPrefixCls('content-wrap')

/**
 * 九期 Phase 3：新版（liquid）下由 ContentWrap 统一充当「玻璃卡片容器」。
 * - 自动挂 data-glass="card"，交给全局唯一 WebGL 画布按 card 档位渲染；
 * - 统一圆角 / 内边距，并把内层再套的描边白卡压平（零嵌套白卡）；
 * - classic 老版保持原生 ElCard 样式，零污染。
 */
const { isLiquid } = useUiEdition()

defineProps({
  title: propTypes.string.def(''),
  message: propTypes.string.def(''),
  bodyStyle: propTypes.object.def({ padding: '10px', overflow: 'hidden' })
})
</script>

<template>
  <ElCard
    :body-style="bodyStyle"
    :class="[prefixCls, 'mb-15px', { 'cw-liquid': isLiquid }]"
    :data-glass="isLiquid ? 'card' : undefined"
    shadow="never"
  >
    <template v-if="title" #header>
      <div class="flex items-center">
        <span class="text-16px font-700">{{ title }}</span>
        <ElTooltip v-if="message" effect="dark" placement="right">
          <template #content>
            <div class="max-w-200px">{{ message }}</div>
          </template>
          <Icon :size="14" class="ml-5px" icon="ep:question-filled" />
        </ElTooltip>
        <div class="flex flex-grow pl-20px">
          <slot name="header"></slot>
        </div>
      </div>
    </template>
    <slot></slot>
  </ElCard>
</template>

<style scoped>
/* 新版：统一圆角 / 内边距；卡片本体交给玻璃层，内部不再套第二层描边白卡 */
html[data-ui-edition='liquid'] .cw-liquid {
  background: transparent;
  border: 1px solid var(--line);
  border-radius: var(--r);
  box-shadow:
    inset 0 1px 0 var(--rim-top), inset 0 0 0 1px var(--rim-in);
}

/* 绝不压死 WebGL 折射：内层 body 透明、圆角走 --r，玻璃面交给 [data-glass] 光场 */
html[data-ui-edition='liquid'] .cw-liquid :deep(.el-card__body) {
  padding: var(--pad-card);
  background: transparent;
  background-color: transparent;
  border-radius: var(--r);
}

html[data-ui-edition='liquid'] .cw-liquid :deep(.el-card__header) {
  padding: 14px var(--pad-card) 0;
  border-bottom: 0;
}

/* 零嵌套白卡：容器内的 el-card 一律压平成「标题 + 细分割线」 */
html[data-ui-edition='liquid'] .cw-liquid :deep(.el-card) {
  background: transparent;
  border: 0;
  border-radius: 0;
  box-shadow: none;
}

html[data-ui-edition='liquid'] .cw-liquid :deep(.el-card .el-card__header) {
  padding: 0 0 8px;
  border-bottom: 1px solid var(--line);
}
</style>
