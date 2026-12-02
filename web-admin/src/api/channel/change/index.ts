import request from '@/config/axios'
import type { ChannelStatusRequest } from '../common'

/** 项目变更明细请求 */
export interface ChangeItemRequest {
  id?: number
  changeId?: number
  itemNo?: number
  action: string
  originalScopeId?: number | null
  name: string
  description?: string | null
  acceptanceCriteria?: string | null
  estimatedDaysDelta?: number | null
}

/** 项目需求变更单信息 */
export interface Change {
  estimatedManDays?: number
  settleMode?: string
  settledAmount?: number
  adjustmentId?: number
  id?: number
  lockVersion?: number
  projectId?: number
  code?: string
  title?: string
  requestedContactId?: number | null
  requestedTime?: string
  ownerUserId?: number
  status?: string
  description?: string
  impactSummary?: string | null
  scheduleDeltaDays?: number | null
  ourCostDelta?: number | string | null
  settlementQuoteDelta?: number | string | null
  externalQuoteDelta?: number | string | null
  assessedBy?: number | null
  assessedTime?: string | null
  confirmedBy?: number | null
  confirmedContactId?: number | null
  confirmedTime?: string | null
  confirmationEvidence?: string | null
  attachmentFileIds?: string | null
  createTime?: string
}

/** 项目需求变更单草稿请求 */
export interface ChangeDraftRequest extends Change {
  items: ChangeItemRequest[]
}

// 项目需求变更单 API
export const ChangeApi = {
  // 查询项目需求变更单分页
  getChangePage: async (params: any) => {
    return await request.get({ url: `/channel/change/page`, params })
  },

  // 查询项目需求变更单详情
  getChange: async (id: number) => {
    return await request.get<Change>({ url: `/channel/change/get?id=` + id })
  },

  // 保存项目需求变更单草稿
  saveChangeDraft: async (data: ChangeDraftRequest) => {
    return await request.post({ url: `/channel/change/save-draft`, data })
  },

  // 项目需求变更单状态迁移
  changeChangeStatus: async (data: ChannelStatusRequest) => {
    return await request.post({ url: `/channel/change/change-status`, data })
  },

  // 导出项目需求变更单 Excel
  exportChange: async (params) => {
    return await request.download({ url: `/channel/change/export-excel`, params })
  }
}
