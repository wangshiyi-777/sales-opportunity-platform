import type { InboxCard, InboxItem } from '@/api/channel/inbox'
import { checkPermi } from '@/utils/permission'

const FINANCE_KINDS = ['finance_check', 'finance_invoice', 'debt_promise']

/**
 * 收件卡片行级锁定（十期 Batch 10）。
 *
 * 还款承诺后端要 channel:debt:create + channel:finance:secret（只有总控有），
 * 行级 canAdoptFinance 为 false 或本人没有这两个码时锁住勾选与类型，提示交给老板登记。
 */
export function useInboxCardLock(
  canFinance: (item: InboxItem) => boolean,
  message: { warning: (text: string) => void }
) {
  const canPromise = () =>
    checkPermi(['channel:debt:create']) && checkPermi(['channel:finance:secret'])
  const cardLocked = (item: InboxItem, card: InboxCard): boolean =>
    card.kind === 'debt_promise' && (!canFinance(item) || !canPromise())
  /** 金额已被后端抹空的卡片：不给点开「填金额」，免得用户以为能自己补一个数 */
  const amountLocked = (item: InboxItem, card: InboxCard): boolean =>
    FINANCE_KINDS.includes(card.kind) && !canFinance(item)
  const onKindChange = (item: InboxItem, card: InboxCard) => {
    if (!cardLocked(item, card)) return
    card.checked = false
    message.warning('这一条要老板登记')
  }
  return { cardLocked, amountLocked, onKindChange }
}

/** 把一条收件还原成可渲染的卡片列表：默认全勾，没权限的还款承诺不预先勾上（后端会整批拒绝） */
export function normalizeInboxItem(
  item: InboxItem,
  cardLocked: (item: InboxItem, card: InboxCard) => boolean
): InboxItem {
  let cards = item.parsed_payload
  if (typeof cards === 'string') {
    try {
      cards = JSON.parse(cards)
    } catch {
      cards = []
    }
  }
  const next: InboxItem = {
    ...item,
    cards: (Array.isArray(cards) ? cards : []).map((card) => ({ ...card, checked: true }))
  }
  for (const card of next.cards ?? []) {
    card.checked = !cardLocked(next, card)
  }
  return next
}
