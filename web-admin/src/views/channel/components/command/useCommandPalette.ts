import type { Component } from 'vue'
/** Component 仅用于其它命令台组件复用时取类型 */
export type PaletteComponent = Component
/**
 * 顶栏命令台的三类条目。
 *
 * 设计依据（Raycast / Linear / Superhuman 的公共约定）：
 *  - 空输入时先给「最近用过 + 按能力过滤的快捷命令」，不留一个空框；
 *  - 有输入时上半区放动作匹配、下半区放商机/客户/合同实时结果；
 *  - 每行右侧都标出它的直达快捷键或回车提示，让人从命令台学会更快的路；
 *  - 动作必须按 `useChannelPerm` 过滤：没这权限的命令根本不出现，避免点下去 403。
 */

export interface PaletteAction {
  /** 行内唯一键，用来记录「最近用过的命令」 */
  key: string
  /** 动词开头的一句话，如「新建项目」 */
  label: string
  /** 灰色副标题：说清点了会发生什么 */
  hint?: string
  /** Element Plus 图标名 */
  icon: string
  /** 分组：新建 / 跳转 / 批量 / 外观 */
  group: string
  /** 额外可搜的词（如拼音缩写、同义词），不显示在行里 */
  keywords?: string
  /** 右侧键位提示，如 `N`、`⌘K` 之类；没有就不显示 */
  shortcut?: string
  /** 不该出现时返回 false（权限、角色能力、当前页面） */
  visible?: () => boolean
  run: () => void | Promise<void>
}

export interface PaletteResultItem {
  type: string
  typeLabel: string
  id: number | string
  title: string
  subtitle?: string
  route: string
}

/** 命令台里的一行：动作和搜索结果合并成一个扁平列表，靠 key 区分 */
export type PaletteRow =
  | { kind: 'action'; action: PaletteAction; key: string }
  | { kind: 'result'; item: PaletteResultItem; key: string }
  | { kind: 'tip'; text: string; key: string }

/**
 * 命令台跳过去后「把看板搜索框聚焦」的内部事件名。
 * 不是权限码，只是 window 事件名；别写成 channel:xxx 形式，否则会被权限守卫当成权限码扫出来。
 */
export const FOCUS_BOARD_SEARCH = 'channel-board-focus-search'

/** 任意页面想打开命令台时派发这个事件（同样不是权限码，别写成 channel:xxx） */
export const OPEN_PALETTE_EVENT = 'channel-palette-open'

const RECENT_KEY = 'channel-palette-recent-v1'
const RECENT_LIMIT = 4

/** 最近用过的命令 key（存本地，换账号不影响命中率，最多 4 条） */
export const readRecentActions = (): string[] => {
  try {
    const raw = localStorage.getItem(RECENT_KEY)
    const list = raw ? JSON.parse(raw) : []
    return Array.isArray(list) ? list.filter((item) => typeof item === 'string').slice(0, RECENT_LIMIT) : []
  } catch {
    return []
  }
}

export const pushRecentAction = (key: string) => {
  try {
    const list = readRecentActions().filter((item) => item !== key)
    list.unshift(key)
    localStorage.setItem(RECENT_KEY, JSON.stringify(list.slice(0, RECENT_LIMIT)))
  } catch {
    // 隐私模式下 localStorage 不可写：记不住就打乱序，不影响使用
  }
}

/**
 * 简易模糊匹配：把关键字拆成字符，按顺序在 `label + hint + group` 里找。
 *
 * <p>不引入 fuzzysort：命令台里中文占多数，逐字包含 + 前缀优先已经够用，
 * 且能保证「新建」三个字一定能命中所有新建类命令，不会因为拼音表差异漏掉。
 */
export const fuzzyScore = (text: string, keyword: string): number => {
  const target = text.toLowerCase()
  const needle = keyword.trim().toLowerCase()
  if (!needle) return 1
  if (target.startsWith(needle)) return 100
  const index = target.indexOf(needle)
  if (index >= 0) return 80 - Math.min(index, 60)
  // 逐字顺序命中：每个都找到才给分，越紧凑分越高
  let cursor = 0
  let hits = 0
  for (const ch of needle) {
    const found = target.indexOf(ch, cursor)
    if (found < 0) return 0
    cursor = found + 1
    hits += 1
  }
  return hits === needle.length ? Math.max(1, 40 - target.length / 10) : 0
}

/** 搜索结果按类型并入命令列表：动作在上、结果在下，中间插一条提示分隔 */
export const mergeRows = (
  actions: PaletteAction[],
  results: PaletteResultItem[],
  keyword: string
): PaletteRow[] => {
  const rows: PaletteRow[] = []
  for (const action of actions) {
    if (action.visible && !action.visible()) continue
    const score = fuzzyScore(`${action.label} ${action.hint ?? ''} ${action.group}`, keyword)
    if (keyword && score <= 0) continue
    rows.push({ kind: 'action', action, key: `action:${action.key}` })
  }
  if (results.length) {
    rows.push({ kind: 'tip', text: keyword ? '搜到的单据' : '最近的单据', key: 'tip:results' })
    for (const item of results) {
      rows.push({ kind: 'result', item, key: `result:${item.type}:${item.id}` })
    }
  }
  return rows
}

/** 结果分组标题（下半区仍按商机/客户/合同分组，扫一眼就知道是哪类单据） */
export const groupResults = (results: PaletteResultItem[]) => {
  const groups: { type: string; typeLabel: string; items: PaletteResultItem[] }[] = []
  for (const item of results) {
    let group = groups.find((g) => g.type === item.type)
    if (!group) {
      group = { type: item.type, typeLabel: item.typeLabel, items: [] }
      groups.push(group)
    }
    group.items.push(item)
  }
  return groups
}
