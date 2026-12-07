/**
 * 业务助手的全局上下文：当前打开的商机、对外发布的「数据已变更」事件、打开助手的入口。
 * 商机详情打开时写入上下文，助手据此理解"这个项目"；助手执行写操作后通知各页面刷新。
 *
 * 四期：收件已并进对话，全站只有这一个入口——打字、粘微信记录、拖文件都进同一条对话。
 */
const current = ref<{ id: number; name?: string } | null>(null)
/**
 * E-33：当前打开的「一页详情」是哪一单。命令台据此把这一单能做的动作排到最前，
 * 并标「来源：当前页」——在项目详情里按 ⌘K，第一眼看到的就是「记跟进 / 登记到账」。
 */
const activeRecord = ref<{ id: number; name?: string; page: 'project-detail' } | null>(null)
const visible = ref(false)
const pendingPrompt = ref('')

export const CHANNEL_DATA_CHANGED = 'channel-data-changed'

/**
 * 「数据已变更」事件里最细的那一层：哪个页面、哪一条。
 *
 * <p>只带商机编号时，任何一单的写操作都会让整页商机详情重新拉十几个接口（W-20）。
 * 这里补上 {@code view} 与 {@code id}，页面能据此只刷自己看得上的那一块：
 * <ul>
 *   <li>{@code opportunity}：某条商机的商机详情（id 是商机编号）；</li>
 *   <li>{@code dev}：某条商机下挂的研发仓库（id 是商机编号）；</li>
 *   <li>{@code clue}：某条商机的报价/费率提醒（id 是商机编号）；</li>
 *   <li>不写 view（助手通用写入）：只要 opportunityId 对得上，页面仍完整刷新。</li>
 * </ul>
 * 只加字段、不改旧语义，没升级的监听方照旧按 opportunityId 判断即可。
 */
export const CHANNEL_DATA_VIEW = {
  opportunity: 'opportunity',
  dev: 'dev',
  clue: 'clue'
} as const

export type ChannelDataView = (typeof CHANNEL_DATA_VIEW)[keyof typeof CHANNEL_DATA_VIEW]

export interface ChannelDataChangedDetail {
  opportunityId?: number
  /** 哪一块变了；不写表示「整条商机」 */
  view?: ChannelDataView
  /** 变了的那一条（当前都是商机编号） */
  id?: number
}

/** 事件里的同名数据变了，当前页面才需要刷新（swr 挂在「看什么」上） */
export const matchesChannelData = (
  detail: ChannelDataChangedDetail | undefined,
  view: ChannelDataView,
  opportunityId?: number | null
) => {
  if (!detail?.opportunityId || !opportunityId || detail.opportunityId !== opportunityId) {
    return false
  }
  if (!detail.view) {
    return true
  }
  return detail.view === view && (detail.id === undefined || detail.id === opportunityId)
}

export const useAgentContext = () => {
  const setOpportunity = (opportunity?: { id?: number; name?: string } | null) => {
    current.value = opportunity?.id ? { id: opportunity.id, name: opportunity.name } : null
  }
  /**
   * 打开助手。
   *
   * @param prompt 预填的一句问题
   */
  const openAgent = (prompt?: string) => {
    pendingPrompt.value = prompt ?? ''
    visible.value = true
  }
  const setActiveRecord = (record?: { id?: number; name?: string } | null) => {
    activeRecord.value = record?.id ? { id: record.id, name: record.name, page: 'project-detail' } : null
  }
  const notifyChanged = (detail?: ChannelDataChangedDetail) => {
    window.dispatchEvent(new CustomEvent(CHANNEL_DATA_CHANGED, { detail }))
  }
  return { current, activeRecord, visible, pendingPrompt, setOpportunity, setActiveRecord, openAgent, notifyChanged }
}
