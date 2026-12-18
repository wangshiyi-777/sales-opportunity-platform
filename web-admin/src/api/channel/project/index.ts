import request from '@/config/axios'
import type { ChannelStatusRequest } from '../common'

/** 阶段条一格：done 做完、doing 进行中、stuck 卡住、todo 还没到 */
export type ProjectSegmentState = 'done' | 'doing' | 'stuck' | 'todo'

/** 项目列表的一行：一个商机的全貌（谈 / 签 / 交付 / 收 + 卡在哪 + 下一步） */
export interface ProjectBoardRow {
  opportunityId: number
  /** 商机乐观锁版本（行内推进阶段用） */
  lockVersion?: number | null
  code?: string
  name?: string
  stage?: string
  stageLabel?: string
  channelPartyId?: number | null
  channelName?: string | null
  customerName?: string | null
  ownerName?: string | null
  contractAmount?: number | null
  upstreamAmount?: number | null
  invoicedAmount?: number | null
  receivedAmount?: number | null
  owedAmount?: number | null
  overdueAmount?: number | null
  unplannedAmount?: number | null
  costPrice?: number | null
  agreedPrice?: number | null
  customerBudget?: number | null
  expectedContractAmount?: number | null
  signedContractCount?: number
  pendingContractCount?: number
  projectStatus?: string | null
  devStatusText?: string | null
  needDev?: boolean | null
  projectCount?: number
  /** 四期：本单有效关系 COMMERCIAL / FINANCE / DELIVERY_ONLY */
  relation?: string
  /** 四期：能否编辑本单商务资料（行内按钮据此显隐，不再只看全局角色） */
  canWriteCommercial?: boolean
  /** P1#4：纯财务能否对本单做财务写操作（已签/已终止合同或 pending 指令） */
  canWriteFinance?: boolean
  /** 四期：能否管本单交付（总控 / 交付项目负责人） */
  canManageProject?: boolean
  projectOwnerUserId?: number | null
  missing?: string | null
  nextAction?: string | null
  nextFollowUpTime?: number | null
  lastFollowUpTime?: number | null
  stuckDays?: number | null
  stuckType?: string | null
  riskLevel?: string | null
  riskReason?: string | null
  devStaleDays?: number | null
  openBlockers?: number | null
  devNeedRepo?: boolean | null
  /** 当前里程碑名（优先进行中，其次第一个未开始） */
  currentMilestone?: string | null
  /** 当前里程碑超期天数（计划日期早于今天且未完成），没超期为空 */
  milestoneOverdueDays?: number | null
  /** 所属视图：talking / signed / delivering / collecting / settled / lost */
  tab?: string
  segments?: Record<string, ProjectSegmentState>
}

export interface ProjectBoardResult {
  counts: Record<string, number>
  total: number
  rows: ProjectBoardRow[]
}

/** 速览抽屉里的最近几条跟进（只给看板右侧分栏用，字段比整页详情少） */
export interface ProjectPeekFollowUp {
  id: number
  authorName?: string | null
  occurredTime?: number | null
  method?: string | null
  content?: string | null
  nextAction?: string | null
  nextFollowUpTime?: number | null
}

/** 速览抽屉里的待办（未完成的交付事项 + 风险待办，统一成一张小卡） */
export interface ProjectPeekTask {
  id?: number | null
  title: string
  kind?: string | null
  dueDate?: number | null
  overdueDays?: number | null
  ownerName?: string | null
  status?: string | null
}

/** 一单的速览数据：阶段进度 / 关键金额 / 最近跟进 / 未完成待办 */
export interface ProjectPeekResult {
  opportunityId: number
  name?: string | null
  code?: string | null
  stageLabel?: string | null
  segments?: Record<string, ProjectSegmentState>
  currentMilestone?: string | null
  milestoneOverdueDays?: number | null
  followUps?: ProjectPeekFollowUp[]
  tasks?: ProjectPeekTask[]
  /** 里程碑完成数 / 总数 */
  milestoneDone?: number | null
  milestoneTotal?: number | null
}

/** 交付项目信息 */
export interface Project {
  id?: number
  lockVersion?: number
  opportunityId?: number
  ownContractId?: number | null
  baselineSolutionVersionId?: number
  code?: string
  name?: string
  ownerUserId?: number
  status?: string
  plannedStartDate?: string | null
  plannedEndDate?: string | null
  actualStartDate?: string | null
  actualEndDate?: string | null
  remark?: string | null
  createTime?: string
}

// 交付项目 API
export const ProjectApi = {
  /** E-70：看板行内换负责人（只改负责人，带版本号防并发覆盖），返回新版本号 */
  changeOwner: async (id: number, ownerUserId: number, lockVersion?: number | null): Promise<number> =>
    await request.post({
      url: '/channel/project/change-owner',
      params: { id, ownerUserId, ...(lockVersion ? { lockVersion } : {}) }
    }),

  // 新建内部项目（不参与经营统计，只用于绑仓库与 AI Review）
  createInternalProject: async (name: string, ownerUserId: number): Promise<number> =>
    await request.post({
      url: '/channel/project/create-internal',
      params: { name, ownerUserId }
    }),

  // 查询交付项目分页
  getProjectPage: async (params: any) => {
    return await request.get({ url: `/channel/project/page`, params })
  },

  // 查询交付项目详情
  getProject: async (id: number) => {
    return await request.get<Project>({ url: `/channel/project/get?id=` + id })
  },

  // 新增交付项目
  createProject: async (data: Project) => {
    return await request.post({ url: `/channel/project/create`, data })
  },

  // 修改交付项目
  updateProject: async (data: Project) => {
    return await request.put({ url: `/channel/project/update`, data })
  },

  // 交付项目状态迁移
  changeProjectStatus: async (data: ChannelStatusRequest) => {
    return await request.post({ url: `/channel/project/change-status`, data })
  },

  // 导出交付项目 Excel
  exportProject: async (params) => {
    return await request.download({ url: `/channel/project/export-excel`, params })
  },

  // 项目列表：商机 / 合同 / 交付 / 应收合成一行，按阶段切视图
  getBoard: async (params: any): Promise<ProjectBoardResult> => {
    return await request.get({ url: `/channel/project/board`, params })
  },

  // 看板行内直改「下一步 / 计划跟进日」：后端顺手记一条跟进留痕，返回是否有实际变化
  quickFollow: async (data: {
    opportunityId: number
    nextAction?: string | null
    nextFollowUpDate?: string | null
    note?: string | null
  }): Promise<boolean> => {
    return await request.put({ url: '/channel/opportunity/quick-follow', data })
  },

  /**
   * 看板右侧速览：一屏要的东西（阶段进度、最近 3 条跟进、未完成待办、里程碑进度）。
   * 金额列直接复用看板行上的已脱敏值，这里不重复返回价格，避免两处口径打架。
   */
  getPeek: async (opportunityId: number): Promise<ProjectPeekResult> => {
    return await request.get({ url: `/channel/project/peek`, params: { opportunityId } })
  }
}
