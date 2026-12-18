import type { Ref } from 'vue'
import { copyPlainText, formatWan } from '../components/useChannelFormat'

/**
 * 「复制复盘文字」（从 reviewboard/index.vue 机械抽出）：把卡片、这个月发生了什么、你的复盘
 * 拼成一段可直接粘进群里的文字。口径与卡片一致，含私账说明只在有渠道账权限时出现。
 */
export const useReviewCopy = (deps: {
  message: ReturnType<typeof useMessage>
  mode: Ref<'week' | 'month' | 'year'>
  month: Ref<string>
  canLedger: Ref<boolean>
  cards: Ref<any>
  whatGroups: Ref<{ label: string; summary: string; items: { name: string }[] }[]>
  noteCardRef: Ref<{ notes: { good: string; bad: string; next: string } } | undefined>
}) => {
  const { message, mode, month, canLedger, cards, whatGroups, noteCardRef } = deps

  const copyReview = async () => {
    const noteGood = noteCardRef.value?.notes.good || ''
    const noteBad = noteCardRef.value?.notes.bad || ''
    const noteNext = noteCardRef.value?.notes.next || ''
    const lines = [
      `【复盘 ${mode.value === 'week' ? '本周' : month.value}】`,
      `签约 ${formatWan(cards.value.signed)}；回款 ${formatWan(cards.value.received)}` +
        (canLedger.value ? `；电信还款 ${formatWan(cards.value.repayment)}` : ''),
      ...(canLedger.value ? [`欠款 ${cards.value.debtText}`] : []),
      ...whatGroups.value.map((group) => {
        const names = group.items.length
          ? `（${group.items.map((item) => item.name).join('、')}）`
          : ''
        return `${group.label}：${group.summary}${names}`
      })
    ]
    if (noteGood || noteBad || noteNext) {
      lines.push(`做得好：${noteGood}`, `问题：${noteBad}`, `下个月：${noteNext}`)
    }
    const ok = await copyPlainText(lines.join('\n'))
    if (ok) {
      message.success('已复制')
    } else {
      message.warning('复制失败，请手动选择')
    }
  }

  return { copyReview }
}
