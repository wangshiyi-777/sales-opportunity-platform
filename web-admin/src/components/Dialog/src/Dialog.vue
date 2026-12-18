<script lang="ts" setup>
import { propTypes } from '@/utils/propTypes'
import { isNumber } from '@/utils/is'

defineOptions({ name: 'Dialog' })

const slots = useSlots()
const emits = defineEmits(['update:modelValue'])

const props = defineProps({
  modelValue: propTypes.bool.def(false),
  title: propTypes.string.def('Dialog'),
  fullscreen: propTypes.bool.def(true),
  width: propTypes.oneOfType([String, Number]).def('40%'),
  scroll: propTypes.bool.def(false), // 是否开启滚动条。如果是的话，按照 maxHeight 设置最大高度
  maxHeight: propTypes.oneOfType([String, Number]).def('400px'),
  loading: propTypes.bool.def(false)
})

const getBindValue = computed(() => {
  const delArr: string[] = ['fullscreen', 'title', 'maxHeight', 'appendToBody', 'loading']
  const attrs = useAttrs()
  const obj = { ...attrs, ...props }
  for (const key in obj) {
    if (delArr.indexOf(key) !== -1) {
      delete obj[key]
    }
  }
  return obj
})

const isFullscreen = ref(false)

const toggleFull = () => {
  isFullscreen.value = !unref(isFullscreen)
}

const dialogHeight = ref(isNumber(props.maxHeight) ? `${props.maxHeight}px` : props.maxHeight)

watch(
  () => isFullscreen.value,
  async (val: boolean) => {
    await nextTick()
    if (val) {
      const windowHeight = document.documentElement.offsetHeight
      dialogHeight.value = `${windowHeight - 55 - 60 - (slots.footer ? 63 : 0)}px`
    } else {
      dialogHeight.value = isNumber(props.maxHeight) ? `${props.maxHeight}px` : props.maxHeight
    }
  },
  {
    immediate: true
  }
)

const dialogStyle = computed(() => {
  return {
    height: unref(dialogHeight)
  }
})

const closing = ref(false)

function closeHandler() {
  emits('update:modelValue', false)
  closing.value = true
}

function closedHandler() {
  closing.value = false
}
</script>

<template>
  <ElDialog
    v-bind="getBindValue"
    :close-on-click-modal="true"
    :fullscreen="isFullscreen"
    :width="width"
    destroy-on-close
    lock-scroll
    draggable
    class="com-dialog"
    :show-close="false"
    @close="closeHandler"
    @closed="closedHandler"
  >
    <template #header="{ close }">
      <div class="com-dialog__head relative h-54px flex items-center justify-between pl-15px pr-15px">
        <div class="com-dialog__title">
          <slot name="title">
            {{ title }}
          </slot>
        </div>
        <div
          class="com-dialog__ops absolute right-15px top-[50%] h-54px flex translate-y-[-50%] items-center justify-between"
        >
          <Icon
            v-if="fullscreen"
            class="com-dialog__op is-hover mr-10px cursor-pointer"
            :icon="isFullscreen ? 'radix-icons:exit-full-screen' : 'radix-icons:enter-full-screen'"
            color="var(--el-color-info)"
            hover-color="var(--el-color-primary)"
            @click="toggleFull"
          />
          <Icon
            class="com-dialog__op is-hover cursor-pointer"
            icon="ep:close"
            hover-color="var(--el-color-primary)"
            color="var(--el-color-info)"
            @click.stop="close"
          />
        </div>
      </div>
    </template>

    <div v-loading="loading" :style="loading ? { minHeight: '120px' } : undefined">
      <template v-if="!loading">
        <ElScrollbar v-if="scroll" :style="dialogStyle">
          <slot></slot>
        </ElScrollbar>
        <slot v-else></slot>
      </template>
    </div>
    <template v-if="slots.footer" #footer>
      <div class="com-dialog__footer" :style="{ 'pointer-events': closing ? 'none' : 'auto' }">
        <slot name="footer"></slot>
      </div>
    </template>
  </ElDialog>
</template>

<style lang="scss">
.com-dialog {
  .#{$elNamespace}-overlay-dialog {
    display: flex;
    justify-content: center;
    align-items: center;
  }

  .#{$elNamespace}-dialog {
    margin: 0 !important;

    &__header {
      height: 54px;
      padding: 0;
      margin-right: 0 !important;
      border-bottom: 1px solid var(--el-border-color);
    }

    &__body {
      padding: 15px !important;
    }

    &__footer {
      border-top: 1px solid var(--el-border-color);
    }

    &__headerbtn {
      top: 0;
    }
  }
}

/* 抬头与操作键仅在 liquid 模式接管，classic 老版 100% 沿用原生标题栏布局与字号 */
html[data-ui-edition='liquid'] .com-dialog__ops {
  position: static;
  display: flex;
  flex-shrink: 0;
  gap: 6px;
  align-items: center;
  height: auto;
  transform: none;
}

/* ------------------------------------------------------------------ */
/* 九期 Phase 4：liquid 模式下的独立悬浮玻璃材质（classic 零污染）      */
/*   顶部 1px 陶瓷高光 + 克制入场 + 底栏单色炭黑「[取消] [主操作]」      */
/*   外框背景 / 圆角 / 毛玻璃由 element-bridge.scss 第 9 节统一接管      */
/*   （--pop-glass-bg + blur(--blur-pop) + calc(--r + 2px)，全部带      */
/*   !important），这里只补桥接层没管的头部高度与分割线，避免双写打架。 */
/* ------------------------------------------------------------------ */
html[data-ui-edition='liquid'] .com-dialog {
  .#{$elNamespace}-dialog__header {
    height: 52px;
    border-bottom: 1px solid var(--line);
  }

  .#{$elNamespace}-dialog__body {
    padding: 16px 20px !important;
    color: var(--tx);
  }

  .#{$elNamespace}-dialog__footer {
    padding: 12px 20px 16px;
    border-top: 1px solid var(--line);
  }
}

html[data-ui-edition='liquid'] .com-dialog__head {
  height: 52px;
  padding: 0 20px;
}

html[data-ui-edition='liquid'] .com-dialog__title {
  overflow: hidden;
  min-width: 0;
  font-size: 15px;
  font-weight: 600;
  color: var(--tx);
  text-overflow: ellipsis;
  white-space: nowrap;
  letter-spacing: -0.015em;
}

html[data-ui-edition='liquid'] .com-dialog__op {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  font-size: 13px;
  color: var(--tx2);
  cursor: pointer;
  background: var(--ink-ctl-s);
  border-radius: 50%;
}

html[data-ui-edition='liquid'] .com-dialog__op:hover {
  color: var(--tx);
  background: var(--ink-ctl-s2);
}

/* 底栏按钮：次操作浅压印、主操作单色炭黑实心，顺序固定 [取消] [主操作] */
html[data-ui-edition='liquid'] .com-dialog__footer {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  justify-content: flex-end;
}

html[data-ui-edition='liquid'] .com-dialog__footer .#{$elNamespace}-button {
  height: 34px;
  margin-left: 0;
  font-weight: 500;
  border-radius: 999px;
  transition:
    background-color 0.16s ease,
    color 0.16s ease,
    transform 0.16s cubic-bezier(0.2, 0.8, 0.2, 1);
}

html[data-ui-edition='liquid'] .com-dialog__footer .#{$elNamespace}-button:active {
  transform: scale(0.97);
}

html[data-ui-edition='liquid']
  .com-dialog__footer
  .#{$elNamespace}-button:not(.#{$elNamespace}-button--primary):not(
    .#{$elNamespace}-button--danger
  ):not(.is-link):not(.is-text) {
  color: var(--tx);
  background: var(--ink-ctl-s);
  border-color: transparent;
  box-shadow: none;
}

html[data-ui-edition='liquid']
  .com-dialog__footer
  .#{$elNamespace}-button:not(.#{$elNamespace}-button--primary):not(
    .#{$elNamespace}-button--danger
  ):not(.is-link):not(.is-text):hover {
  background: var(--ink-ctl-s2);
  border-color: transparent;
}

html[data-ui-edition='liquid']
  .com-dialog__footer
  .#{$elNamespace}-button--primary {
  color: var(--ink-ctl-tx);
  background: var(--ink-ctl);
  border-color: var(--ink-ctl);
  box-shadow: 0 4px 12px -4px rgba(var(--sh), 0.28);
}

html[data-ui-edition='liquid']
  .com-dialog__footer
  .#{$elNamespace}-button--primary:hover {
  background: var(--ink-ctl-h);
  border-color: var(--ink-ctl-h);
}

html[data-ui-edition='liquid']
  .com-dialog__footer
  .#{$elNamespace}-button--primary.is-disabled {
  color: var(--tx-dis);
  background: var(--ink-ctl-s);
  border-color: transparent;
  box-shadow: none;
}

html[data-ui-edition='liquid']
  .com-dialog__footer
  .#{$elNamespace}-button--danger {
  color: var(--bad);
  background: var(--bad-s);
  border-color: transparent;
  box-shadow: none;
}
</style>
