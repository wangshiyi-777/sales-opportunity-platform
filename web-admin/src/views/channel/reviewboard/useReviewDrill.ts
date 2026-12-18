import type { Ref } from 'vue'
import type { Router } from 'vue-router'
import type { Contract } from '@/api/channel/contract'
import type { Receipt } from '@/api/channel/receipt'
import { drillChannel, drillWeek, weekRange } from './useDrillDown'

/**
 * 复盘下钻（从 reviewboard/index.vue 机械抽出）：点签约 / 回款卡列出周报区间里的合同 / 到账；
 * 点渠道行金额列出该渠道签约与到账；下钻里再点一笔进项目详情；点渠道名进渠道账（无权限不跳）。
 */
export const useReviewDrill = (deps: {
  router: Router
  canLedger: { value: boolean }
  mode: { value: 'week' | 'month' | 'year' }
  month: { value: string }
  weekly: Ref<any>
  rangeOf: Ref<[string, string]>
  signedContracts: Ref<Contract[]>
  receipts: Ref<Receipt[]>
  drillRef: Ref<any>
}) => {
  const {
    router,
    canLedger,
    mode,
    month,
    weekly,
    rangeOf,
    signedContracts,
    receipts,
    drillRef
  } = deps

  /** 点「签约 / 回款」卡：把周报区间里的合同 / 到账列出来 */
  const openDrill = (kind: 'signed' | 'received') => {
    const range = weekRange(weekly.value)
    const [start, end] = mode.value === 'week' ? [range.start, range.end] : rangeOf.value
    drillRef.value?.open(
      drillWeek({
        kind,
        contracts: signedContracts.value,
        receipts: receipts.value,
        start: String(start).slice(0, 10),
        end: String(end).slice(0, 10)
      })
    )
  }

  /**
   * 点渠道表某行的金额：列出这个渠道在这段时间的签约与到账。
   * 到账行没带渠道时，用商机在「签约合同」里反查渠道（复盘本来就是按渠道表算的）。
   */
  const channelOfOpportunity = (opportunityId?: number | null) => {
    if (!opportunityId) return null
    return (
      signedContracts.value.find((row) => row.opportunityId === opportunityId)
        ?.settlementChannelPartyId ?? null
    )
  }
  const openChannelDrill = (row: {
    channelPartyId?: number | null
    channelName?: string | null
    contractAmount?: number
    receivedAmount?: number
  }) => {
    const result = drillChannel({
      channelPartyId: row.channelPartyId,
      contracts: signedContracts.value,
      receipts: receipts.value,
      month: mode.value === 'week' ? rangeOf.value[0].slice(0, 7) : month.value,
      channelOfOpportunity
    })
    drillRef.value?.open({ ...result, title: `${row.channelName || '未指定渠道'}：签约与回款` })
  }

  /** 下钻里再点一笔：进项目详情 */
  const openDrillTarget = (target: { type: 'opportunity' | 'receipt' | 'contract'; id: number }) => {
    if (target.type === 'opportunity') {
      router.push({ path: '/channel/project/detail', query: { id: target.id } })
    }
  }

  const openLedger = (channelPartyId?: number | null) => {
    if (!canLedger.value) return
    router.push({
      path: '/channel/ledger',
      query: channelPartyId ? { channel: String(channelPartyId) } : {}
    })
  }

  return { openDrill, openChannelDrill, openDrillTarget, openLedger }
}
