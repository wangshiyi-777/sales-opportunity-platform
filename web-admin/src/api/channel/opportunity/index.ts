import request from '@/config/axios'
import type { ChannelAmountSummary } from '../common'

/** 渠道商机信息 */
export interface Opportunity {
  /** 四期（W-7）：当前账号与这条商机的有效关系 COMMERCIAL / FINANCE / DELIVERY_ONLY */
  relation?: string
  /** 四期：能否编辑本单商务资料 */
  canEditCommercial?: boolean
  /** P1#4：纯财务能否对本单做财务写操作（已签/已终止合同或 pending 指令） */
  canWriteFinance?: boolean
  /** 本单商务类写操作许可位（与写守卫一致） */
  canWriteCommercial?: boolean
  id?: number
  code?: string
  name?: string
  ownerUserId?: number
  ownerDeptId?: number
  stage?: string
  source?: string | null
  primaryChannelPartyId?: number | null
  customerBudget?: number | string | null
  awardedAmount?: number | string | null
  /** 成本价：我们报的开发成本 */
  costPrice?: number | string | null
  /** 约定价：电信约定给我们的价格 */
  agreedPrice?: number | string | null
  /** 预计合同价（接单影响预估用） */
  expectedContractAmount?: number | string | null
  /** 结算方式：bidding 招投标、cloud 云公司、selection 甄选（经季总） */
  settlementMethod?: 'bidding' | 'cloud' | 'selection' | null
  /** 回款通道（如季总），为空表示直接回款 */
  collectionPartyId?: number | null
  currency?: string
  lastFollowUpTime?: string | null
  nextFollowUpTime?: string | null
  nextAction?: string | null
  expectedSignDate?: string | null
  /** 欠款产生日：本方合同签订日，无合同取赢单日；为空表示未知（可补录） */
  debtSinceDate?: string | null
  closedTime?: string | null
  closeReason?: string | null
  remark?: string | null
  createTime?: string
  lockVersion?: number
}

/** 商机金额概览：统一口径 + 商机登记金额 + 当前确认报价三层金额 */
export interface OpportunityAmountSummary extends ChannelAmountSummary {
  customerBudget?: number | null
  awardedAmount?: number | null
  confirmedQuoteVersionNo?: number | null
  quoteOurCostAmount?: number | null
  quoteChannelSettlementAmount?: number | null
  quoteChannelExternalAmount?: number | null
}

/** 商机业务链路状态（本方合同口径：合同 → 开票 → 回款） */
export interface OpportunityChainStatus {
  opportunityId: number
  stage: string
  signedContractCount: number
  pendingContractCount: number
  contractAmount: number | string
  invoicedAmount: number | string
  receivableAmount: number | string
  receivedAmount: number | string
  overdueAmount: number | string
}

/** 商机列表洞察（欠款/卡了几天/风险/线索） */
export interface OpportunityInsight {
  opportunityId: number
  owedAmount?: number | string | null
  stuckDays?: number | null
  /** unsigned_contract 赢单未签、signed_not_received 签了没收完 */
  stuckType?: string | null
  riskScore?: number | string | null
  /** high / medium / low */
  riskLevel?: string | null
  riskReason?: string | null
  pendingClues?: number
  /** 开发停滞天数（交付中的定开项目） */
  devStaleDays?: number
  /** 未关闭的 blocker 问题数 */
  openBlockers?: number
  /** 交付中的定开项目还没挂仓库 */
  devNeedRepo?: boolean | null
}

export interface OpportunityStageRequest {
  id: number
  lockVersion: number
  status: string
  reason?: string
  /** 丢单主因分类（阶段切到 lost 时后端强制要求） */
  lostReasonCode?: string
}

export interface OpportunityShareRequest {
  opportunityId: number
  lockVersion: number
  userId: number
  accessLevel: string
}

export interface OpportunityPartyLinkRequest {
  lockVersion: number
  id?: number
  opportunityId: number
  partyId: number
  role: string
  contactId?: number
  remark?: string
}

// 渠道商机 API
export const OpportunityApi = {
  // 商机转项目（幂等，已有项目直接返回项目编号）
  convertToProject: async (opportunityId: number, templateId?: number): Promise<number> => {
    return await request.post({
      url: `/channel/project/convert`,
      params: { opportunityId, templateId }
    })
  },

  // 查询渠道商机分页
  getOpportunityPage: async (params: any) => {
    return await request.get({ url: `/channel/opportunity/page`, params })
  },

  // 查询渠道商机详情
  getOpportunity: async (id: number) => {
    return await request.get<Opportunity>({ url: `/channel/opportunity/get?id=` + id })
  },

  // 批量查询商机业务链路状态（列表页合同/开票/回款进度）
  getChainStatus: async (ids: number[]) => {
    return await request.get<OpportunityChainStatus[]>({
      url: `/channel/opportunity/chain-status`,
      params: { ids: ids.join(',') }
    })
  },

  // 批量查询商机洞察（列表页欠款/卡了几天/风险/线索）
  getInsight: async (ids: number[]) => {
    return await request.get<OpportunityInsight[]>({
      url: `/channel/opportunity/insight`,
      params: { ids: ids.join(',') }
    })
  },

  // 修改成本价/约定价（任意阶段）
  updatePrices: async (data: {
    id: number
    lockVersion: number
    costPrice: number | null
    agreedPrice: number | null
  }) => {
    return await request.put({ url: `/channel/opportunity/update-prices`, data })
  },

  // 修改结算方式/回款通道（任意阶段）
  updateSettlement: async (data: {
    id: number
    lockVersion: number
    settlementMethod: string | null
    collectionPartyId: number | null
  }) => {
    return await request.put({ url: `/channel/opportunity/update-settlement`, data })
  },

  // 查询商机金额概览（后端统一口径）
  getAmountSummary: async (id: number) => {
    return await request.get<OpportunityAmountSummary>({
      url: `/channel/opportunity/amount-summary?id=` + id
    })
  },

  createOpportunity: async (data: Opportunity) => {
    return await request.post({ url: `/channel/opportunity/create`, data })
  },

  updateOpportunity: async (data: Opportunity) => {
    return await request.put({ url: `/channel/opportunity/update`, data })
  },

  deleteOpportunity: async (id: number, cascade = false) => {
    return await request.delete({
      url: `/channel/opportunity/delete?id=` + id + (cascade ? '&cascade=true' : '')
    })
  },

  changeStage: async (data: OpportunityStageRequest) => {
    return await request.put({ url: `/channel/opportunity/change-stage`, data })
  },

  // 共享商机给协作成员
  shareOpportunity: async (data: OpportunityShareRequest) => {
    return await request.put({ url: `/channel/opportunity/share`, data })
  },

  // 关联商机参与方
  linkOpportunityParty: async (data: OpportunityPartyLinkRequest) => {
    return await request.put({ url: `/channel/opportunity/link-party`, data })
  },

  // 导出渠道商机 Excel
  exportOpportunity: async (params) => {
    return await request.download({ url: `/channel/opportunity/export-excel`, params })
  }
}
