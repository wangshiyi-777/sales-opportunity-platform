<template>
  <CommandPaletteNodes v-model="innerOpen" :actions="actions" @close="emit('close')" />
</template>

<script setup lang="ts">
/**
 * 命令台对外壳：保持原 `ChannelCommandPalette` 名字与 defineExpose({ trigger, isMac }) 接口不变，
 * 真正的遮罩 / 输入 / 列表 / 键位提示与搜索逻辑见 CommandPaletteNodes.vue 与 useCommandPaletteLogic.ts。
 */
import { computed } from 'vue'
import { PaletteAction, OPEN_PALETTE_EVENT } from './useCommandPalette'
import CommandPaletteNodes from './CommandPaletteNodes.vue'

defineOptions({ name: 'ChannelCommandPalette' })

const props = defineProps<{
  modelValue: boolean
  /** 由外部按角色能力算好的全部动作（组件负责过滤、排序、键盘） */
  actions: PaletteAction[]
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', value: boolean): void
  (e: 'close'): void
}>()

const isMac = /Mac|iPhone|iPad/.test(navigator.platform || navigator.userAgent)

const innerOpen = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value)
})

const close = () => {
  emit('update:modelValue', false)
  emit('close')
}

/** 外部（顶栏 / 快捷键）打开或关闭 */
const trigger = () => {
  if (props.modelValue) {
    close()
  } else {
    emit('update:modelValue', true)
  }
}

const onGlobalKeydown = (event: KeyboardEvent) => {
  if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k') {
    event.preventDefault()
    trigger()
  }
}

onMounted(() => {
  window.addEventListener('keydown', onGlobalKeydown)
  window.addEventListener(OPEN_PALETTE_EVENT, trigger as EventListener)
})
onUnmounted(() => {
  window.removeEventListener('keydown', onGlobalKeydown)
  window.removeEventListener(OPEN_PALETTE_EVENT, trigger as EventListener)
})

defineExpose({ trigger, isMac })
</script>
