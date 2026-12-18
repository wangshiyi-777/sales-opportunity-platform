<template>
  <Teleport to="body">
    <div v-if="modelValue" class="cp-mask" @mousedown.self="close">
      <div class="cp-panel" role="dialog" aria-modal="true" aria-label="命令台" @keydown.stop>
        <div class="cp-input-row">
          <Icon icon="ep:search" :size="16" class="cp-input-row__icon" />
          <input
            ref="inputRef"
            v-model="keyword"
            class="cp-input"
            role="combobox"
            aria-autocomplete="list"
            :aria-expanded="true"
            :aria-activedescendant="activeKey ? `cp-row-${activeKey}` : undefined"
            placeholder="搜项目、客户、合同，或输入要执行的动作…"
            @keydown="onKeydown"
            @compositionstart="composing = true"
            @compositionend="onCompositionEnd"
          />
          <kbd class="cp-kbd">Esc</kbd>
        </div>

        <div ref="listRef" class="cp-body" role="listbox" :aria-busy="loading">
          <!-- 第一段：快捷命令（空输入时含「最近用过」，始终排在最前） -->
          <template v-for="group in actionGroups" :key="group.group">
            <template v-for="line in group.items" :key="line.key">
              <div v-if="line.row === 'title'" class="cp-group-title">
                <span>{{ line.group }}</span>
                <span v-if="line.tip" class="cp-group-title__tip">{{ line.tip }}</span>
              </div>
              <div
                v-else
                :id="`cp-row-${line.key}`"
                class="cp-row"
                :class="{ 'is-active': activeKey === line.key }"
                role="option"
                :aria-selected="activeKey === line.key"
                @mousemove="activeKey = line.key"
                @click="runAction(line.action)"
              >
                <span class="cp-row__icon"><Icon :icon="line.action.icon" :size="15" /></span>
                <span class="cp-row__main">
                  <span class="cp-row__label">{{ line.action.label }}</span>
                  <span v-if="line.action.hint" class="cp-row__hint">{{ line.action.hint }}</span>
                </span>
                <kbd v-if="line.action.shortcut" class="cp-kbd cp-kbd--row">{{
                  line.action.shortcut
                }}</kbd>
                <Icon
                  v-else-if="activeKey === line.key"
                  icon="ep:right"
                  :size="13"
                  class="cp-row__go"
                />
              </div>
            </template>
          </template>

          <!-- 第二段：商机 / 客户 / 合同的实时结果 -->
          <template v-if="results.length">
            <div class="cp-divider">
              <span>{{ keyword ? '搜到的单据' : '最近打开的单据' }}</span>
            </div>
            <div
              v-for="item in results"
              :id="`cp-row-result:${item.type}:${item.id}`"
              :key="`${item.type}-${item.id}`"
              class="cp-row"
              :class="{ 'is-active': activeKey === `result:${item.type}:${item.id}` }"
              role="option"
              :aria-selected="activeKey === `result:${item.type}:${item.id}`"
              @mousemove="activeKey = `result:${item.type}:${item.id}`"
              @click="openResult(item)"
            >
              <span class="cp-row__icon cp-row__icon--muted">
                <Icon :icon="iconOf(item.type)" :size="15" />
              </span>
              <span class="cp-row__main">
                <span class="cp-row__label cp-row__label--link">{{ item.title }}</span>
                <span class="cp-row__hint">
                  <span class="cp-row__tag">{{ item.typeLabel }}</span>
                  <template v-if="item.subtitle">{{ item.subtitle }}</template>
                </span>
              </span>
              <Icon
                v-if="activeKey === `result:${item.type}:${item.id}`"
                icon="ep:right"
                :size="13"
                class="cp-row__go"
              />
            </div>
          </template>

          <div v-if="loading" class="cp-tip">正在查…</div>
          <!-- 网络失败和「确实没有」是两件事：否则用户以为系统里没有这单 -->
          <div v-else-if="keyword && searchFailed" class="cp-tip"
            >没查成功，可能是网络不稳，再敲一个字重试</div
          >
          <div v-else-if="keyword && !results.length && !visibleActions.length" class="cp-tip">
            没有匹配的命令或单据，“{{ keyword }}” 换个说法试试
          </div>
        </div>
      </div>
    </div>
  </Teleport>
</template>

<script setup lang="ts">
import { Icon } from '@/components/Icon'
import { ChannelSearchItem } from '@/api/channel/search'
import { PaletteAction, OPEN_PALETTE_EVENT } from './useCommandPalette'
import { useCommandPalette } from './useCommandPaletteLogic'

/** 命令台面板：遮罩 + 输入行 + 分组/结果列表 + 底部键位提示（键盘与搜索逻辑见 useCommandPaletteLogic）。 */
defineOptions({ name: 'ChannelCommandPaletteNodes' })

const props = defineProps<{
  modelValue: boolean
  /** 由外部按角色能力算好的全部动作（组件负责过滤、排序、键盘） */
  actions: PaletteAction[]
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', value: boolean): void
  (e: 'close'): void
}>()

const inputRef = ref<HTMLInputElement>()
const keyword = ref('')
const composing = ref(false)
const listRef = ref<HTMLElement>()

const isMac = /Mac|iPhone|iPad/.test(navigator.platform || navigator.userAgent)

const close = () => {
  emit('update:modelValue', false)
  emit('close')
}

const {
  loading,
  searchFailed,
  activeKey,
  visibleActions,
  actionGroups,
  results,
  flatKeys,
  move,
  runAction,
  resetResults,
  dispose
} = useCommandPalette(keyword, toRef(props, 'actions'), composing, listRef, close)

const openResult = (item: ChannelSearchItem) => {
  close()
  const [path, search] = item.route.split('?')
  const query: Record<string, string> = { name: item.title }
  if (search) {
    for (const pair of search.split('&')) {
      const [key, value] = pair.split('=')
      if (key) query[key] = decodeURIComponent(value ?? '')
    }
  }
  router.push({ path, query })
}

const router = useRouter()

/**
 * 方向键 / 回车 / Esc。
 * 输入法正在拼写时（中文输入还没上屏）不处理回车和上下键，否则选词会把命令执行掉。
 */
const onKeydown = (event: KeyboardEvent) => {
  const key = event.key
  if (composing.value || (event as any).isComposing) {
    if (key === 'Escape') close()
    return
  }
  if (key === 'ArrowDown' || (key === 'n' && event.ctrlKey)) {
    event.preventDefault()
    move(1)
  } else if (key === 'ArrowUp' || (key === 'p' && event.ctrlKey)) {
    event.preventDefault()
    move(-1)
  } else if (key === 'Home') {
    event.preventDefault()
    const first = flatKeys.value[0]
    if (first) activeKey.value = first
  } else if (key === 'End') {
    event.preventDefault()
    const last = flatKeys.value[flatKeys.value.length - 1]
    if (last) activeKey.value = last
  } else if (key === 'Enter') {
    event.preventDefault()
    activate()
  } else if (key === 'Escape') {
    event.preventDefault()
    close()
  }
}

/** 回车执行当前高亮行（动作或搜索结果） */
const activate = () => {
  const key = activeKey.value || flatKeys.value[0]
  if (!key) return
  if (key.startsWith('action:')) {
    const action = visibleActions.value.find((item) => `action:${item.key}` === key)
    if (action) runAction(action)
  } else {
    const [, type, id] = key.split(':')
    const item = results.value.find((row) => row.type === type && String(row.id) === id)
    if (item) openResult(item)
  }
}

const iconOf = (type: string) => {
  switch (type) {
    case 'opportunity':
      return 'ep:document'
    case 'party':
      return 'ep:office-building'
    case 'contract':
      return 'ep:tickets'
    default:
      return 'ep:search'
  }
}

const reset = () => {
  keyword.value = ''
  resetResults()
  composing.value = false
  activeKey.value = flatKeys.value[0] ?? ''
}

const onCompositionEnd = () => {
  composing.value = false
  // 输入法上屏后再触发一次搜索（watch 在拼写期间被跳过）
  if (keyword.value.trim()) {
    const value = keyword.value
    keyword.value = `${value} `
    nextTick(() => (keyword.value = value))
  }
}

/**
 * e2e-full v5 P1-30：把列表可视高度对齐到整行高度。
 * 只按整行给高度，滚动停住时不会把最后一条结果切掉一半。
 */
const fitRows = () => {
  const body = listRef.value
  if (!body) return
  const row = body.querySelector<HTMLElement>('.cp-row')
  if (!row) return
  const rowH = row.offsetHeight + 1
  if (!rowH) return
  const top = body.getBoundingClientRect().top
  // 面板最多占到视口 88%，再留 12px 呼吸；可用高度只取整行倍数
  const avail = Math.max(rowH * 3, window.innerHeight * 0.88 - top - 12)
  const rows = Math.max(3, Math.floor(avail / rowH))
  body.style.maxHeight = `${rows * rowH + 12}px`
}

watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      reset()
      nextTick(() => {
        inputRef.value?.focus()
        activeKey.value = flatKeys.value[0] ?? ''
        fitRows()
      })
    }
  }
)

watch([keyword, results], () => nextTick(fitRows))

const onGlobalKeydown = (event: KeyboardEvent) => {
  if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k') {
    event.preventDefault()
    trigger()
  }
}

/** 外部（顶栏 / 快捷键）打开或关闭 */
const trigger = () => {
  if (props.modelValue) {
    close()
  } else {
    emit('update:modelValue', true)
  }
}

onMounted(() => {
  window.addEventListener('keydown', onGlobalKeydown)
  window.addEventListener(OPEN_PALETTE_EVENT, trigger as EventListener)
})
onUnmounted(() => {
  window.removeEventListener('keydown', onGlobalKeydown)
  window.removeEventListener(OPEN_PALETTE_EVENT, trigger as EventListener)
  dispose()
})

defineExpose({ trigger, isMac })
</script>

<style scoped>
.cp-mask {
  position: fixed;
  inset: 0;
  z-index: 2600;
  display: flex;
  align-items: flex-start;
  justify-content: center;
  padding-top: 12vh;
  background: var(--el-mask-color);
  backdrop-filter: none;
}

.cp-panel {
  width: 640px;
  max-width: calc(100vw - 32px);
  /* e2e-full v5 P1-30：高度取整到行高倍数，滚动停住时不会把最后一行切一半 */
  max-height: min(78vh, 728px);
  display: flex;
  flex-direction: column;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color);
  border-radius: 10px;
  overflow: hidden;
}

.cp-input-row {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 12px 14px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.cp-input-row__icon {
  color: var(--el-text-color-secondary);
  flex: none;
}

.cp-input {
  flex: 1;
  min-width: 0;
  border: none;
  outline: none;
  font-size: 15px;
  color: var(--el-text-color-primary);
  background: transparent;
}

.cp-input::placeholder {
  color: var(--el-text-color-placeholder);
}

.cp-kbd {
  flex: none;
  padding: 0 5px;
  font-family: inherit;
  font-size: 11px;
  line-height: 18px;
  color: var(--el-text-color-secondary);
  background: var(--el-fill-color-light);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 4px;
}

.cp-kbd--row {
  margin-left: 8px;
}

.cp-body {
  flex: 1;
  min-height: 120px;
  overflow-y: auto;
  /* 底部留够一行高度：最后一条结果不再被面板底边拦腰切掉（e2e-full P1-30） */
  padding: 6px 6px 20px;
  scroll-padding-bottom: 20px;
}

.cp-group-title {
  display: flex;
  align-items: baseline;
  gap: 8px;
  padding: 8px 8px 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.cp-group-title__tip {
  font-size: 11px;
  color: var(--el-text-color-placeholder);
}

.cp-divider {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 8px 8px 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.cp-divider::after {
  content: '';
  flex: 1;
  height: 1px;
  background: var(--el-border-color-lighter);
}

.cp-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 7px 10px;
  border-radius: 6px;
  cursor: pointer;
}

.cp-row.is-active,
.cp-row:hover {
  background: var(--el-fill-color-light);
}

.cp-row__icon {
  flex: none;
  width: 20px;
  display: inline-flex;
  justify-content: center;
  color: var(--el-color-primary);
}

.cp-row__icon--muted {
  color: var(--el-text-color-secondary);
}

.cp-row__main {
  flex: 1;
  min-width: 0;
  display: flex;
  align-items: baseline;
  gap: 8px;
}

.cp-row__label {
  font-size: 14px;
  color: var(--el-text-color-primary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.cp-row__label--link {
  color: var(--el-color-primary);
}

.cp-row__hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.cp-row__tag {
  margin-right: 6px;
  padding: 0 5px;
  font-size: 11px;
  line-height: 16px;
  color: var(--el-text-color-secondary);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 3px;
}

.cp-row__go {
  flex: none;
  color: var(--el-text-color-placeholder);
}

.cp-tip {
  padding: 22px 0;
  text-align: center;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.cp-foot {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 8px 14px;
  border-top: 1px solid var(--el-border-color-lighter);
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.cp-foot__item {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.cp-foot__item--muted {
  color: var(--el-text-color-placeholder);
}

.cp-foot__spacer {
  flex: 1;
}
</style>
