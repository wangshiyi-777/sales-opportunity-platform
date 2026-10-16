import request from '@/config/axios'

/** 渠道层级树节点 */
export interface PartyHierarchyNode {
  id: number
  name: string
  parentId?: number | null
  status?: number | null
  children?: PartyHierarchyNode[]
}

/** 下级渠道欠款 */
export interface PartyHierarchyChildDebt {
  channelPartyId?: number | null
  channelName?: string | null
  owedAmount: number
  repaidAmount: number
  outstandingAmount: number
  projectCount: number
}

/** 上级渠道欠款汇总 */
export interface PartyHierarchyDebt {
  channelPartyId?: number | null
  channelName?: string | null
  ownOutstanding: number
  childrenOutstanding: number
  totalOutstanding: number
  ownOwed: number
  childrenOwed: number
  totalOwed: number
  totalRepaid: number
  ownProjectCount: number
  childrenProjectCount: number
  children: PartyHierarchyChildDebt[]
}

export const PartyHierarchyApi = {
  tree: async (): Promise<PartyHierarchyNode[]> =>
    await request.get({ url: `/channel/party-hierarchy/tree` }),
  debt: async (): Promise<PartyHierarchyDebt[]> =>
    await request.get({ url: `/channel/party-hierarchy/debt` })
}
