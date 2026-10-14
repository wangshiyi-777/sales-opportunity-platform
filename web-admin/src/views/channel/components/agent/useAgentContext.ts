/**
 * 业务助手的全局上下文：当前打开的商机、对外发布的「数据已变更」事件、打开助手的入口。
 * 商机详情打开时写入上下文，助手据此理解“这个项目”；助手执行写操作后通知各页面刷新。
 */
const current = ref<{ id: number; name?: string } | null>(null)
const visible = ref(false)
const pendingPrompt = ref('')

export const CHANNEL_DATA_CHANGED = 'channel-data-changed'

export const useAgentContext = () => {
  const setOpportunity = (opportunity?: { id?: number; name?: string } | null) => {
    current.value = opportunity?.id ? { id: opportunity.id, name: opportunity.name } : null
  }
  /** 打开助手，可带一句预填问题 */
  const openAgent = (prompt?: string) => {
    pendingPrompt.value = prompt ?? ''
    visible.value = true
  }
  const notifyChanged = (detail?: Record<string, any>) => {
    window.dispatchEvent(new CustomEvent(CHANNEL_DATA_CHANGED, { detail }))
  }
  return { current, visible, pendingPrompt, setOpportunity, openAgent, notifyChanged }
}
