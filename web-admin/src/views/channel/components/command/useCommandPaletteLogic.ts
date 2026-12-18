import { computed, nextTick, ref, watch, type Ref } from 'vue'
import {
  PaletteAction,
  pushRecentAction,
  readRecentActions
} from './useCommandPalette'
import type { ChannelSearchItem } from '@/api/channel/search'

/**
 * 命令台纯逻辑（从 CommandPalette.vue 机械抽出，行为与渲染顺序保持完全一致）：
 * 动作过滤评分、分组标题展开、键盘上下键扁平顺序、异步搜索防抖与请求序号。
 */
export const useCommandPalette = (
  keyword: Ref<string>,
  actions: Ref<PaletteAction[]>,
  composing: Ref<boolean>,
  listRef: Ref<HTMLElement | undefined>,
  close: () => void
) => {
  const loading = ref(false)
  const searchFailed = ref(false)
  const rawResults = ref<ChannelSearchItem[]>([])
  const activeKey = ref('')

  /** 动作过滤后按分组排：最近用过 → 新建 → 跳转 → 批量 → 外观 */
  const visibleActions = computed<PaletteAction[]>(() => {
    return actions.value
      .filter((action) => !action.visible || action.visible())
      .map((action) => ({ action, score: scoreOf(action) }))
      .filter((row) => !keyword.value.trim() || row.score > 0)
      .sort((a, b) => {
        if (b.score !== a.score) return b.score - a.score
        return 0
      })
      .map((row) => row.action)
  })

  const scoreOf = (action: PaletteAction) => {
    const text = `${action.label} ${action.hint ?? ''} ${action.group} ${action.keywords ?? ''}`
    const needle = keyword.value.trim().toLowerCase()
    if (!needle) return 1
    // 最近用过的命令在同分时排前：这里额外加一点权重，不影响前缀优先
    return mergeScore(text, needle) + (readRecentActions().includes(action.key) ? 5 : 0)
  }

  const mergeScore = (text: string, needle: string) => {
    const target = text.toLowerCase()
    if (target.startsWith(needle)) return 100
    const index = target.indexOf(needle)
    if (index >= 0) return 80 - Math.min(index, 60)
    let cursor = 0
    for (const ch of needle) {
      const found = target.indexOf(ch, cursor)
      if (found < 0) return 0
      cursor = found + 1
    }
    return 30
  }

  const actionBlocks = computed(() => {
    const blocks: { group: string; items: PaletteAction[] }[] = []
    const recentKeys = readRecentActions()
    // 空输入时把「最近用过」单独提到最前
    if (!keyword.value.trim() && recentKeys.length) {
      const recent = recentKeys
        .map((key) => visibleActions.value.find((action) => action.key === key))
        .filter((action): action is PaletteAction => !!action)
      if (recent.length) blocks.push({ group: '最近用过', items: recent })
    }
    for (const action of visibleActions.value) {
      if (!keyword.value.trim() && recentKeys.includes(action.key)) continue
      let block = blocks.find((b) => b.group === action.group)
      if (!block) {
        block = { group: action.group, items: [] }
        blocks.push(block)
      }
      block.items.push(action)
    }
    return blocks
  })

  /**
   * 模板里一维展开：每个动作分组前插一行分组标题。
   * 这样「键盘上下键顺序」和「眼睛看到的行顺序」共用同一份数据，不会因为嵌套分组错位一行。
   */
  type RenderRow =
    | { row: 'title'; key: string; group: string; tip?: string }
    | { row: 'action'; key: string; action: PaletteAction }

  const actionGroups = computed<{ group: string; items: RenderRow[] }[]>(() =>
    actionBlocks.value.map((block) => ({
      group: block.group,
      items: [
        {
          row: 'title' as const,
          key: `title:${block.group}`,
          group: block.group,
          tip: block.group === '最近用过' ? '按使用习惯排的手快命令' : undefined
        },
        ...block.items.map((action) => ({
          row: 'action' as const,
          key: `action:${action.key}`,
          action
        }))
      ]
    }))
  )

  const results = computed(() => rawResults.value)

  /** 扁平顺序 = 键盘上下键的移动顺序，必须和模板渲染顺序一致 */
  const flatKeys = computed(() => {
    const keys: string[] = []
    for (const block of actionBlocks.value) {
      for (const action of block.items) keys.push(`action:${action.key}`)
    }
    for (const item of results.value) keys.push(`result:${item.type}:${item.id}`)
    return keys
  })

  const move = (delta: number) => {
    const keys = flatKeys.value
    if (!keys.length) return
    const current = keys.indexOf(activeKey.value)
    const next = current < 0 ? (delta > 0 ? 0 : keys.length - 1) : (current + delta + keys.length) % keys.length
    activeKey.value = keys[next]
    nextTick(() => {
      const el = listRef.value?.querySelector<HTMLElement>(`#cp-row-${CSS.escape(activeKey.value)}`)
      el?.scrollIntoView({ block: 'nearest' })
    })
  }

  const runAction = async (action: PaletteAction) => {
    pushRecentAction(action.key)
    close()
    // 等弹层消失再切换页面 / 打开抽屉，避免两个浮层叠在一起闪烁
    await nextTick()
    await action.run()
  }

  const resetResults = () => {
    rawResults.value = []
    searchFailed.value = false
    loading.value = false
  }

  let timer: ReturnType<typeof setTimeout> | undefined
  /** 请求序号：慢的旧响应不能覆盖新关键字的结果 */
  let seq = 0
  watch(keyword, (value) => {
    if (timer) clearTimeout(timer)
    const text = (value || '').trim()
    if (composing.value) return
    if (!text) {
      resetResults()
      activeKey.value = flatKeys.value[0] ?? ''
      return
    }
    // 开始打字就把焦点落到第一条命中的动作上，回车即是用户最想要的那个
    activeKey.value = flatKeys.value[0] ?? ''
    timer = setTimeout(async () => {
      const requestSeq = ++seq
      loading.value = true
      searchFailed.value = false
      try {
        const data = (await import('@/api/channel/search')).ChannelSearchApi
        const list = (await data.search(text)) ?? []
        if (requestSeq === seq) rawResults.value = list
      } catch {
        if (requestSeq === seq) {
          rawResults.value = []
          searchFailed.value = true
        }
      } finally {
        if (requestSeq === seq) loading.value = false
      }
    }, 220)
  })

  const dispose = () => {
    if (timer) clearTimeout(timer)
  }

  return {
    loading,
    searchFailed,
    rawResults,
    activeKey,
    visibleActions,
    actionGroups,
    results,
    flatKeys,
    move,
    runAction,
    resetResults,
    dispose
  }
}
