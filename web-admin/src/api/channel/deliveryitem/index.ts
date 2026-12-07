import request from '@/config/axios'

/** 交付修改 / 任务池（二期 §2.3） */
export type DeliveryItemKind = 'impl_task' | 'bug' | 'minor_tweak' | 'new_feature'
export type DeliveryItemStatus = 'todo' | 'doing' | 'to_verify' | 'closed'
export type GateStatus = 'not_required' | 'pending_decision' | 'to_formal_change' | 'approved_free_gift'

/**
 * 后端走 JdbcTemplate 返回原始列名（蛇形），而登记入参是 record（驼峰）。
 * 两套都声明在这里，避免前端混用：列表用蛇形字段，提交用驼峰。
 */
export interface DeliveryItem {
  id: number
  project_id: number
  opportunity_id?: number | null
  milestone_id?: number | null
  code?: string | null
  title: string
  description?: string | null
  file_ids?: string | null
  item_kind: DeliveryItemKind
  scope_gate_status: GateStatus
  linked_change_id?: number | null
  assignee_user_id?: number | null
  assignee_name?: string | null
  estimated_man_days: number
  actual_man_days?: number | null
  due_date?: string | null
  status: DeliveryItemStatus
  closed_time?: string | null
}

/** 登记入参：必须与后端 ItemInput record 的字段名一致（驼峰） */
export interface DeliveryItemInput {
  kind: DeliveryItemKind
  title: string
  description?: string | null
  fileIds?: string | null
  milestoneId?: number | null
  assigneeUserId?: number | null
  verifierUserId?: number | null
  estimatedManDays?: number
  dueDate?: string | null
}

// 顺序：实施任务 / 缺陷 / 微调 / 新增功能（新功能与超阈值微调会走范围拍板）
export const DELIVERY_KIND_LABELS: Record<DeliveryItemKind, string> = {
  impl_task: '实施任务',
  bug: '缺陷修复',
  minor_tweak: '沟通微调',
  new_feature: '新增功能'
}

export const DELIVERY_STATUS_LABELS: Record<DeliveryItemStatus, string> = {
  todo: '待处理',
  doing: '处理中',
  to_verify: '待验证',
  closed: '已关闭'
}

export const DeliveryItemApi = {
  list: async (projectId: number, status?: DeliveryItemStatus): Promise<DeliveryItem[]> =>
    await request.get({ url: '/channel/delivery-item/list', params: { projectId, status } }),
  mine: async (): Promise<DeliveryItem[]> => await request.get({ url: '/channel/delivery-item/mine' }),
  create: async (data: {
    projectId: number
    sourceInboxId?: number | null
    items: DeliveryItemInput[]
  }): Promise<number[]> =>
    await request.post({ url: '/channel/delivery-item/create', data }),
  changeStatus: async (data: { id: number; status: DeliveryItemStatus; actualManDays?: number }): Promise<boolean> =>
    await request.put({ url: '/channel/delivery-item/change-status', data }),
  decideGate: async (data: { id: number; outcome: 'free_gift' | 'formal_change'; changeId?: number }): Promise<boolean> =>
    await request.put({ url: '/channel/delivery-item/decide-gate', data }),
  /** 行内极速指派 / 改截止日（派单权）；空值表示清空 */
  assign: async (data: { id: number; assigneeUserId?: number | null; dueDate?: string | null }): Promise<boolean> =>
    await request.put({ url: '/channel/delivery-item/assign', data }),
  /** 行内一键流转：本人凭 update-status，替别人需派单权（后端再校验一次） */
  advance: async (data: { id: number; status: DeliveryItemStatus; actualManDays?: number }): Promise<boolean> =>
    await request.put({ url: '/channel/delivery-item/advance', data }),
  /** 按状态分组计数 */
  counts: async (projectId: number): Promise<Record<'todo' | 'doing' | 'to_verify' | 'gate', number>> =>
    await request.get({ url: '/channel/delivery-item/counts', params: { projectId } }),
  dueRisks: async (projectId: number): Promise<{ milestone_id: number; milestone_name: string; planned_date: string; open_count: number }[]> =>
    await request.get({ url: '/channel/delivery-item/due-risks', params: { projectId } }),
  customerReply: async (projectId: number): Promise<{ text: string }> =>
    await request.get({ url: '/channel/delivery-item/customer-reply', params: { projectId } })
}
