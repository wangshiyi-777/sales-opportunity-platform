import request from '@/config/axios'

/** 项目成员贡献（二期 §2.4）：金额字段只有总控能拿到，其余角色为 null */
export interface MemberShare {
  userId: number
  nickname?: string | null
  memberRole?: 'dev' | 'pm' | 'impl' | null
  codeupActiveDays: number
  autoDevManDays: number
  closedItemCount: number
  closedBugCount: number
  implTaskManDays: number
  settledManDays?: number | null
  contributionPercent?: number | null
  dailyCostSnapshot?: number | null
  settledLaborCost?: number | null
  frozen?: boolean
}

export interface CostProfile {
  id?: number
  /** 后端 JdbcTemplate 返回蛇形；保存入参是驼峰（见 saveCostProfile） */
  user_id: number
  nickname?: string | null
  role_type: 'dev' | 'pm' | 'impl'
  daily_cost: number
  remark?: string | null
}

export const MemberShareApi = {
  summary: async (projectId: number): Promise<MemberShare[]> =>
    await request.get({ url: '/channel/member-share/summary', params: { projectId } }),
  settle: async (projectId: number, userId: number, settledManDays?: number): Promise<boolean> =>
    await request.put({ url: '/channel/member-share/settle', params: { projectId, userId, settledManDays } }),
  freeze: async (projectId: number): Promise<boolean> =>
    await request.put({ url: '/channel/member-share/freeze', params: { projectId } }),
  costProfiles: async (): Promise<CostProfile[]> =>
    await request.get({ url: '/channel/member-share/cost-profiles' }),
  saveCostProfile: async (data: {
    userId: number
    roleType: 'dev' | 'pm' | 'impl'
    dailyCost: number
    remark?: string | null
  }): Promise<boolean> =>
    await request.put({ url: '/channel/member-share/cost-profile', data })
}
